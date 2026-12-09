# Pioneers MC mods

Mods that the [Pioneers MC](https://github.com/NetheriteNinja10/Pioneers-MC) launcher installs as its "Pioneers client".

- `renderer/` - **Pioneers renderer** 0.7, Fabric 1.21.1 (Sodium optional): coloured light, soft shadows incl. entity model shadows, sky, fog, water, ambient occlusion, armor trim glow, master on/off switch, quality presets, Video Settings tabs. Build with JDK 25 (`cd renderer; ./gradlew build`).
- `renderer-neoforge/` - the same mod for NeoForge 1.21.1 (shares `renderer/`'s sources). `renderer-forge1201/` - Forge 1.20.1, vanilla renderer. `renderer-1.21.11/` - Fabric 1.21.11. 26.x is not ported. See `renderer/README.md`.
- `utility/`, `utility-1.21.11/`, `utility-26.3/`, `utility-26.4/` - **Pioneers utility**, Fabric: in-game menu, HUDs, crosshair, hit reach indicator, mace and spear effects, custom shield image, shulker box preview, item borders and tooltips, enchant glint colours, main menu layout, optimizers (off by default) and more. See `utility/README.md`.
- `luxvoxy-legacy/` - older NeoForge 1.21.1 coloured-lighting mod that targeted Luxium. Kept for reference only; not used by the launcher.

Jars are published as releases in this repo (`renderer-<version>`, `utility-<version>`), and the launcher pins each by URL and SHA-1
in the launcher's `src/client_pins.rs`.

License: GPL-3.0 (see `LICENSE`). Luxium is a separate third-party mod and is not included.
