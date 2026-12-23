# Pioneers for Minecraft beta 1.7.3

A one-off backport of the Pioneers client, renderer and Figura-style avatars to beta 1.7.3 (Babric). It is frozen:
it does not follow the releases of the modern mods.

- Real accounts and skins: started from the official Minecraft Launcher it uses the signed-in session; skins (64x64,
  outer layers, slim arms) and capes are fetched from Mojang.
- Client: HUD, crosshair, keybinds, chat macros, particles, sound muffler, hit range circle, menu (beta's pause menu or
  the mod's key).
- Renderer: coloured and dynamic lighting, sun and moon shadows, water, post effects, FSR upscaling, scene editor.
- Avatars: folders in `figura/avatars/<name>/` (avatar.json, .bbmodel models, Lua scripts), chosen on the menu's Avatar
  page, seen by you only.

## Avatars: what works

Cubes and meshes, textures embedded in the .bbmodel, `_e` glow textures, animations (rotation, position, scale;
linear, step, smooth), groups named Head, Body, LeftArm, RightArm, LeftLeg, RightLeg following the player, and the
common script parts: `events` (entity_init, tick, world_tick, render, post_render), `models`, `animations`,
`vanilla_model`, `player`, `world`, `client`, `keybinds`, `particles`, `sounds`, `vec`/`vectors`, the `math` extras,
`require`, `host:setActionbar`.

Not there: action wheel, nameplates, pings between players, custom textures from scripts, HUD/world/skull parts,
bezier keyframes and keyframe formulae. Calling one of the missing APIs does nothing and is noted once in the log.

Scripts have no access to files, processes or Java, and one that runs too long is stopped.

## Build and test

Java 21: `./gradlew build` (jar in build/libs). `./gradlew runClient -Pautotest=autotest/<script>.txt` runs a scripted
session with screenshots in run/screenshots. The avatar scripts expect the copies named at their top.
