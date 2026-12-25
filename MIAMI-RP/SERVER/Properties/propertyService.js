import { runInTransaction } from '../Database/db.js';
import { sanitizeText } from '../Security/crypto.js';

export class PropertyError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.status = status;
  }
}

const SELL_REFUND_RATIO = 0.7;

export function createPropertyService(db) {
  function assertOwnsCharacter(userId, characterId) {
    const ch = db.prepare(`
      SELECT c.id, c.cash, b.balance AS bank_balance, b.is_frozen
      FROM characters c
      JOIN bank_accounts b ON b.character_id = c.id
      WHERE c.id = ? AND c.user_id = ?
    `).get(characterId, userId);
    if (!ch) throw new PropertyError('Character not found or unauthorized.', 404);
    return ch;
  }

  function listProperties({ district = null, forSaleOnly = false } = {}) {
    const conditions = [];
    const params = [];
    if (district) {
      conditions.push('p.district = ?');
      params.push(sanitizeText(district, 32));
    }
    if (forSaleOnly) {
      conditions.push('p.is_for_sale = 1 AND po.property_id IS NULL');
    }
    const whereClause = conditions.length > 0 ? `WHERE ${conditions.join(' AND ')}` : '';
    return db.prepare(`
      SELECT p.id, p.code, p.property_type, p.district, p.price, p.rent_price,
             p.pos_x, p.pos_y, p.pos_z, p.parking_slots, p.is_for_sale,
             CASE WHEN po.property_id IS NULL THEN 0 ELSE 1 END AS is_owned,
             oc.full_name AS owner_name
      FROM properties p
      LEFT JOIN property_ownership po ON po.property_id = p.id
      LEFT JOIN characters oc ON oc.id = po.owner_character_id
      ${whereClause}
      ORDER BY p.district ASC, p.price ASC
    `).all(...params);
  }

  function listOwnedProperties(userId, characterId) {
    assertOwnsCharacter(userId, characterId);
    return db.prepare(`
      SELECT p.*, po.ownership_type, po.bills_due, po.acquired_at
      FROM properties p
      JOIN property_ownership po ON po.property_id = p.id
      WHERE po.owner_character_id = ?
      ORDER BY p.id ASC
    `).all(characterId);
  }

  function buyProperty(userId, { characterId, propertyId, paymentPool = 'bank', idempotencyKey = null }) {
    const pool = paymentPool === 'cash' ? 'cash' : 'bank';
    const key = idempotencyKey ? sanitizeText(idempotencyKey, 96) : null;

    return runInTransaction(db, () => {
      if (key) {
        const dup = db.prepare('SELECT id FROM transactions WHERE idempotency_key = ?').get(key);
        if (dup) return { duplicate: true, transactionId: dup.id };
      }

      const ch = assertOwnsCharacter(userId, characterId);
      const prop = db.prepare('SELECT * FROM properties WHERE id = ?').get(propertyId);
      if (!prop) throw new PropertyError('Property not found.', 404);

      const existing = db.prepare('SELECT owner_character_id FROM property_ownership WHERE property_id = ?').get(propertyId);
      if (!prop.is_for_sale || existing) {
        throw new PropertyError('Property is not available for purchase.', 409);
      }

      const now = new Date().toISOString();
      if (pool === 'bank') {
        if (ch.is_frozen) throw new PropertyError('Bank account is frozen.', 403);
        if (ch.bank_balance < prop.price) throw new PropertyError('Insufficient bank balance.', 400);
        db.prepare('UPDATE bank_accounts SET balance = balance - ?, updated_at = ? WHERE character_id = ?')
          .run(prop.price, now, characterId);
      } else {
        if (ch.cash < prop.price) throw new PropertyError('Insufficient cash.', 400);
        db.prepare('UPDATE characters SET cash = cash - ?, updated_at = ? WHERE id = ?')
          .run(prop.price, now, characterId);
      }

      db.prepare('UPDATE properties SET is_for_sale = 0 WHERE id = ?').run(propertyId);
      db.prepare(`
        INSERT INTO property_ownership (property_id, owner_character_id, ownership_type, bills_due, acquired_at)
        VALUES (?, ?, 'owned', 0, ?)
      `).run(propertyId, characterId, now);

      const tx = db.prepare(`
        INSERT INTO transactions (idempotency_key, tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
        VALUES (?, 'purchase', ?, NULL, ?, ?, ?, ?)
      `).run(key, characterId, prop.price, pool, `Property purchase: ${prop.code}`, now);

      return {
        duplicate: false,
        transactionId: Number(tx.lastInsertRowid),
        propertyId: prop.id,
        code: prop.code,
        pricePaid: prop.price,
        paymentPool: pool,
        cashRemaining: pool === 'cash' ? ch.cash - prop.price : ch.cash,
        bankRemaining: pool === 'bank' ? ch.bank_balance - prop.price : ch.bank_balance,
      };
    });
  }

  function sellProperty(userId, { characterId, propertyId, idempotencyKey = null }) {
    const key = idempotencyKey ? sanitizeText(idempotencyKey, 96) : null;
    return runInTransaction(db, () => {
      if (key) {
        const dup = db.prepare('SELECT id FROM transactions WHERE idempotency_key = ?').get(key);
        if (dup) return { duplicate: true, transactionId: dup.id };
      }

      const ch = assertOwnsCharacter(userId, characterId);
      const owned = db.prepare(`
        SELECT p.*, po.bills_due
        FROM properties p
        JOIN property_ownership po ON po.property_id = p.id
        WHERE p.id = ? AND po.owner_character_id = ?
      `).get(propertyId, characterId);
      if (!owned) throw new PropertyError('Property not owned by this character.', 403);
      if (owned.bills_due > 0) throw new PropertyError('Pay outstanding property bills before selling.', 400);

      const refund = Math.floor(owned.price * SELL_REFUND_RATIO);
      const now = new Date().toISOString();

      db.prepare('DELETE FROM property_ownership WHERE property_id = ?').run(propertyId);
      db.prepare('UPDATE properties SET is_for_sale = 1 WHERE id = ?').run(propertyId);
      db.prepare('UPDATE bank_accounts SET balance = balance + ?, updated_at = ? WHERE character_id = ?')
        .run(refund, now, characterId);

      const tx = db.prepare(`
        INSERT INTO transactions (idempotency_key, tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
        VALUES (?, 'sale', NULL, ?, ?, 'bank', ?, ?)
      `).run(key, characterId, refund, `Property sale: ${owned.code}`, now);

      return {
        duplicate: false,
        transactionId: Number(tx.lastInsertRowid),
        propertyId: owned.id,
        refund,
        bankBalance: ch.bank_balance + refund,
      };
    });
  }

  function payBills(userId, { characterId, propertyId, idempotencyKey = null }) {
    const key = idempotencyKey ? sanitizeText(idempotencyKey, 96) : null;
    return runInTransaction(db, () => {
      if (key) {
        const dup = db.prepare('SELECT id FROM transactions WHERE idempotency_key = ?').get(key);
        if (dup) return { duplicate: true, transactionId: dup.id };
      }

      const ch = assertOwnsCharacter(userId, characterId);
      const owned = db.prepare(`
        SELECT p.code, po.bills_due
        FROM property_ownership po
        JOIN properties p ON p.id = po.property_id
        WHERE po.property_id = ? AND po.owner_character_id = ?
      `).get(propertyId, characterId);
      if (!owned) throw new PropertyError('Property not owned by this character.', 403);
      if (owned.bills_due <= 0) return { duplicate: false, paid: 0, bankBalance: ch.bank_balance };

      if (ch.is_frozen) throw new PropertyError('Bank account is frozen.', 403);
      if (ch.bank_balance < owned.bills_due) throw new PropertyError('Insufficient bank balance for bills.', 400);

      const now = new Date().toISOString();
      db.prepare('UPDATE bank_accounts SET balance = balance - ?, updated_at = ? WHERE character_id = ?')
        .run(owned.bills_due, now, characterId);
      db.prepare('UPDATE property_ownership SET bills_due = 0 WHERE property_id = ?').run(propertyId);
      const tx = db.prepare(`
        INSERT INTO transactions (idempotency_key, tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
        VALUES (?, 'purchase', ?, NULL, ?, 'bank', ?, ?)
      `).run(key, characterId, owned.bills_due, `Property bills: ${owned.code}`, now);

      return {
        duplicate: false,
        transactionId: Number(tx.lastInsertRowid),
        paid: owned.bills_due,
        bankBalance: ch.bank_balance - owned.bills_due,
      };
    });
  }

  return { listProperties, listOwnedProperties, buyProperty, sellProperty, payBills };
}
