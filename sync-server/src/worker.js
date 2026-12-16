// Pioneers cosmetics sync: a Cloudflare Worker with one KV namespace (PROFILES).
//
//   GET  /v1/players/<uuid>         what a player shares, or 404
//   GET  /v1/players/<uuid>/shield  their shield image (a PNG strip of frames)
//   POST /v1/publish                replace what you share; {id, time, cert, profile, signature} (see verify)
//
// Publishing is proved with the key pair the game already holds for chat signing: Mojang signs that public key together
// with the account's uuid, and the mod signs this request with the private half. Mojang's own session server cannot be
// asked from a Worker (it refuses Cloudflare), and nothing of the account but a public key ever reaches this server.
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

const TRIM_MOST = 8; // trim colours a player may have
const TRIM_ITEMS = 64; // item ids or patterns in one of them
const ITEM_PATTERN = /^[a-z0-9_.:/*-]{1,80}$/;

const TRIM_SHADES = 8; // shades in a trim picture

const whole = (v) => Number.isInteger(v) ? v & 0xFFFFFF : null;
const clampTo = (v, least, most) => Number.isFinite(v) ? Math.min(Math.max(v, least), most) : least;

/**
 * One custom trim and the items it is worn on: a colour, with an optional second one to fade into, or one colour for
 * each shade; a glowing aura; and item ids or patterns. Only what the two grants allow is kept.
 */
export function trim(from, colours = true, auras = true) {
  if (!from || typeof from !== 'object') return null;
  const items = (Array.isArray(from.items) ? from.items : []).filter(i => typeof i === 'string' && ITEM_PATTERN.test(i));
  if (!items.length) return null;
  const out = { items: items.slice(0, TRIM_ITEMS) };
  if (colours) {
    if (whole(from.colour) !== null) out.colour = whole(from.colour);
    if (whole(from.colour2) !== null) out.colour2 = whole(from.colour2);
    if (Array.isArray(from.shades) && from.shades.length === TRIM_SHADES && from.shades.every(v => Number.isInteger(v))) {
      out.shades = from.shades.map(whole);
    }
  }
  if (auras && from.aura && typeof from.aura === 'object') {
    out.aura = { strength: clampTo(from.aura.strength, 0.1, 1), size: clampTo(from.aura.size, 0.3, 2.5) };
    if (whole(from.aura.colour) !== null) out.aura.colour = whole(from.aura.colour);
  }
  return out.colour === undefined && !out.shades && !out.aura ? null : out;
}

// the two things the admin grants, each on its own: trim colours (g:) and the glowing aura around trims (a:)
async function grants(env, uuid) {
  return { colours: !!(await env.PROFILES.get('g:' + uuid)), auras: !!(await env.PROFILES.get('a:' + uuid)) };
}

/** the stored trims with only what is granted left in */
const allowed = (trims, may) => (Array.isArray(trims) ? trims : []).slice(0, TRIM_MOST)
  .map(t => trim(t, may.colours, may.auras)).filter(Boolean);

async function read(request, env, uuid, wantShield) {
  if (wantShield) {
    const png = await env.PROFILES.get('s:' + uuid, 'arrayBuffer');
    return png ? new Response(png, { headers: { 'content-type': 'image/png', 'cache-control': 'public, max-age=60' } })
      : text('not found', 404);
  }
  const stored = await env.PROFILES.get('p:' + uuid);
  const may = await grants(env, uuid);
  if (!stored && !may.colours && !may.auras) return text('not found', 404);
  const profile = stored ? JSON.parse(stored) : { fx: [] };
  // a custom trim is only ever served as far as it is granted; the player learns of the grants from the same answer
  if (may.colours) profile.granted = true;
  if (may.auras) profile.aura = true;
  const trims = allowed(profile.trim, may);
  if (trims.length) profile.trim = trims;
  else delete profile.trim;
  return new Response(JSON.stringify(profile), { headers: { 'content-type': 'application/json', 'cache-control': 'public, max-age=120', 'access-control-allow-origin': '*' } });
}

function sameKey(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

const CORS = {
  'access-control-allow-origin': '*',
  'access-control-allow-methods': 'GET, PUT, DELETE, OPTIONS',
  'access-control-allow-headers': 'authorization',
  'access-control-max-age': '86400',
};

/**
 * The admin's own routes (the admin page uses them). Off unless ADMIN_KEY is set; every one needs it as a bearer key.
 *   GET /v1/admin/check                          200 when the key is right
 *   GET|PUT|DELETE /v1/admin/grants[/<uuid>]     who may colour their armor trim (taking it back removes their colours)
 *   GET|PUT|DELETE /v1/admin/auras[/<uuid>]      who may wear a glowing aura on it (likewise)
 *   GET|PUT|DELETE /v1/admin/bans[/<uuid>]       who may not publish (banning removes what they shared)
 *   GET|DELETE /v1/admin/players[/<uuid>]        who shares something; delete removes what a player shares
 */
async function admin(request, env, path) {
  const route = path.match(/^\/v1\/admin\/(check|grants|auras|bans|players)(?:\/([0-9a-f]{32}))?$/);
  if (!route || !env.ADMIN_KEY) return null;
  const reply = (body, status = 200) => new Response(body, { status, headers: CORS });
  if (request.method === 'OPTIONS') return reply(null, 204);
  const sent = (request.headers.get('authorization') || '').replace(/^Bearer /, '');
  if (!sameKey(sent, String(env.ADMIN_KEY))) return reply('not allowed', 401);
  const [, kind, uuid] = route;
  if (kind === 'check') return reply('ok');
  const prefix = { grants: 'g:', auras: 'a:', bans: 'b:', players: 'p:' }[kind];
  if (!uuid) {
    if (request.method !== 'GET') return reply('not found', 404);
    const names = await env.PROFILES.list({ prefix });
    return reply(names.keys.map(k => k.name.slice(2)).join('\n'));
  }
  const dropProfile = async () => {
    await env.PROFILES.delete('p:' + uuid);
    await env.PROFILES.delete('s:' + uuid);
  };
  if (request.method === 'PUT' && kind === 'grants') {
    await env.PROFILES.put('g:' + uuid, 'trim');
    return reply('granted');
  }
  if (request.method === 'PUT' && kind === 'auras') {
    await env.PROFILES.put('a:' + uuid, '1');
    return reply('granted');
  }
  if (request.method === 'PUT' && kind === 'bans') {
    await env.PROFILES.put('b:' + uuid, '1');
    await dropProfile();
    return reply('banned');
  }
  if (request.method === 'DELETE' && (kind === 'grants' || kind === 'auras')) {
    await env.PROFILES.delete(prefix + uuid);
    const stored = await env.PROFILES.get('p:' + uuid);
    if (stored) {
      const profile = JSON.parse(stored);
      if (profile.trim) {
        // the other grant's part of each trim stays
        const left = allowed(profile.trim, await grants(env, uuid));
        if (left.length) profile.trim = left;
        else delete profile.trim;
        if (!profile.fx.length && !profile.glint && !profile.shield && !profile.trim) await env.PROFILES.delete('p:' + uuid);
        else await env.PROFILES.put('p:' + uuid, JSON.stringify(profile));
      }
    }
    return reply('taken back');
  }
  if (request.method === 'DELETE' && kind === 'bans') {
    await env.PROFILES.delete('b:' + uuid);
    return reply('unbanned');
  }
  if (request.method === 'DELETE' && kind === 'players') {
    await dropProfile();
    return reply('removed');
  }
  return reply('not found', 404);
}

// Mojang's keys that sign players' chat certificates (https://api.minecraftservices.com/publickeys, playerCertificateKeys)
const MOJANG_KEYS = [
  "MIICIjANBgkqhkiG9w0BAQEFAAOCAg8AMIICCgKCAgEAylB4B6m5lz7jwrcFz6Fd/fnfUhcvlxsTSn5kIK/2aGG1C3kMy4VjhwlxF6BFUSnfxhNswPjh3ZitkBxEAFY25uzkJFRwHwVA9mdwjashXILtR6OqdLXXFVyUPIURLOSWqGNBtb08EN5fMnG8iFLgEJIBMxs9BvF3s3/FhuHyPKiVTZmXY0WY4ZyYqvoKR+XjaTRPPvBsDa4WI2u1zxXMeHlodT3lnCzVvyOYBLXL6CJgByuOxccJ8hnXfF9yY4F0aeL080Jz/3+EBNG8RO4ByhtBf4Ny8NQ6stWsjfeUIvH7bU/4zCYcYOq4WrInXHqS8qruDmIl7P5XXGcabuzQstPf/h2CRAUpP/PlHXcMlvewjmGU6MfDK+lifScNYwjPxRo4nKTGFZf/0aqHCh/EAsQyLKrOIYRE0lDG3bzBh8ogIMLAugsAfBb6M3mqCqKaTMAf/VAjh5FFJnjS+7bE+bZEV0qwax1CEoPPJL1fIQjOS8zj086gjpGRCtSy9+bTPTfTR/SJ+VUB5G2IeCItkNHpJX2ygojFZ9n5Fnj7R9ZnOM+L8nyIjPu3aePvtcrXlyLhH/hvOfIOjPxOlqW+O5QwSFP4OEcyLAUgDdUgyW36Z5mB285uKW/ighzZsOTevVUG2QwDItObIV6i8RCxFbN2oDHyPaO5j1tTaBNyVt8CAwEAAQ==",
  "MIICIjANBgkqhkiG9w0BAQEFAAOCAg8AMIICCgKCAgEAt4t9NPuu7cktclnaH7eZj0omkLcJHeLz5MKsyJEntHZ0INtuBjSSul3Pp3pBeJN8k3ADdcdBLUN90bcAi7WsQqTx3Ft363q3W7TbM8j2iTEdp/0uVspoRt/DP1tkaWFs/w2WwUv9jbVoBUzfUc4pSTIxRwdjmqjZQfvjwKNDbOx3IhP2H0WXodbISejPi1wBZqNW4m1rnZAXp/EpUguxA8mobCa4vUCBkyFDyXdl69/wUSJHyCPmgcMJ364OlAhIqtwVPShBZObvrK/f0BYk6ShJD3N7TFDatSYsIIdcTKRknaIm91s+EsMrdB9U4Yw+ZJ/pyCB4S3vk8zfDCnb0DWIxYH3/EMzaxl77djmTmMzi/JDITup5z3jfWtRZmrAhU2/+W5IO5hEpo3/bCS9PXIY5xb41Lmp2ZO8dXKtyD66Chchy0W129n8vPl2GIruOdrxsjZAHnneyAb9jm0uaGaphwnEnuecX/qgHY6ZMtayvLLsPst8PO6R1vufMy8WqjK+j7LnC1krL7CPDg0NEhyQTmw5l+NCNjSlvB1juM9V4PARg0bYCOkGXm7ydRCjSSH8CJXZpwnd5cBB5WKAX3KPzutRgMi/LFwNSMZzFuUyXaYOZPpD259yqph1LmGqegEdDriACVU+dVEONFMm8eIuBofe7ljmsAFKW9BINwK0CAwEAAQ=="
];

const bytes = (b64) => Uint8Array.from(atob(b64), c => c.charCodeAt(0));
const FIVE_MINUTES = 5 * 60 * 1000;

/**
 * Who sent a publish request: {uuid, profile} or {error}. The body carries the account id, a certificate (the public
 * key, when it expires and Mojang's signature of both with the id) and the request signed with the private key. The
 * certificate proves the key belongs to that account; the signature proves the sender holds the key.
 */
async function verify(body, env) {
  const { id, time, cert, profile: text, signature } = body || {};
  const uuid = typeof id === 'string' ? id.replaceAll('-', '').toLowerCase() : '';
  if (!/^[0-9a-f]{32}$/.test(uuid) || !Number.isSafeInteger(time) || typeof text !== 'string' || !cert
      || !Number.isSafeInteger(cert.expires) || typeof cert.key !== 'string' || typeof cert.sig !== 'string'
      || typeof signature !== 'string') {
    return { error: 'bad request' };
  }
  const now = Date.now();
  if (Math.abs(now - time) > FIVE_MINUTES) return { error: 'the request is too old or the clock is wrong' };
  if (cert.expires < now) return { error: 'the chat key has expired: restart the game to get a new one' };
  let profile;
  try {
    profile = JSON.parse(text);
    if (!profile || typeof profile !== 'object') throw new Error();
  } catch {
    return { error: 'bad request' };
  }
  try {
    const key = bytes(cert.key);
    // what Mojang signed: the uuid as two big-endian longs, the expiry in milliseconds, then the key
    const payload = new Uint8Array(24 + key.length);
    const view = new DataView(payload.buffer);
    view.setBigUint64(0, BigInt('0x' + uuid.slice(0, 16)));
    view.setBigUint64(8, BigInt('0x' + uuid.slice(16)));
    view.setBigUint64(16, BigInt(cert.expires));
    payload.set(key, 24);
    let signed = false;
    for (const mojang of JSON.parse(env.CERT_KEYS || 'null') || MOJANG_KEYS) {
      const trusted = await crypto.subtle.importKey('spki', bytes(mojang),
        { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-1' }, false, ['verify']);
      if (await crypto.subtle.verify('RSASSA-PKCS1-v1_5', trusted, bytes(cert.sig), payload)) {
        signed = true;
        break;
      }
    }
    if (!signed) return { error: 'Mojang did not sign this chat key for that account' };
    const theirs = await crypto.subtle.importKey('spki', key, { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false,
      ['verify']);
    const message = new TextEncoder().encode(['pioneers-sync-v1', uuid, time, text].join('\n'));
    if (!await crypto.subtle.verify('RSASSA-PKCS1-v1_5', theirs, bytes(signature), message)) {
      return { error: 'the request was not signed with the chat key of that account' };
    }
  } catch {
    return { error: 'the chat key or a signature could not be read' };
  }
  return { uuid, profile };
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
  const checked = await verify(body, env);
  if (checked.error) return text(checked.error, checked.error === 'bad request' ? 400 : 401);
  const { uuid, profile } = checked;
  const banned = String(env.BANNED || '').toLowerCase().replaceAll('-', '').split(',').map(s => s.trim());
  if (banned.includes(uuid) || await env.PROFILES.get('b:' + uuid)) return text('this account may not publish', 403);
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
  const colours = allowed(profile.trim, await grants(env, uuid));
  if (!effects.length && !picture && !shimmer && !colours.length) {
    await env.PROFILES.delete('p:' + uuid);
    return text('removed', 200);
  }
  const saved = { fx: effects };
  if (shimmer) saved.glint = shimmer;
  if (colours.length) saved.trim = colours;
  if (picture) saved.shield = { id: await sha256(picture.png), delays: picture.delays };
  await env.PROFILES.put('p:' + uuid, JSON.stringify(saved));
  return text('published', 200);
}

/** The whole service; ask is fetch, replaced in tests. */
export async function handle(request, env, ask = fetch) {
  const path = new URL(request.url).pathname;
  const admins = await admin(request, env, path);
  if (admins) return admins;
  const player = path.match(/^\/v1\/players\/([0-9a-f]{32})(\/shield)?$/);
  if (request.method === 'GET' && player) return read(request, env, player[1], !!player[2]);
  if (request.method === 'POST' && path === '/v1/publish') return publish(request, env, ask);
  return text('not found', 404);
}

export default { fetch: (request, env) => handle(request, env) };
