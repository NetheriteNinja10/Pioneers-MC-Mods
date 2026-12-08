# Pioneers Utility

The non-rendering half of the Pioneers client. Client-side only, Fabric, GPL-3.0.

| Folder | Minecraft | Java |
|---|---|---|
| `utility/` (also holds the shared `core/`) | 1.21.1 | 21 |
| `utility-1.21.11/` | 1.21.11 | 21 |
| `utility-26.3/` | 26.3 | 25 |

Needs Fabric API. Open the menu with the **Pioneers Utility** button on the in-world pause screen.
Settings are in `config/pioneers_utility/config.json`. NeoForge and Forge are not ported yet.

## Build and test

In any of the three folders, with `JAVA_HOME` unset so Gradle runs on Java 25:

    ./gradlew build
    ./gradlew runClient -Pautotest=autotest/<script>.txt

The jar lands in `build/libs/`. `-Pnosodium` drops Sodium from the dev client, `-Prenderer=<jar>` adds the renderer
(1.21.1 and 1.21.11). `core/` is plain Java that draws through `Canvas` and asks questions through `Game`;
each folder's `src/` is the per-version adapter.

## Status

"Seen" = checked in a dev client (screenshot or log) on all three versions unless noted.

| # | Feature | State | Not verified |
|---|---|---|---|
| 1 | Pause-menu button and settings menu | Seen | Clicking and typing by hand |
| 2 | Hit reach indicator | Seen: 2.99 for a hit with 0.01 to spare; spear jab on 1.21.11 and 26.3 | |
| 3 | Shield height, fire height, item size | Settings and screens work; effect seen on 1.21.1 | Third-person and dropped sizes |
| 4 | Drag HUD editor | Screen renders | Dragging, scroll-scaling, reset by hand |
| 5 | InventoryHUD+ features (inventory, armour, potion HUDs) | Seen | |
| 6 | Crosshair, cooldown and interact indicators | Seen (1.21.1) | Every shape and style combination |
| 7 | Consumable optimizer (off) | Runs | Its effect needs real latency |
| 8 | Shield bug fix | Implemented | Needs a second player |
| 9 | Shield banner fix | Seen | Appearance on an enchanted shield |
| 10 | Mace and spear velocity and hit effects, impact frames (off) | Seen | |
| 11 | Self / others / everyone per effect | Self seen | Effects on other players |
| 12 | Crossbow optimizer (off) | Prediction fires in single player | Benefit and rollback need latency |
| 13 | Custom shield image (PNG, JPG, GIF) with crop tool | PNG seen on the shield; crop screen on 1.21.1 | GIF timing, cropping by hand |
| 14 | Tick input visualizer | Seen | Fine timing against real hardware input |
| 15 | Raw input buffer (off, Windows) | Registers and releases | Real mouse motion and buttons |
| 16 | Totem pop chams (depth-tested) | Seen on self; hidden by a wall on 1.21.1 | Other players |
| 17 | No pearl interpolation (off) | Implemented | Needs a second player |
| 18 | Crystal optimizer (off) | Prediction fires in single player | Benefit and rollback need latency |
| 19 | Sound and texture replacement | Texture seen (1.21.1) | `.ogg` replacement |
| 20 | Golden apple and armour warnings | Message seen | Warning sound |
| 21 | Healing warning (low health, optionally few healing potions) | Messages seen | |
| 22 | Custom vanilla-particle effects for movement and hits | Both triggers and the editor seen | Effects on other players |
| 23 | A text box beside every slider (hex for colours) | Number entry seen | Hex and item-size entry |

Sodium: loaded in the test runs on all three. Pioneers renderer 0.4.0 with Sodium on 1.21.1: the `hud`, `view`, `fx`
and `banner` scripts ran with no crash or mixin error, and the screenshots showed nothing broken (fire height and
crosshair also compared with the renderer absent). The renderer was not tried with 1.21.11 or 26.3.
The jars have not been run from a launcher instance.

## What the loosely named features do here

None of them automates anything, and the only packets the mod adds are those of the server opt-out below. The
optimizers are off by default and the menu says some servers disallow them.

- **Consumable optimizer**: the eating animation and munching stop when your eat time is up instead of waiting for the
  server, and a stale "still using" echo is ignored. Hunger and inventory still come from the server.
  (On 26.3 vanilla already stops the pose itself.)
- **Crossbow optimizer**: on firing, the crossbow is emptied on the client at once so reloading can start without
  waiting a round trip; it is restored if the server never replaces the stack. With use held, your next use packet is
  therefore sent without that wait.
- **Crystal optimizer**: an end crystal you attack is removed on the client straight away (after the normal attack
  packet, with a weakness check) and restored if the server does not confirm. A server can switch it off (below).
- **Shield bug fix**: MC-238293 (another player's use flag arrives before the item, so their shield stays lowered),
  MC-105068 (shield sounds, 1.21.1 only; later versions play them server-side) and an optional display of the 5-tick
  raise delay.
- **Shield banner fix**: MC-86135, shield patterns drawn from the 20x40 banner textures instead of the 10x20 shield
  ones. On an enchanted shield the glint does not show over the banner area.
- **No pearl interpolation**: another player's teleport that lands next to a recently seen pearl is drawn at the
  destination at once. Only the drawn model moves.

## Particle effects

*Velocity FX* and *Hit FX* each have **Particle effects...**: any number of effects, each with its own vanilla particle
(including dust in any colour), shape (sphere, ball, ring, disc, column, spiral, cone, trail, box, point), motion,
count, size, repeats, speed threshold and who it shows for. **Try it** plays the chosen effect in front of you.
They are drawn only for you and change nothing on the server.

## Server opt-out

A server can switch the crystal optimizer off with the channel of Marlow's Crystal Optimizer
([protocol](https://github.com/Bram1903/MarlowsCrystalOptimizer/blob/HEAD/PROTOCOL.md)): it sends an empty
`marlowcrystal:opt_out`, the client answers with an empty `marlowcrystal:opt_out_ack`, and the optimizer stays off
until you disconnect. The menu says so. To receive it, the client announces the channel when it joins. Their version
and challenge messages are not sent, so a server that detects the mod through those will not see it. If Marlow's mod
is installed, ours stays off and leaves the channel to it.

Tested with `autotest/optout.txt` on all three versions: the integrated server sends the message over the real
channel, the acknowledgement arrives, the next crystal hit is not predicted, the menu shows it, and a new connection
clears it. Not tested: a third-party server or proxy, and running next to Marlow's mod.

## Custom files

- Shield images: `config/pioneers_utility/banners/`
- Replacements: `config/pioneers_utility/replace/` (`.png` and `.ogg`, matched by the end of the vanilla asset path),
  built into `resourcepacks/PioneersReplacements`

## Credits and licences

- `RawInput.java` is adapted from Walksy's [RawInputBuffer](https://github.com/Walksy/RawInputBuffer) (MIT).
- Written independently after the behaviour of Walksy's VisualInputs, TotemPopChams, NoPearlInterpolation,
  Shield Fixes and Consumable Optimizer (MIT), and Marlow's Crystal Optimizer.
- The RawInputBuffer licence notice ships in every jar as `THIRD_PARTY_NOTICES`.
- InventoryHUD+ and Shield Banner Fix are All Rights Reserved: behaviour reference only, no code or assets used.
