# Pioneers MC mods

Mods that the [Pioneers MC](https://github.com/NetheriteNinja10/Pioneers-MC) launcher installs as its "Pioneers client".

- `renderer/` - **Pioneers renderer**, Fabric 1.21.1 (Sodium optional): coloured light, shadows, sky, fog, water, armor trim glow, quality presets, Video Settings tabs. Build with JDK 25 (`cd renderer; ./gradlew build`).
- `renderer-neoforge/` - the same mod for NeoForge 1.21.1 (shares `renderer/`'s sources). `renderer-forge1201/` - Forge 1.20.1, vanilla renderer. 1.21.11 and 26.3 are not ported yet. See `renderer/README.md`.
- `luxvoxy-legacy/` - older NeoForge 1.21.1 coloured-lighting mod that targeted Luxium. Kept for reference only; not used by the launcher.

Jars are published as releases in this repo (`renderer-<version>`), and the launcher pins each by URL and SHA-1
in `internal/client/client.go`.

License: GPL-3.0 (see `LICENSE`). Luxium is a separate third-party mod and is not included.
