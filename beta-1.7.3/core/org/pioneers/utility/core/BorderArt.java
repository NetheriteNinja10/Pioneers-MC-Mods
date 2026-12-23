package org.pioneers.utility.core;

/** The frame around an item in its 16 by 16 slot, drawn before the item so that the item stays on top. */
public final class BorderArt {
    private static final float SIDE = 16;

    private BorderArt() {
    }

    public static void draw(Canvas c, Config.BorderStyle st, int nameColour, float x, float y, double seconds) {
        double t = seconds * st.speed;
        float strength = st.opacity;
        if (st.animation == Config.BorderAnim.PULSE) strength *= (float) (0.6 + 0.4 * Math.sin(t * 3.4));
        float width = Math.max(0.25f, Math.min(3, st.thickness));
        boolean rainbow = st.colourFrom == Config.ColourFrom.RAINBOW;
        int base = (st.colourFrom == Config.ColourFrom.CUSTOM ? st.colour : nameColour) | 0xFF000000;
        if (rainbow) base = ItemStyles.rainbow(t * 0.25);
        int low = (st.colour2 >>> 24) != 0 && !rainbow ? st.colour2 | 0xFF000000 : base;
        Paint paint = new Paint(base, low, rainbow, st.animation == Config.BorderAnim.CHASE, t, strength);
        // segments are only needed when the colour changes along the edge
        boolean plain = base == low && !rainbow && !paint.chase;

        if (st.fill > 0) c.fill(x, y, x + SIDE, y + SIDE, ItemStyles.alpha(base, st.fill * strength));
        switch (st.shape == null ? Config.BorderShape.FRAME : st.shape) {
            case FRAME -> ring(c, x, y, SIDE, width, 0, paint, plain, 1);
            case ROUNDED -> ring(c, x, y, SIDE, width, width, paint, plain, 1);
            case DOUBLE -> {
                ring(c, x, y, SIDE, width * 0.75f, 0, paint, plain, 1);
                ring(c, x + width * 1.5f, y + width * 1.5f, SIDE - width * 3, width * 0.5f, 0, paint, plain, 0.6f);
            }
            case GLOW -> {
                for (int i = 0; i < 4; i++) {
                    ring(c, x + i * width * 0.8f, y + i * width * 0.8f, SIDE - i * width * 1.6f, width * 0.8f, 0,
                            paint, plain, 0.85f - i * 0.22f);
                }
            }
            case CORNERS -> {
                float arm = 5;
                for (int corner = 0; corner < 4; corner++) {
                    boolean right = (corner & 1) != 0, bottom = (corner & 2) != 0;
                    float cx = right ? x + SIDE - arm : x, cy = bottom ? y + SIDE - width : y;
                    int colour = paint.at(corner == 0 ? 0 : corner == 1 ? 0.25f : corner == 3 ? 0.5f : 0.75f, bottom ? 1 : 0, 1);
                    c.fill(cx, cy, cx + arm, cy + width, colour);
                    float vx = right ? x + SIDE - width : x, vy = bottom ? y + SIDE - arm : y + width;
                    c.fill(vx, vy, vx + width, vy + arm - width, colour);
                }
            }
            case UNDERLINE -> {
                for (int i = 0; i < SIDE; i++) {
                    c.fill(x + i, y + SIDE - width * 1.6f, x + i + 1, y + SIDE, paint.at(i / (SIDE * 4) + 0.5f, 1, 1));
                }
            }
        }
    }

    private record Paint(int top, int bottom, boolean rainbow, boolean chase, double t, float strength) {
        /** around: how far round the edge, 0..1 from the top left; down: 0 at the top, 1 at the bottom */
        int at(float around, float down, float share) {
            int colour = rainbow ? ItemStyles.rainbow(around - t * 0.25) : ItemStyles.mix(top, bottom, down);
            float a = strength * share;
            if (chase) {
                double head = t * 0.6 % 1.0;
                double behind = (head - around + 1) % 1.0; // how far behind the running light this spot is
                float light = (float) Math.max(0, 1 - behind / 0.35);
                colour = ItemStyles.mix(colour, 0xFFFFFFFF, light * light);
                a *= 0.45f + 0.55f * light;
            }
            return ItemStyles.alpha(colour, a);
        }
    }

    /** the four edges of a square; cut: how much is left off each corner */
    private static void ring(Canvas c, float x, float y, float side, float width, float cut, Paint paint, boolean plain,
            float share) {
        if (plain) {
            int colour = paint.at(0, 0, share);
            c.fill(x + cut, y, x + side - cut, y + width, colour);
            c.fill(x + cut, y + side - width, x + side - cut, y + side, colour);
            c.fill(x, y + Math.max(width, cut), x + width, y + side - Math.max(width, cut), colour);
            c.fill(x + side - width, y + Math.max(width, cut), x + side, y + side - Math.max(width, cut), colour);
            return;
        }
        int parts = 12;
        float step = side / parts;
        for (int i = 0; i < parts; i++) {
            float a = i * step, b = a + step;
            float from = Math.max(a, cut), to = Math.min(b, side - cut);
            if (to > from) {
                c.fill(x + from, y, x + to, y + width, paint.at(i / (parts * 4f), 0, share));
                c.fill(x + from, y + side - width, x + to, y + side, paint.at(0.75f - (i + 1) / (parts * 4f), 1, share));
            }
            from = Math.max(a, Math.max(width, cut));
            to = Math.min(b, side - Math.max(width, cut));
            if (to > from) {
                float down = (i + 0.5f) / parts;
                c.fill(x + side - width, y + from, x + side, y + to, paint.at(0.25f + i / (parts * 4f), down, share));
                c.fill(x, y + from, x + width, y + to, paint.at(1 - (i + 1) / (parts * 4f), down, share));
            }
        }
    }
}
