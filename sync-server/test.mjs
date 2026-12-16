// node --test
import test from 'node:test';
import assert from 'node:assert/strict';
import { handle } from './src/worker.js';

const UUID = '0123456789abcdef0123456789abcdef';
const SERVER_ID = 'a'.repeat(40);

function store() {
  const values = new Map();
  return {
    values,
    PROFILES: {
      get: async (key) => values.get(key) ?? null,
      put: async (key, value) => void values.set(key, value),
      delete: async (key) => void values.delete(key),
      list: async ({ prefix }) => ({ keys: [...values.keys()].filter(k => k.startsWith(prefix)).map(name => ({ name })) }),
    },
  };
}

// only the header is looked at, so the rest of the picture can be blank
function png(width, height) {
  const bytes = new Uint8Array(40);
  bytes.set([137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13, 73, 72, 68, 82]);
  const view = new DataView(bytes.buffer);
  view.setUint32(16, width);
  view.setUint32(20, height);
  return Buffer.from(bytes).toString('base64');
}

// a stand-in for Mojang (signs players' chat keys) and one player's own key pair
const b64 = (buffer) => Buffer.from(buffer).toString('base64');
const rsa = (hash) => crypto.subtle.generateKey({ name: 'RSASSA-PKCS1-v1_5', modulusLength: 2048,
  publicExponent: new Uint8Array([1, 0, 1]), hash }, true, ['sign', 'verify']);
const mojangPair = await rsa('SHA-1');
const playerPair = await rsa('SHA-256');
const mojangKeys = JSON.stringify([b64(await crypto.subtle.exportKey('spki', mojangPair.publicKey))]);
const playerKey = new Uint8Array(await crypto.subtle.exportKey('spki', playerPair.publicKey));

async function certificate(uuid, expires, signer = mojangPair) {
  const payload = new Uint8Array(24 + playerKey.length);
  const view = new DataView(payload.buffer);
  view.setBigUint64(0, BigInt('0x' + uuid.slice(0, 16)));
  view.setBigUint64(8, BigInt('0x' + uuid.slice(16)));
  view.setBigUint64(16, BigInt(expires));
  payload.set(playerKey, 24);
  const sig = await crypto.subtle.sign('RSASSA-PKCS1-v1_5', signer.privateKey, payload);
  return { expires, key: b64(playerKey), sig: b64(sig) };
}

async function signed(profile, { id = UUID, time = Date.now(), expires = Date.now() + 3600e3, signer, signId = id } = {}) {
  const text = JSON.stringify(profile);
  const message = new TextEncoder().encode(['pioneers-sync-v1', id, time, text].join('\n'));
  const signature = await crypto.subtle.sign('RSASSA-PKCS1-v1_5', playerPair.privateKey, message);
  return { id, time, cert: await certificate(signId, expires, signer), profile: text, signature: b64(signature) };
}

const send = async (env, body) => handle(new Request('https://sync.test/v1/publish', {
  method: 'POST',
  body: JSON.stringify(await body),
}), { ...env, CERT_KEYS: mojangKeys });
const publish = (env, profile, options) => send(env, signed(profile, options));
const get = (env, path) => handle(new Request('https://sync.test' + path), env);

test('publish, read back, wait, remove', async () => {
  const env = store();
  assert.equal((await get(env, '/v1/players/' + UUID)).status, 404);
  const greedy = { trigger: 'HIT', particle: 'minecraft:flame', count: 100000, size: 50, radius: 1e9, extra: 'x' };
  const banned = { trigger: 'HIT', particle: 'flash' };
  const response = await publish(env, { fx: [greedy, banned], shield: { png: png(64, 256), delays: [1, 100] } });
  assert.equal(response.status, 200);

  const saved = await (await get(env, '/v1/players/' + UUID)).json();
  assert.equal(saved.fx.length, 1);
  assert.equal(saved.fx[0].count, 60);
  assert.equal(saved.fx[0].size, 2);
  assert.equal(saved.fx[0].radius, 4);
  assert.equal(saved.fx[0].extra, undefined);
  assert.deepEqual(saved.shield.delays, [20, 100]);
  assert.match(saved.shield.id, /^[0-9a-f]{64}$/);
  assert.equal((await get(env, `/v1/players/${UUID}/shield`)).status, 200);

  assert.equal((await publish(env, {})).status, 429);
  env.values.delete('r:' + UUID); // the minute passes
  assert.equal((await publish(env, {})).status, 200);
  assert.equal((await get(env, '/v1/players/' + UUID)).status, 404);
  assert.equal((await get(env, `/v1/players/${UUID}/shield`)).status, 404);
});

test('only the owner of a chat key Mojang signed for that account may publish', async () => {
  const env = store();
  assert.equal((await publish(env, {})).status, 200);
  env.values.delete('r:' + UUID);
  // a certificate not signed by Mojang
  assert.equal((await publish(env, {}, { signer: playerPair })).status, 401);
  // a certificate Mojang signed for another account
  assert.equal((await publish(env, {}, { signId: 'f'.repeat(32) })).status, 401);
  // an expired one, and a stale request
  assert.equal((await publish(env, {}, { expires: Date.now() - 1000 })).status, 401);
  assert.equal((await publish(env, {}, { time: Date.now() - 10 * 60e3 })).status, 401);
  // a request changed after it was signed
  const body = await signed({});
  body.profile = JSON.stringify({ fx: [{ trigger: 'HIT', particle: 'minecraft:flame' }] });
  assert.equal((await send(env, body)).status, 401);
  const bad = await signed({});
  delete bad.cert;
  assert.equal((await send(env, bad)).status, 400);
  assert.equal(env.values.size, 0);
});

test('refuses strangers, banned accounts and bad pictures', async () => {
  const env = store();
  assert.equal((await send(env, { id: UUID })).status, 400);
  assert.equal((await publish({ ...env, BANNED: UUID }, {})).status, 403);
  for (const shield of [{ png: png(128, 128), delays: [100] }, { png: png(64, 128), delays: [100, 100] },
    { png: 'bm90IGEgcG5n', delays: [100] }]) {
    assert.equal((await publish(env, { shield })).status, 400);
  }
  assert.equal(env.values.size, 0);
  const huge = new Request('https://sync.test/v1/publish', { method: 'POST', body: 'x'.repeat(500 * 1024) });
  assert.equal((await handle(huge, env)).status, 413);
});

test('an enchant glint alone is kept, and held to the limits', async () => {
  const env = store();
  const loud = { colours: 'TWO', colour: -1, colour2: 0x40e0ff, brightness: 99, extra: 'x' };
  assert.equal((await publish(env, { glint: loud })).status, 200);
  const saved = await (await get(env, '/v1/players/' + UUID)).json();
  assert.deepEqual(saved.glint, { colours: 'TWO', colour: 0xffffff, colour2: 0x40e0ff, brightness: 1.5 });
  assert.deepEqual(saved.fx, []);
});

test('an unknown glint is dropped', async () => {
  const env = store();
  assert.equal((await publish(env, { glint: { colours: 'STROBE' } })).status, 200);
  assert.equal((await get(env, '/v1/players/' + UUID)).status, 404);
});

test('a custom trim colour is only kept for a player the admin granted it to', async () => {
  const env = { ...store(), ADMIN_KEY: 'secret' };
  const mine = { trim: [{ colour: 0xFF8800, colour2: 0x00FFAA, items: ['minecraft:diamond_chestplate', '*_helmet', 'BAD ONE'] },
    { colour: 'red', items: ['x'] }, { colour: 1, items: [] }] };
  const admin = (method, path, key = 'secret') => handle(new Request('https://sync.test/v1/admin/grants' + path,
    { method, headers: { authorization: 'Bearer ' + key } }), env);

  // not granted: the colour is dropped, and with nothing else shared nothing is stored
  assert.equal((await publish(env, mine)).status, 200);
  assert.equal(await env.values.get('p:' + UUID), undefined);
  assert.equal((await get(env, '/v1/players/' + UUID)).status, 404);

  // the admin's key is needed, and only the admin's key
  assert.equal((await admin('PUT', '/' + UUID, 'wrong')).status, 401);
  assert.equal((await admin('PUT', '/' + UUID, '')).status, 401);
  assert.equal((await handle(new Request('https://sync.test/v1/admin/grants/' + UUID, { method: 'PUT' }), env)).status, 401);
  assert.equal((await handle(new Request('https://sync.test/v1/admin/grants/' + UUID, { method: 'PUT' }), store())).status, 404);
  assert.equal((await admin('PUT', '/' + UUID)).status, 200);
  assert.equal((await (await admin('GET', '')).text()), UUID);

  // the player learns of the grant before sharing anything, then shares only well formed colours
  assert.deepEqual(await (await get(env, '/v1/players/' + UUID)).json(), { fx: [], granted: true });
  env.values.delete('r:' + UUID);
  assert.equal((await publish(env, mine)).status, 200);
  const seen = await (await get(env, '/v1/players/' + UUID)).json();
  assert.equal(seen.granted, true);
  assert.deepEqual(seen.trim, [{ colour: 0xFF8800, items: ['minecraft:diamond_chestplate', '*_helmet'], colour2: 0x00FFAA }]);

  // taking it back removes the colour from what everyone sees
  assert.equal((await admin('DELETE', '/' + UUID)).status, 200);
  assert.equal((await get(env, '/v1/players/' + UUID)).status, 404);
});

test('the admin routes: key, CORS, bans and removing what a player shares', async () => {
  const env = { ...store(), ADMIN_KEY: 'secret' };
  const call = (method, path, key = 'secret') => handle(new Request('https://sync.test/v1/admin' + path,
    { method, headers: key === null ? {} : { authorization: 'Bearer ' + key } }), env);
  const pre = await call('OPTIONS', '/grants', null);
  assert.equal(pre.status, 204);
  assert.equal(pre.headers.get('access-control-allow-origin'), '*');
  assert.equal((await call('GET', '/check', 'nope')).status, 401);
  assert.equal((await call('GET', '/check', 'nope')).headers.get('access-control-allow-origin'), '*');
  assert.equal((await call('GET', '/check')).status, 200);

  assert.equal((await publish(env, { glint: { colours: 'ONE', colour: 0xff2020, colour2: 0xff2020, brightness: 1 } })).status, 200);
  assert.equal(await (await call('GET', '/players')).text(), UUID);
  assert.equal((await call('PUT', '/bans/' + UUID)).status, 200);
  assert.equal(await (await call('GET', '/players')).text(), '');
  assert.equal(await (await call('GET', '/bans')).text(), UUID);
  env.values.delete('r:' + UUID);
  assert.equal((await publish(env, {})).status, 403);
  assert.equal((await call('DELETE', '/bans/' + UUID)).status, 200);
  assert.equal((await publish(env, {})).status, 200);
  assert.equal((await call('GET', '/nothing')).status, 404);
});

test('the trim aura and trim colours are granted separately', async () => {
  const env = { ...store(), ADMIN_KEY: 'secret' };
  const admin = (method, kind) => handle(new Request('https://sync.test/v1/admin/' + kind + '/' + UUID,
    { method, headers: { authorization: 'Bearer secret' } }), env);
  const shades = [1, 2, 3, 4, 5, 6, 7, 8];
  const mine = { trim: [{ colour: 4, shades, aura: { colour: 0x123456, strength: 9, size: 0 }, items: ['*_helmet'] }] };
  const seen = async () => (await get(env, '/v1/players/' + UUID)).json();
  const share = async () => { env.values.delete('r:' + UUID); assert.equal((await publish(env, mine)).status, 200); };
  const aura = { strength: 1, size: 0.3, colour: 0x123456 };

  // the aura alone: the colours and shades are dropped
  assert.equal((await admin('PUT', 'auras')).status, 200);
  await share();
  assert.deepEqual(await seen(), { fx: [], trim: [{ items: ['*_helmet'], aura }], aura: true });

  // both
  assert.equal((await admin('PUT', 'grants')).status, 200);
  await share();
  assert.deepEqual((await seen()).trim, [{ items: ['*_helmet'], colour: 4, shades, aura }]);

  // taking one back leaves the other's part
  assert.equal((await admin('DELETE', 'auras')).status, 200);
  assert.deepEqual(await seen(), { fx: [], trim: [{ items: ['*_helmet'], colour: 4, shades }], granted: true });
  assert.equal((await admin('DELETE', 'grants')).status, 200);
  assert.equal((await get(env, '/v1/players/' + UUID)).status, 404);
});

test('shades must be all eight', async () => {
  const env = { ...store(), ADMIN_KEY: 'secret' };
  env.values.set('g:' + UUID, 'trim');
  assert.equal((await publish(env, { trim: [{ shades: [1, 2, 3], items: ['x'] }] })).status, 200);
  assert.equal(env.values.get('p:' + UUID), undefined);
});
