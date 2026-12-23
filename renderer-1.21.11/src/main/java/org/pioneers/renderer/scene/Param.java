package org.pioneers.renderer.scene;

import org.pioneers.renderer.RenderConfig;

/** Everything a scene can set. The name is what is saved, so renaming one loses it from saved scenes. */
public enum Param {
    TIME(Group.WORLD, "Time of day", 0, 24000, 50, Kind.TIME),
    SUN_HEADING(Group.WORLD, "Sun direction", -180, 180, 5, Kind.DEGREES),
    RAIN(Group.WORLD, "Rain", 0, 1, 0.05f, Kind.PERCENT),
    FOV(Group.WORLD, "Field of view", 10, 120, 1, Kind.DEGREES),

    SHADOW_STRENGTH(Group.LIGHT, "Shadow darkness", 0, 1, 0.05f, Kind.PERCENT),
    SHADOW_SOFTNESS(Group.LIGHT, "Shadow softness", 0, RenderConfig.MAX_SOFTNESS, 0.005f, Kind.NUMBER),
    SHADOW_PIXELS(Group.LIGHT, "Shadow pixels", 0, 32, 2, Kind.PIXELS),
    LIGHT_PIXELS(Group.LIGHT, "Light pixels", 0, 32, 2, Kind.PIXELS),
    SUN_RED(Group.LIGHT, "Sunlight red", 0, 2, 0.05f, Kind.PERCENT),
    SUN_GREEN(Group.LIGHT, "Sunlight green", 0, 2, 0.05f, Kind.PERCENT),
    SUN_BLUE(Group.LIGHT, "Sunlight blue", 0, 2, 0.05f, Kind.PERCENT),
    CREASES(Group.LIGHT, "Corner shading", 0, 1, 0.05f, Kind.PERCENT),

    EXPOSURE(Group.PICTURE, "Exposure", 0.3f, 2.5f, 0.05f, Kind.PERCENT),
    CONTRAST(Group.PICTURE, "Contrast", 0.7f, 1.5f, 0.02f, Kind.PERCENT),
    SATURATION(Group.PICTURE, "Saturation", 0, 2, 0.05f, Kind.PERCENT),
    VIGNETTE(Group.PICTURE, "Vignette", 0, 0.6f, 0.02f, Kind.PERCENT),
    BLOOM(Group.PICTURE, "Bloom", 0, 1.5f, 0.05f, Kind.PERCENT),
    GOD_RAYS(Group.PICTURE, "God rays", 0, 1.5f, 0.05f, Kind.PERCENT),
    FLARE(Group.PICTURE, "Lens flare", 0, 1.5f, 0.05f, Kind.PERCENT),
    HAZE(Group.PICTURE, "Haze", 0, 3, 0.05f, Kind.PERCENT),
    FRINGES(Group.PICTURE, "Colour fringes", 0, 1, 0.05f, Kind.PERCENT),
    GRAIN(Group.PICTURE, "Film grain", 0, 1, 0.05f, Kind.PERCENT);

    public enum Group { WORLD, LIGHT, PICTURE }

    private enum Kind { TIME, DEGREES, PERCENT, NUMBER, PIXELS }

    public final Group group;
    public final String label;
    public final float min, max, step;
    private final Kind kind;

    Param(Group group, String label, float min, float max, float step, Kind kind) {
        this.group = group;
        this.label = label;
        this.min = min;
        this.max = max;
        this.step = step;
        this.kind = kind;
    }

    public float clamp(float value) {
        return Math.max(min, Math.min(max, Math.round(value / step) * step));
    }

    public String format(float value) {
        return switch (kind) {
            case TIME -> {
                // the day starts at 6 in the morning
                int minutes = Math.round((value / 1000f + 6) % 24 * 60);
                yield String.format("%02d:%02d", minutes / 60 % 24, minutes % 60);
            }
            case DEGREES -> Math.round(value) + "°";
            case PERCENT -> Math.round(value * 100) + "%";
            case NUMBER -> String.format("%.3f", value);
            case PIXELS -> value < 1 ? "smooth" : Math.round(value) + "px";
        };
    }

    /**
     * Between two values. Direction goes the short way round. Time runs forward, as a time lapse would (day to night
     * through sunset), unless going back is a matter of a few hours.
     */
    public float mix(float a, float b, float t) {
        float d = b - a;
        if (this == TIME) {
            d = (d % 24000 + 24000) % 24000;
            if (d > 18000) d -= 24000;
            return ((a + d * t) % 24000 + 24000) % 24000;
        }
        if (this == SUN_HEADING) {
            d -= 360 * Math.round(d / 360);
            float v = a + d * t;
            return v > 180 ? v - 360 : v < -180 ? v + 360 : v;
        }
        return a + d * t;
    }

    /** What the player's own settings have, for a value the scene does not set. World values come from {@link Scenes}. */
    float ofSettings(RenderConfig.Data d) {
        return switch (this) {
            case SHADOW_STRENGTH -> d.shadows ? d.shadowStrength : 0;
            case SHADOW_SOFTNESS -> d.shadowSoftness;
            case SHADOW_PIXELS -> d.shadowPixels;
            case LIGHT_PIXELS -> d.lightPixels;
            case SUN_RED, SUN_GREEN, SUN_BLUE -> 1;
            case CREASES -> d.ambientOcclusion ? d.aoStrength : 0;
            case EXPOSURE -> d.grading ? d.exposure : 1;
            case CONTRAST -> d.grading ? d.contrast : 1;
            case SATURATION -> d.grading ? d.saturation : 1;
            case VIGNETTE -> d.grading ? d.vignette : 0;
            case BLOOM -> d.bloom ? d.bloomStrength : 0;
            case GOD_RAYS -> d.godRays ? d.godRayStrength : 0;
            case FLARE -> d.lensFlare ? d.flareStrength : 0;
            case HAZE -> d.fog ? d.fogStrength : 0;
            case FRINGES -> d.chromatic ? d.chromaticStrength : 0;
            case GRAIN -> d.grain ? d.grainStrength : 0;
            case TIME, SUN_HEADING, RAIN, FOV -> 0;
        };
    }

    /** Puts a scene's value into a copy of the settings. */
    void apply(RenderConfig.Data d, float v) {
        switch (this) {
            case SHADOW_STRENGTH -> {
                d.shadows = v > 0;
                d.shadowStrength = v;
            }
            case SHADOW_SOFTNESS -> d.shadowSoftness = v;
            case SHADOW_PIXELS -> d.shadowPixels = Math.round(v);
            case LIGHT_PIXELS -> d.lightPixels = Math.round(v);
            case CREASES -> {
                d.ambientOcclusion = v > 0;
                d.aoStrength = v;
            }
            case EXPOSURE -> d.exposure = v;
            case CONTRAST -> d.contrast = v;
            case SATURATION -> d.saturation = v;
            case VIGNETTE -> d.vignette = v;
            case BLOOM -> {
                d.bloom = v > 0;
                d.bloomStrength = v;
            }
            case GOD_RAYS -> {
                d.godRays = v > 0;
                d.godRayStrength = v;
            }
            case FLARE -> {
                d.lensFlare = v > 0;
                d.flareStrength = v;
            }
            case HAZE -> {
                d.fog = v > 0;
                d.fogStrength = v;
            }
            case FRINGES -> {
                d.chromatic = v > 0;
                d.chromaticStrength = v;
            }
            case GRAIN -> {
                d.grain = v > 0;
                d.grainStrength = v;
            }
            case TIME, SUN_HEADING, RAIN, FOV, SUN_RED, SUN_GREEN, SUN_BLUE -> {
            }
        }
    }

    /** The picture settings only work with grading on; a scene that sets one turns it on with the others neutral. */
    boolean grades() {
        return this == EXPOSURE || this == CONTRAST || this == SATURATION || this == VIGNETTE;
    }
}
