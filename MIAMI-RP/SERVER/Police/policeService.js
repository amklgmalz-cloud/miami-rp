import { runInTransaction } from '../Database/db.js';
import { sanitizeText } from '../Security/crypto.js';

export class PoliceError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.status = status;
  }
}

const JAIL_SPAWN = Object.freeze({ x: -120.0, y: 2.0, z: -140.0, district: 'police' });
const RELEASE_SPAWN = Object.freeze({ x: -102.0, y: 2.0, z: -128.0, district: 'police' });
const MAX_FINE_AMOUNT = 50_000;
const MIN_JAIL_SECONDS = 30;
const MAX_JAIL_SECONDS = 3600;

export function createPoliceService(db) {
  function assertOwnsCharacter(userId, characterId) {
    const ch = db.prepare(`
      SELECT c.id, c.user_id, c.full_name, c.cash, b.balance AS bank_balance, b.is_frozen
      FROM characters c
      JOIN bank_accounts b ON b.character_id = c.id
      WHERE c.id = ? AND c.user_id = ?
    `).get(characterId, userId);
    if (!ch) throw new PoliceError('Character not found or unauthorized.', 404);
    return ch;
  }

  function assertOnDutyPoliceOfficer(userId, officerCharacterId) {
    const row = db.prepare(`
      SELECT c.id, c.full_name, fm.rank_level, fm.rank_title, f.code AS faction_code, f.faction_type
      FROM characters c
      JOIN faction_members fm ON fm.character_id = c.id
      JOIN factions f ON f.id = fm.faction_id
      WHERE c.id = ? AND c.user_id = ? AND f.faction_type = 'police'
    `).get(officerCharacterId, userId);
    if (!row) throw new PoliceError('Only police officers can perform this action.', 403);
    return row;
  }

  function listFactions() {
    return db.prepare('SELECT id, code, name_ar, name_en, faction_type FROM factions ORDER BY id ASC').all();
  }

  function getDutyStatus(userId, characterId) {
    assertOwnsCharacter(userId, characterId);
    const membership = db.prepare(`
      SELECT f.code, f.name_ar, f.name_en, f.faction_type, fm.rank_level, fm.rank_title, fm.joined_at
      FROM faction_members fm
      JOIN factions f ON f.id = fm.faction_id
      WHERE fm.character_id = ?
    `).get(characterId);
    return membership || null;
  }

  function issueFine(userId, { officerCharacterId, targetCharacterId, reason, amount }) {
    assertOnDutyPoliceOfficer(userId, officerCharacterId);
    const cleanReason = sanitizeText(reason, 200);
    if (!cleanReason) throw new PoliceError('Fine reason is required.', 400);

    const fineAmount = Number(amount);
    if (!Number.isInteger(fineAmount) || fineAmount <= 0 || fineAmount > MAX_FINE_AMOUNT) {
      throw new PoliceError(`Fine amount must be an integer between 1 and ${MAX_FINE_AMOUNT}.`, 400);
    }

    const target = db.prepare('SELECT id, full_name FROM characters WHERE id = ?').get(targetCharacterId);
    if (!target) throw new PoliceError('Target character not found.', 404);
    if (Number(officerCharacterId) === Number(targetCharacterId)) {
      throw new PoliceError('Cannot issue a fine to yourself.', 400);
    }

    const now = new Date().toISOString();
    const res = db.prepare(`
      INSERT INTO fines (target_character_id, officer_character_id, reason, amount, is_paid, issued_at)
      VALUES (?, ?, ?, ?, 0, ?)
    `).run(targetCharacterId, officerCharacterId, cleanReason, fineAmount, now);

    return {
      fineId: Number(res.lastInsertRowid),
      targetCharacterId: target.id,
      amount: fineAmount,
      reason: cleanReason,
      issuedAt: now,
    };
  }

  function listFines(userId, characterId) {
    assertOwnsCharacter(userId, characterId);
    return db.prepare(`
      SELECT fi.id, fi.reason, fi.amount, fi.is_paid, fi.issued_at, fi.paid_at,
             oc.full_name AS officer_name
      FROM fines fi
      LEFT JOIN characters oc ON oc.id = fi.officer_character_id
      WHERE fi.target_character_id = ?
      ORDER BY fi.id DESC
    `).all(characterId);
  }

  function payFine(userId, { characterId, fineId, paymentPool = 'cash', idempotencyKey = null }) {
    const pool = paymentPool === 'bank' ? 'bank' : 'cash';
    const key = idempotencyKey ? sanitizeText(idempotencyKey, 96) : null;

    return runInTransaction(db, () => {
      if (key) {
        const dup = db.prepare('SELECT id FROM transactions WHERE idempotency_key = ?').get(key);
        if (dup) return { duplicate: true, transactionId: dup.id };
      }

      const ch = assertOwnsCharacter(userId, characterId);
      const fine = db.prepare('SELECT * FROM fines WHERE id = ? AND target_character_id = ?').get(fineId, characterId);
      if (!fine) throw new PoliceError('Fine not found.', 404);
      if (fine.is_paid) throw new PoliceError('Fine is already paid.', 409);

      if (pool === 'bank') {
        if (ch.is_frozen) throw new PoliceError('Bank account is frozen.', 403);
        if (ch.bank_balance < fine.amount) throw new PoliceError('Insufficient bank balance.', 400);
        db.prepare('UPDATE bank_accounts SET balance = balance - ?, updated_at = ? WHERE character_id = ?')
          .run(fine.amount, new Date().toISOString(), characterId);
      } else {
        if (ch.cash < fine.amount) throw new PoliceError('Insufficient cash.', 400);
        db.prepare('UPDATE characters SET cash = cash - ?, updated_at = ? WHERE id = ?')
          .run(fine.amount, new Date().toISOString(), characterId);
      }

      const now = new Date().toISOString();
      db.prepare('UPDATE fines SET is_paid = 1, paid_at = ? WHERE id = ?').run(now, fineId);
      const tx = db.prepare(`
        INSERT INTO transactions (idempotency_key, tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
        VALUES (?, 'fine', ?, NULL, ?, ?, ?, ?)
      `).run(key, characterId, fine.amount, pool, `Police fine #${fine.id}: ${fine.reason}`, now);

      return {
        duplicate: false,
        fineId: fine.id,
        transactionId: Number(tx.lastInsertRowid),
        paidAmount: fine.amount,
        paymentPool: pool,
        cashRemaining: pool === 'cash' ? ch.cash - fine.amount : ch.cash,
        bankRemaining: pool === 'bank' ? ch.bank_balance - fine.amount : ch.bank_balance,
      };
    });
  }

  function jailCharacter(userId, { officerCharacterId, targetCharacterId, reason, durationSeconds = 120 }) {
    assertOnDutyPoliceOfficer(userId, officerCharacterId);
    const cleanReason = sanitizeText(reason, 200);
    if (!cleanReason) throw new PoliceError('Jail reason is required.', 400);

    const duration = Number(durationSeconds);
    if (!Number.isInteger(duration) || duration < MIN_JAIL_SECONDS || duration > MAX_JAIL_SECONDS) {
      throw new PoliceError(`Duration must be between ${MIN_JAIL_SECONDS} and ${MAX_JAIL_SECONDS} seconds.`, 400);
    }

    const target = db.prepare('SELECT id FROM characters WHERE id = ?').get(targetCharacterId);
    if (!target) throw new PoliceError('Target character not found.', 404);
    if (Number(officerCharacterId) === Number(targetCharacterId)) {
      throw new PoliceError('Cannot jail yourself.', 400);
    }

    return runInTransaction(db, () => {
      const startMs = Date.now();
      const startedAt = new Date(startMs).toISOString();
      const releaseAt = new Date(startMs + duration * 1000).toISOString();
      const res = db.prepare(`
        INSERT INTO jail_records (target_character_id, officer_character_id, reason, duration_seconds, started_at, release_at, released_early)
        VALUES (?, ?, ?, ?, ?, ?, 0)
      `).run(targetCharacterId, officerCharacterId, cleanReason, duration, startedAt, releaseAt);

      db.prepare(`
        UPDATE characters SET pos_x = ?, pos_y = ?, pos_z = ?, district = ?, updated_at = ?
        WHERE id = ?
      `).run(JAIL_SPAWN.x, JAIL_SPAWN.y, JAIL_SPAWN.z, JAIL_SPAWN.district, startedAt, targetCharacterId);

      return {
        jailId: Number(res.lastInsertRowid),
        targetCharacterId,
        durationSeconds: duration,
        startedAt,
        releaseAt,
        spawn: JAIL_SPAWN,
      };
    });
  }

  function getActiveJailStatus(userId, characterId) {
    assertOwnsCharacter(userId, characterId);
    const nowIso = new Date().toISOString();
    const record = db.prepare(`
      SELECT jr.*, oc.full_name AS officer_name
      FROM jail_records jr
      LEFT JOIN characters oc ON oc.id = jr.officer_character_id
      WHERE jr.target_character_id = ? AND jr.released_early = 0 AND jr.release_at > ?
      ORDER BY jr.id DESC
      LIMIT 1
    `).get(characterId, nowIso);
    if (!record) return { jailed: false, record: null };
    const remainingSeconds = Math.max(0, Math.ceil((new Date(record.release_at).getTime() - Date.now()) / 1000));
    return { jailed: remainingSeconds > 0, remainingSeconds, record };
  }

  function releaseCharacter(userId, { officerCharacterId, targetCharacterId }) {
    assertOnDutyPoliceOfficer(userId, officerCharacterId);
    return runInTransaction(db, () => {
      const nowIso = new Date().toISOString();
      const res = db.prepare(`
        UPDATE jail_records SET released_early = 1, release_at = ?
        WHERE target_character_id = ? AND released_early = 0 AND release_at > ?
      `).run(nowIso, targetCharacterId, nowIso);
      if (res.changes > 0) {
        db.prepare(`
          UPDATE characters SET pos_x = ?, pos_y = ?, pos_z = ?, district = ?, updated_at = ?
          WHERE id = ?
        `).run(RELEASE_SPAWN.x, RELEASE_SPAWN.y, RELEASE_SPAWN.z, RELEASE_SPAWN.district, nowIso, targetCharacterId);
      }
      return { released: res.changes > 0, spawn: RELEASE_SPAWN };
    });
  }

  return {
    listFactions,
    getDutyStatus,
    issueFine,
    listFines,
    payFine,
    jailCharacter,
    getActiveJailStatus,
    releaseCharacter,
  };
}
