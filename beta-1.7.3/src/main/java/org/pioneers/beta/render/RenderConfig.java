package org.pioneers.beta.render;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.pioneers.beta.Beta;
import org.pioneers.utility.core.Opt;

/** The renderer's settings, shown on the menu's Renderer page. */
public final class RenderConfig {
    public static final class Data {
        @Opt(value = "Pioneers renderer", note = "off draws the game as it was")
        public boolean enabled = true;
        @Opt("Coloured block light")
        public boolean colouredLight = true;
        @Opt(value = "Light stacking", note = "lights near each other shine further", max = 1)
        public float lightStacking = 1f;
        @Opt("Held and dropped lights")
        public boolean dynamicLights = true;
        @Opt(value = "Light pixels per block", note = "0 is smooth", max = 16, step = 1)
        public int lightPixels = 16;
        @Opt(value = "Sky light colour", note = "by time of day and weather")
        public boolean skyLight = true;
        @Opt("Sun and moon shadows")
        public boolean shadows = true;
        @Opt("Entity shadows")
        public boolean entityShadows = true;
        @Opt(value = "Shadow strength", max = 0.9f)
        public float shadowStrength = 0.5f;
        @Opt(value = "Shadow rays", min = 1, max = 6, step = 1)
        public int shadowRays = 2;
        @Opt(value = "Shadow softness", max = 0.1f, step = 0.005f)
        public float shadowSoftness = 0.03f;
        @Opt(value = "Shadow distance", min = 8, max = 96, step = 4)
        public int shadowDistance = 48;
        @Opt(value = "Shadow pixels per block", note = "0 is smooth", max = 16, step = 1)
        public int shadowPixels = 16;
        @Opt("Water waves and reflections")
        public boolean water = true;
        @Opt(value = "Water strength", max = 1)
        public float waterStrength = 0.4f;
        @Opt("Swirling nether portals")
        public boolean netherPortal = true;
        @Opt("Bigger sun and moon")
        public boolean bigSun = false;
        @Opt("Bloom")
        public boolean bloom = true;
        @Opt(value = "Bloom strength", max = 1)
        public float bloomStrength = 0.35f;
        @Opt(value = "Bloom threshold", min = 0.4f, max = 1)
        public float bloomThreshold = 0.8f;
        @Opt("Light shafts")
        public boolean godRays = true;
        @Opt(value = "Light shaft strength", max = 1)
        public float godRayStrength = 0.5f;
        @Opt("Atmospheric haze")
        public boolean haze = true;
        @Opt(value = "Haze strength", max = 2)
        public float hazeStrength = 1f;
        @Opt("Ambient occlusion")
        public boolean ambientOcclusion = true;
        @Opt(value = "Occlusion strength", max = 1)
        public float aoStrength = 0.5f;
        @Opt("Colour grading")
        public boolean grading = true;
        @Opt(value = "Exposure", min = 0.5f, max = 1.8f)
        public float exposure = 1f;
        @Opt(value = "Contrast", min = 0.8f, max = 1.4f, step = 0.01f)
        public float contrast = 1.06f;
        @Opt(value = "Saturation", max = 2)
        public float saturation = 1.1f;
        @Opt(value = "Vignette", max = 0.6f, step = 0.02f)
        public float vignette = 0.12f;
        @Opt("Colour fringes")
        public boolean chromatic = false;
        @Opt("Film grain")
        public boolean grain = false;
        @Opt(value = "Render at a lower resolution", note = "and scale up to the window")
        public boolean upscaling = false;
        @Opt(value = "Render scale", min = 0.33f, max = 1, step = 0.01f)
        public float renderScale = 0.67f;
        @Opt("FSR 1.0 upscaling and sharpening")
        public boolean fsr = true;
        @Opt(value = "Sharpness", max = 1)
        public float sharpness = 0.8f;
    }

    public static Data settings = new Data();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private RenderConfig() {
    }

    private static Path file() {
        return Beta.configDir().resolve("renderer.json");
    }

    public static void load() {
        try {
            if (Files.exists(file())) {
                Data read = GSON.fromJson(Files.readString(file()), Data.class);
                if (read != null) settings = read;
            }
        } catch (IOException | RuntimeException e) {
            Beta.LOGGER.warn("cannot read the renderer settings: {}", e.toString());
        }
    }

    public static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(settings));
        } catch (IOException e) {
            Beta.LOGGER.warn("cannot save the renderer settings: {}", e.toString());
        }
    }

    /** LOW, MEDIUM, HIGH or ULTRA: the settings that cost something. */
    public static void preset(String name) {
        Data d = settings;
        int level = java.util.List.of("LOW", "MEDIUM", "HIGH", "ULTRA").indexOf(name);
        d.enabled = true;
        d.colouredLight = d.dynamicLights = d.skyLight = d.water = d.grading = true;
        d.shadows = level >= 1;
        d.entityShadows = level >= 2;
        d.shadowRays = level >= 3 ? 4 : level >= 2 ? 2 : 1;
        d.shadowDistance = level >= 3 ? 72 : level >= 2 ? 48 : 32;
        d.bloom = level >= 1;
        d.godRays = level >= 2;
        d.haze = level >= 1;
        d.ambientOcclusion = level >= 2;
        save();
    }
}
