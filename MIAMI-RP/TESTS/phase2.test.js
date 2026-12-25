import test from 'node:test';
import assert from 'node:assert/strict';
import { createMiamiRpServer } from '../SERVER/index.js';

function createWsClient(url) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(url);
    const queue = [];
    const waiters = [];
    ws.addEventListener('message', (ev) => {
      const msg = JSON.parse(String(ev.data));
      const waiter = waiters.shift();
      if (waiter) waiter(msg);
      else queue.push(msg);
    });
    ws.addEventListener('open', () => {
      resolve({
        ws,
        send(obj) {
          ws.send(JSON.stringify(obj));
        },
        nextMessage(timeoutMs = 2000) {
          if (queue.length > 0) return Promise.resolve(queue.shift());
          return new Promise((res, rej) => {
            const t = setTimeout(() => rej(new Error('WS message timeout')), timeoutMs);
            waiters.push((m) => {
              clearTimeout(t);
              res(m);
            });
          });
        },
        close() {
          ws.close();
        },
      });
    });
    ws.addEventListener('error', (err) => reject(err));
  });
}

test('WebSocket world server authenticates, syncs nearby players, enforces interest radius, clamps speed, rate-limits chat, and persists position', async () => {
  const { server, db, world, services } = createMiamiRpServer({ dbPath: ':memory:' });
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  const wsUrl = `ws://127.0.0.1:${port}/ws`;

  const u1 = services.auth.register({ username: 'AlphaOne', email: 'a1@miamirp.local', password: 'Password123!' });
  const u2 = services.auth.register({ username: 'BetaTwo', email: 'b2@miamirp.local', password: 'Password123!' });
  const u3 = services.auth.register({ username: 'FarThree', email: 'f3@miamirp.local', password: 'Password123!' });

  const c1 = services.characters.createCharacter(u1.user.id, { firstName: 'Alpha', lastName: 'One' });
  const c2 = services.characters.createCharacter(u2.user.id, { firstName: 'Beta', lastName: 'Two' });
  const c3 = services.characters.createCharacter(u3.user.id, { firstName: 'Far', lastName: 'Three' });
  // Place third player 800m away (outside 250m interest radius)
  db.prepare('UPDATE characters SET pos_x = 800, pos_z = 800 WHERE id = ?').run(c3.id);

  let badClient, p1, p2, p3;
  try {
    // 1. Unauthorized token must be rejected
    badClient = await createWsClient(wsUrl);
    badClient.send({ type: 'auth', token: 'invalid-token', characterId: c1.id });
    const badMsg = await badClient.nextMessage();
    assert.equal(badMsg.code, 'UNAUTHORIZED');

    // 2. Real players connect and receive snapshots & join events
    p1 = await createWsClient(wsUrl);
    p1.send({ type: 'auth', token: u1.token, characterId: c1.id });
    const snap1 = await p1.nextMessage();
    assert.equal(snap1.type, 'world_snapshot');
    assert.equal(snap1.self.name, 'Alpha_One');
    assert.equal(snap1.players.length, 0);

    p2 = await createWsClient(wsUrl);
    p2.send({ type: 'auth', token: u2.token, characterId: c2.id });
    const snap2 = await p2.nextMessage();
    assert.equal(snap2.type, 'world_snapshot');
    assert.equal(snap2.players.length, 1);
    assert.equal(snap2.players[0].name, 'Alpha_One');

    const p1Join = await p1.nextMessage();
    assert.equal(p1Join.type, 'player_join');
    assert.equal(p1Join.player.name, 'Beta_Two');

    // 3. Distant player joins outside 250m — does not appear in nearby list
    p3 = await createWsClient(wsUrl);
    p3.send({ type: 'auth', token: u3.token, characterId: c3.id });
    const snap3 = await p3.nextMessage();
    assert.equal(snap3.players.length, 0);
    assert.equal(world.getStats().onlinePlayers, 3);

    // 4. Legitimate movement syncs to nearby player
    p1.send({ type: 'move', x: 2, y: 2, z: 2, rotY: 1.2, anim: 'run' });
    const p2Move = await p2.nextMessage();
    assert.equal(p2Move.type, 'player_move');
    assert.equal(p2Move.x, 2);
    assert.equal(p2Move.anim, 'run');

    // 5. Impossible teleport triggers authoritative correction
    p1.send({ type: 'move', x: 999, y: 2, z: 999, rotY: 0, anim: 'run' });
    const correction = await p1.nextMessage();
    assert.equal(correction.type, 'position_correction');
    assert.equal(correction.reason, 'speed_limit');
    assert.equal(correction.x, 2);

    // 6. Local chat broadcasts to nearby & rate-limits spam
    p1.send({ type: 'chat', text: 'Hello Miami!' });
    const cSelf = await p1.nextMessage();
    const cNear = await p2.nextMessage();
    assert.equal(cSelf.type, 'chat_local');
    assert.equal(cNear.text, 'Hello Miami!');

    p1.send({ type: 'chat', text: 'Spam right away!' });
    const spamErr = await p1.nextMessage();
    assert.equal(spamErr.code, 'RATE_LIMITED');

    // 7. Disconnect persists last authoritative position in SQLite
    p1.close();
    await new Promise((r) => setTimeout(r, 120));
    const saved = db.prepare('SELECT pos_x, pos_z FROM characters WHERE id = ?').get(c1.id);
    assert.equal(saved.pos_x, 2);
    assert.equal(saved.pos_z, 2);

    // 8. Check /api/world/status reflects remaining players
    const status = await (await fetch(`http://127.0.0.1:${port}/api/world/status`)).json();
    assert.equal(status.onlinePlayers, 2);
  } finally {
    badClient?.close();
    p1?.close();
    p2?.close();
    p3?.close();
    world.closeAll();
    server.close();
    db.close();
  }
});
