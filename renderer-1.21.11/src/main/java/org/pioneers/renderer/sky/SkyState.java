package org.pioneers.renderer.sky;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.pioneers.renderer.RenderConfig;

/**
 * What the sky is doing this frame, as numbers the shaders can use: the colour of sky light by time of day and
 * weather, and the direction and strength of the main light (the sun by day, the moon by night).
 * The End is lit by its collapsed star (see {@link EndSky}); other dimensions without a sky get a neutral tint and
 * no shadows.
 */
public final class SkyState {
    /** Multiplier for the sky part of the light map. */
    public static final float[] TINT = {1, 1, 1};
    /** Unit vector towards the main light. */
    public static final float[] LIGHT_DIRECTION = {0, 1, 0};
    /** 0 to 1: how much direct light the main light gives right now. */
    public static float strength;
    /** Sun elevation, -1 to 1, for effects that follow the sun. */
    public static float sunHeight;
    public static boolean hasSky;
    /** In the End with its light on. */
    public static boolean end;
    /** Extra light on surfaces that face the main light, used in the End only. */
    public static final float[] KEY = {0, 0, 0};
    /** The colour of the sky overhead, for reflections. */
    public static final float[] SKY_COLOR = {0.5f, 0.7f, 1f};

    private static final float[] NOON = {1.00f, 0.98f, 0.93f};
    private static final float[] HORIZON = {1.00f, 0.62f, 0.38f};
    private static final float[] MOON = {0.62f, 0.74f, 1.00f};
    // the End's own light is flat and greenish: dim and cool it, and give back brightness from the star's side
    private static final float[] END_AMBIENT = {0.56f, 0.50f, 0.82f};
    private static final float[] END_KEY = {0.80f, 0.70f, 0.56f};

    private SkyState() {
    }

    /**
     * How much larger the sun's or moon's square is drawn when the dramatic sky is on: about three times, and up to
     * twice as much again as it nears the horizon.
     */
    public static float disc(boolean sun) {
        if (!RenderConfig.settings.dramaticSky || !org.pioneers.renderer.PioneersRenderer.enabled()) return 1;
        float height = sun ? sunHeight : -sunHeight;
        float low = 1 - Mth.clamp(Math.abs(height), 0, 1);
        return 3f + 3f * low * low;
    }

    /** Whether the main light casts shadows right now. */
    public static boolean casts() {
        return (hasSky || end) && strength > 0.01f;
    }

    public static void update(ClientLevel level, net.minecraft.world.phys.Vec3 camera, float partialTick) {
        vanilla(level, camera, partialTick);
        float[] sunlight = org.pioneers.renderer.scene.Scenes.sunlight();
        for (int i = 0; i < 3; i++) TINT[i] *= sunlight[i];
        float heading = org.pioneers.renderer.scene.Scenes.heading();
        if (heading != 0 && hasSky && !end) {
            // the same turn the sun is drawn with
            float sin = (float) Math.sin(Math.toRadians(heading)), cos = (float) Math.cos(Math.toRadians(heading));
            float x = LIGHT_DIRECTION[0], z = LIGHT_DIRECTION[2];
            LIGHT_DIRECTION[0] = x * cos + z * sin;
            LIGHT_DIRECTION[2] = z * cos - x * sin;
        }
    }

    private static void vanilla(ClientLevel level, net.minecraft.world.phys.Vec3 camera, float partialTick) {
        int overhead = level.environmentAttributes().getValue(EnvironmentAttributes.SKY_COLOR, camera);
        SKY_COLOR[0] = (overhead >> 16 & 255) / 255f;
        SKY_COLOR[1] = (overhead >> 8 & 255) / 255f;
        SKY_COLOR[2] = (overhead & 255) / 255f;
        hasSky = level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime();
        TINT[0] = TINT[1] = TINT[2] = 1;
        strength = 0;
        end = RenderConfig.settings.endAtmosphere
                && level.dimensionType().skybox() == net.minecraft.world.level.dimension.DimensionType.Skybox.END;
        for (int i = 0; i < 3; i++) KEY[i] = end ? END_KEY[i] : 0;
        if (org.pioneers.renderer.eventide.Eventide.on()) {
            // the End's kind of light, from the brightest star or the glow around the black hole
            end = true;
            hasSky = false;
            sunHeight = 0;
            strength = 1;
            for (int i = 0; i < 3; i++) {
                TINT[i] = org.pioneers.renderer.eventide.Eventide.DUSK[i];
                KEY[i] = org.pioneers.renderer.eventide.Eventide.KEY[i];
                LIGHT_DIRECTION[i] = org.pioneers.renderer.eventide.Eventide.KEY_DIRECTION[i];
            }
            return;
        }
        if (end) {
            sunHeight = 0;
            strength = 1;
            EndSky.update();
            for (int i = 0; i < 3; i++) {
                TINT[i] = END_AMBIENT[i];
                LIGHT_DIRECTION[i] = EndSky.STAR[i];
            }
            return;
        }
        if (!hasSky) return;
        double angle = Math.toRadians(level.environmentAttributes().getValue(EnvironmentAttributes.SUN_ANGLE, camera));
        float sx = (float) -Math.sin(angle), sy = (float) Math.cos(angle);
        sunHeight = sy;
        // sun by day, moon by night, blended through dusk and dawn
        float day = (float) Mth.smoothstep(Mth.clamp((sy + 0.06f) / 0.26f, 0, 1));
        float dx = Mth.lerp(day, -sx, sx), dy = Mth.lerp(day, -sy, sy);
        float length = Mth.sqrt(dx * dx + dy * dy);
        LIGHT_DIRECTION[0] = dx / length;
        LIGHT_DIRECTION[1] = dy / length;
        LIGHT_DIRECTION[2] = 0;

        float low = 1 - (float) Mth.smoothstep(Mth.clamp(sy / 0.4f, 0, 1));
        float rain = level.getRainLevel(partialTick), storm = level.getThunderLevel(partialTick);
        float cloud = Math.max(rain, storm * 0.7f);
        float moon = 0.35f * net.minecraft.world.level.dimension.DimensionType.MOON_BRIGHTNESS_PER_PHASE[
                level.environmentAttributes().getValue(EnvironmentAttributes.MOON_PHASE, camera).index()];
        strength = Mth.lerp(day, moon, 1) * (1 - cloud * 0.85f);
        if (!RenderConfig.settings.skyLight) return;
        for (int i = 0; i < 3; i++) {
            float sun = Mth.lerp(low, NOON[i], HORIZON[i]);
            float colour = Mth.lerp(day, MOON[i], sun);
            float grey = (NOON[0] + NOON[1] + NOON[2]) / 3 * (0.9f - 0.2f * storm);
            TINT[i] = Mth.lerp(cloud * 0.6f, colour, grey);
        }
    }
}
