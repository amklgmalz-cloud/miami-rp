import { runInTransaction } from '../Database/db.js';
import { sanitizeText } from '../Security/crypto.js';

export class AdminError extends Error {
  constructor(message, status = 403) {
    super(message);
    this.status = status;
  }
}

export function createAdminService(db) {
  function hasPermission(userId, permissionKey) {
    const user = db.prepare('SELECT admin_role_id FROM users WHERE id = ?').get(userId);
    if (!user?.admin_role_id) return false;
    const perm = db.prepare(
      "SELECT 1 FROM admin_permissions WHERE role_id = ? AND (permission_key = '*' OR permission_key = ?) LIMIT 1",
    ).get(user.admin_role_id, permissionKey);
    return Boolean(perm);
  }

  function requirePermission(userId, permissionKey) {
    if (!hasPermission(userId, permissionKey)) {
      throw new AdminError(`Missing required admin permission: ${permissionKey}`, 403);
    }
  }

  function logAction({ adminUserId, targetId, action, reason, result }) {
    db.prepare(
      'INSERT INTO admin_logs (admin_user_id, target_id, action, reason, result, created_at) VALUES (?, ?, ?, ?, ?, ?)',
    ).run(adminUserId, targetId ? String(targetId) : null, action, sanitizeText(reason, 240), result, new Date().toISOString());
  }

  function getDashboardStats(adminUserId, onlinePlayers = 0) {
    requirePermission(adminUserId, 'logs.view');
    const usersCount = db.prepare('SELECT COUNT(*) AS c FROM users').get().c;
    const charsCount = db.prepare('SELECT COUNT(*) AS c FROM characters').get().c;
    const openReports = db.prepare("SELECT COUNT(*) AS c FROM player_reports WHERE status IN ('open', 'reviewing')").get().c;
    const activeBans = db.prepare('SELECT COUNT(*) AS c FROM bans WHERE is_active = 1').get().c;
    const totalCash = db.prepare('SELECT COALESCE(SUM(cash), 0) AS s FROM characters').get().s;
    const totalBank = db.prepare('SELECT COALESCE(SUM(balance), 0) AS s FROM bank_accounts').get().s;
    const propertiesSold = db.prepare('SELECT COUNT(*) AS c FROM property_ownership').get().c;
    const vehiclesOwned = db.prepare('SELECT COUNT(*) AS c FROM vehicle_ownership').get().c;
    return {
      usersCount,
      charsCount,
      onlinePlayers,
      openReports,
      activeBans,
      totalCash,
      totalBank,
      propertiesSold,
      vehiclesOwned,
    };
  }

  function listPlayers(adminUserId, search = '') {
    requirePermission(adminUserId, 'logs.view');
    const term = `%${sanitizeText(search, 48)}%`;
    return db.prepare(`
      SELECT u.id AS user_id, u.username, r.code AS admin_role,
             c.id AS character_id, c.full_name, c.cash, b.balance AS bank_balance,
             c.district, f.code AS faction_code, fm.rank_level
      FROM users u
      LEFT JOIN admin_roles r ON r.id = u.admin_role_id
      LEFT JOIN characters c ON c.user_id = u.id
      LEFT JOIN bank_accounts b ON b.character_id = c.id
      LEFT JOIN faction_members fm ON fm.character_id = c.id
      LEFT JOIN factions f ON f.id = fm.faction_id
      WHERE (? = '%%' OR u.username LIKE ? OR COALESCE(c.full_name, '') LIKE ?)
      ORDER BY u.id DESC
      LIMIT 100
    `).all(term, term, term);
  }

  function banUser(adminUserId, { targetUserId, reason, expiresAt = null }) {
    requirePermission(adminUserId, 'player.ban');
    const cleanReason = sanitizeText(reason, 240);
    if (!cleanReason) throw new AdminError('Ban reason is required.', 400);
    const target = db.prepare('SELECT id FROM users WHERE id = ?').get(targetUserId);
    if (!target) throw new AdminError('Target user not found.', 404);

    const now = new Date().toISOString();
    const res = db.prepare(
      'INSERT INTO bans (user_id, admin_user_id, reason, expires_at, is_active, created_at) VALUES (?, ?, ?, ?, 1, ?)',
    ).run(targetUserId, adminUserId, cleanReason, expiresAt, now);
    db.prepare('UPDATE sessions SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL').run(now, targetUserId);
    logAction({ adminUserId, targetId: targetUserId, action: 'ban', reason: cleanReason, result: 'ok' });
    return { banId: Number(res.lastInsertRowid) };
  }

  function unbanUser(adminUserId, { targetUserId, reason = 'Manual unban' }) {
    requirePermission(adminUserId, 'player.unban');
    const now = new Date().toISOString();
    const res = db.prepare('UPDATE bans SET is_active = 0, lifted_at = ? WHERE user_id = ? AND is_active = 1')
      .run(now, targetUserId);
    logAction({ adminUserId, targetId: targetUserId, action: 'unban', reason, result: `lifted:${res.changes}` });
    return { lifted: res.changes };
  }

  function listBans(adminUserId) {
    requirePermission(adminUserId, 'logs.view');
    return db.prepare(`
      SELECT b.id, b.user_id, u.username, b.reason, b.expires_at, b.is_active, b.created_at, b.lifted_at
      FROM bans b
      JOIN users u ON u.id = b.user_id
      ORDER BY b.id DESC
      LIMIT 100
    `).all();
  }

  function warnUser(adminUserId, { targetUserId, reason }) {
    requirePermission(adminUserId, 'player.warn');
    const cleanReason = sanitizeText(reason, 240);
    if (!cleanReason) throw new AdminError('Warning reason is required.', 400);
    const target = db.prepare('SELECT id FROM users WHERE id = ?').get(targetUserId);
    if (!target) throw new AdminError('Target user not found.', 404);
    const res = db.prepare('INSERT INTO warnings (user_id, admin_user_id, reason, created_at) VALUES (?, ?, ?, ?)')
      .run(targetUserId, adminUserId, cleanReason, new Date().toISOString());
    logAction({ adminUserId, targetId: targetUserId, action: 'warn', reason: cleanReason, result: 'ok' });
    return { warningId: Number(res.lastInsertRowid) };
  }

  function createReport(userId, { reporterCharacterId = null, targetCharacterId = null, category = 'general', details }) {
    const cleanDetails = sanitizeText(details, 500);
    const cleanCategory = sanitizeText(category, 40) || 'general';
    if (!cleanDetails) throw new AdminError('Report details are required.', 400);

    let verifiedReporterId = null;
    if (reporterCharacterId != null) {
      const ch = db.prepare('SELECT id FROM characters WHERE id = ? AND user_id = ?').get(reporterCharacterId, userId);
      if (!ch) throw new AdminError('Reporter character not found or unauthorized.', 403);
      verifiedReporterId = ch.id;
    }

    const res = db.prepare(`
      INSERT INTO player_reports (reporter_character_id, target_character_id, category, details, status, created_at)
      VALUES (?, ?, ?, ?, 'open', ?)
    `).run(verifiedReporterId, targetCharacterId || null, cleanCategory, cleanDetails, new Date().toISOString());
    return { reportId: Number(res.lastInsertRowid), status: 'open' };
  }

  function listReports(adminUserId, status = null) {
    requirePermission(adminUserId, 'report.manage');
    if (status && ['open', 'reviewing', 'resolved', 'dismissed'].includes(status)) {
      return db.prepare(`
        SELECT r.*, rc.full_name AS reporter_name, tc.full_name AS target_name
        FROM player_reports r
        LEFT JOIN characters rc ON rc.id = r.reporter_character_id
        LEFT JOIN characters tc ON tc.id = r.target_character_id
        WHERE r.status = ?
        ORDER BY r.id DESC
        LIMIT 100
      `).all(status);
    }
    return db.prepare(`
      SELECT r.*, rc.full_name AS reporter_name, tc.full_name AS target_name
      FROM player_reports r
      LEFT JOIN characters rc ON rc.id = r.reporter_character_id
      LEFT JOIN characters tc ON tc.id = r.target_character_id
      ORDER BY r.id DESC
      LIMIT 100
    `).all();
  }

  function resolveReport(adminUserId, { reportId, status = 'resolved', reason = 'Handled by staff' }) {
    requirePermission(adminUserId, 'report.manage');
    if (!['reviewing', 'resolved', 'dismissed'].includes(status)) {
      throw new AdminError('Invalid report status.', 400);
    }
    const existing = db.prepare('SELECT id FROM player_reports WHERE id = ?').get(reportId);
    if (!existing) throw new AdminError('Report not found.', 404);
    const now = new Date().toISOString();
    const resolvedAt = status === 'reviewing' ? null : now;
    db.prepare('UPDATE player_reports SET status = ?, handled_by_user_id = ?, resolved_at = ? WHERE id = ?')
      .run(status, adminUserId, resolvedAt, reportId);
    logAction({ adminUserId, targetId: `report:${reportId}`, action: `report.${status}`, reason, result: 'ok' });
    return { reportId, status };
  }

  function adjustEconomy(adminUserId, { characterId, pool = 'bank', delta, reason }) {
    requirePermission(adminUserId, 'economy.adjust');
    const cleanReason = sanitizeText(reason, 200);
    if (!cleanReason) throw new AdminError('Adjustment reason is required.', 400);
    const amt = Number(delta);
    if (!Number.isInteger(amt) || amt === 0 || Math.abs(amt) > 10_000_000) {
      throw new AdminError('Delta must be a non-zero integer within ±10,000,000.', 400);
    }
    const targetPool = pool === 'cash' ? 'cash' : 'bank';

    return runInTransaction(db, () => {
      const ch = db.prepare(`
        SELECT c.id, c.cash, b.balance AS bank_balance
        FROM characters c
        JOIN bank_accounts b ON b.character_id = c.id
        WHERE c.id = ?
      `).get(characterId);
      if (!ch) throw new AdminError('Character not found.', 404);

      const currentBalance = targetPool === 'cash' ? ch.cash : ch.bank_balance;
      const newBalance = currentBalance + amt;
      if (newBalance < 0) throw new AdminError('Adjustment would cause negative balance.', 400);

      const now = new Date().toISOString();
      if (targetPool === 'cash') {
        db.prepare('UPDATE characters SET cash = ?, updated_at = ? WHERE id = ?').run(newBalance, now, characterId);
      } else {
        db.prepare('UPDATE bank_accounts SET balance = ?, updated_at = ? WHERE character_id = ?').run(newBalance, now, characterId);
      }

      db.prepare(`
        INSERT INTO transactions (tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
        VALUES ('admin_adjust', ?, ?, ?, ?, ?, ?)
      `).run(amt < 0 ? characterId : null, amt > 0 ? characterId : null, Math.abs(amt), targetPool, cleanReason, now);

      logAction({ adminUserId, targetId: `char:${characterId}`, action: `economy.adjust.${targetPool}`, reason: `${amt}: ${cleanReason}`, result: 'ok' });
      return { characterId, pool: targetPool, previousBalance: currentBalance, newBalance };
    });
  }

  function assignFactionMember(adminUserId, { characterId, factionCode, rankLevel = 1, rankTitle = 'Member' }) {
    requirePermission(adminUserId, 'faction.manage');
    const ch = db.prepare('SELECT id FROM characters WHERE id = ?').get(characterId);
    if (!ch) throw new AdminError('Character not found.', 404);

    if (!factionCode || factionCode === 'none') {
      db.prepare('DELETE FROM faction_members WHERE character_id = ?').run(characterId);
      db.prepare('UPDATE characters SET faction_id = NULL, updated_at = ? WHERE id = ?').run(new Date().toISOString(), characterId);
      logAction({ adminUserId, targetId: `char:${characterId}`, action: 'faction.remove', reason: 'Removed from faction', result: 'ok' });
      return { characterId, factionCode: null };
    }

    const faction = db.prepare('SELECT id, code FROM factions WHERE code = ?').get(String(factionCode));
    if (!faction) throw new AdminError('Faction not found.', 404);
    const rank = Math.max(1, Math.min(20, Number(rankLevel) || 1));
    const title = sanitizeText(rankTitle, 64) || 'Member';
    const now = new Date().toISOString();

    runInTransaction(db, () => {
      db.prepare(`
        INSERT INTO faction_members (character_id, faction_id, rank_level, rank_title, joined_at)
        VALUES (?, ?, ?, ?, ?)
        ON CONFLICT(character_id) DO UPDATE SET
          faction_id = excluded.faction_id,
          rank_level = excluded.rank_level,
          rank_title = excluded.rank_title
      `).run(characterId, faction.id, rank, title, now);
      db.prepare('UPDATE characters SET faction_id = ?, updated_at = ? WHERE id = ?').run(faction.id, now, characterId);
    });
    logAction({ adminUserId, targetId: `char:${characterId}`, action: 'faction.assign', reason: `${faction.code}:${rank}`, result: 'ok' });
    return { characterId, factionCode: faction.code, rankLevel: rank, rankTitle: title };
  }

  function createAnnouncement(adminUserId, { titleAr, titleEn, bodyAr, bodyEn, priority = 'normal' }) {
    requirePermission(adminUserId, 'announcement.send');
    const cleanTitleAr = sanitizeText(titleAr, 120);
    const cleanBodyAr = sanitizeText(bodyAr, 600);
    const cleanTitleEn = sanitizeText(titleEn || titleAr, 120);
    const cleanBodyEn = sanitizeText(bodyEn || bodyAr, 600);
    const prio = ['normal', 'important', 'emergency'].includes(priority) ? priority : 'normal';
    if (!cleanTitleAr || !cleanBodyAr) {
      throw new AdminError('Announcement title and body are required.', 400);
    }
    const res = db.prepare(`
      INSERT INTO announcements (title_ar, title_en, body_ar, body_en, priority, published_by_user_id, created_at)
      VALUES (?, ?, ?, ?, ?, ?, ?)
    `).run(cleanTitleAr, cleanTitleEn, cleanBodyAr, cleanBodyEn, prio, adminUserId, new Date().toISOString());
    logAction({ adminUserId, targetId: `ann:${res.lastInsertRowid}`, action: 'announcement.send', reason: cleanTitleAr, result: 'ok' });
    return { announcementId: Number(res.lastInsertRowid), priority: prio };
  }

  function listAnnouncements(limit = 20) {
    return db.prepare(`
      SELECT id, title_ar, title_en, body_ar, body_en, priority, created_at
      FROM announcements
      ORDER BY id DESC
      LIMIT ?
    `).all(Math.min(50, Math.max(1, Number(limit || 20))));
  }

  function publishGameVersion(adminUserId, {
    version,
    buildNumber,
    minCompatibleBuild,
    releaseNotesAr,
    releaseNotesEn,
    isRequired = false,
    maintenanceMode = false,
    downloadUrl = null,
    sha256 = null,
  }) {
    requirePermission(adminUserId, 'version.manage');
    const cleanVersion = sanitizeText(version, 32);
    const buildNum = Number(buildNumber);
    const minBuild = Number(minCompatibleBuild);
    if (!cleanVersion || !Number.isInteger(buildNum) || buildNum <= 0 || !Number.isInteger(minBuild) || minBuild <= 0) {
      throw new AdminError('Invalid version or build number.', 400);
    }
    const now = new Date().toISOString();
    db.prepare(`
      INSERT INTO game_versions (version, build_number, min_compatible_build, release_notes_ar, release_notes_en, is_required, maintenance_mode, download_url, sha256, released_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    `).run(
      cleanVersion,
      buildNum,
      minBuild,
      sanitizeText(releaseNotesAr, 400),
      sanitizeText(releaseNotesEn || releaseNotesAr, 400),
      isRequired ? 1 : 0,
      maintenanceMode ? 1 : 0,
      downloadUrl ? sanitizeText(downloadUrl, 300) : null,
      sha256 ? sanitizeText(sha256, 64) : null,
      now,
    );
    logAction({ adminUserId, targetId: cleanVersion, action: 'version.publish', reason: `build:${buildNum}`, result: 'ok' });
    return { version: cleanVersion, buildNumber: buildNum };
  }

  function checkClientVersion(clientBuild = 0) {
    const latest = db.prepare('SELECT * FROM game_versions ORDER BY build_number DESC LIMIT 1').get();
    if (!latest) {
      return { upToDate: true, updateRequired: false, maintenanceMode: false, latest: null };
    }
    const build = Number(clientBuild) || 0;
    const updateAvailable = build < latest.build_number;
    const updateRequired = Boolean(latest.is_required) && updateAvailable || build < latest.min_compatible_build;
    return {
      upToDate: !updateAvailable,
      updateAvailable,
      updateRequired,
      maintenanceMode: Boolean(latest.maintenance_mode),
      latest: {
        version: latest.version,
        buildNumber: latest.build_number,
        minCompatibleBuild: latest.min_compatible_build,
        releaseNotesAr: latest.release_notes_ar,
        releaseNotesEn: latest.release_notes_en,
        downloadUrl: latest.download_url,
        sha256: latest.sha256,
        releasedAt: latest.released_at,
      },
    };
  }

  function listLogs(adminUserId, limit = 50) {
    requirePermission(adminUserId, 'logs.view');
    return db.prepare('SELECT * FROM admin_logs ORDER BY id DESC LIMIT ?')
      .all(Math.min(200, Math.max(1, Number(limit || 50))));
  }

  return {
    hasPermission,
    requirePermission,
    getDashboardStats,
    listPlayers,
    banUser,
    unbanUser,
    listBans,
    warnUser,
    createReport,
    listReports,
    resolveReport,
    adjustEconomy,
    assignFactionMember,
    createAnnouncement,
    listAnnouncements,
    publishGameVersion,
    checkClientVersion,
    listLogs,
  };
}
