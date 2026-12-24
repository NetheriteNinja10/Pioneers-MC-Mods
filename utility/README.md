# Pioneers Utility

The non-rendering half of the Pioneers client. Client-side only, Fabric, GPL-3.0.

| Folder | Minecraft | Java |
|---|---|---|
| `utility/` (also holds the shared `core/`) | 1.21.1 | 21 |
| `utility-1.21.11/` | 1.21.11 | 21 |
| `utility-26.3/` | 26.3 | 25 |
| `utility-26.4/` | 26.4 | 25 |

Needs Fabric API. Open the menu with the **Pioneers Utility** button on the in-world pause screen.
Settings are in `config/pioneers_utility/config.json`. NeoForge and Forge are not ported yet.

## Build and test

In any of the four folders, with `JAVA_HOME` unset so Gradle runs on Java 25:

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
| 11 | Effects are shown on yourself only (others see what they share) | Self seen | Effects on other players |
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
| 24 | Custom trim colours per item group, one colour or a separate one for each of the pattern's 8 shades, granted by the admin through the sync server (`g:<uuid>`), shared with other players | Seen on 1.21.1, 1.21.11, 26.3 and 26.4 (`autotest/trim.txt` with a local sync server) | Another player's shared colours in game |
| 25 | Glowing aura around trims (colour, strength, size), its own grant (`a:<uuid>`), shared with other players. The emissive trims of Pioneers renderer need no grant | Seen on 1.21.1, 1.21.11, 26.3 and 26.4; with the renderer on 1.21.1 and 1.21.11 | Another player's aura in game |
| 23 | A text box beside every slider (hex for colours) | Number entry seen | Hex and item-size entry |

Sodium: loaded in the test runs on all three. Pioneers renderer 0.4.0 with Sodium on 1.21.1: the `hud`, `view`, `fx`
and `banner` scripts ran with no crash or mixin error, and the screenshots showed nothing broken (fire height and
crosshair also compared with the renderer absent). The renderer was not tried with 1.21.11 or 26.3.
The jars have not been run from a launcher instance.

0.3.0 (`autotest/new.txt`): seen in game on all three versions are the HUD pictures (GIF animating), PNG and thin
crosshair, armour warning with item and name, main-menu button with a picture background and the totem animation toggle.
On 1.21.1 only: the scale box and a preset round trip (`editor.txt`), GIF and panorama backgrounds (`background.txt`).
Not verified: muffled sounds by ear or by area, dropping files onto the screens, sync between two real players.

## What the loosely named features do here

None of them automates anything, and the only packets the mod adds are those of the server opt-out below and, on
1.21.11, of FarView's far terrain. The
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

## Added in 0.3.0

- **HUD editor**: every element, each warning on its own, drags separately; scroll resizes, **middle click** opens a box
  to type the scale. The armour warning can show the worn item, its name, both or neither.
- **Numbers** typed beside a slider may go past its end (never below a minimum above zero).
- **Crosshair**: thickness down to a quarter of a GUI pixel, or your own PNG.
- **HUD pictures**: PNG, JPG and GIF files placed and sized like any other element.
- **Menu background**: a picture, GIF or six-face panorama (`panorama_0.png` to `panorama_5.png`) behind the main menu
  and the screens outside a world. **Pioneers Utility** also opens from the main menu.
- **Sound muffler**: turn any sound down or off, everywhere or only within an area (the idea of
  [Extreme Sound Muffler](https://github.com/LeoBeliik/ExtremeSoundMuffler); none of its code).
- **Presets**: built-in ones, your own saved as `.zip` with their pictures, shared by dropping the file on the screen.
  They never change player sync, raw input or the optimizers.
- **Totem animation** can be switched off (the spinning totem and your own burst of particles).
- The hit/velocity particle list shows each particle.
- **Player sync** (off by default): share your effects and shield image and see others', through a server you run
  yourself, see [`../sync-server/`](../sync-server/README.md). Publishing needs a signed-in account.
- Reach display now starts off. Totem chams spread farther when dispersal is on (it still starts off). Settings saved by
  0.2.0 are moved over once.

## Chat macros

The "Chat macros" page binds chat messages and commands (starting with `/`) to keys, or to the middle and side mouse
buttons. A key sends once per press and only in play, never with a screen or chat open; several macros on one key all
send, in order. The On/Off button beside a macro switches just that one off, keeping its text and key. A key the game also uses still does its own job too (the editor says which). Macros are left out of saved
presets and a loaded preset cannot change them.

## Added in 0.10.0 (1.21.11 only)

- **Far terrain from FarView servers**: with [Voxy](https://modrinth.com/mod/voxy) installed and on (tested with
  0.2.16-beta) and FarView 1.1.0 or newer on the server, the server sends land beyond the render distance and it is
  handed to Voxy, as far as Voxy is set to draw. It does nothing without both. Code: `utility-1.21.11/.../mc/far/`.

## Added in 0.6.0

- **Key bindings** (Options, Controls, "Pioneers Utility"; none is bound to start with): the whole Utility HUD on or off, particle cosmetics, velocity
  effects, hit effects, hit range circle, rear view mirror, voice visualizer and its settings, and the component editor.
- **Armour HUD**: "Durability bar as well" keeps the bar under each piece while the number or percentage is shown.
- **Potion timer warning** (Warnings): names an effect that is about to run out, a chosen number of seconds ahead, for all
  effects or the ones you list; beacon and conduit effects can be left out.
- **Ping numbers** (View & items): milliseconds in the player list instead of the bars.
- **Hit range circle**: your reach drawn on the ground around you, and optionally a second circle for a held spear's
  longer reach. It changes colour while you aim at something close enough to hit.
- **Rear view mirror**: a small live view behind you, placed in the HUD editor; the key toggles it or shows it while held.
  It draws the world a second time, so it costs frames; "Pictures per second" limits how often.
- **Voice visualizer** (needs Simple Voice Chat): who is speaking, with face, name and a line that follows the sound of their voice (or a level display). It follows the
  behaviour and settings of [voice-chat-vizualizer](https://github.com/Maciej-Borkowski/voice-chat-vizualizer) (MIT,
  (c) Maciej Borkowski), written again for this mod. Its "only in game" setting is left out: this HUD only ever draws in
  a world.
- **Component editor** (its key, or "Edit held item's components..." in the menu): every component of the held item, with
  Tab completion for names and values, a check as you type, formatting, and a text writer for names and lore. Mods'
  components are listed with the rest. Applying needs creative mode; elsewhere "Copy /give" copies the command.
- **Border and tooltip rules are one list.** The higher rule wins and the arrows move rules up and down; a rule can give a
  tooltip, a border or both. Name rules can also search the lore, and a rule can ask for a name within an item group.
  Older settings are moved over, tooltip rules first.

## Added in 0.5.0

- **Item groups**: name a set of items once and give it a border, a tooltip style and a size in one go. Menu, Item groups:
  add items by searching (add or remove everything shown, the item in your hand, or everything you carry), then use the
  group's Border, Tooltip and Size buttons. Borders and Tooltips also take a group as a rule ("Add a group of items..."),
  and Item sizes takes one too. A group can hold up to 2000 items, and there can be 64 groups.
- **More tooltip looks** (Item tooltips): seven new backgrounds (glass, stripes, grid, checker, bricks, waves, lava), six
  new borders (rounded, bevel, dashed, neon, brackets, stitch) and eight new effects (snow, rain, fireflies, lightning,
  aurora, scanlines, pulse, bubbles) next to the ones from 0.4.0. Checked on 1.21.1, 1.21.11, 26.3 and 26.4.

## Changed in 0.4.1

- Velocity effects, mace and spear hit effects and totem chams now start off. Settings saved by an older version are
  switched off once; turn them on again in the menu.

## Added in 0.4.0

- **Shulker preview** (on by default): the box under the mouse shows its contents instead of its tooltip, either slot by
  slot or as a total of each item, optionally as stacks plus the rest.
- **Main menu** (off by default): flat or vanilla buttons, a logo picture or text, buttons dragged, resized or hidden,
  and up to 12 buttons that join a server straight away, with its player count.
- **Panorama**: "Take a panorama where I stand" on the Menu background page, with the facing, size, spin, tilt and
  starting angle to choose.
- Ctrl+V pastes into the menu's text boxes. The HUD editor no longer smears when opened from the main menu.
- **Item borders** (off by default): a border on items in inventories, chests and the hotbar, in the colour of the item's
  name unless you pick another. Shape, thickness, fill, animation and colours are all settings.
- **Item tooltips** (off by default): own background, border, name effect, item picture, particles and an extra line.
  A background can be your own picture: put it in `config/pioneers_utility/tooltips/`. The dragon egg comes with a
  rule of its own, which you can change or remove.
- Both have a global style plus rules for one item, part of a name, or a name colour (rarity).
- **Enchant glint** (off by default): one colour, two, or a rainbow, on your items and armour. With player sync on,
  others who use it see your colours and you see theirs; dropped items and mobs keep the vanilla glint. The sync
  server has to be redeployed from this version for that.
- Minecraft 26.4. On 26.x, typing and the Enter, Escape, Backspace and arrow keys now reach the menu.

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
- HUD pictures, crosshairs, menu backgrounds, presets: `images/`, `crosshairs/`, `backgrounds/`, `presets/` beside it
- Replacements: `config/pioneers_utility/replace/` (`.png` and `.ogg`, matched by the end of the vanilla asset path),
  built into `resourcepacks/PioneersReplacements`

## Credits and licences

- `RawInput.java` is adapted from Walksy's [RawInputBuffer](https://github.com/Walksy/RawInputBuffer) (MIT).
- Written independently after the behaviour of Walksy's VisualInputs, TotemPopChams, NoPearlInterpolation,
  Shield Fixes and Consumable Optimizer (MIT), and Marlow's Crystal Optimizer.
- The RawInputBuffer licence notice ships in every jar as `THIRD_PARTY_NOTICES`.
- InventoryHUD+ and Shield Banner Fix are All Rights Reserved: behaviour reference only, no code or assets used.
