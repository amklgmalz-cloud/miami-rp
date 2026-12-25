import crypto from 'node:crypto';
import { runInTransaction } from '../Database/db.js';
import { isValidCharacterPart, sanitizeText } from '../Security/crypto.js';

export class CharacterError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.status = status;
  }
}

export function createCharacterService(db) {
  function generateAccountNumber() {
    return 'MRP-' + crypto.randomInt(10000000, 99999999).toString();
  }

  function getSettingInt(key, fallback) {
    const row = db.prepare('SELECT value FROM server_settings WHERE key = ?').get(key);
    const parsed = Number(row?.value);
    return Number.isFinite(parsed) && parsed >= 0 ? parsed : fallback;
  }

  function createCharacter(userId, { firstName, lastName, gender = 'male', skinTone = 'medium', hairStyle = 'short_01', outfitId = 'starter_casual_01' }) {
    const first = sanitizeText(firstName, 20);
    const last = sanitizeText(lastName, 20);
    if (!isValidCharacterPart(first) || !isValidCharacterPart(last)) {
      throw new CharacterError('Names must start with an uppercase letter and contain only letters (2-19 chars each).', 400);
    }
    if (!['male', 'female', 'other'].includes(gender)) {
      throw new CharacterError('Invalid gender value.', 400);
    }
    const fullName = `${first}_${last}`;
    const exists = db.prepare('SELECT id FROM characters WHERE full_name = ?').get(fullName);
    if (exists) {
      throw new CharacterError('Character name is already taken.', 409);
    }

    const startCash = getSettingInt('starting_cash', 1500);
    const startBank = getSettingInt('starting_bank', 5000);
    const now = new Date().toISOString();

    return runInTransaction(db, () => {
      const res = db.prepare(`
        INSERT INTO characters (user_id, first_name, last_name, full_name, gender, cash, created_at, updated_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
      `).run(userId, first, last, fullName, gender, startCash, now, now);
      const characterId = Number(res.lastInsertRowid);

      db.prepare(`
        INSERT INTO character_appearance (character_id, skin_tone, hair_style, outfit_id, updated_at)
        VALUES (?, ?, ?, ?, ?)
      `).run(characterId, sanitizeText(skinTone, 32), sanitizeText(hairStyle, 32), sanitizeText(outfitId, 48), now);

      const acctNum = generateAccountNumber();
      db.prepare(`
        INSERT INTO bank_accounts (character_id, account_number, balance, updated_at)
        VALUES (?, ?, ?, ?)
      `).run(characterId, acctNum, startBank, now);

      db.prepare('INSERT INTO inventory (character_id, item_id, quantity, updated_at) VALUES (?, ?, ?, ?)')
        .run(characterId, 'id_card', 1, now);

      return getCharacterById(characterId);
    });
  }

  function listUserCharacters(userId) {
    return db.prepare(`
      SELECT c.*, b.account_number, b.balance AS bank_balance,
             a.skin_tone, a.hair_style, a.outfit_id
      FROM characters c
      LEFT JOIN bank_accounts b ON b.character_id = c.id
      LEFT JOIN character_appearance a ON a.character_id = c.id
      WHERE c.user_id = ?
      ORDER BY c.id ASC
    `).all(userId);
  }

  function getCharacterById(characterId) {
    return db.prepare(`
      SELECT c.*, b.account_number, b.balance AS bank_balance,
             a.skin_tone, a.hair_style, a.outfit_id
      FROM characters c
      LEFT JOIN bank_accounts b ON b.character_id = c.id
      LEFT JOIN character_appearance a ON a.character_id = c.id
      WHERE c.id = ?
    `).get(characterId);
  }

  return { createCharacter, listUserCharacters, getCharacterById };
}
