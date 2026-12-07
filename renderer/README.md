# Pioneers Renderer

Client-side mod (`pioneers_renderer`, MIT) that adds lighting and post effects, on top of
[Sodium](https://modrinth.com/mod/sodium) or, without it, on the vanilla renderer. Written from scratch for Pioneers MC;
no code, shaders or algorithms are taken from Luxium or any other shader mod.

| Build | Folder | Status |
| --- | --- | --- |
| Fabric 1.21.1 (+ Sodium 0.8.13 or vanilla) | `renderer/` | all features, verified by screenshot |
| NeoForge 1.21.1 (+ Sodium 0.8.13 or vanilla) | `../renderer-neoforge/` | verified in the NeoForge dev client, both ways |
| Forge 1.20.1 (vanilla renderer only) | `../renderer-forge1201/` | verified in the Forge dev client; production jar not run yet |
| Fabric 1.21.11, 26.3 (M7) | not started | see "Not done" below |

Settings: `,` opens the renderer settings, `.` opens the light colour editor. With Sodium the settings are also tabs in
Video Settings ("Pioneers Renderer": Light and shadows, Effects); without it, Video Settings has a
"Pioneers Renderer..." button. Config lives in `config/pioneers_renderer/` (`renderer.json` for features and quality,
the other files for light colours).

## What it does

| Feature | How | Status |
| --- | --- | --- |
| Coloured block light on terrain | Per-section flood fill off-thread into a ring-buffered 3D texture; Sodium terrain fragment shader recolours the light map's block part | verified, M1 |
| Entities, items, item frames, particles, hand | Vanilla core vertex shaders are patched at load so their light map fetch goes through the same volumes | verified, M2 (particles: patched, not separately screenshotted) |
| Dynamic lights (held items, dropped items, burning mobs, ...) | Second small volume rebuilt every frame around the camera | verified, M2 |
| Light through stained glass | Flood carries a tint; sunlight rays also pick up the glass colour | verified, M2/M5 |
| Light colour editor, presets, auto-detect colour from texture | Ported from the earlier NeoForge mod | ported, opens in game (screenshot); picking and saving colours not re-tested in depth |
| Sky light by time of day, weather, dimension | `SkyState` tints the sky part of the light map; neutral where there is no sky | verified, M3 |
| Sun and moon shadows | Rays marched through a per-block shade volume (leaves partial, glass tinted) plus entity bounding boxes; 1-4 rays per pixel for soft edges | verified, M3 |
| Haze, bloom, god rays, lens flare, tone mapping, grading | One post pass between world and interface | verified, M4 |
| Water | Ripple normals, fresnel sky reflection, sun/moon glints; default strength lowered, slider `waterStrength` | verified, M5 + A6 (no refraction, no screen-space reflection of terrain) |
| Pixelated shadows | Shadow rays sample on a snapped texel grid (`shadowPixels`, 0 = smooth, default 4 per block) | verified: `docs/screenshots/a1_pixel_shadow_0_4_8.png` |
| Shadow quality | Grazing-angle bias, per-texel noise, soft penumbra floor (`shadowEdge`) so barely shadowed surfaces stay light | verified by screenshots: no acne in any shadow shot; the "lift floor" tuning is by eye |
| Lens flare occlusion | 9 depth taps around the sun against a depth copy taken before the hand pass clears depth; fades off the horizon, behind blocks and off screen | verified, 4 cases: `a4_*` screenshots on all three builds |
| Glowing armor trims | `renderTrim` light pulled towards full brightness (`trimGlow`, `trimGlowStrength`) | verified night screenshots on all three builds; no editor tab (settings screen and Sodium tab only) |
| Video Settings integration | Sodium config API page (`SodiumConfig`, also on NeoForge via `@ConfigEntryPointForge`) and a vanilla button | verified screenshots; applying a changed value by clicking in the Sodium screen was not exercised |
| Quality presets (Low/Medium/High/Ultra) and per-feature toggles | `RenderConfig`, settings screen | verified, M6 |

### Differences from what was asked

* **Shadows are ray-marched through a voxel volume, not cascaded shadow maps.** Sodium builds chunk meshes for the
  camera only, so redrawing terrain from the light's view would mean replaying Sodium's internals. Voxel rays give hard
  or softened (multi-ray) shadows with block-accurate edges and cost nothing per chunk, but are not a general shadow map:
  only full blocks and leaves cast, non-cubic shapes (slabs, fences, plants) do not.
* Water has no refraction and no reflection of terrain (it would need the opaque scene copied mid-frame inside Sodium).
* **Without Sodium** (vanilla mode, also the only mode on 1.20.1): coloured light, entities, dynamic lights, sky light,
  coarse per-vertex sun shadows and the whole post pass work. Pixel-grid / per-pixel shadows and water effects live in
  Sodium's terrain fragment shader and are **not** available there; vanilla terrain only gets per-vertex shadows.
* **Not done: M7 (Fabric 1.21.11 and 26.3), Minecraft versions below 1.20.1.** In 1.21.11 `ShaderInstance`, `Program`
  and `CoreShaders` no longer exist (the renderer moved to `RenderPipeline` / `GpuDevice`), so the light-map patching and
  the main-target access in the post pass need a new hook layer, not a rename.
* **Forge 1.20.1 production jar** is built (reobfuscated, refmap, `MixinConfigs` manifest entry) but only the dev client
  was run. It has no Sodium hooks (Sodium has no 1.20.1 release); Embeddium is not supported.

## Compatibility

* **Sodium 0.8.13**: terrain shaders are swapped through `ShaderLoader.getShaderSource`; uniforms are set after
  `ShaderChunkRenderer.begin`. Only those two Sodium classes (and `GlProgram.delete`) are touched.
* **Figura**: the renderer never draws entities a second time (no shadow-map or reflection pass), so avatar scripts are
  not re-run. The earlier NeoForge mod needed Figura mixins only because Luxium did extra entity passes.
* **Entity Culling**: shadow casters come from `ClientLevel.entitiesForRendering()`, so culled entities are simply not
  casters. Not run in the Loom dev client (its bundled libraries do not load there); needs a check in a real instance.
* **Lithium, FerriteCore**: run together with the renderer in the dev client (screenshot in `docs/screenshots`).

## Build and test

```
cd renderer
unset JAVA_HOME        # Loom 1.19 needs Gradle 9.8 and a Java 25 JVM to run; the mod compiles for Java 21
./gradlew build        # build/libs/pioneers-renderer-0.1.0+mc1.21.1.jar   (Fabric)
./gradlew runClient -Pautotest=autotest/colour.txt   # scripted session with screenshots in run/screenshots
./gradlew runClient -Pnosodium -Pautotest=autotest/vanilla.txt   # without Sodium

cd ../renderer-neoforge && ./gradlew build   # build/libs/pioneers-renderer-0.1.0+mc1.21.1-neoforge.jar (Java 21)
cd ../renderer-forge1201 && ./gradlew build  # build/libs/pioneers-renderer-0.1.0+mc1.20.1-forge.jar (Java 17)
# both take -Pautotest=../renderer/autotest/<script>.txt (use trims_1_20.txt for trims on 1.20.1) and -Pnosodium (NeoForge)
```

The NeoForge and Forge projects compile `renderer/src/main/java` and `renderer/src/main/resources` plus their own
loader and version specific files (`NeoForgeEntry`, `ForgeEntry`, the 1.20.1 mixins). Debug aids: `-Pglcheck` logs OpenGL
errors and post pass values; `autotest` step `set <field> <value>` changes a config value.

Scripts in `autotest/` create a superflat world, run commands, and take screenshots (`dev/AutoTest.java`). `-Pdisable`
turns the renderer off for before/after comparisons. `docs/screenshots/` holds the evidence for each milestone.

## Performance (one number, one machine)

Plain scene, RX 9070 XT, vsync off, frames per second: Sodium alone ~3000-3500; Low 1942; Medium 1678; High 1294;
Ultra 718. That is roughly 0.3 ms per frame at Medium on a fast GPU. It says nothing yet about low-end GPUs: the
shadow rays and the post pass are the parts that scale with resolution, so Low turns bloom, god rays, flare and entity
shadows off and shortens shadow rays to 24 blocks.
