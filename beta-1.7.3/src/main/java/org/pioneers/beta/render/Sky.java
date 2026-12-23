package org.pioneers.beta.render;

import net.minecraft.world.World;

/** Where the sun or moon stands, the colour its light has, and how sharp the shadows it throws are. */
final class Sky {
    float x, y = 1, z;
    float strength;
    float tintR = 1, tintG = 1, tintB = 1;
    /** the sun itself, for the glare and the light shafts; below the horizon at night. Beta's goes over along Z */
    float sunY = 1, sunZ;
    float daylight = 1;

    void update(World world, float tickDelta) {
        double angle = world.getTime(tickDelta) * Math.PI * 2;
        sunY = (float) Math.cos(angle);
        sunZ = (float) Math.sin(angle);
        float rain = world.getRainGradient(tickDelta);
        boolean night = sunY < 0;
        x = 0;
        y = night ? -sunY : sunY;
        z = night ? -sunZ : sunZ;
        // shadows fade through sunrise and sunset, and under cloud; the moon's are fainter
        strength = world.dimension.isNether ? 0 : smooth(0.04f, 0.3f, y) * (1 - rain * 0.9f) * (night ? 0.55f : 1);
        daylight = smooth(-0.12f, 0.2f, sunY);
        float low = 1 - smooth(0.05f, 0.45f, Math.abs(sunY));
        float r = mix(0.72f, 1.02f, daylight), g = mix(0.84f, 1.0f, daylight), b = mix(1.22f, 0.97f, daylight);
        r = mix(r, 1.22f, low * 0.8f);
        g = mix(g, 0.86f, low * 0.8f);
        b = mix(b, 0.66f, low * 0.8f);
        tintR = mix(r, 0.86f, rain);
        tintG = mix(g, 0.89f, rain);
        tintB = mix(b, 0.96f, rain);
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float smooth(float from, float to, float v) {
        float t = Math.max(0, Math.min(1, (v - from) / (to - from)));
        return t * t * (3 - 2 * t);
    }
}
