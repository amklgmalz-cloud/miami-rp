import { runInTransaction } from '../Database/db.js';
import { sanitizeText } from '../Security/crypto.js';

export class EconomyError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.status = status;
  }
}

export function createEconomyService(db) {
  function assertPositiveAmount(amount) {
    const num = Number(amount);
    if (!Number.isInteger(num) || num <= 0) {
      throw new EconomyError('Amount must be a positive integer.', 400);
    }
    return num;
  }

  function checkIdempotency(key) {
    if (!key) return null;
    return db.prepare('SELECT * FROM transactions WHERE idempotency_key = ?').get(key);
  }

  function getOwnedCharacter(userId, characterId) {
    const row = db.prepare(`
      SELECT c.id, c.cash, b.id AS bank_id, b.balance AS bank_balance, b.is_frozen
      FROM characters c
      JOIN bank_accounts b ON b.character_id = c.id
      WHERE c.id = ? AND c.user_id = ?
    `).get(characterId, userId);
    if (!row) throw new EconomyError('Character not found or unauthorized.', 404);
    return row;
  }

  function deposit(userId, { characterId, amount, idempotencyKey = null }) {
    const amt = assertPositiveAmount(amount);
    const key = idempotencyKey ? sanitizeText(idempotencyKey, 96) : null;
    return runInTransaction(db, () => {
      const prior = checkIdempotency(key);
      if (prior) return { duplicate: true, transaction: prior };

      const ch = getOwnedCharacter(userId, characterId);
      if (ch.is_frozen) throw new EconomyError('Bank account is frozen.', 403);
      if (ch.cash < amt) throw new EconomyError('Insufficient cash.', 400);

      const now = new Date().toISOString();
      db.prepare('UPDATE characters SET cash = cash - ?, updated_at = ? WHERE id = ?').run(amt, now, characterId);
      db.prepare('UPDATE bank_accounts SET balance = balance + ?, updated_at = ? WHERE character_id = ?').run(amt, now, characterId);
      const tx = db.prepare(`
        INSERT INTO transactions (idempotency_key, tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
        VALUES (?, 'deposit', ?, ?, ?, 'bank', 'Cash deposit to bank', ?)
      `).run(key, characterId, characterId, amt, now);
      return {
        duplicate: false,
        transactionId: Number(tx.lastInsertRowid),
        cash: ch.cash - amt,
        bankBalance: ch.bank_balance + amt,
      };
    });
  }

  function withdraw(userId, { characterId, amount, idempotencyKey = null }) {
    const amt = assertPositiveAmount(amount);
    const key = idempotencyKey ? sanitizeText(idempotencyKey, 96) : null;
    return runInTransaction(db, () => {
      const prior = checkIdempotency(key);
      if (prior) return { duplicate: true, transaction: prior };

      const ch = getOwnedCharacter(userId, characterId);
      if (ch.is_frozen) throw new EconomyError('Bank account is frozen.', 403);
      if (ch.bank_balance < amt) throw new EconomyError('Insufficient bank balance.', 400);

      const now = new Date().toISOString();
      db.prepare('UPDATE bank_accounts SET balance = balance - ?, updated_at = ? WHERE character_id = ?').run(amt, now, characterId);
      db.prepare('UPDATE characters SET cash = cash + ?, updated_at = ? WHERE id = ?').run(amt, now, characterId);
      const tx = db.prepare(`
        INSERT INTO transactions (idempotency_key, tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
        VALUES (?, 'withdraw', ?, ?, ?, 'cash', 'Bank withdrawal to cash', ?)
      `).run(key, characterId, characterId, amt, now);
      return {
        duplicate: false,
        transactionId: Number(tx.lastInsertRowid),
        cash: ch.cash + amt,
        bankBalance: ch.bank_balance - amt,
      };
    });
  }

  function transferBank(userId, { fromCharacterId, toCharacterId, amount, description = 'Bank transfer', idempotencyKey = null }) {
    const amt = assertPositiveAmount(amount);
    if (fromCharacterId === toCharacterId) {
      throw new EconomyError('Cannot transfer to the same character.', 400);
    }
    const key = idempotencyKey ? sanitizeText(idempotencyKey, 96) : null;
    return runInTransaction(db, () => {
      const prior = checkIdempotency(key);
      if (prior) return { duplicate: true, transaction: prior };

      const sender = getOwnedCharacter(userId, fromCharacterId);
      if (sender.is_frozen) throw new EconomyError('Sender bank account is frozen.', 403);
      if (sender.bank_balance < amt) throw new EconomyError('Insufficient bank balance.', 400);

      const receiver = db.prepare('SELECT character_id, balance, is_frozen FROM bank_accounts WHERE character_id = ?').get(toCharacterId);
      if (!receiver) throw new EconomyError('Recipient bank account not found.', 404);
      if (receiver.is_frozen) throw new EconomyError('Recipient bank account is frozen.', 403);

      const now = new Date().toISOString();
      db.prepare('UPDATE bank_accounts SET balance = balance - ?, updated_at = ? WHERE character_id = ?').run(amt, now, fromCharacterId);
      db.prepare('UPDATE bank_accounts SET balance = balance + ?, updated_at = ? WHERE character_id = ?').run(amt, now, toCharacterId);
      const tx = db.prepare(`
        INSERT INTO transactions (idempotency_key, tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
        VALUES (?, 'transfer', ?, ?, ?, 'bank', ?, ?)
      `).run(key, fromCharacterId, toCharacterId, amt, sanitizeText(description, 160), now);
      return {
        duplicate: false,
        transactionId: Number(tx.lastInsertRowid),
        senderBankBalance: sender.bank_balance - amt,
        receiverBankBalance: receiver.balance + amt,
      };
    });
  }

  return { deposit, withdraw, transferBank };
}
