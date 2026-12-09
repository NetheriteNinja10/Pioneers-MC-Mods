# Pioneers cosmetics sync

Lets players see each other's hit and velocity effects, custom shield images and enchant glint colours. A Cloudflare Worker with one KV
namespace; the free plan is enough for a small community. `src/worker.js` is the whole service, `node --test` its tests.

Why not GitHub: writing to a repository needs a token, and a token shipped inside a mod is a token anyone can take.

## How it works

- Nothing is uploaded until a player presses **Publish my cosmetics** (Pioneers Utility > Player sync). Sync is off by
  default and there is no default server: players type the address in.
- To publish, the game proves the account the same way it does when joining a server. Mojang tells the Worker which
  account it was; the session token goes only to Mojang. Looking at others needs no account at all: offline players, and players whose publish was refused, still see
  everyone else's cosmetics (a failed lookup is retried after 30 seconds, then less often, never after ten minutes).
  Offline accounts cannot publish. The game also sends the account's id, so that an out-of-date name (a switcher such
  as Essential, a renamed account) is looked up again before Mojang is asked a second time; the answer Mojang gives
  still decides which account it is.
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

The tests stand in for Mojang and KV. The service has not been deployed or called with a real account.

## Updating

If you deployed the Worker before enchant glint colours existed, deploy it again (`npx wrangler deploy`); the old one
drops the colours.

Deploy it again too for the account-id check above; a Worker without it refuses an account whose name the game
got wrong. A refusal now says what Mojang answered, and the game logs it (`pioneers_utility: sync publish`).
