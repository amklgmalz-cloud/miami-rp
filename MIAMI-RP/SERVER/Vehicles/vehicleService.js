import crypto from 'node:crypto';
import { runInTransaction } from '../Database/db.js';

export class VehicleError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.status = status;
  }
}

export const VEHICLE_CATALOG = Object.freeze({
  miami_sedan: { category: 'sedan', nameAr: 'سيدان ميامي', nameEn: 'Miami Sedan', price: 3500, fuelPricePerUnit: 2 },
  sunset_suv: { category: 'suv', nameAr: 'إس يو في غروب', nameEn: 'Sunset SUV', price: 7500, fuelPricePerUnit: 3 },
  coast_sports: { category: 'sports', nameAr: 'سبورت الساحل', nameEn: 'Coast Sports', price: 18000, fuelPricePerUnit: 4 },
  ocean_supercar: { category: 'supercar', nameAr: 'سوبركار أوشن', nameEn: 'Ocean Supercar', price: 45000, fuelPricePerUnit: 5 },
  work_pickup: { category: 'pickup', nameAr: 'بيك أب عمل', nameEn: 'Work Pickup', price: 5200, fuelPricePerUnit: 2 },
  palm_bike: { category: 'motorcycle', nameAr: 'دراجة النخيل', nameEn: 'Palm Bike', price: 2400, fuelPricePerUnit: 1 },
});

export function createVehicleService(db) {
  function generatePlate() {
    const letters = 'ABCDEFGHJKLMNPRSTUVWXYZ';
    const l1 = letters[crypto.randomInt(0, letters.length)];
    const l2 = letters[crypto.randomInt(0, letters.length)];
    const num = crypto.randomInt(1000, 9999);
    return `MIA-${l1}${l2}${num}`;
  }

  function assertOwnsCharacter(userId, characterId) {
    const ch = db.prepare('SELECT id, cash FROM characters WHERE id = ? AND user_id = ?').get(characterId, userId);
    if (!ch) throw new VehicleError('Character not found or unauthorized.', 404);
    return ch;
  }

  function assertOwnsVehicle(userId, vehicleId) {
    const row = db.prepare(`
      SELECT v.*, vo.owner_character_id, c.user_id, c.cash
      FROM vehicles v
      JOIN vehicle_ownership vo ON vo.vehicle_id = v.id
      JOIN characters c ON c.id = vo.owner_character_id
      WHERE v.id = ?
    `).get(vehicleId);
    if (!row || row.user_id !== userId) {
      throw new VehicleError('Vehicle not found or unauthorized.', 403);
    }
    return row;
  }

  function getCatalog() {
    return Object.entries(VEHICLE_CATALOG).map(([modelCode, spec]) => ({ modelCode, ...spec }));
  }

  function listOwnedVehicles(userId, characterId) {
    assertOwnsCharacter(userId, characterId);
    return db.prepare(`
      SELECT v.*, vo.registered_at
      FROM vehicles v
      JOIN vehicle_ownership vo ON vo.vehicle_id = v.id
      WHERE vo.owner_character_id = ?
      ORDER BY v.id DESC
    `).all(characterId);
  }

  function buyVehicle(userId, { characterId, modelCode, colorHex = '#1f2937', idempotencyKey = null }) {
    const spec = VEHICLE_CATALOG[modelCode];
    if (!spec) throw new VehicleError('Unknown vehicle model.', 400);
    if (!/^#[0-9a-fA-F]{6}$/.test(String(colorHex))) {
      throw new VehicleError('Invalid colorHex format.', 400);
    }

    return runInTransaction(db, () => {
      if (idempotencyKey) {
        const dup = db.prepare('SELECT id FROM transactions WHERE idempotency_key = ?').get(String(idempotencyKey));
        if (dup) return { duplicate: true, transactionId: dup.id };
      }
      const ch = assertOwnsCharacter(userId, characterId);
      if (ch.cash < spec.price) throw new VehicleError('Insufficient cash to buy vehicle.', 400);

      let plate = generatePlate();
      while (db.prepare('SELECT id FROM vehicles WHERE plate_number = ?').get(plate)) {
        plate = generatePlate();
      }
      const now = new Date().toISOString();
      db.prepare('UPDATE characters SET cash = cash - ?, updated_at = ? WHERE id = ?').run(spec.price, now, characterId);
      const vRes = db.prepare(`
        INSERT INTO vehicles (model_code, category, plate_number, color_hex, fuel, health, is_locked, garage_id, created_at, updated_at)
        VALUES (?, ?, ?, ?, 100.0, 1000.0, 1, 'downtown_main', ?, ?)
      `).run(modelCode, spec.category, plate, colorHex, now, now);
      const vehicleId = Number(vRes.lastInsertRowid);

      db.prepare('INSERT INTO vehicle_ownership (vehicle_id, owner_character_id, registered_at) VALUES (?, ?, ?)')
        .run(vehicleId, characterId, now);

      db.prepare(`
        INSERT INTO transactions (idempotency_key, tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
        VALUES (?, 'purchase', ?, NULL, ?, 'cash', ?, ?)
      `).run(idempotencyKey ? String(idempotencyKey) : null, characterId, spec.price, `Vehicle purchase: ${modelCode} (${plate})`, now);

      return {
        duplicate: false,
        vehicle: db.prepare('SELECT * FROM vehicles WHERE id = ?').get(vehicleId),
        cashRemaining: ch.cash - spec.price,
      };
    });
  }

  function setLockState(userId, { vehicleId, locked }) {
    assertOwnsVehicle(userId, vehicleId);
    const val = locked ? 1 : 0;
    db.prepare('UPDATE vehicles SET is_locked = ?, updated_at = ? WHERE id = ?')
      .run(val, new Date().toISOString(), vehicleId);
    return { vehicleId, isLocked: Boolean(val) };
  }

  function refuelVehicle(userId, { vehicleId, units = 100 }) {
    const reqUnits = Number(units);
    if (!Number.isFinite(reqUnits) || reqUnits <= 0) {
      throw new VehicleError('Fuel units must be positive.', 400);
    }
    return runInTransaction(db, () => {
      const v = assertOwnsVehicle(userId, vehicleId);
      const spec = VEHICLE_CATALOG[v.model_code];
      const missing = Math.max(0, 100 - Number(v.fuel));
      const added = Math.min(missing, reqUnits);
      if (added <= 0) return { vehicleId, fuel: 100, cost: 0, cashRemaining: v.cash };

      const cost = Math.ceil(added * (spec?.fuelPricePerUnit || 2));
      if (v.cash < cost) throw new VehicleError('Insufficient cash for fuel.', 400);

      const newFuel = Math.min(100, Number(v.fuel) + added);
      const now = new Date().toISOString();
      db.prepare('UPDATE characters SET cash = cash - ?, updated_at = ? WHERE id = ?').run(cost, now, v.owner_character_id);
      db.prepare('UPDATE vehicles SET fuel = ?, updated_at = ? WHERE id = ?').run(newFuel, now, vehicleId);
      db.prepare(`
        INSERT INTO transactions (tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
        VALUES ('purchase', ?, NULL, ?, 'cash', ?, ?)
      `).run(v.owner_character_id, cost, `Fuel refill for ${v.plate_number}`, now);

      return { vehicleId, fuel: Number(newFuel.toFixed(1)), cost, cashRemaining: v.cash - cost };
    });
  }

  return { getCatalog, listOwnedVehicles, buyVehicle, setLockState, refuelVehicle };
}
