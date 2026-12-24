# Pioneers Renderer

Client-side mod (`pioneers_renderer`, MIT) that adds lighting and post effects, on top of
[Sodium](https://modrinth.com/mod/sodium) or, without it, on the vanilla renderer. Written from scratch for Pioneers MC;
no code, shaders or algorithms are taken from Luxium or any other shader mod.

| Build | Folder | Status |
| --- | --- | --- |
| Fabric 1.21.1 (+ Sodium 0.8.13 or vanilla) | `renderer/` | all features, verified by screenshot |
| NeoForge 1.21.1 (+ Sodium 0.8.13 or vanilla) | `../renderer-neoforge/` | verified in the NeoForge dev client, both ways |
| Forge 1.20.1 (vanilla renderer only) | `../renderer-forge1201/` | verified in the Forge dev client (master switch, AO, aberration, grain, per-vertex shadows); production jar not run yet. No Sodium: per-pixel shadows, soft borders, shadow rays above 1, entity model shadows on terrain pixels, water effects and de-tiling do not exist there (per-vertex shadows only). 0.4 adds the missing `pack.mcmeta`, without which Forge opened on a loading-warning screen |
| Fabric 1.21.11 (+ Sodium 0.8.12 or vanilla) | `../renderer-1.21.11/` (a copy, not shared sources) | 0.7: test scripts run and screenshots checked, built jar run outside the dev setup, entity model shadows included |
| Fabric 26.3, 26.4 | not ported | see "Not done" below |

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
| Sun and moon shadows | Rays traced through the shade volume, exact near blocks, striding by a distance field elsewhere (see Shadows below); 2 rays by default; entities cast their model shape | verified, M3 + 0.4 (per pixel with Sodium) |
| Haze, bloom, god rays, lens flare, tone mapping, grading | One post pass between world and interface | verified, M4 |
| The End (0.5, moving since 0.6) | Its own sky in place of vanilla's: stars and nebulae that wheel slowly, four distant planets circling and spinning at their own speeds, and a black hole with a spinning disc that circles the sky faster than the stars. The hole lights surfaces that face it and casts shadows, which move with it. While the dragon's boss bar thickens the fog, where vanilla draws no sky at all, the sky churns into dull, blocky whirls like a nether portal's picture and sinks into the fog's colour at the horizon instead (`endAtmosphere`) | verified by screenshot on Fabric, NeoForge and Forge 1.20.1 (`autotest/end.txt`, `autotest/endsky.txt`, `autotest/end_bossfog.txt`) |
| Dramatic black hole (0.6) | Larger hole that bends and drags the sky behind it, a lifted halo from the far side of the disc, two jets, faster and hotter disc (`endDramatic`, off by default) | verified by screenshot |
| Eventide galaxy (1.21.11 only) | A look of its own for the Eventide dimension (any dimension or biome with the namespace `eventide`). Sky: nebulae, stars, the galaxy's arms and the Maw, a black hole whose light is traced along its bent paths, with its disc, ring of light and jets at the place and size the galaxy has them. All 54 stars, planets and moons are drawn at any distance, and at the edge of the render distance blocks give way to them one by one. Light: disc, jets and stars flow, pulse and boil; planets have a day and a night side from their own star; light hangs around the stars. Voxy's terrain gets the same light and covers the drawn bodies with real blocks. `eventide`, `eventideGlow`, `eventideDetail` (0 to 3, set by the presets), on the Sky page and in Sodium's options. The star systems the plugin makes beyond the galaxy differ per seed, so only their blocks show, not far-off stand-ins; without Sodium the sky is there but the blocks are not lit specially | verified by screenshot with and without Voxy, as `eventide:galaxy` and as the overworld (`autotest/eventide.txt`); GPU cost not measured yet (`autotest/eventide_perf.txt`) |
| End portal and gateway (0.6) | Replaces `rendertype_end_portal`: layers of moving light at different depths, rising sparks and energy over the surface, plus particles above portals (`endPortalEffect`) | verified by screenshot on Fabric and Forge 1.20.1 (`autotest/portal.txt`) |
| Night sky (0.6) | Added over vanilla's: finer stars, a faint band, an occasional falling star and the End's planets, very far off; hidden by day, rain, fluids and blindness (`nightSky`) | verified by screenshot on Fabric and NeoForge (`autotest/night.txt`); falling stars not caught in a screenshot |
| Dramatic sun and moon | Sun and moon drawn about 3x larger, up to 6x near the horizon; off by default (`dramaticSky`, Sky page and Sodium options) | verified by screenshot on 1.21.1 and 1.21.11 (`autotest/dramatic_sky.txt`); NeoForge and Forge 1.20.1 build but not run |
| Water | Ripple normals, fresnel sky reflection, sun/moon glints; default strength lowered, slider `waterStrength` | verified, M5 + A6 (no refraction, no screen-space reflection of terrain) |
| Pixelated shadows | Shadow rays sample on a snapped texel grid (`shadowPixels`, 0 = smooth, default 16 per block on a fresh install and in every preset; 0.4 moves saved 4s, and 8s from the old Low preset, to 16) | verified: `docs/screenshots/a1_pixel_shadow_0_4_8.png` |
| Pixelated light (1.21.11 only) | Block, ambient occlusion and moving light step per block texel on terrain, and per texture pixel on entities, held and dropped items (`lightPixels`, 16 on, 0 smooth). Entity light is still worked out per corner, only stepped | verified by screenshot (`autotest/pixel_light.txt`) |
| Shadow quality | Grazing-angle bias, soft penumbra floor (`shadowEdge`) so barely shadowed surfaces stay light | verified by screenshots: no acne in any shadow shot; the "lift floor" tuning is by eye |
| Lens flare occlusion | 9 depth taps around the sun against a depth copy taken before the hand pass clears depth; fades off the horizon, behind blocks and off screen | verified, 4 cases: `a4_*` screenshots on all three builds |
| Plant shadows | Grass, flowers, crops, saplings and sugar cane cast shadows in the voxel trace, as two crossed planes of uneven blades. The game's small random offset of each plant is not followed | verified by screenshot on 1.21.1 and 1.21.11 (`autotest/plants_aura.txt`) |
| Crying obsidian glow | A faint breathing violet halo round exposed crying obsidian within 32 blocks, up to 24 of them (`cryingAura`, on) | verified by screenshot on 1.21.1 and 1.21.11 |
| Far shadows (1.21.11 only) | A 2048x2048 height map of 4 block columns (8 km), from loaded chunks and from Voxy's saved land, swept into a shadow map when the light moves, a quarter of one step per frame; each pixel past the traced shadows reads one texel. Edges are 4 blocks coarse, and overhangs shade like solid columns (`farShadows`, on) | verified by screenshot with and without Voxy (`autotest/far_shadows.txt`) |
| Far crying obsidian glow (1.21.11 only) | Patches seen are remembered per world (`config/pioneers_renderer/glow/`) and drawn as small soft discs from 24 to 4096 blocks, the nearest 192; hidden behind hills by the height map (`farGlow`, on) | verified by screenshot, day, night and behind a wall |
| Glowing armor trims | `renderTrim` light pulled towards full brightness, plus an unshaded additive second drawing of the trim (`trim/TrimGlow`; `trimGlow`, `trimGlowStrength`) | verified night screenshots on all three builds; no editor tab (settings screen and Sodium tab only) |
| Video Settings integration | Sodium config API page (`SodiumConfig`, also on NeoForge via `@ConfigEntryPointForge`) and a vanilla button | verified screenshots; applying a changed value by clicking in the Sodium screen was not exercised |
| Quality presets (Low/Medium/High/Ultra) and per-feature toggles | `RenderConfig`, settings screen | verified, M6 |
| Soft shadow borders (0.3) | The trace carries a cone penumbra from the distance field: contact stays sharp, the edge fades wider with distance to the blocker; `shadowSoftness` (0 = hard, up to 0.10 in both settings screens) | verified by screenshot |
| Entity model shadows (0.3) | `ModelPart.compile` hands each posed cuboid to `EntityShapes`; up to 24 boxes per entity, 32 entities, uploaded as a small float texture. Players, mobs, armor stands (`entityModelShadows`; off = bounding box) | verified by screenshot |
| Water without tiling (0.3) | Nine non-aligned waves, a slow domain warp, drifting amplitude, and the still-water sprite averaged over four rotated lattices (`waterDetile`) | verified by screenshot (FFT peak/median 308 to 139 top view, 261 to 93 mid view) |
| First person hand (0.4) | World based effects (ambient occlusion, haze, god rays) are masked off the hand and held items by the depth the hand pass leaves. The hand is lit by sky colour and block light only: it does not darken when you stand in shade | verified: empty hand, block, tool, shields |
| Master switch (0.3) | `enabled`; Sodium page, vanilla screen, key `;`. Live: shaders reload and terrain rebuilds. Off = no shader replacement, no post pass, no volume work | verified by screenshots and frame time (see Performance) |
| Ambient occlusion (0.3, reworked 0.4) | Eight normal-oriented depth taps at half resolution, a 4x4 depth aware blur, depth aware upsample; fades out between 24 and 56 blocks; never applied over the hand (`ambientOcclusion`, `aoStrength`) | verified by screenshot; subtle by design |
| Chromatic aberration, film grain (0.3) | Two extra scene reads / one hash in the composite pass; both **off by default** | verified by screenshot |
| Nether portals (0.7) | Moving, layered energy drawn in the terrain shader, with extra sparks (`netherPortalEffect`, on). The shader part needs Sodium, so Forge 1.20.1 does not have it | verified by screenshot on Fabric 1.21.1 and 1.21.11 |
| End portal particles (0.7) | `endPortalParticles`: share of the smoke an end portal gives off, 0 to 1 (default 1, vanilla) | checked on Fabric 1.21.1 |
| Ringed planet (0.7) | The large planet in the End and night sky is drawn as Saturn: banded globe, gapped rings, their shadows | verified by screenshot on Fabric 1.21.1 and 1.21.11 |
| Render scale and FSR 1.0 (0.8) | With `upscaling` on, the 3D world is drawn at `renderScale` (33 to 100 %) of the window and scaled up by AMD FidelityFX Super Resolution 1.0 (edge-adaptive upscale, then contrast-adaptive sharpening, `fsr`, `sharpness`), or bilinearly with `fsr` off. The interface stays at full resolution. Modes from Ultra Quality (77 %) to Ultra Performance (33 %) in the "Upscaling and frames" page; sharpening alone works at 100 %. Not used under Fabulous graphics on 1.21.1 (its transparency chain holds the real framebuffer) or on the title panorama. FSR 1.0 is MIT licensed, see `NOTICE-FSR.txt`. The shaders are rewrites of the published algorithm in GLSL 330 | verified by screenshot (native against bilinear, EASU, EASU+RCAS, sharpen only, glow outlines and water with scaling) on Fabric 1.21.1 and 1.21.11 in the dev client and as built jars, and on NeoForge and Forge 1.20.1 in the dev client. No FPS gain measured: the test machine is limited by the CPU at the frame rates the tests ran at |
| Frame reprojection (0.8) | `reprojection`, `generatedFrames` 1 to 3: after a real frame, the next one to three frames are not rendered but the last real frame turned to the new view direction (Catmull-Rom sampled), so the picture follows the mouse while the next real frame is still due. Rotation only: no camera movement, no depth, nothing that moves by itself, so it is for turning the view, not for walking. It steps aside in third person, in panoramas, after a size change, when the last real frame is older than 120 ms or when the view turned more than 35 degrees or moved more than 2.5 blocks since it. Edges where the turn exposes unseen picture are stretched. Off by default. Written from scratch, similar in purpose to the temporal frame feature of Luxium | verified: a frozen reprojection against a real frame at the same view (match except at the stretched edge) and counters (1 generated frame per real frame, 2 for 2) on Fabric 1.21.1 and 1.21.11 in the dev client and as built jars, and on NeoForge and Forge 1.20.1 in the dev client. No FPS gain measured |
| Light stacking (1.21.11 only) | Light blocks within 6 blocks of each other make each other stronger, up to 8 levels more (23 in all), so a cluster shines brighter and further (`lightStacking`, on; Light colours screen and Sodium page). Seen only: the game's own light, and so mob spawning, is unchanged. Voxy's far terrain is not boosted | verified by screenshot |
| Scene editor (1.21.11 only) | Its own key, unbound until set under Controls. Time of day, sun direction, rain, field of view, shadows, sunlight colour, picture grading, placed lamps (coloured, up to strength 23), saved spots and a screenshot button. Client-side only. Lamps cast no sharp shadows and show within about 60 blocks. In a Flashback replay, keyframes change the scene over time and Flashback's exports follow them; click the replay picture before pressing your key | tested in the dev client and with Flashback 0.39.10 (record, replay, keyframes, PNG export) |

### Differences from what was asked

* **Shadows are ray-marched through a voxel volume, not cascaded shadow maps.** Sodium builds chunk meshes for the
  camera only, so redrawing terrain from the light's view would mean replaying Sodium's internals. Voxel rays give
  block-accurate edges and cost nothing per chunk, but are not a general shadow map: only full blocks, leaves and plants
  cast; other non-cubic shapes (slabs, fences) do not.
* Water has no refraction and no reflection of terrain (it would need the opaque scene copied mid-frame inside Sodium).
* **Without Sodium** (vanilla mode, also the only mode on 1.20.1): coloured light, entities, dynamic lights, sky light,
  coarse per-vertex sun shadows and the whole post pass work. Pixel-grid / per-pixel shadows and water effects live in
  Sodium's terrain fragment shader and are **not** available there; vanilla terrain only gets per-vertex shadows.
* **Not done: Minecraft 26.3 and 26.4, and versions below 1.20.1.** 26.x compiles every shader to SPIR-V before the
  graphics backend sees it, Sodium 0.9 draws through the game's own GPU layer, and 26.4 starts on Vulkan by default. The
  renderer's data flow (loose uniforms and textures set with OpenGL calls) has to be rebuilt for that.
* **Forge 1.20.1 production jar** is built (reobfuscated, refmap, `MixinConfigs` manifest entry) but only the dev client
  was run. It has no Sodium hooks (Sodium has no 1.20.1 release); Embeddium is not supported.

### Shadows

Each worker thread, while it builds a section's shade data, also builds a **distance field**: one byte per cell, the
chessboard distance (up to 6 cells) to the nearest shading cell. A **slab texture** (one texel per 16-block section)
lets rays cross empty sections in one step. The pixel shader's trace:

* **Hits are exact.** Near blocks the ray walks cell by cell; it only strides by the distance field where that cannot
  pass a blocker. (0.3 took fixed 0.3 block steps, which skipped block corners and left sawtooth notches at the joins
  between blocks.)
* **Soft edges** come from how closely the ray misses a block, measured where it crosses cell walls. Those points move
  smoothly with the surface point, so there is no jump at block boundaries. The cone is never wider than the ray's
  height over its own surface, so a flat floor cannot shade itself.
* **Extra rays** (`shadowRays`, default 2; 1 in the Low preset, 4 in Ultra) fan out in fixed directions, with no per
  pixel noise, and are skipped when the first ray passes well clear of everything. Entities and the vanilla-renderer
  path are lit per vertex and always use one ray.
* Block face normals are snapped to the axis: derivative noise used to flip faces that run along the light between
  lit and "turned away". Such faces (north and south walls) now receive real shadows instead of being all dark.

**Entity shadows follow the model.** The `ModelPart.compile` hook (not `Cube.compile`: Sodium draws cuboids itself)
records each posed cuboid while `EntityRenderDispatcher.render` runs for an entity, as boxes relative to the entity
(rotated cuboids split into 2-4 slices, nearly covered boxes dropped, at most 24 per entity). The boxes of the 32 nearest
entities go into a float texture, with a 64x64 grid laid across the light's direction that tells a pixel which
entities its ray could meet at all (usually none, for one texture read). Because terrain is drawn before entities, shapes lag one frame; an entity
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
* **Voxy 0.2.16-beta** (1.21.11, level of detail terrain): run together with the renderer on Sodium 0.8.12, the Sodium
  version Voxy accepts; a tower 160 blocks away at render distance 4 is drawn by Voxy beside the renderer's own
  effects. In the 1.21.11 build its two terrain shaders are patched as they load (`far/VoxyShaders`, only if they read
  as expected; Voxy is compiled against, never rebuilt or shipped), so its land gets the same sky tint, sun and moon
  shadows and reflective water, and the post pass counts it as land, not sky. Coloured block light still reaches only
  what Sodium draws, and crying obsidian far off glows through the far glow above. In the other builds Voxy's land keeps
  its own lighting. The same goes for Roxy, which runs the same Voxy jar on NeoForge 1.21.1: not run here yet.
* **Figura**: the renderer never draws entities a second time (no shadow-map or reflection pass), so avatar scripts are
  not re-run. The earlier NeoForge mod needed Figura mixins only because Luxium did extra entity passes.
* **Entity Culling**: shadow casters come from `ClientLevel.entitiesForRendering()`, so culled entities are simply not
  casters. Not run in the Loom dev client (its bundled libraries do not load there); needs a check in a real instance.
* **Lithium, FerriteCore**: run together with the renderer in the dev client (screenshot in `docs/screenshots`).

## Build and test

```
cd renderer
unset JAVA_HOME        # Loom 1.19 needs Gradle 9.8 and a Java 25 JVM to run; the mod compiles for Java 21
./gradlew build        # build/libs/pioneers-renderer-0.8.0+mc1.21.1.jar   (Fabric)
./gradlew runClient -Pautotest=autotest/colour.txt   # scripted session with screenshots in run/screenshots
./gradlew runClient -Pnosodium -Pautotest=autotest/vanilla.txt   # without Sodium

cd ../renderer-neoforge && ./gradlew build   # build/libs/pioneers-renderer-0.8.0+mc1.21.1-neoforge.jar (Java 21)
cd ../renderer-forge1201 && ./gradlew build  # build/libs/pioneers-renderer-0.8.0+mc1.20.1-forge.jar (Java 17)
# both take -Pautotest=../renderer/autotest/<script>.txt (use trims_1_20.txt for trims on 1.20.1) and -Pnosodium (NeoForge)
```

The NeoForge and Forge projects compile `renderer/src/main/java` and `renderer/src/main/resources` plus their own
loader and version specific files (`NeoForgeEntry`, `ForgeEntry`, the 1.20.1 mixins). Debug aids: `-Pglcheck` logs OpenGL
errors and post pass values; `autotest` step `set <field> <value>` changes a config value.

Scripts in `autotest/` create a superflat world, run commands, and take screenshots (`dev/AutoTest.java`). `-Pdisable`
turns the renderer off for before/after comparisons. `docs/screenshots/` holds the evidence for each milestone.

## Performance

`dev/Perf.java` (autotest step `perf <label> <frames>`) turns the camera one full turn and logs frame times plus
**GPU times from timestamp queries** (world pass up to the hand, and the post pass). `autotest/perf_gpu.txt`: grove,
walls, water, twelve mobs, low sun, 2560x1440, RX 9070 XT, Fabric + Sodium. GPU milliseconds, 0.3.0 and 0.4.0:

| | world 0.3.0 | world 0.4.0 | post 0.3.0 | post 0.4.0 |
| --- | --- | --- | --- | --- |
| 1 shadow ray (0.3 default) | 1.40 | 1.28 | 0.81 | 0.38 |
| 2 shadow rays (0.4 default) | 2.49 | 2.11 | 0.76 | 0.37 |
| 2 rays, no entity shadows | 2.05 | 1.85 | 0.80 | 0.37 |
| shadows off | 0.25 | 0.26 | 0.82 | 0.38 |
| 2 rays, AO off | 2.65 | 2.11 | 0.23 | 0.25 |
| renderer off | 0.14 | 0.15 | 0.00 | 0.00 |

So the second ray costs about 0.8 ms of GPU time here (1.1 ms in 0.3), entity shadows about 0.26 ms (was 0.44) and
ambient occlusion about 0.12 ms (was 0.52). With the new 2 ray default the whole frame is 2.51 ms of GPU time against
2.25 ms for 0.3.0 at its 1 ray default, and 3.28 ms for 0.3.0 at 2 rays. Both columns were measured back to back.
Absolute figures move with the machine's state: an earlier session on the same machine measured everything about 1.8
times lower, with similar ratios. A slower GPU scales these up; the Low preset keeps 1 ray.

### Older number (0.1/0.2), one machine


Plain scene, RX 9070 XT, vsync off, frames per second: Sodium alone ~3000-3500; Low 1942; Medium 1678; High 1294;
Ultra 718. That is roughly 0.3 ms per frame at Medium on a fast GPU. It says nothing yet about low-end GPUs: the
shadow rays and the post pass are the parts that scale with resolution, so Low turns bloom, god rays, flare and entity
shadows off and shortens shadow rays to 24 blocks.
