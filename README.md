# Pioneers MC mods

Mods that the [Pioneers MC](https://github.com/NetheriteNinja10/Pioneers-MC) launcher installs as its "Pioneers client".

- `renderer/` - **Pioneers renderer**, a Fabric mod on top of Sodium: coloured light, shadows, sky, fog, water, quality presets. Minecraft 1.21.1 first; 1.21.11 and 26.3 to come. Build with JDK 25 (`cd renderer; ./gradlew build`).
- `luxvoxy-legacy/` - older NeoForge 1.21.1 coloured-lighting mod that targeted Luxium. Kept for reference only; not used by the launcher.

Jars are published as releases in this repo (`renderer-<version>`), and the launcher pins each by URL and SHA-1
in `internal/client/client.go`.

License: GPL-3.0 (see `LICENSE`). Luxium is a separate third-party mod and is not included.
