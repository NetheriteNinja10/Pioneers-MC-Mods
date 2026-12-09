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
    },
  };
}

const mojang = async (url) => {
  assert.match(url, /hasJoined\?username=Steve&serverId=a{40}$/);
  return new Response(JSON.stringify({ id: UUID, name: 'Steve' }), { status: 200 });
};
const nobody = async () => new Response(null, { status: 204 });

// only the header is looked at, so the rest of the picture can be blank
function png(width, height) {
  const bytes = new Uint8Array(40);
  bytes.set([137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13, 73, 72, 68, 82]);
  const view = new DataView(bytes.buffer);
  view.setUint32(16, width);
  view.setUint32(20, height);
  return Buffer.from(bytes).toString('base64');
}

const publish = (env, profile, ask = mojang) => handle(new Request('https://sync.test/v1/publish', {
  method: 'POST',
  body: JSON.stringify({ name: 'Steve', serverId: SERVER_ID, profile }),
}), env, ask);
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

test('an out-of-date name is looked up again from the account id', async () => {
  const env = store();
  const calls = [];
  const mojangNow = async (url) => {
    calls.push(url);
    if (/hasJoined\?username=Steve&/.test(url)) return new Response(JSON.stringify({ id: UUID, name: 'Steve' }), { status: 200 });
    if (/hasJoined/.test(url)) return new Response(null, { status: 204 });
    assert.match(url, new RegExp('/session/minecraft/profile/' + UUID + '$'));
    return new Response(JSON.stringify({ id: UUID, name: 'Steve' }), { status: 200 });
  };
  const send = (name, id) => handle(new Request('https://sync.test/v1/publish', {
    method: 'POST',
    body: JSON.stringify({ name, id, serverId: SERVER_ID, profile: {} }),
  }), env, mojangNow);

  assert.equal((await send('Stale_Name', UUID)).status, 200);
  assert.equal(calls.length, 3);
  env.values.delete('r:' + UUID);
  // without an id there is nothing to look up
  const refused = await send('Stale_Name', undefined);
  assert.equal(refused.status, 401);
  assert.match(await refused.text(), /answered 204 for Stale_Name/);
  // an id that is not the account Mojang confirms is refused
  assert.equal((await send('Steve', 'f'.repeat(32))).status, 401);
  assert.equal((await send('Steve', 'not an id')).status, 400);
});

test('refuses strangers, banned accounts and bad pictures', async () => {
  const env = store();
  assert.equal((await publish(env, {}, nobody)).status, 401);
  assert.equal((await publish({ ...env, BANNED: UUID }, {})).status, 403);
  for (const shield of [{ png: png(128, 128), delays: [100] }, { png: png(64, 128), delays: [100, 100] },
    { png: 'bm90IGEgcG5n', delays: [100] }]) {
    assert.equal((await publish(env, { shield })).status, 400);
  }
  assert.equal(env.values.size, 0);
  const huge = new Request('https://sync.test/v1/publish', { method: 'POST', body: 'x'.repeat(500 * 1024) });
  assert.equal((await handle(huge, env, mojang)).status, 413);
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
