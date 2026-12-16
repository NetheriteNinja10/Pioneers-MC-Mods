# Pioneers cosmetics sync

Lets players see each other's hit and velocity effects, custom shield images and enchant glint colours. A Cloudflare Worker with one KV
namespace; the free plan is enough for a small community. `src/worker.js` is the whole service, `node --test` its tests.

Why not GitHub: writing to a repository needs a token, and a token shipped inside a mod is a token anyone can take.

## How it works

- Nothing is uploaded until a player presses **Publish my cosmetics** (Pioneers Utility > Player sync). Sync is off by
  default and there is no default server: players type the address in.
- To publish, the game signs the request with the chat key pair it already holds for the account. Mojang has signed
  the public half together with the account's uuid, so the Worker can check both signatures offline against Mojang's
  published keys (`MOJANG_KEYS` in `src/worker.js`; they are listed at https://api.minecraftservices.com/publickeys,
  `playerCertificateKeys`). Mojang's session server is never asked: it refuses requests from Cloudflare. No token or
  password reaches the Worker, only a public key and a signature. A request is good for five minutes. Accounts with no
  chat key (offline, or chat restricted) cannot publish.
- Looking at others needs no account at all: offline players, and players whose publish was refused, still see
  everyone else's cosmetics (a failed lookup is retried after 30 seconds, then less often, never after ten minutes).
- Limits, enforced by the Worker and again by every mod that receives them: 8 effects, 60 particles and 4 repeats each,
  no screen-filling particles, one 64x128 shield image of up to 32 frames and 256 KB, one glint look (one or two colours
  or a rainbow, brightness 0.2 to 1.5).
- Each viewer can cap what others play on their screen (particles a second from one player and from everyone, effects
  per player), turn effects, shields or glint colours off, or hide particular players.

## Deploy (about five minutes)

1. Make a free Cloudflare account and install Node.js.
2. In this folder: `npx wrangler login`
3. `npx wrangler kv namespace create PROFILES`, then put the printed id in `wrangler.toml`.
4. `npx wrangler deploy`. It prints the address, like `https://pioneers-sync.<you>.workers.dev`.
5. In game: Pioneers Utility > Player sync > turn it on, enter that address, Publish.

To stop an account publishing, add its uuid to `BANNED` in `wrangler.toml` and deploy again. To remove what it shared:
`npx wrangler kv key delete --binding PROFILES --remote p:<uuid>` (and `s:<uuid>`).

## Free plan limits (December 2026)

100,000 requests, 100,000 reads and 1,000 writes a day, 1 GB stored. A publish uses three writes, so about 300 publishes
a day. The mod looks each player up at most once every 10 minutes. Past a limit, requests fail until 00:00 UTC.

## Not yet tried

The tests stand in for Mojang (a key pair of their own signs the certificates) and KV. A Java-signed request was
checked against the Worker, but the service has not been called with a real account's certificate yet.

## Updating

If you deployed the Worker before enchant glint colours existed, deploy it again (`npx wrangler deploy`); the old one
drops the colours.

Deploy it again for the chat-key check above: an older Worker asks Mojang's session server, which refuses Cloudflare, so
nothing can be published. A refusal says why, and the game logs it (`pioneers_utility: sync publish`).

## Custom trim colours (granted by the admin)

A player can colour the armor trim of their item groups (item groups menu, Trim button) only if the admin has granted
the account that. The grant lives in the KV namespace as `g:<uuid>`; a trim colour published by an account without one is
dropped, and the server only shows one for an account that has it. The grant covers one colour or one colour for each of
the 8 shades of a trim picture. The glowing aura around trims is a second grant of its own, `a:<uuid>`, given on the
admin page's "Trim aura" tab (or `PUT /v1/admin/auras/<uuid>`); neither includes the other. Set an admin key once (any long random string):

    npx wrangler secret put ADMIN_KEY

then, with the player's uuid (32 hex digits, no dashes):

    curl -X PUT    -H "Authorization: Bearer <key>" https://<worker>/v1/admin/grants/<uuid>   # grant
    curl -X DELETE -H "Authorization: Bearer <key>" https://<worker>/v1/admin/grants/<uuid>   # take back (also removes their colours)
    curl           -H "Authorization: Bearer <key>" https://<worker>/v1/admin/grants          # who has it

Without `ADMIN_KEY` the admin routes do not exist. The player's game learns of the grant the next time it looks itself up
(within ten minutes, or on rejoining); their colours reach others when they publish.

## Admin page

`admin.html` is a standalone page (no install, no internet needed but for the optional name lookup): open it in a
browser, enter the Worker's address and the `ADMIN_KEY`, and add or remove custom trim colour grants and bans, and look at
or remove what a player shares. It can look names up (`Notch` or a uuid) through playerdb.co. Extra admin routes it uses:
`GET /v1/admin/check`, `/v1/admin/bans[/<uuid>]` (PUT bans and removes what the account shared, DELETE unbans) and
`/v1/admin/players[/<uuid>]` (GET lists, DELETE removes). The Worker must be redeployed for them.
