// Pioneers cosmetics sync: a Cloudflare Worker with one KV namespace (PROFILES).
//
//   GET  /v1/players/<uuid>         what a player shares, or 404
//   GET  /v1/players/<uuid>/shield  their shield image (a PNG strip of frames)
//   POST /v1/publish                replace what you share; {name, serverId, profile}
//
// Publishing is proved the way a game server proves a player: the client "joins" a random server id at Mojang with its
// own session, and we ask Mojang who joined. No token or password ever reaches this server. The uuid comes from Mojang.
//
// The mod holds what it receives to the same limits (Sync.java); they are enforced here as well so the store stays small.

const MOST_EFFECTS = 8, MOST_COUNT = 60, MOST_REPEATS = 4, MOST_FRAMES = 32;
const SHIELD_WIDTH = 64, SHIELD_HEIGHT = 128, MOST_SHIELD = 256 * 1024, MOST_BODY = 400 * 1024;
const WAIT_SECONDS = 60; // between two publishes of one player (the shortest KV can expire)

const BANNED_PARTICLES = new Set(['flash', 'elder_guardian', 'explosion_emitter', 'explosion', 'sonic_boom',
  'campfire_cosy_smoke', 'campfire_signal_smoke', 'squid_ink', 'glow_squid_ink', 'gust_emitter_large',
  'gust_emitter_small'].map(name => 'minecraft:' + name));

const CHOICES = {
  trigger: ['HIT', 'VELOCITY'],
  holding: ['MACE_OR_SPEAR', 'ANYTHING'],
  shape: ['POINT', 'SPHERE', 'BALL', 'RING', 'FACING_RING', 'DISC', 'COLUMN', 'SPIRAL', 'CONE', 'TRAIL', 'BOX'],
  motion: ['NONE', 'OUTWARD', 'INWARD', 'UP', 'DOWN', 'FORWARD', 'BACKWARD', 'SWIRL', 'RANDOM'],
};

const WHOLE = { count: [1, MOST_COUNT], repeats: [1, MOST_REPEATS], delay: [2, 20], every: [2, 40] };
const REAL = {
  minSpeed: [0, 10], radius: [0, 4], height: [0, 5], offsetY: [-2, 4], speed: [0, 1], spread: [0, 1.5],
  spin: [0, 90], turns: [0.5, 10], size: [0.1, 2],
};

const within = (value, [least, most]) =>
  Number.isFinite(value) ? Math.max(least, Math.min(most, value)) : least;

const GLINT_COLOURS = ['ONE', 'TWO', 'RAINBOW'];
const GLINT_BRIGHTNESS = [0.2, 1.5];

/** A clean copy of an enchant glint's colours, or null when there is none. */
export function glint(from) {
  if (!from || typeof from !== 'object' || !GLINT_COLOURS.includes(from.colours)) return null;
  const colour = value => (Number.isInteger(value) ? value & 0xFFFFFF : 0xFFFFFF);
  return { colours: from.colours, colour: colour(from.colour), colour2: colour(from.colour2),
    brightness: within(from.brightness, GLINT_BRIGHTNESS) };
}

/** A clean copy of one effect holding only known fields, or null when it may not be shared. */
export function effect(from) {
  if (!from || typeof from !== 'object' || typeof from.particle !== 'string') return null;
  const particle = from.particle.includes(':') ? from.particle : 'minecraft:' + from.particle;
  if (!/^[a-z0-9_.:/-]{1,64}$/.test(from.particle) || BANNED_PARTICLES.has(particle)) return null;
  const out = { particle: from.particle, who: 'EVERYONE', enabled: from.enabled !== false, scale: from.scale === true };
  for (const [key, allowed] of Object.entries(CHOICES)) {
    if (allowed.includes(from[key])) out[key] = from[key];
  }
  if (!out.trigger) return null;
  for (const [key, range] of Object.entries(WHOLE)) out[key] = Math.round(within(from[key], range));
  for (const [key, range] of Object.entries(REAL)) out[key] = within(from[key], range);
  for (const key of ['colour', 'colour2']) {
    if (Number.isInteger(from[key])) out[key] = from[key] | 0;
  }
  return out;
}

/** The shield's bytes and frame times, or an error message. */
export function shield(from) {
  if (typeof from.png !== 'string' || !Array.isArray(from.delays)) return { error: 'bad shield' };
  let png;
  try {
    png = Uint8Array.from(atob(from.png), c => c.charCodeAt(0));
  } catch {
    return { error: 'bad shield data' };
  }
  const frames = from.delays.length;
  const signature = [137, 80, 78, 71, 13, 10, 26, 10];
  if (png.length < 33 || png.length > MOST_SHIELD || !signature.every((b, i) => png[i] === b)
      || String.fromCharCode(...png.subarray(12, 16)) !== 'IHDR') {
    return { error: 'the shield image must be a PNG of at most 256 KB' };
  }
  const view = new DataView(png.buffer, png.byteOffset);
  if (frames < 1 || frames > MOST_FRAMES || view.getUint32(16) !== SHIELD_WIDTH
      || view.getUint32(20) !== SHIELD_HEIGHT * frames) {
    return { error: 'wrong shield image size' };
  }
  return { png, delays: from.delays.map(d => Math.round(within(d, [20, 5000]))) };
}

const text = (body, status) => new Response(body, { status });

async function sha256(bytes) {
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  return [...new Uint8Array(digest)].map(b => b.toString(16).padStart(2, '0')).join('');
}

async function read(request, env, uuid, wantShield) {
  if (wantShield) {
    const png = await env.PROFILES.get('s:' + uuid, 'arrayBuffer');
    return png ? new Response(png, { headers: { 'content-type': 'image/png', 'cache-control': 'public, max-age=60' } })
      : text('not found', 404);
  }
  const profile = await env.PROFILES.get('p:' + uuid);
  return profile
    ? new Response(profile, { headers: { 'content-type': 'application/json', 'cache-control': 'public, max-age=120' } })
    : text('not found', 404);
}

async function publish(request, env, ask) {
  if (Number(request.headers.get('content-length') || 0) > MOST_BODY) return text('too large', 413);
  let body;
  try {
    const raw = await request.text();
    if (raw.length > MOST_BODY) return text('too large', 413);
    body = JSON.parse(raw);
  } catch {
    return text('not JSON', 400);
  }
  const { name, serverId, profile } = body || {};
  // the account's own id, when the mod sends it: only used to look its current name up, never believed by itself
  const claimed = typeof body?.id === 'string' ? body.id.replaceAll('-', '').toLowerCase() : '';
  if (typeof name !== 'string' || !/^[A-Za-z0-9_]{1,16}$/.test(name) || typeof serverId !== 'string'
      || !/^[0-9a-f]{40}$/.test(serverId) || !profile || typeof profile !== 'object'
      || (claimed && !/^[0-9a-f]{32}$/.test(claimed))) {
    return text('bad request', 400);
  }
  const hasJoined = (who) => ask('https://sessionserver.mojang.com/session/minecraft/hasJoined?username='
    + encodeURIComponent(who) + '&serverId=' + serverId);
  let answer = await hasJoined(name);
  if (answer.status !== 200 && claimed) {
    // a launcher or account switcher can hand the game a name that is out of date or spelt differently
    // from the account's: ask Mojang what the account is called now and check again
    try {
      const known = await ask('https://sessionserver.mojang.com/session/minecraft/profile/' + claimed);
      const current = known.status === 200 ? (await known.json()).name : null;
      if (typeof current === 'string' && /^[A-Za-z0-9_]{1,16}$/.test(current) && current !== name) {
        answer = await hasJoined(current);
      }
    } catch {
      // the first answer stands
    }
  }
  if (answer.status !== 200) {
    return text('Mojang did not confirm the account (it answered ' + answer.status + ' for ' + name
      + '; the game must have told Mojang it is joining first)', 401);
  }
  const uuid = String((await answer.json()).id || '').toLowerCase();
  if (!/^[0-9a-f]{32}$/.test(uuid)) return text('Mojang did not confirm the account', 401);
  if (claimed && claimed !== uuid) return text('Mojang confirmed a different account than the one claimed', 401);
  const banned = String(env.BANNED || '').toLowerCase().replaceAll('-', '').split(',').map(s => s.trim());
  if (banned.includes(uuid)) return text('this account may not publish', 403);
  if (await env.PROFILES.get('r:' + uuid)) return text('wait a minute before publishing again', 429);

  // an empty profile takes everything down
  const effects = (Array.isArray(profile.fx) ? profile.fx : []).slice(0, MOST_EFFECTS).map(effect).filter(Boolean);
  let picture = null;
  if (profile.shield) {
    picture = shield(profile.shield);
    if (picture.error) return text(picture.error, 400);
  }
  await env.PROFILES.put('r:' + uuid, '1', { expirationTtl: WAIT_SECONDS });
  if (picture) await env.PROFILES.put('s:' + uuid, picture.png);
  else await env.PROFILES.delete('s:' + uuid);
  const shimmer = glint(profile.glint);
  if (!effects.length && !picture && !shimmer) {
    await env.PROFILES.delete('p:' + uuid);
    return text('removed', 200);
  }
  const saved = { fx: effects };
  if (shimmer) saved.glint = shimmer;
  if (picture) saved.shield = { id: await sha256(picture.png), delays: picture.delays };
  await env.PROFILES.put('p:' + uuid, JSON.stringify(saved));
  return text('published', 200);
}

/** The whole service; ask is fetch, replaced in tests. */
export async function handle(request, env, ask = fetch) {
  const path = new URL(request.url).pathname;
  const player = path.match(/^\/v1\/players\/([0-9a-f]{32})(\/shield)?$/);
  if (request.method === 'GET' && player) return read(request, env, player[1], !!player[2]);
  if (request.method === 'POST' && path === '/v1/publish') return publish(request, env, ask);
  return text('not found', 404);
}

export default { fetch: (request, env) => handle(request, env) };
