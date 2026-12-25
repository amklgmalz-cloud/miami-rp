import { runInTransaction } from '../Database/db.js';
import { sanitizeText } from '../Security/crypto.js';

export class InventoryError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.status = status;
  }
}

const MAX_CARRY_WEIGHT_KG = 30.0;

const ITEM_EFFECTS = Object.freeze({
  water_bottle: { hungerDelta: 15, healthDelta: 5 },
  burger: { hungerDelta: 40, healthDelta: 10 },
  bandage: { hungerDelta: 0, healthDelta: 25 },
  medkit: { hungerDelta: 0, healthDelta: 50 },
});

export function createInventoryService(db) {
  function assertOwnsCharacter(userId, characterId) {
    const ch = db.prepare(`
      SELECT id, cash, health, hunger FROM characters WHERE id = ? AND user_id = ?
    `).get(characterId, userId);
    if (!ch) throw new InventoryError('Character not found or unauthorized.', 404);
    return ch;
  }

  function getShopCatalog() {
    return db.prepare(`
      SELECT id, name_ar, name_en, description_ar, description_en, icon_key, category, weight, stack_limit, base_price
      FROM inventory_items
      WHERE base_price > 0
      ORDER BY category ASC, base_price ASC
    `).all();
  }

  function getInventory(userId, characterId) {
    assertOwnsCharacter(userId, characterId);
    const items = db.prepare(`
      SELECT i.item_id, i.quantity, i.updated_at,
             it.name_ar, it.name_en, it.description_ar, it.description_en,
             it.icon_key, it.category, it.weight, it.stack_limit, it.base_price
      FROM inventory i
      JOIN inventory_items it ON it.id = i.item_id
      WHERE i.character_id = ?
      ORDER BY it.category ASC, it.id ASC
    `).all(characterId);

    const totalWeight = Number(items.reduce((sum, r) => sum + Number(r.weight) * r.quantity, 0).toFixed(2));
    return { items, totalWeight, maxWeight: MAX_CARRY_WEIGHT_KG };
  }

  function buyItem(userId, { characterId, itemId, quantity = 1, idempotencyKey = null }) {
    const qty = Number(quantity);
    if (!Number.isInteger(qty) || qty <= 0 || qty > 50) {
      throw new InventoryError('Quantity must be an integer between 1 and 50.', 400);
    }
    const key = idempotencyKey ? sanitizeText(idempotencyKey, 96) : null;

    return runInTransaction(db, () => {
      if (key) {
        const dup = db.prepare('SELECT id FROM transactions WHERE idempotency_key = ?').get(key);
        if (dup) return { duplicate: true, transactionId: dup.id };
      }

      const ch = assertOwnsCharacter(userId, characterId);
      const item = db.prepare('SELECT * FROM inventory_items WHERE id = ?').get(String(itemId || ''));
      if (!item || item.base_price <= 0) {
        throw new InventoryError('Item is not available for purchase.', 404);
      }

      const existing = db.prepare('SELECT quantity FROM inventory WHERE character_id = ? AND item_id = ?')
        .get(characterId, item.id);
      const newQty = (existing?.quantity || 0) + qty;
      if (newQty > item.stack_limit) {
        throw new InventoryError(`Stack limit exceeded (max ${item.stack_limit}).`, 400);
      }

      const currentWeightRow = db.prepare(`
        SELECT COALESCE(SUM(i.quantity * it.weight), 0) AS total_weight
        FROM inventory i
        JOIN inventory_items it ON it.id = i.item_id
        WHERE i.character_id = ?
      `).get(characterId);
      const nextWeight = Number(currentWeightRow.total_weight) + Number(item.weight) * qty;
      if (nextWeight > MAX_CARRY_WEIGHT_KG) {
        throw new InventoryError(`Inventory weight limit exceeded (max ${MAX_CARRY_WEIGHT_KG} kg).`, 400);
      }

      const totalCost = item.base_price * qty;
      if (ch.cash < totalCost) throw new InventoryError('Insufficient cash.', 400);

      const now = new Date().toISOString();
      db.prepare('UPDATE characters SET cash = cash - ?, updated_at = ? WHERE id = ?').run(totalCost, now, characterId);
      if (existing) {
        db.prepare('UPDATE inventory SET quantity = ?, updated_at = ? WHERE character_id = ? AND item_id = ?')
          .run(newQty, now, characterId, item.id);
      } else {
        db.prepare('INSERT INTO inventory (character_id, item_id, quantity, updated_at) VALUES (?, ?, ?, ?)')
          .run(characterId, item.id, newQty, now);
      }

      const tx = db.prepare(`
        INSERT INTO transactions (idempotency_key, tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
        VALUES (?, 'purchase', ?, NULL, ?, 'cash', ?, ?)
      `).run(key, characterId, totalCost, `Shop purchase: ${qty}x ${item.id}`, now);

      return {
        duplicate: false,
        transactionId: Number(tx.lastInsertRowid),
        itemId: item.id,
        quantity: newQty,
        totalCost,
        cashRemaining: ch.cash - totalCost,
        totalWeight: Number(nextWeight.toFixed(2)),
      };
    });
  }

  function useItem(userId, { characterId, itemId }) {
    return runInTransaction(db, () => {
      const ch = assertOwnsCharacter(userId, characterId);
      const cleanItemId = String(itemId || '');
      const effect = ITEM_EFFECTS[cleanItemId];
      if (!effect) throw new InventoryError('Item cannot be consumed directly.', 400);

      const existing = db.prepare('SELECT quantity FROM inventory WHERE character_id = ? AND item_id = ?')
        .get(characterId, cleanItemId);
      if (!existing || existing.quantity <= 0) {
        throw new InventoryError('Item not found in inventory.', 404);
      }

      const now = new Date().toISOString();
      const remainingQty = existing.quantity - 1;
      if (remainingQty <= 0) {
        db.prepare('DELETE FROM inventory WHERE character_id = ? AND item_id = ?').run(characterId, cleanItemId);
      } else {
        db.prepare('UPDATE inventory SET quantity = ?, updated_at = ? WHERE character_id = ? AND item_id = ?')
          .run(remainingQty, now, characterId, cleanItemId);
      }

      const newHealth = Math.min(100.0, Number(ch.health) + effect.healthDelta);
      const newHunger = Math.min(100.0, Number(ch.hunger) + effect.hungerDelta);
      db.prepare('UPDATE characters SET health = ?, hunger = ?, updated_at = ? WHERE id = ?')
        .run(newHealth, newHunger, now, characterId);

      return { itemId: cleanItemId, remainingQuantity: remainingQty, health: newHealth, hunger: newHunger };
    });
  }

  function dropItem(userId, { characterId, itemId, quantity = 1 }) {
    const qty = Number(quantity);
    if (!Number.isInteger(qty) || qty <= 0) {
      throw new InventoryError('Drop quantity must be a positive integer.', 400);
    }
    return runInTransaction(db, () => {
      assertOwnsCharacter(userId, characterId);
      const cleanItemId = String(itemId || '');
      const existing = db.prepare('SELECT quantity FROM inventory WHERE character_id = ? AND item_id = ?')
        .get(characterId, cleanItemId);
      if (!existing || existing.quantity < qty) {
        throw new InventoryError('Not enough items to drop.', 400);
      }

      const remainingQty = existing.quantity - qty;
      if (remainingQty <= 0) {
        db.prepare('DELETE FROM inventory WHERE character_id = ? AND item_id = ?').run(characterId, cleanItemId);
      } else {
        db.prepare('UPDATE inventory SET quantity = ?, updated_at = ? WHERE character_id = ? AND item_id = ?')
          .run(remainingQty, new Date().toISOString(), characterId, cleanItemId);
      }

      return { itemId: cleanItemId, remainingQuantity: remainingQty };
    });
  }

  return { getShopCatalog, getInventory, buyItem, useItem, dropItem };
}
