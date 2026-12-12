package org.pioneers.utility.core;

/** A circle on the ground around the player at attack reach, and a second one for how far a spear reaches. */
public final class HitRange {
    private static final int STEPS = 96;
    /** what a vanilla spear reaches, for showing its circle with none in hand */
    private static final float SPEAR = 4.5f;

    private HitRange() {
    }

    public static boolean active() {
        return Config.data.hitRange.enabled;
    }

    /** (x,y,z) is the player's feet; reach and spear are what the game says, spear 0 with no spear in hand */
    public static void render(Fx.Sink out, double x, double y, double z, float reach, float spear) {
        Config.HitRange cfg = Config.data.hitRange;
        if (!cfg.enabled) return;
        ring(out, x, y + 0.04, z, reach, cfg.width, cfg.colour);
        if (!cfg.spear) return;
        float far = spear > 0 ? spear : cfg.spearOnlyHeld ? 0 : SPEAR;
        if (far > 0) ring(out, x, y + 0.05, z, far, cfg.width, cfg.spearColour);
    }

    private static void ring(Fx.Sink out, double x, double y, double z, float radius, float width, int argb) {
        for (int i = 0; i < STEPS; i++) {
            double a = i * Math.PI * 2 / STEPS, b = (i + 1) * Math.PI * 2 / STEPS;
            out.line(x + Math.cos(a) * radius, y, z + Math.sin(a) * radius,
                    x + Math.cos(b) * radius, y, z + Math.sin(b) * radius, width, argb);
        }
    }
}
