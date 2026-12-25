import test from 'node:test';
import assert from 'node:assert/strict';
import { createMiamiRpServer } from '../SERVER/index.js';

test('vehicle service enforces catalog pricing, ownership lock, atomic purchase, and refuel math', () => {
  const { db, services } = createMiamiRpServer({ dbPath: ':memory:' });
  const u1 = services.auth.register({ username: 'DriverOne', email: 'd1@miamirp.local', password: 'Password123!' });
  const u2 = services.auth.register({ username: 'DriverTwo', email: 'd2@miamirp.local', password: 'Password123!' });
  const c1 = services.characters.createCharacter(u1.user.id, { firstName: 'Driver', lastName: 'One' });
  const c2 = services.characters.createCharacter(u2.user.id, { firstName: 'Driver', lastName: 'Two' });

  // Starting cash is 1500; sedan costs 3500 -> must fail
  assert.throws(() => {
    services.vehicles.buyVehicle(u1.user.id, { characterId: c1.id, modelCode: 'miami_sedan' });
  }, /Insufficient cash/);

  // Withdraw 2500 from bank so cash becomes 4000
  services.economy.withdraw(u1.user.id, { characterId: c1.id, amount: 2500 });

  const buy1 = services.vehicles.buyVehicle(u1.user.id, {
    characterId: c1.id,
    modelCode: 'miami_sedan',
    colorHex: '#ff7a00',
    idempotencyKey: 'veh-buy-1',
  });
  const buyDup = services.vehicles.buyVehicle(u1.user.id, {
    characterId: c1.id,
    modelCode: 'miami_sedan',
    colorHex: '#ff7a00',
    idempotencyKey: 'veh-buy-1',
  });
  assert.equal(buy1.duplicate, false);
  assert.equal(buyDup.duplicate, true);
  assert.equal(buy1.cashRemaining, 500);
  assert.match(buy1.vehicle.plate_number, /^MIA-[A-Z]{2}\d{4}$/);

  // Other user cannot lock/unlock c1's vehicle
  assert.throws(() => {
    services.vehicles.setLockState(u2.user.id, { vehicleId: buy1.vehicle.id, locked: false });
  }, /unauthorized/);

  const unlocked = services.vehicles.setLockState(u1.user.id, { vehicleId: buy1.vehicle.id, locked: false });
  assert.equal(unlocked.isLocked, false);

  // Drain fuel and refuel atomically
  db.prepare('UPDATE vehicles SET fuel = 60 WHERE id = ?').run(buy1.vehicle.id);
  const refuel = services.vehicles.refuelVehicle(u1.user.id, { vehicleId: buy1.vehicle.id, units: 50 });
  assert.equal(refuel.fuel, 100);
  assert.equal(refuel.cost, 80); // 40 missing * 2
  assert.equal(refuel.cashRemaining, 420);

  // Non-owner cannot list c1's vehicles
  assert.throws(() => {
    services.vehicles.listOwnedVehicles(u2.user.id, c1.id);
  }, /unauthorized/);
  db.close();
});

test('job service lists 10 jobs, pays salary atomically, levels up XP, and enforces anti-farm cooldown', () => {
  const { db, services } = createMiamiRpServer({ dbPath: ':memory:', jobCooldownMs: 60_000 });
  const u = services.auth.register({ username: 'WorkerOne', email: 'w1@miamirp.local', password: 'Password123!' });
  const c = services.characters.createCharacter(u.user.id, { firstName: 'Worker', lastName: 'One' });

  const jobs = services.jobs.listJobsWithProgress(u.user.id, c.id);
  assert.equal(jobs.length, 10);

  const done = services.jobs.completeTask(u.user.id, { characterId: c.id, jobCode: 'taxi' });
  assert.equal(done.salaryPaid, 250);
  assert.equal(done.xp, 25);
  assert.equal(done.level, 1);
  assert.equal(done.newCash, 1750);

  // Immediate repeat must be blocked by cooldown
  assert.throws(() => {
    services.jobs.completeTask(u.user.id, { characterId: c.id, jobCode: 'taxi' });
  }, /cooldown/);
  db.close();
});

test('Phase 3 REST endpoints serve vehicle catalog and job tasks end-to-end', async () => {
  const { server, db, world } = createMiamiRpServer({ dbPath: ':memory:', jobCooldownMs: 1000 });
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  const { port } = server.address();
  const base = `http://127.0.0.1:${port}`;
  try {
    const cat = await (await fetch(`${base}/api/vehicles/catalog`)).json();
    assert.equal(cat.catalog.length, 6);

    const reg = await (await fetch(`${base}/api/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: 'ApiDriver', email: 'apid@miamirp.local', password: 'Password123!' }),
    })).json();
    const headers = { 'Content-Type': 'application/json', Authorization: `Bearer ${reg.token}` };

    const { character } = await (await fetch(`${base}/api/characters`, {
      method: 'POST', headers, body: JSON.stringify({ firstName: 'Api', lastName: 'Driver' }),
    })).json();

    const jobsRes = await (await fetch(`${base}/api/jobs?characterId=${character.id}`, { headers })).json();
    assert.equal(jobsRes.jobs.length, 10);

    const payRes = await fetch(`${base}/api/jobs/complete`, {
      method: 'POST', headers, body: JSON.stringify({ characterId: character.id, jobCode: 'courier' }),
    });
    assert.equal(payRes.status, 200);
    const payData = await payRes.json();
    assert.equal(payData.salaryPaid, 220);
  } finally {
    world.closeAll();
    server.close();
    db.close();
  }
});
