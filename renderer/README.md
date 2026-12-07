# Pioneers Renderer

Client-side mod (`pioneers_renderer`, MIT) that adds lighting and post effects, on top of
[Sodium](https://modrinth.com/mod/sodium) or, without it, on the vanilla renderer. Written from scratch for Pioneers MC;
no code, shaders or algorithms are taken from Luxium or any other shader mod.

| Build | Folder | Status |
| --- | --- | --- |
| Fabric 1.21.1 (+ Sodium 0.8.13 or vanilla) | `renderer/` | all features, verified by screenshot |
| NeoForge 1.21.1 (+ Sodium 0.8.13 or vanilla) | `../renderer-neoforge/` | verified in the NeoForge dev client, both ways |
| Forge 1.20.1 (vanilla renderer only) | `../renderer-forge1201/` | verified in the Forge dev client (master switch, AO, aberration, grain, per-vertex shadows); production jar not run yet. No Sodium: per-pixel shadows, soft borders, water effects and de-tiling do not exist there |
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
| Sun and moon shadows | One ray per pixel sphere-traced through a distance field of the shade volume with 16-block section leaping (see Shadows below); entities cast their model shape | verified, M3 + 0.3 (Sodium only) |
| Haze, bloom, god rays, lens flare, tone mapping, grading | One post pass between world and interface | verified, M4 |
| Water | Ripple normals, fresnel sky reflection, sun/moon glints; default strength lowered, slider `waterStrength` | verified, M5 + A6 (no refraction, no screen-space reflection of terrain) |
| Pixelated shadows | Shadow rays sample on a snapped texel grid (`shadowPixels`, 0 = smooth, default 16 per block since 0.3; older files at the old default 4 move to 16) | verified: `docs/screenshots/a1_pixel_shadow_0_4_8.png`, `look_soft*.png` |
| Shadow quality | Grazing-angle bias, per-texel noise, soft penumbra floor (`shadowEdge`) so barely shadowed surfaces stay light | verified by screenshots: no acne in any shadow shot; the "lift floor" tuning is by eye |
| Lens flare occlusion | 9 depth taps around the sun against a depth copy taken before the hand pass clears depth; fades off the horizon, behind blocks and off screen | verified, 4 cases: `a4_*` screenshots on all three builds |
| Glowing armor trims | `renderTrim` light pulled towards full brightness (`trimGlow`, `trimGlowStrength`) | verified night screenshots on all three builds; no editor tab (settings screen and Sodium tab only) |
| Video Settings integration | Sodium config API page (`SodiumConfig`, also on NeoForge via `@ConfigEntryPointForge`) and a vanilla button | verified screenshots; applying a changed value by clicking in the Sodium screen was not exercised |
| Quality presets (Low/Medium/High/Ultra) and per-feature toggles | `RenderConfig`, settings screen | verified, M6 |
| Soft shadow borders (0.3) | The trace carries a cone penumbra from the distance field: contact stays sharp, the edge fades wider with distance to the blocker; `shadowSoftness` (0 = hard) | verified: `docs/screenshots/look_soft*.png` |
| Entity model shadows (0.3) | `ModelPart.compile` hands each posed cuboid to `EntityShapes`; up to 24 boxes per entity, 32 entities, uploaded as a small float texture. Players, mobs, armor stands (`entityModelShadows`; off = bounding box) | verified: `docs/screenshots/ent_*.png` |
| Water without tiling (0.3) | Nine non-aligned waves, a slow domain warp, drifting amplitude, and the still-water sprite averaged over four rotated lattices (`waterDetile`) | verified: `docs/screenshots/wtold_*` vs `wtnew_*` (FFT peak/median 308 to 139 top view, 261 to 93 mid view) |
| Master switch (0.3) | `enabled`; Sodium page, vanilla screen, key `;`. Live: shaders reload and terrain rebuilds. Off = no shader replacement, no post pass, no volume work | verified by screenshots and frame time (see Performance) |
| Ambient occlusion (0.3) | Eight normal-oriented depth taps in the composite pass, fades out beyond 24-56 blocks (`ambientOcclusion`, `aoStrength`) | verified: `docs/screenshots/fx_ao_cmp.png`; subtle by design |
| Chromatic aberration, film grain (0.3) | Two extra scene reads / one hash in the composite pass; both **off by default** | verified: `fx_ca.png`, `fx_grain.png` |

### Differences from what was asked

* **Shadows are ray-marched through a voxel volume, not cascaded shadow maps.** Sodium builds chunk meshes for the
  camera only, so redrawing terrain from the light's view would mean replaying Sodium's internals. Voxel rays give
  block-accurate edges and cost nothing per chunk, but are not a general shadow map: only full blocks and leaves cast,
  non-cubic shapes (slabs, fences, plants) do not.
* Water has no refraction and no reflection of terrain (it would need the opaque scene copied mid-frame inside Sodium).
* **Without Sodium** (vanilla mode, also the only mode on 1.20.1): coloured light, entities, dynamic lights, sky light,
  coarse per-vertex sun shadows and the whole post pass work. Pixel-grid / per-pixel shadows and water effects live in
  Sodium's terrain fragment shader and are **not** available there; vanilla terrain only gets per-vertex shadows.
* **Not done: M7 (Fabric 1.21.11 and 26.3), Minecraft versions below 1.20.1.** In 1.21.11 `ShaderInstance`, `Program`
  and `CoreShaders` no longer exist (the renderer moved to `RenderPipeline` / `GpuDevice`), so the light-map patching and
  the main-target access in the post pass need a new hook layer, not a rename.
* **Forge 1.20.1 production jar** is built (reobfuscated, refmap, `MixinConfigs` manifest entry) but only the dev client
  was run. It has no Sodium hooks (Sodium has no 1.20.1 release); Embeddium is not supported.

### Shadows in 0.3

Each worker thread, while it builds a section's shade data, also builds a **distance field**: one byte per cell, the
chessboard distance (up to 6 cells) to the nearest shading cell, from a two-sweep 3x3x3 chamfer over the section and
its 26 neighbours. A **slab texture** (one texel per 16-block section, 255 if the section holds any shade) lets rays
leap over empty sections. The pixel shader sphere-traces: it steps by the field distance (at least 0.3 blocks), reads
the exact shade cell once it is inside a block, and tracks the narrowest `distance / travelled` ratio on the way, which
is a cone penumbra. Contact edges stay sharp, the fade grows with distance to the blocker, and the interior shade is
unchanged (`shadowSoftness` 0 gives hard edges). Back-facing block faces return 0 without tracing. Shadows fade between
0.7x and 1x `shadowFade` instead of cutting off. `shadowRays` above 1 still jitters extra rays, which the cone makes
mostly unnecessary.

**Entity shadows follow the model.** The `ModelPart.compile` hook (not `Cube.compile`: Sodium draws cuboids itself)
records each posed cuboid while `EntityRenderDispatcher.render` runs for an entity, as boxes relative to the entity
(rotated cuboids split into 2-4 slices, nearly covered boxes dropped, at most 24 per entity). The boxes of the 32 nearest
entities go into a 2048x1 float texture. Because terrain is drawn before entities, shapes lag one frame; an entity
with no recorded shape yet uses its bounding box. Verified with a zombie, cow, armor stand, iron golem and skeleton.

### Features added in 0.3 beyond the asked-for ones, and why these

Picked for look per cost, all in the existing composite pass (no extra full-screen passes):
ambient occlusion (the biggest depth cue a flat-lit block world is missing; 8 depth reads), chromatic aberration and
film grain (both nearly free, **off by default** so the default picture stays clean). Existing and kept: bloom, haze,
tone mapping, grading and vignette, sun glow via god rays and flare.
**Not done, on purpose:** depth of field and motion blur (need extra blur passes or previous-frame matrices; both fight
the pixel-art look and cost most on weak GPUs), waving foliage (needs a vertex shader hook in Sodium's terrain vertex
stage and per-material flags; high risk for the gain), screen-space or planar reflections (need the opaque scene copied
mid-frame inside Sodium), rain wetness, stars and aurora (sky is vanilla-drawn before our hooks; would need a sky pass).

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
./gradlew build        # build/libs/pioneers-renderer-0.3.0+mc1.21.1.jar   (Fabric)
./gradlew runClient -Pautotest=autotest/colour.txt   # scripted session with screenshots in run/screenshots
./gradlew runClient -Pnosodium -Pautotest=autotest/vanilla.txt   # without Sodium

cd ../renderer-neoforge && ./gradlew build   # build/libs/pioneers-renderer-0.3.0+mc1.21.1-neoforge.jar (Java 21)
cd ../renderer-forge1201 && ./gradlew build  # build/libs/pioneers-renderer-0.3.0+mc1.20.1-forge.jar (Java 17)
# both take -Pautotest=../renderer/autotest/<script>.txt (use trims_1_20.txt for trims on 1.20.1) and -Pnosodium (NeoForge)
```

The NeoForge and Forge projects compile `renderer/src/main/java` and `renderer/src/main/resources` plus their own
loader and version specific files (`NeoForgeEntry`, `ForgeEntry`, the 1.20.1 mixins). Debug aids: `-Pglcheck` logs OpenGL
errors and post pass values; `autotest` step `set <field> <value>` changes a config value.

Scripts in `autotest/` create a superflat world, run commands, and take screenshots (`dev/AutoTest.java`). `-Pdisable`
turns the renderer off for before/after comparisons. `docs/screenshots/` holds the evidence for each milestone.

## Performance (0.3)

`dev/Perf.java` (autotest step `perf <label> <frames>`) turns the camera one full turn over a fixed grove scene and
logs the average frame time and 1% low. This machine's GPU is so fast that frame times are CPU-bound (0.3-1 ms), so
read these as relative cost, not as what a weaker GPU will do. Fabric 1.21.1 + Sodium, 1920x1080, time 5000:

| | shadows on | shadows off | shadow cost |
| --- | --- | --- | --- |
| 0.2.0 (fixed-step march) | 1.147 / 1.149 ms avg, 1% low 2.07 / 2.26 ms | 0.495 ms | ~0.65 ms |
| 0.3.0 (distance field + slab leaping) | 0.744 / 0.611 ms | 0.485 ms | ~0.14-0.26 ms (2.5-4.5x cheaper) |

Master switch (`master_toggle.txt`, 2000 frames each): Fabric on 0.669 / 0.577 ms, switched off live 0.321 ms, on again
0.577 ms; `-Pdisable` from launch gives 0.325 ms, so switching off at run time reaches the same cost as never loading.
NeoForge: on 0.625, off 0.333, on again 0.514 ms. Forge 1.20.1 (vanilla renderer, per-vertex shadows): on 0.585, off
0.522, on again 0.555 ms. New post effects (`effects.txt`, 1280x720): AO 0.60 vs 0.58 ms, aberration and grain within
noise of off (Fabric); numbers vary +-0.05 ms run to run.

### Older number (0.1/0.2), one machine


Plain scene, RX 9070 XT, vsync off, frames per second: Sodium alone ~3000-3500; Low 1942; Medium 1678; High 1294;
Ultra 718. That is roughly 0.3 ms per frame at Medium on a fast GPU. It says nothing yet about low-end GPUs: the
shadow rays and the post pass are the parts that scale with resolution, so Low turns bloom, god rays, flare and entity
shadows off and shortens shadow rays to 24 blocks.
