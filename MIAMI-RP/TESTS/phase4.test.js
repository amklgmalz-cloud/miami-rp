import test from 'node:test';
import assert from 'node:assert/strict';
import { createMiamiRpServer } from '../SERVER/index.js';
import { ADMIN_DASHBOARD_HTML } from '../SERVER/AdminWeb/adminHtml.js';

function createFixture() {
  const ctx = createMiamiRpServer({ dbPath: ':memory:', jobCooldownMs: 0 });
  const { db, services } = ctx;

  const owner = services.auth.register({ username: 'owner_p4', email: 'owner_p4@miami.rp', password: 'StrongPassword1!' });
  db.prepare('UPDATE users SET admin_role_id = 1 WHERE id = ?').run(owner.user.id);

  const officerUser = services.auth.register({ username: 'cop_p4', email: 'cop_p4@miami.rp', password: 'StrongPassword1!' });
  const medicUser = services.auth.register({ username: 'medic_p4', email: 'medic_p4@miami.rp', password: 'StrongPassword1!' });
  const citizenUser = services.auth.register({ username: 'cit_p4', email: 'cit_p4@miami.rp', password: 'StrongPassword1!' });

  const officerChar = services.characters.createCharacter(officerUser.user.id, { firstName: 'Marcus', lastName: 'Vega', gender: 'male' });
  const medicChar = services.characters.createCharacter(medicUser.user.id, { firstName: 'Elena', lastName: 'Cruz', gender: 'female' });
  const citizenChar = services.characters.createCharacter(citizenUser.user.id, { firstName: 'Tariq', lastName: 'Salem', gender: 'male' });

  services.admin.assignFactionMember(owner.user.id, { characterId: officerChar.id, factionCode: 'mrpd', rankLevel: 3, rankTitle: 'Sergeant' });
  services.admin.assignFactionMember(owner.user.id, { characterId: medicChar.id, factionCode: 'ems', rankLevel: 2, rankTitle: 'Paramedic' });

  return { ctx, owner, officerUser, medicUser, citizenUser, officerChar, medicChar, citizenChar };
}

test('police service enforces faction RBAC, fines, idempotent payment, and jail lifecycle', () => {
  const { ctx, citizenUser, officerUser, officerChar, citizenChar } = createFixture();
  const { police } = ctx.services;

  assert.throws(
    () => police.issueFine(citizenUser.user.id, { officerCharacterId: citizenChar.id, targetCharacterId: officerChar.id, reason: 'Fake', amount: 100 }),
    /Only police officers/,
  );

  const fine = police.issueFine(officerUser.user.id, {
    officerCharacterId: officerChar.id,
    targetCharacterId: citizenChar.id,
    reason: 'Speeding on Ocean Dr',
    amount: 300,
  });
  assert.ok(fine.fineId > 0);

  const pay1 = police.payFine(citizenUser.user.id, { characterId: citizenChar.id, fineId: fine.fineId, paymentPool: 'cash', idempotencyKey: 'fine-key-1' });
  assert.equal(pay1.cashRemaining, 1200);
  const payDup = police.payFine(citizenUser.user.id, { characterId: citizenChar.id, fineId: fine.fineId, paymentPool: 'cash', idempotencyKey: 'fine-key-1' });
  assert.equal(payDup.duplicate, true);
  assert.throws(
    () => police.payFine(citizenUser.user.id, { characterId: citizenChar.id, fineId: fine.fineId, paymentPool: 'cash' }),
    /already paid/,
  );

  const jail = police.jailCharacter(officerUser.user.id, {
    officerCharacterId: officerChar.id,
    targetCharacterId: citizenChar.id,
    reason: 'Evading arrest',
    durationSeconds: 180,
  });
  assert.equal(jail.spawn.district, 'police');
  assert.equal(police.getActiveJailStatus(citizenUser.user.id, citizenChar.id).jailed, true);

  const rel = police.releaseCharacter(officerUser.user.id, { officerCharacterId: officerChar.id, targetCharacterId: citizenChar.id });
  assert.equal(rel.released, true);
  assert.equal(police.getActiveJailStatus(citizenUser.user.id, citizenChar.id).jailed, false);
  ctx.db.close();
});

test('medical service restricts treatments to EMS, charges safely, and revives citizens', () => {
  const { ctx, citizenUser, medicUser, medicChar, citizenChar } = createFixture();
  const { medical } = ctx.services;

  ctx.db.prepare('UPDATE characters SET health = 35.0, hunger = 20.0 WHERE id = ?').run(citizenChar.id);
  assert.throws(
    () => medical.treatPatient(citizenUser.user.id, { medicCharacterId: citizenChar.id, patientCharacterId: medicChar.id, diagnosis: 'Test', treatment: 'Bandage' }),
    /Only medical staff/,
  );

  const treated = medical.treatPatient(medicUser.user.id, {
    medicCharacterId: medicChar.id,
    patientCharacterId: citizenChar.id,
    diagnosis: 'Minor fracture',
    treatment: 'Splint and pain relief',
    cost: 150,
    idempotencyKey: 'med-1',
  });
  assert.equal(treated.health, 100.0);
  assert.equal(treated.charged, 150);

  ctx.db.prepare('UPDATE characters SET health = 0.0, cash = 0 WHERE id = ?').run(citizenChar.id);
  ctx.db.prepare('UPDATE bank_accounts SET balance = 0 WHERE character_id = ?').run(citizenChar.id);
  const revived = medical.reviveAtHospital(citizenUser.user.id, { characterId: citizenChar.id });
  assert.equal(revived.health, 100.0);
  assert.equal(revived.charged, 0);
  assert.equal(revived.spawn.district, 'medical');
  assert.equal(medical.listRecords(citizenUser.user.id, citizenChar.id).length, 2);
  ctx.db.close();
});

test('property service enforces atomic purchase, ownership, bills check, and 70% resale', () => {
  const { ctx, owner, citizenUser, officerUser, citizenChar, officerChar } = createFixture();
  const { properties, admin } = ctx.services;

  const list = properties.listProperties({ district: 'downtown', forSaleOnly: true });
  assert.ok(list.length >= 1);
  const apt = list[0];

  assert.throws(
    () => properties.buyProperty(citizenUser.user.id, { characterId: citizenChar.id, propertyId: apt.id, paymentPool: 'bank' }),
    /Insufficient bank balance/,
  );

  admin.adjustEconomy(owner.user.id, { characterId: citizenChar.id, pool: 'bank', delta: 30000, reason: 'Phase 4 test grant' });
  const bought = properties.buyProperty(citizenUser.user.id, { characterId: citizenChar.id, propertyId: apt.id, paymentPool: 'bank', idempotencyKey: 'prop-1' });
  assert.equal(bought.code, apt.code);

  assert.throws(
    () => properties.buyProperty(officerUser.user.id, { characterId: officerChar.id, propertyId: apt.id, paymentPool: 'bank' }),
    /not available/,
  );

  ctx.db.prepare('UPDATE property_ownership SET bills_due = 200 WHERE property_id = ?').run(apt.id);
  assert.throws(
    () => properties.sellProperty(citizenUser.user.id, { characterId: citizenChar.id, propertyId: apt.id }),
    /outstanding property bills/,
  );
  const paidBills = properties.payBills(citizenUser.user.id, { characterId: citizenChar.id, propertyId: apt.id });
  assert.equal(paidBills.paid, 200);

  const sold = properties.sellProperty(citizenUser.user.id, { characterId: citizenChar.id, propertyId: apt.id });
  assert.equal(sold.refund, Math.floor(apt.price * 0.7));
  assert.equal(properties.listOwnedProperties(citizenUser.user.id, citizenChar.id).length, 0);
  ctx.db.close();
});

test('inventory shop enforces stack limits, weight limits, and consumable effects', () => {
  const { ctx, citizenUser, citizenChar } = createFixture();
  const { inventory } = ctx.services;

  ctx.db.prepare('UPDATE characters SET health = 60.0, hunger = 50.0 WHERE id = ?').run(citizenChar.id);
  const catalog = inventory.getShopCatalog();
  assert.ok(catalog.some((i) => i.id === 'bandage'));

  const bought = inventory.buyItem(citizenUser.user.id, { characterId: citizenChar.id, itemId: 'bandage', quantity: 2, idempotencyKey: 'shop-1' });
  assert.equal(bought.totalCost, 160);
  assert.throws(
    () => inventory.buyItem(citizenUser.user.id, { characterId: citizenChar.id, itemId: 'bandage', quantity: 9 }),
    /Stack limit exceeded/,
  );

  const used = inventory.useItem(citizenUser.user.id, { characterId: citizenChar.id, itemId: 'bandage' });
  assert.equal(used.remainingQuantity, 1);
  assert.equal(used.health, 85.0);

  const dropped = inventory.dropItem(citizenUser.user.id, { characterId: citizenChar.id, itemId: 'bandage', quantity: 1 });
  assert.equal(dropped.remainingQuantity, 0);
  const invAfter = inventory.getInventory(citizenUser.user.id, citizenChar.id).items;
  assert.equal(invAfter.some((i) => i.item_id === 'bandage'), false);
  ctx.db.close();
});

test('Phase 4 admin API, reports, announcements, version check, and /admin dashboard work end-to-end', async () => {
  const { ctx, owner, citizenUser, citizenChar } = createFixture();

  // Verify embedded Web Admin dashboard JavaScript parses cleanly with no syntax errors.
  const scriptMatch = ADMIN_DASHBOARD_HTML.match(/<script>([\s\S]*?)<\/script>/);
  assert.ok(scriptMatch, 'ADMIN_DASHBOARD_HTML must contain a script block');
  assert.doesNotThrow(() => new Function(scriptMatch[1]));

  await new Promise((resolve) => ctx.server.listen(0, '127.0.0.1', resolve));
  const addr = ctx.server.address();
  const baseUrl = `http://127.0.0.1:${addr.port}`;

  try {
    const adminPageRes = await fetch(`${baseUrl}/admin`);
    assert.equal(adminPageRes.status, 200);
    const adminHtml = await adminPageRes.text();
    assert.ok(adminHtml.includes('MIAMI RP'));

    const healthRes = await fetch(`${baseUrl}/api/health`);
    const health = await healthRes.json();
    assert.equal(health.phase, '4');

    const reportRes = await fetch(`${baseUrl}/api/reports`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${citizenUser.token}` },
      body: JSON.stringify({ reporterCharacterId: citizenChar.id, category: 'bug', details: 'Test report from Phase 4' }),
    });
    assert.equal(reportRes.status, 201);
    const reportData = await reportRes.json();

    const statsDenied = await fetch(`${baseUrl}/api/admin/stats`, {
      headers: { Authorization: `Bearer ${citizenUser.token}` },
    });
    assert.equal(statsDenied.status, 403);

    const statsRes = await fetch(`${baseUrl}/api/admin/stats`, {
      headers: { Authorization: `Bearer ${owner.token}` },
    });
    assert.equal(statsRes.status, 200);
    const stats = await statsRes.json();
    assert.equal(stats.openReports, 1);

    const resolveRes = await fetch(`${baseUrl}/api/admin/reports/resolve`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${owner.token}` },
      body: JSON.stringify({ reportId: reportData.reportId, status: 'resolved' }),
    });
    assert.equal(resolveRes.status, 200);

    const annRes = await fetch(`${baseUrl}/api/admin/announcements`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${owner.token}` },
      body: JSON.stringify({ titleAr: 'تحديث الصيانة', bodyAr: 'اختبار الإعلانات', priority: 'important' }),
    });
    assert.equal(annRes.status, 201);

    const verPubRes = await fetch(`${baseUrl}/api/admin/versions`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${owner.token}` },
      body: JSON.stringify({
        version: '0.4.0-alpha',
        buildNumber: 4,
        minCompatibleBuild: 4,
        releaseNotesAr: 'المرحلة الرابعة',
        isRequired: true,
      }),
    });
    assert.equal(verPubRes.status, 201);

    const checkRes = await fetch(`${baseUrl}/api/version/check?build=1`);
    const check = await checkRes.json();
    assert.equal(check.updateAvailable, true);
    assert.equal(check.updateRequired, true);
    assert.equal(check.latest.version, '0.4.0-alpha');
  } finally {
    ctx.server.close();
    ctx.db.close();
  }
});
