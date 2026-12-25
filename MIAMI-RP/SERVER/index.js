import http from 'node:http';
import { pathToFileURL } from 'node:url';
import { loadConfig } from './Core/config.js';
import { openDatabase } from './Database/db.js';
import { createRateLimiter } from './Security/crypto.js';
import { createAuthService } from './Authentication/authService.js';
import { createCharacterService } from './Players/characterService.js';
import { createEconomyService } from './Economy/economyService.js';
import { createAdminService } from './Administration/adminService.js';
import { attachWorldServer } from './World/worldServer.js';
import { createVehicleService } from './Vehicles/vehicleService.js';
import { createJobService } from './Jobs/jobService.js';
import { createPoliceService } from './Police/policeService.js';
import { createMedicalService } from './Medical/medicalService.js';
import { createPropertyService } from './Properties/propertyService.js';
import { createInventoryService } from './Inventory/inventoryService.js';
import { ADMIN_DASHBOARD_HTML } from './AdminWeb/adminHtml.js';

function sendJson(res, status, data) {
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'X-Content-Type-Options': 'nosniff',
  });
  res.end(JSON.stringify(data));
}

function sendHtml(res, status, html) {
  res.writeHead(status, {
    'Content-Type': 'text/html; charset=utf-8',
    'X-Content-Type-Options': 'nosniff',
    'X-Frame-Options': 'DENY',
  });
  res.end(html);
}

async function readJsonBody(req) {
  const chunks = [];
  let size = 0;
  for await (const chunk of req) {
    size += chunk.length;
    if (size > 64 * 1024) throw Object.assign(new Error('Payload too large'), { status: 413 });
    chunks.push(chunk);
  }
  if (chunks.length === 0) return {};
  return JSON.parse(Buffer.concat(chunks).toString('utf8'));
}

export function createMiamiRpServer(overrides = {}) {
  const config = loadConfig(overrides);
  const db = openDatabase(config.dbPath);
  const auth = createAuthService(db, config);
  const characters = createCharacterService(db);
  const economy = createEconomyService(db);
  const admin = createAdminService(db);
  const vehicles = createVehicleService(db);
  const jobs = createJobService(db, { taskCooldownMs: overrides.jobCooldownMs });
  const police = createPoliceService(db);
  const medical = createMedicalService(db);
  const properties = createPropertyService(db);
  const inventory = createInventoryService(db);
  const authLimiter = createRateLimiter({ windowMs: 60_000, maxRequests: 30 });
  let world = null;

  function getBearer(req) {
    const header = req.headers.authorization || '';
    return header.startsWith('Bearer ') ? header.slice(7).trim() : null;
  }

  function requireSession(req) {
    const session = auth.verifySession(getBearer(req));
    if (!session) throw Object.assign(new Error('Unauthorized'), { status: 401 });
    return session;
  }

  const server = http.createServer(async (req, res) => {
    const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
    const { pathname } = url;
    const method = req.method || 'GET';
    const ip = req.socket?.remoteAddress || null;

    try {
      if (method === 'GET' && pathname === '/admin') {
        return sendHtml(res, 200, ADMIN_DASHBOARD_HTML);
      }

      if (method === 'GET' && pathname === '/api/health') {
        const version = db.prepare('SELECT version, build_number, maintenance_mode FROM game_versions ORDER BY build_number DESC LIMIT 1').get();
        return sendJson(res, 200, {
          ok: true,
          service: 'miami-rp-server',
          phase: '4',
          protocolVersion: config.protocolVersion,
          latestVersion: version?.version || '0.1.0-alpha',
          maintenanceMode: Boolean(version?.maintenance_mode),
          ...(world ? world.getStats() : { onlinePlayers: 0 }),
        });
      }

      if (method === 'GET' && pathname === '/api/version/check') {
        const build = Number(url.searchParams.get('build') || 0);
        return sendJson(res, 200, admin.checkClientVersion(build));
      }

      if (method === 'GET' && pathname === '/api/announcements') {
        return sendJson(res, 200, { announcements: admin.listAnnouncements(url.searchParams.get('limit')) });
      }

      if (method === 'GET' && pathname === '/api/world/status') {
        return sendJson(res, 200, {
          ok: true,
          protocolVersion: config.protocolVersion,
          wsPath: '/ws',
          ...(world ? world.getStats() : { onlinePlayers: 0 }),
        });
      }

      if (method === 'POST' && pathname === '/api/auth/register') {
        if (!authLimiter(ip || 'unknown')) return sendJson(res, 429, { error: 'Too many requests' });
        const body = await readJsonBody(req);
        return sendJson(res, 201, auth.register({ ...body, ip }));
      }

      if (method === 'POST' && pathname === '/api/auth/login') {
        if (!authLimiter(ip || 'unknown')) return sendJson(res, 429, { error: 'Too many requests' });
        const body = await readJsonBody(req);
        return sendJson(res, 200, auth.login({ ...body, ip }));
      }

      if (method === 'POST' && pathname === '/api/auth/logout') {
        auth.logout(getBearer(req));
        return sendJson(res, 200, { ok: true });
      }

      if (method === 'GET' && pathname === '/api/characters') {
        const session = requireSession(req);
        return sendJson(res, 200, { characters: characters.listUserCharacters(session.userId) });
      }

      if (method === 'POST' && pathname === '/api/characters') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 201, { character: characters.createCharacter(session.userId, body) });
      }

      if (method === 'POST' && pathname === '/api/economy/deposit') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, economy.deposit(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/economy/withdraw') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, economy.withdraw(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/economy/transfer') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, economy.transferBank(session.userId, body));
      }

      if (method === 'GET' && pathname === '/api/vehicles/catalog') {
        return sendJson(res, 200, { catalog: vehicles.getCatalog() });
      }

      if (method === 'GET' && pathname === '/api/vehicles') {
        const session = requireSession(req);
        const charId = Number(url.searchParams.get('characterId'));
        return sendJson(res, 200, { vehicles: vehicles.listOwnedVehicles(session.userId, charId) });
      }

      if (method === 'POST' && pathname === '/api/vehicles/buy') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 201, vehicles.buyVehicle(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/vehicles/lock') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, vehicles.setLockState(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/vehicles/refuel') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, vehicles.refuelVehicle(session.userId, body));
      }

      if (method === 'GET' && pathname === '/api/jobs') {
        const session = requireSession(req);
        const charId = Number(url.searchParams.get('characterId'));
        return sendJson(res, 200, { jobs: jobs.listJobsWithProgress(session.userId, charId) });
      }

      if (method === 'POST' && pathname === '/api/jobs/complete') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, jobs.completeTask(session.userId, body));
      }

      // Phase 4 — Police & Factions
      if (method === 'GET' && pathname === '/api/factions') {
        return sendJson(res, 200, { factions: police.listFactions() });
      }

      if (method === 'GET' && pathname === '/api/factions/status') {
        const session = requireSession(req);
        const charId = Number(url.searchParams.get('characterId'));
        return sendJson(res, 200, { membership: police.getDutyStatus(session.userId, charId) });
      }

      if (method === 'GET' && pathname === '/api/police/fines') {
        const session = requireSession(req);
        const charId = Number(url.searchParams.get('characterId'));
        return sendJson(res, 200, { fines: police.listFines(session.userId, charId) });
      }

      if (method === 'POST' && pathname === '/api/police/fines/issue') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 201, police.issueFine(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/police/fines/pay') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, police.payFine(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/police/jail') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 201, police.jailCharacter(session.userId, body));
      }

      if (method === 'GET' && pathname === '/api/police/jail/status') {
        const session = requireSession(req);
        const charId = Number(url.searchParams.get('characterId'));
        return sendJson(res, 200, police.getActiveJailStatus(session.userId, charId));
      }

      if (method === 'POST' && pathname === '/api/police/jail/release') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, police.releaseCharacter(session.userId, body));
      }

      // Phase 4 — Medical
      if (method === 'POST' && pathname === '/api/medical/treat') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 201, medical.treatPatient(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/medical/revive') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, medical.reviveAtHospital(session.userId, body));
      }

      if (method === 'GET' && pathname === '/api/medical/records') {
        const session = requireSession(req);
        const charId = Number(url.searchParams.get('characterId'));
        return sendJson(res, 200, { records: medical.listRecords(session.userId, charId) });
      }

      // Phase 4 — Properties
      if (method === 'GET' && pathname === '/api/properties') {
        const district = url.searchParams.get('district') || null;
        const forSaleOnly = url.searchParams.get('forSale') === '1';
        return sendJson(res, 200, { properties: properties.listProperties({ district, forSaleOnly }) });
      }

      if (method === 'GET' && pathname === '/api/properties/mine') {
        const session = requireSession(req);
        const charId = Number(url.searchParams.get('characterId'));
        return sendJson(res, 200, { properties: properties.listOwnedProperties(session.userId, charId) });
      }

      if (method === 'POST' && pathname === '/api/properties/buy') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 201, properties.buyProperty(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/properties/sell') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, properties.sellProperty(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/properties/bills/pay') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, properties.payBills(session.userId, body));
      }

      // Phase 4 — Inventory & Shops
      if (method === 'GET' && pathname === '/api/shop/items') {
        return sendJson(res, 200, { items: inventory.getShopCatalog() });
      }

      if (method === 'GET' && pathname === '/api/inventory') {
        const session = requireSession(req);
        const charId = Number(url.searchParams.get('characterId'));
        return sendJson(res, 200, inventory.getInventory(session.userId, charId));
      }

      if (method === 'POST' && pathname === '/api/shop/buy') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 201, inventory.buyItem(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/inventory/use') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, inventory.useItem(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/inventory/drop') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, inventory.dropItem(session.userId, body));
      }

      // Player Reports
      if (method === 'POST' && pathname === '/api/reports') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 201, admin.createReport(session.userId, body));
      }

      // Admin API
      if (method === 'GET' && pathname === '/api/admin/stats') {
        const session = requireSession(req);
        const online = world ? world.getStats().onlinePlayers : 0;
        return sendJson(res, 200, admin.getDashboardStats(session.userId, online));
      }

      if (method === 'GET' && pathname === '/api/admin/players') {
        const session = requireSession(req);
        return sendJson(res, 200, { players: admin.listPlayers(session.userId, url.searchParams.get('q') || '') });
      }

      if (method === 'POST' && pathname === '/api/admin/bans') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 201, admin.banUser(session.userId, body));
      }

      if (method === 'GET' && pathname === '/api/admin/bans') {
        const session = requireSession(req);
        return sendJson(res, 200, { bans: admin.listBans(session.userId) });
      }

      if (method === 'POST' && pathname === '/api/admin/unban') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, admin.unbanUser(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/admin/warnings') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 201, admin.warnUser(session.userId, body));
      }

      if (method === 'GET' && pathname === '/api/admin/reports') {
        const session = requireSession(req);
        return sendJson(res, 200, { reports: admin.listReports(session.userId, url.searchParams.get('status')) });
      }

      if (method === 'POST' && pathname === '/api/admin/reports/resolve') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, admin.resolveReport(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/admin/economy/adjust') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, admin.adjustEconomy(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/admin/factions/assign') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 200, admin.assignFactionMember(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/admin/announcements') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 201, admin.createAnnouncement(session.userId, body));
      }

      if (method === 'POST' && pathname === '/api/admin/versions') {
        const session = requireSession(req);
        const body = await readJsonBody(req);
        return sendJson(res, 201, admin.publishGameVersion(session.userId, body));
      }

      if (method === 'GET' && pathname === '/api/admin/logs') {
        const session = requireSession(req);
        return sendJson(res, 200, { logs: admin.listLogs(session.userId, url.searchParams.get('limit')) });
      }

      return sendJson(res, 404, { error: 'Not found' });
    } catch (err) {
      return sendJson(res, err.status || 500, { error: err.message || 'Internal server error' });
    }
  });

  world = attachWorldServer(server, { db, authService: auth, characterService: characters });

  return {
    server,
    db,
    config,
    world,
    services: { auth, characters, economy, admin, vehicles, jobs, police, medical, properties, inventory },
  };
}

if (import.meta.url === pathToFileURL(process.argv[1] || '').href) {
  const { server, config } = createMiamiRpServer();
  server.listen(config.port, config.host, () => {
    console.log(`MIAMI RP Server listening on http://${config.host}:${config.port} (Admin: /admin | WS: /ws)`);
  });
}
