import crypto from 'node:crypto';
import { sanitizeText } from '../Security/crypto.js';

const WS_GUID = '258EAFA5-E914-47DA-95CA-C5AB0DC85B11';
const MAX_FRAME_BYTES = 16 * 1024;
const INTEREST_RADIUS_SQ = 250 * 250; // 250m interest management radius
const MAX_SPEED_MPS = 28; // generous sprint/vehicle cap for Phase 2 foundation
const MIN_CHAT_INTERVAL_MS = 1000;

function encodeTextFrame(text) {
  const payload = Buffer.from(text, 'utf8');
  const len = payload.length;
  let header;
  if (len < 126) {
    header = Buffer.alloc(2);
    header[0] = 0x81; // FIN + text frame
    header[1] = len;
  } else if (len < 65536) {
    header = Buffer.alloc(4);
    header[0] = 0x81;
    header[1] = 126;
    header.writeUInt16BE(len, 2);
  } else {
    header = Buffer.alloc(10);
    header[0] = 0x81;
    header[1] = 127;
    header.writeBigUInt64BE(BigInt(len), 2);
  }
  return Buffer.concat([header, payload]);
}

function encodeCloseFrame() {
  return Buffer.from([0x88, 0x00]);
}

function decodeClientFrames(buffer) {
  const messages = [];
  let offset = 0;
  let shouldClose = false;

  while (offset + 2 <= buffer.length) {
    const first = buffer[offset];
    const second = buffer[offset + 1];
    const opcode = first & 0x0f;
    const masked = (second & 0x80) !== 0;
    let payloadLen = second & 0x7f;
    let headerLen = 2;

    if (payloadLen === 126) {
      if (offset + 4 > buffer.length) break;
      payloadLen = buffer.readUInt16BE(offset + 2);
      headerLen = 4;
    } else if (payloadLen === 127) {
      if (offset + 10 > buffer.length) break;
      const bigLen = buffer.readBigUInt64BE(offset + 2);
      if (bigLen > BigInt(MAX_FRAME_BYTES)) return { messages, remaining: Buffer.alloc(0), shouldClose: true };
      payloadLen = Number(bigLen);
      headerLen = 10;
    }

    if (payloadLen > MAX_FRAME_BYTES || !masked) {
      return { messages, remaining: Buffer.alloc(0), shouldClose: true };
    }

    const totalLen = headerLen + 4 + payloadLen;
    if (offset + totalLen > buffer.length) break;

    const maskKey = buffer.subarray(offset + headerLen, offset + headerLen + 4);
    const maskedData = buffer.subarray(offset + headerLen + 4, offset + totalLen);
    const data = Buffer.alloc(payloadLen);
    for (let i = 0; i < payloadLen; i++) {
      data[i] = maskedData[i] ^ maskKey[i % 4];
    }

    offset += totalLen;
    if (opcode === 0x08) {
      shouldClose = true;
      break;
    }
    if (opcode === 0x01) {
      messages.push(data.toString('utf8'));
    }
  }

  return { messages, remaining: buffer.subarray(offset), shouldClose };
}

function isWithinInterest(a, b) {
  const dx = a.x - b.x;
  const dz = a.z - b.z;
  return dx * dx + dz * dz <= INTEREST_RADIUS_SQ;
}

function publicPlayerState(p) {
  return {
    characterId: p.characterId,
    name: p.name,
    x: Number(p.x.toFixed(2)),
    y: Number(p.y.toFixed(2)),
    z: Number(p.z.toFixed(2)),
    rotY: Number(p.rotY.toFixed(2)),
    anim: p.anim,
    health: p.health,
  };
}

export function attachWorldServer(httpServer, { db, authService, characterService }) {
  const players = new Map(); // characterId -> player state + socket

  function sendJson(playerOrSocket, obj) {
    const socket = playerOrSocket.socket || playerOrSocket;
    if (!socket || socket.destroyed) return;
    try {
      socket.write(encodeTextFrame(JSON.stringify(obj)));
    } catch (_) {}
  }

  function broadcastNearby(originPlayer, obj, includeSelf = false) {
    for (const p of players.values()) {
      if (!includeSelf && p.characterId === originPlayer.characterId) continue;
      if (isWithinInterest(originPlayer, p)) {
        sendJson(p, obj);
      }
    }
  }

  function persistPlayer(p) {
    try {
      db.prepare(
        'UPDATE characters SET pos_x = ?, pos_y = ?, pos_z = ?, rot_y = ?, health = ?, updated_at = ? WHERE id = ?',
      ).run(p.x, p.y, p.z, p.rotY, p.health, new Date().toISOString(), p.characterId);
    } catch (_) {}
  }

  function disconnectPlayer(player, reason = 'disconnected') {
    if (!player || !players.has(player.characterId)) return;
    players.delete(player.characterId);
    persistPlayer(player);
    broadcastNearby(player, { type: 'player_leave', characterId: player.characterId, reason });
  }

  httpServer.on('upgrade', (req, socket) => {
    const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
    if (url.pathname !== '/ws') {
      socket.write('HTTP/1.1 404 Not Found\r\n\r\n');
      socket.destroy();
      return;
    }

    const wsKey = req.headers['sec-websocket-key'];
    if (!wsKey || typeof wsKey !== 'string') {
      socket.write('HTTP/1.1 400 Bad Request\r\n\r\n');
      socket.destroy();
      return;
    }

    const accept = crypto.createHash('sha1').update(wsKey + WS_GUID).digest('base64');
    socket.write(
      'HTTP/1.1 101 Switching Protocols\r\n' +
      'Upgrade: websocket\r\n' +
      'Connection: Upgrade\r\n' +
      `Sec-WebSocket-Accept: ${accept}\r\n\r\n`,
    );

    let buffer = Buffer.alloc(0);
    let activePlayer = null;
    const allowedAnims = new Set(['idle', 'walk', 'run', 'jump', 'fall', 'sit', 'drive']);

    function handleMessage(rawText) {
      let msg;
      try {
        msg = JSON.parse(rawText);
      } catch (_) {
        sendJson(socket, { type: 'error', code: 'BAD_JSON', message: 'Invalid JSON payload' });
        return;
      }

      if (msg.type === 'ping') {
        sendJson(socket, { type: 'pong', ts: Date.now() });
        return;
      }

      if (!activePlayer) {
        if (msg.type !== 'auth') {
          sendJson(socket, { type: 'error', code: 'AUTH_REQUIRED', message: 'Authenticate first' });
          return;
        }
        const session = authService.verifySession(String(msg.token || ''));
        if (!session) {
          sendJson(socket, { type: 'error', code: 'UNAUTHORIZED', message: 'Invalid or expired session' });
          socket.write(encodeCloseFrame());
          socket.end();
          return;
        }
        const charId = Number(msg.characterId);
        const ch = Number.isInteger(charId) ? characterService.getCharacterById(charId) : null;
        if (!ch || ch.user_id !== session.userId) {
          sendJson(socket, { type: 'error', code: 'INVALID_CHARACTER', message: 'Character not found or unauthorized' });
          socket.write(encodeCloseFrame());
          socket.end();
          return;
        }

        // Replace stale connection for same character
        if (players.has(ch.id)) {
          const prev = players.get(ch.id);
          disconnectPlayer(prev, 'replaced');
          try { prev.socket.destroy(); } catch (_) {}
        }

        activePlayer = {
          socket,
          userId: session.userId,
          characterId: ch.id,
          name: ch.full_name,
          x: Number(ch.pos_x || 0),
          y: Number(ch.pos_y || 2),
          z: Number(ch.pos_z || 0),
          rotY: Number(ch.rot_y || 0),
          health: Number(ch.health ?? 100),
          anim: 'idle',
          lastMoveAt: Date.now(),
          lastChatAt: 0,
        };
        players.set(ch.id, activePlayer);

        const nearby = [];
        for (const other of players.values()) {
          if (other.characterId !== ch.id && isWithinInterest(activePlayer, other)) {
            nearby.push(publicPlayerState(other));
          }
        }
        sendJson(activePlayer, {
          type: 'world_snapshot',
          self: publicPlayerState(activePlayer),
          players: nearby,
        });
        broadcastNearby(activePlayer, { type: 'player_join', player: publicPlayerState(activePlayer) });
        return;
      }

      if (msg.type === 'move') {
        const nx = Number(msg.x);
        const ny = Number(msg.y);
        const nz = Number(msg.z);
        const nrot = Number(msg.rotY ?? activePlayer.rotY);
        if (![nx, ny, nz, nrot].every(Number.isFinite)) return;
        if (Math.abs(nx) > 10_000 || Math.abs(nz) > 10_000 || Math.abs(ny) > 500) return;

        const now = Date.now();
        const dtSec = Math.max(0.05, (now - activePlayer.lastMoveAt) / 1000);
        const dx = nx - activePlayer.x;
        const dy = ny - activePlayer.y;
        const dz = nz - activePlayer.z;
        const dist = Math.hypot(dx, dy, dz);
        const maxAllowedDist = MAX_SPEED_MPS * dtSec + 4.0;

        if (dist > maxAllowedDist) {
          // Reject impossible teleport and send authoritative correction
          sendJson(activePlayer, {
            type: 'position_correction',
            reason: 'speed_limit',
            ...publicPlayerState(activePlayer),
          });
          return;
        }

        activePlayer.x = nx;
        activePlayer.y = ny;
        activePlayer.z = nz;
        activePlayer.rotY = nrot;
        if (typeof msg.anim === 'string' && allowedAnims.has(msg.anim)) {
          activePlayer.anim = msg.anim;
        }
        activePlayer.lastMoveAt = now;

        broadcastNearby(activePlayer, {
          type: 'player_move',
          ...publicPlayerState(activePlayer),
        });
        return;
      }

      if (msg.type === 'chat') {
        const now = Date.now();
        if (now - activePlayer.lastChatAt < MIN_CHAT_INTERVAL_MS) {
          sendJson(activePlayer, { type: 'error', code: 'RATE_LIMITED', message: 'Slow down before sending another message' });
          return;
        }
        const text = sanitizeText(msg.text, 200);
        if (!text) return;
        activePlayer.lastChatAt = now;
        broadcastNearby(activePlayer, {
          type: 'chat_local',
          characterId: activePlayer.characterId,
          sender: activePlayer.name,
          text,
          ts: now,
        }, true);
      }
    }

    socket.on('data', (chunk) => {
      buffer = Buffer.concat([buffer, chunk]);
      const { messages, remaining, shouldClose } = decodeClientFrames(buffer);
      buffer = remaining;
      for (const m of messages) handleMessage(m);
      if (shouldClose) {
        if (activePlayer) disconnectPlayer(activePlayer, 'client_close');
        try { socket.end(); } catch (_) {}
      }
    });

    socket.on('close', () => {
      if (activePlayer) disconnectPlayer(activePlayer, 'socket_close');
    });

    socket.on('error', () => {
      if (activePlayer) disconnectPlayer(activePlayer, 'socket_error');
    });
  });

  function getStats() {
    return { onlinePlayers: players.size, interestRadiusMeters: 250 };
  }

  function closeAll() {
    for (const p of Array.from(players.values())) {
      persistPlayer(p);
      try { p.socket.destroy(); } catch (_) {}
    }
    players.clear();
  }

  return { getStats, closeAll };
}
