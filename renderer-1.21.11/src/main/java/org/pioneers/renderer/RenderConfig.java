package org.pioneers.renderer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Quality presets and per-feature toggles (config/pioneers_renderer/renderer.json). */
public final class RenderConfig {
    public enum Preset { LOW, MEDIUM, HIGH, ULTRA }

    /** The widest penumbra either settings screen offers. */
    public static final float MAX_SOFTNESS = 0.1f;

    /** Bumped when a default changes; see {@link #migrate}. */
    private static final int VERSION = 4;

    public static final class Data implements Cloneable {
        /** A copy to change for one frame; every setting is a plain value, so this is enough. */
        public Data copy() {
            try {
                return (Data) clone();
            } catch (CloneNotSupportedException e) {
                throw new AssertionError(e);
            }
        }

        /** The config file's version, so defaults that changed can be moved on for existing files. */
        public int version = VERSION;
        /** The master switch: off restores the unmodified (vanilla or plain Sodium) renderer. */
        public boolean enabled = true;
        public String preset = "MEDIUM";
        /** Time of day, weather and dimension aware colour of the sky light. */
        public boolean skyLight = true;
        /** The End gets its own sky, and a star that lights it and casts shadows. */
        public boolean endAtmosphere = true;
        /** A larger black hole that bends the sky around it and throws out jets. */
        public boolean endDramatic = false;
        /** The Eventide galaxy gets its own sky, a black hole that bends light, and light from its stars. */
        public boolean eventide = true;
        /** How strongly its stars, disc and jets glow and move: 0 is calm, 1 the full effect. */
        public float eventideGlow = 1f;
        /** 0 to 3: how finely light around the black hole is followed. */
        public int eventideDetail = 1;
        /** Depth, swirling light and sparks for end portals and gateways. */
        public boolean endPortalEffect = true;
        /** How many of the particles above an end portal are made: 1 all of them (smoke and sparks), 0 none. */
        public float endPortalParticles = 1f;
        /** Nether portals become a swirling violet depth with a glowing rim. */
        public boolean netherPortalEffect = true;
        /** More stars, a faint band of them and far-off planets at night. */
        public boolean nightSky = true;
        /** The sun and moon drawn several times larger, and larger still near the horizon. */
        public boolean dramaticSky = false;
        /** a faint violet glow around crying obsidian */
        public boolean cryingAura = true;
        public boolean shadows = true;
        /** Shadows past the ray traced ones, out to Voxy's terrain. */
        public boolean farShadows = true;
        /** Crying obsidian glows from far away. */
        public boolean farGlow = true;
        /** Entities cast shadows too (their bounding boxes). */
        public boolean entityShadows = true;
        /** Entity shadows follow the shape of the model; off uses the bounding box. */
        public boolean entityModelShadows = true;
        /** Rays per terrain pixel for sun shadows; extra rays are only traced near shadow edges. */
        public int shadowRays = 2;
        /** How far, in blocks, a shadow ray travels. */
        public int shadowDistance = 48;
        public float shadowStrength = 0.5f;
        /** Shadow texels per block; 0 is smooth, 2 to 16 gives blocky pixel shadows. */
        public int shadowPixels = 16;
        /** Block, moving and entity light in texels per block, like the shadows; 0 is smooth. */
        public int lightPixels = 16;
        /** Light blocks near each other shine further and brighter; 0 is off, 1 the full effect. */
        public float lightStacking = 1f;
        /** Above 1, barely shadowed surfaces stay close to their lit brightness. */
        public float shadowEdge = 1.6f;
        /** Penumbra width: 0 is hard, 0.05 is a soft edge that grows with the distance to the blocker. */
        public float shadowSoftness = 0.04f;
        /** Shadows fade out towards this distance in blocks and are not computed past it. */
        public int shadowFade = 96;

        /** Glow around bright parts of the picture. */
        public boolean bloom = true;
        public float bloomStrength = 0.35f;
        public float bloomThreshold = 0.8f;
        public int bloomLevels = 4;
        /** Light shafts through gaps in terrain and trees. */
        public boolean godRays = true;
        public float godRayStrength = 0.5f;
        public int godRaySteps = 24;
        public boolean lensFlare = true;
        public float flareStrength = 0.8f;
        /** Atmospheric haze, warmed towards the sun. */
        public boolean fog = true;
        public float fogStrength = 1.0f;
        /** Water: waves, fresnel sky reflection and sun glints. */
        public boolean water = true;
        /** Reflection, ripple and glint strength: 0 is flat vanilla water, 1 is strong. */
        public float waterStrength = 0.4f;
        /** Lay the water texture over the surface at an angle, so its one block repeat does not show. */
        public boolean waterDetile = true;
        /** Armor trims glow in the dark. */
        public boolean trimGlow = true;
        /** 0 is vanilla lighting, 1 is full brightness. */
        public float trimGlowStrength = 0.7f;
        /** Tone mapping and colour grading. */
        public boolean grading = true;
        public float exposure = 1.0f;
        public float contrast = 1.06f;
        public float saturation = 1.1f;
        public float vignette = 0.12f;
        /** Screen space ambient occlusion: darkens creases and where blocks meet (about 8 depth reads a pixel). */
        public boolean ambientOcclusion = true;
        public float aoStrength = 0.6f;
        /** Colour fringes towards the screen edges (off by default; nearly free). */
        public boolean chromatic = false;
        public float chromaticStrength = 0.5f;
        /** Film grain (off by default; nearly free). */
        public boolean grain = false;
        public float grainStrength = 0.4f;

        /** Draw the world smaller and scale it up to the window (off by default). */
        public boolean upscaling = false;
        /** The world's size as a fraction of the window's: 0.67 is FSR's Quality mode, 0.5 its Performance mode. */
        public float renderScale = 0.67f;
        /** FSR 1.0 (edge adaptive) for the scale up and the sharpening; off is a plain bilinear stretch. */
        public boolean fsr = true;
        /** FSR's contrast adaptive sharpening after the scale up: 0 is off, 1 the strongest. */
        public float sharpness = 0.8f;

        /** Between real frames show the last one turned to the player's view instead of drawing the world (off by default). */
        public boolean reprojection = false;
        /** How many frames in a row are made that way between two real ones. */
        public int generatedFrames = 1;
    }

    public static Data settings = new Data();

    private RenderConfig() {
    }

    private static Path file() {
        return PioneersRenderer.configDir().resolve("renderer.json");
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static void load() {
        try {
            Path file = file();
            if (Files.exists(file)) {
                JsonObject json = GSON.fromJson(Files.readString(file), JsonObject.class);
                if (json != null) {
                    Data read = GSON.fromJson(json, Data.class);
                    // files written before the version field existed would otherwise take its current default
                    if (!json.has("version")) read.version = 1;
                    settings = migrate(read);
                }
            }
        } catch (IOException | RuntimeException e) {
            PioneersRenderer.LOGGER.error("Could not read {}; using defaults", file(), e);
        }
        save();
    }

    /** Moves an older file to the current defaults: only values still equal to the old default change. */
    private static Data migrate(Data read) {
        if (read.version < 4) {
            // 4 was the first default, 8 came with the Low preset; other values are the player's own choice
            if (read.shadowPixels == 4 || (read.shadowPixels == 8 && "LOW".equals(read.preset))) read.shadowPixels = 16;
            if (read.shadowRays == 1 && !"LOW".equals(read.preset)) read.shadowRays = 2;
        }
        read.version = VERSION;
        read.shadowRays = Math.max(1, Math.min(8, read.shadowRays));
        read.shadowSoftness = Math.max(0f, Math.min(MAX_SOFTNESS, read.shadowSoftness));
        read.renderScale = Math.max(0.33f, Math.min(1f, read.renderScale));
        read.sharpness = Math.max(0f, Math.min(1f, read.sharpness));
        read.eventideGlow = Math.max(0f, Math.min(1.5f, read.eventideGlow));
        read.eventideDetail = Math.max(0, Math.min(3, read.eventideDetail));
        read.generatedFrames = Math.max(1, Math.min(3, read.generatedFrames));
        return read;
    }

    public static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(settings));
        } catch (IOException e) {
            PioneersRenderer.LOGGER.error("Could not write {}", file(), e);
        }
    }

    /** Sets every quality knob and feature toggle from a preset. */
    public static void apply(Preset preset) {
        Data d = settings;
        d.preset = preset.name();
        d.skyLight = true;
        d.shadows = true;
        d.fog = true;
        d.grading = true;
        d.water = true;
        d.ambientOcclusion = preset != Preset.LOW;
        d.eventideDetail = preset.ordinal();
        switch (preset) {
            case LOW -> {
                d.shadowPixels = 16;
                d.lightPixels = 16;
                d.shadowRays = 1;
                d.shadowDistance = 24;
                d.entityShadows = false;
                d.bloom = false;
                d.bloomLevels = 3;
                d.godRays = false;
                d.godRaySteps = 12;
                d.lensFlare = false;
            }
            case MEDIUM -> {
                d.shadowPixels = 16;
                d.lightPixels = 16;
                d.shadowRays = 2;
                d.shadowDistance = 48;
                d.entityShadows = true;
                d.bloom = true;
                d.bloomLevels = 4;
                d.godRays = true;
                d.godRaySteps = 16;
                d.lensFlare = true;
            }
            case HIGH -> {
                d.shadowPixels = 16;
                d.lightPixels = 16;
                d.shadowRays = 2;
                d.shadowDistance = 64;
                d.entityShadows = true;
                d.bloom = true;
                d.bloomLevels = 4;
                d.godRays = true;
                d.godRaySteps = 24;
                d.lensFlare = true;
            }
            case ULTRA -> {
                d.shadowPixels = 16;
                d.lightPixels = 16;
                d.shadowRays = 4;
                d.shadowDistance = 96;
                d.entityShadows = true;
                d.bloom = true;
                d.bloomLevels = 4;
                d.godRays = true;
                d.godRaySteps = 40;
                d.lensFlare = true;
            }
        }
        save();
    }
}
