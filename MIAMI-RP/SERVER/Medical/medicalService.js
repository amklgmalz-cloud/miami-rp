import { runInTransaction } from '../Database/db.js';
import { sanitizeText } from '../Security/crypto.js';

export class MedicalError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.status = status;
  }
}

const HOSPITAL_SPAWN = Object.freeze({ x: 180.0, y: 2.0, z: -120.0, district: 'medical' });
const MAX_TREATMENT_COST = 5_000;
const EMERGENCY_REVIVE_COST = 200;

export function createMedicalService(db) {
  function assertOwnsCharacter(userId, characterId) {
    const ch = db.prepare(`
      SELECT c.id, c.cash, c.health, c.hunger, b.balance AS bank_balance, b.is_frozen
      FROM characters c
      JOIN bank_accounts b ON b.character_id = c.id
      WHERE c.id = ? AND c.user_id = ?
    `).get(characterId, userId);
    if (!ch) throw new MedicalError('Character not found or unauthorized.', 404);
    return ch;
  }

  function assertOnDutyMedic(userId, medicCharacterId) {
    const row = db.prepare(`
      SELECT c.id, c.full_name
      FROM characters c
      JOIN faction_members fm ON fm.character_id = c.id
      JOIN factions f ON f.id = fm.faction_id
      WHERE c.id = ? AND c.user_id = ? AND f.faction_type = 'medical'
    `).get(medicCharacterId, userId);
    if (!row) throw new MedicalError('Only medical staff can perform treatments.', 403);
    return row;
  }

  function treatPatient(userId, { medicCharacterId, patientCharacterId, diagnosis, treatment, cost = 150, idempotencyKey = null }) {
    assertOnDutyMedic(userId, medicCharacterId);
    const cleanDiagnosis = sanitizeText(diagnosis, 160);
    const cleanTreatment = sanitizeText(treatment, 160);
    if (!cleanDiagnosis || !cleanTreatment) {
      throw new MedicalError('Diagnosis and treatment are required.', 400);
    }

    const bill = Number(cost);
    if (!Number.isInteger(bill) || bill < 0 || bill > MAX_TREATMENT_COST) {
      throw new MedicalError(`Treatment cost must be between 0 and ${MAX_TREATMENT_COST}.`, 400);
    }
    const key = idempotencyKey ? sanitizeText(idempotencyKey, 96) : null;

    return runInTransaction(db, () => {
      if (key) {
        const dup = db.prepare('SELECT id FROM transactions WHERE idempotency_key = ?').get(key);
        if (dup) return { duplicate: true, transactionId: dup.id };
      }

      const patient = db.prepare(`
        SELECT c.id, c.cash, b.balance AS bank_balance, b.is_frozen
        FROM characters c
        JOIN bank_accounts b ON b.character_id = c.id
        WHERE c.id = ?
      `).get(patientCharacterId);
      if (!patient) throw new MedicalError('Patient character not found.', 404);

      const now = new Date().toISOString();
      let charged = 0;
      let pool = 'cash';

      if (bill > 0) {
        if (patient.cash >= bill) {
          db.prepare('UPDATE characters SET cash = cash - ?, updated_at = ? WHERE id = ?').run(bill, now, patientCharacterId);
          charged = bill;
          pool = 'cash';
        } else if (!patient.is_frozen && patient.bank_balance >= bill) {
          db.prepare('UPDATE bank_accounts SET balance = balance - ?, updated_at = ? WHERE character_id = ?').run(bill, now, patientCharacterId);
          charged = bill;
          pool = 'bank';
        } else {
          throw new MedicalError('Patient cannot afford this treatment.', 400);
        }

        db.prepare(`
          INSERT INTO transactions (idempotency_key, tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
          VALUES (?, 'purchase', ?, NULL, ?, ?, ?, ?)
        `).run(key, patientCharacterId, charged, pool, `Medical treatment: ${cleanTreatment}`, now);
      }

      db.prepare('UPDATE characters SET health = 100.0, updated_at = ? WHERE id = ?').run(now, patientCharacterId);
      const res = db.prepare(`
        INSERT INTO medical_records (patient_character_id, medic_character_id, diagnosis, treatment, cost, created_at)
        VALUES (?, ?, ?, ?, ?, ?)
      `).run(patientCharacterId, medicCharacterId, cleanDiagnosis, cleanTreatment, charged, now);

      return {
        duplicate: false,
        recordId: Number(res.lastInsertRowid),
        patientCharacterId,
        health: 100.0,
        charged,
        paymentPool: pool,
      };
    });
  }

  function reviveAtHospital(userId, { characterId, idempotencyKey = null }) {
    const key = idempotencyKey ? sanitizeText(idempotencyKey, 96) : null;
    return runInTransaction(db, () => {
      if (key) {
        const dup = db.prepare('SELECT id FROM transactions WHERE idempotency_key = ?').get(key);
        if (dup) return { duplicate: true, transactionId: dup.id };
      }

      const ch = assertOwnsCharacter(userId, characterId);
      const now = new Date().toISOString();
      let charged = 0;
      let pool = 'cash';

      // Never soft-lock broke players; emergency public aid covers the bill if funds are too low.
      if (ch.cash >= EMERGENCY_REVIVE_COST) {
        db.prepare('UPDATE characters SET cash = cash - ? WHERE id = ?').run(EMERGENCY_REVIVE_COST, characterId);
        charged = EMERGENCY_REVIVE_COST;
        pool = 'cash';
      } else if (!ch.is_frozen && ch.bank_balance >= EMERGENCY_REVIVE_COST) {
        db.prepare('UPDATE bank_accounts SET balance = balance - ?, updated_at = ? WHERE character_id = ?')
          .run(EMERGENCY_REVIVE_COST, now, characterId);
        charged = EMERGENCY_REVIVE_COST;
        pool = 'bank';
      }

      if (charged > 0) {
        db.prepare(`
          INSERT INTO transactions (idempotency_key, tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
          VALUES (?, 'purchase', ?, NULL, ?, ?, 'Emergency hospital revival', ?)
        `).run(key, characterId, charged, pool, now);
      }

      const newHunger = Math.max(Number(ch.hunger), 50.0);
      db.prepare(`
        UPDATE characters SET health = 100.0, hunger = ?, pos_x = ?, pos_y = ?, pos_z = ?, district = ?, updated_at = ?
        WHERE id = ?
      `).run(newHunger, HOSPITAL_SPAWN.x, HOSPITAL_SPAWN.y, HOSPITAL_SPAWN.z, HOSPITAL_SPAWN.district, now, characterId);

      const res = db.prepare(`
        INSERT INTO medical_records (patient_character_id, medic_character_id, diagnosis, treatment, cost, created_at)
        VALUES (?, NULL, 'Emergency admission', 'Hospital revival and stabilization', ?, ?)
      `).run(characterId, charged, now);

      return {
        duplicate: false,
        recordId: Number(res.lastInsertRowid),
        health: 100.0,
        hunger: newHunger,
        charged,
        paymentPool: pool,
        spawn: HOSPITAL_SPAWN,
      };
    });
  }

  function listRecords(userId, characterId) {
    assertOwnsCharacter(userId, characterId);
    return db.prepare(`
      SELECT mr.id, mr.diagnosis, mr.treatment, mr.cost, mr.created_at, mc.full_name AS medic_name
      FROM medical_records mr
      LEFT JOIN characters mc ON mc.id = mr.medic_character_id
      WHERE mr.patient_character_id = ?
      ORDER BY mr.id DESC
    `).all(characterId);
  }

  return { treatPatient, reviveAtHospital, listRecords };
}
