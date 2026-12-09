package org.pioneers.utility.core;

/**
 * Everything behind and around an item tooltip's text: shadow, background, border, line under the name, effects and the
 * item itself. The game still lays out and draws the text.
 */
public final class TooltipArt {
    private static final float PAD = 4;
    private static Game game;
    private static String soft;

    private TooltipArt() {
    }

    static void init(Game host) {
        game = host;
    }

    private record Box(float x0, float y0, float x1, float y1) {
        float w() {
            return x1 - x0;
        }

        float h() {
            return y1 - y0;
        }
    }

    /** x, y, w, h: where the game will put the text. */
    public static void draw(Canvas c, Config.TooltipStyle st, Game.Stack stack, float x, float y, float w, float h,
            double seconds) {
        double t = seconds * st.speed;
        Box box = new Box(x - PAD, y - PAD, x + w + PAD, y + h + PAD);
        int first = edgeColour(st, stack.colour(), t, 0);
        int second = edgeColour(st, stack.colour(), t, 1);

        for (int i = 3; i >= 1; i--) {
            c.fill(box.x0 - i + 2, box.y0 - i + 3, box.x1 + i + 2, box.y1 + i + 3, 0x16000000);
        }
        background(c, st, box, first, second, t);
        if (st.effect == Config.TooltipEffect.SWEEP) sweep(c, box, t, st.amount);
        frame(c, st.frame, box, first, second, t);
        if (st.divider && h > 14) divider(c, x, y + 10.5f, w, first);
        if (st.effect == Config.TooltipEffect.SPARKLES) sparkles(c, box, first, t, st.amount);
        if (st.effect == Config.TooltipEffect.EMBERS) embers(c, box, t, st.amount);
        if (st.effect == Config.TooltipEffect.END_MOTES) motes(c, box, first, t, st.amount);
        if (st.effect != null) extra(c, st.effect, box, first, second, t, st.amount);
        icon(c, st, stack, box, first, second, t);
    }

    private static int edgeColour(Config.TooltipStyle st, int nameColour, double t, int which) {
        if (st.colourFrom == Config.ColourFrom.RAINBOW) return ItemStyles.rainbow(t * 0.15 + which * 0.28);
        int first = (st.colourFrom == Config.ColourFrom.CUSTOM ? st.colour : nameColour) | 0xFF000000;
        if (which == 0) return first;
        return (st.colour2 >>> 24) != 0 ? st.colour2 | 0xFF000000 : ItemStyles.mix(first, 0xFF000000, 0.55f);
    }

    private static float random(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) >>> 8) / (float) (1 << 24);
    }

    private static void gradient(Canvas c, float x0, float y0, float x1, float y1, int top, int bottom) {
        gradient(c, x0, y0, x1, y1, top, bottom, 0);
    }

    /** cut: how many pixels the corners are notched by */
    private static void gradient(Canvas c, float x0, float y0, float x1, float y1, int top, int bottom, int cut) {
        float all = y1 - y0;
        if (cut > 0 && all > cut * 2 + 2) {
            for (int i = 0; i < cut; i++) {
                float inset = cut - i;
                c.fill(x0 + inset, y0 + i, x1 - inset, y0 + i + 1, ItemStyles.mix(top, bottom, (i + 0.5f) / all));
                c.fill(x0 + inset, y1 - i - 1, x1 - inset, y1 - i, ItemStyles.mix(top, bottom, 1 - (i + 0.5f) / all));
            }
            gradient(c, x0, y0 + cut, x1, y1 - cut, ItemStyles.mix(top, bottom, cut / all),
                    ItemStyles.mix(top, bottom, 1 - cut / all), 0);
            return;
        }
        int bands = Math.max(1, Math.min(48, (int) ((y1 - y0) / 2)));
        float step = (y1 - y0) / bands;
        for (int i = 0; i < bands; i++) {
            c.fill(x0, y0 + i * step, x1, i == bands - 1 ? y1 : y0 + (i + 1) * step,
                    ItemStyles.mix(top, bottom, bands == 1 ? 0 : i / (float) (bands - 1)));
        }
    }

    private static void background(Canvas c, Config.TooltipStyle st, Box box, int first, int second, double t) {
        if (st.background == Config.TooltipBackground.PICTURE && picture(c, st, box)) return;
        Config.TooltipBackground kind = st.background == null ? Config.TooltipBackground.PANEL : st.background;
        int cut = st.frame == Config.TooltipFrame.ROUNDED ? 2 : 0;
        if (kind == Config.TooltipBackground.GLASS) {
            gradient(c, box.x0, box.y0, box.x1, box.y1, ItemStyles.alpha(st.top, 0.5f), ItemStyles.alpha(st.bottom, 0.5f), cut);
            gradient(c, box.x0 + cut, box.y0, box.x1 - cut, box.y0 + box.h() * 0.4f, 0x24FFFFFF, 0x00FFFFFF);
            return;
        }
        if (kind == Config.TooltipBackground.SOLID) {
            gradient(c, box.x0, box.y0, box.x1, box.y1, st.top, st.top, cut);
            return;
        }
        gradient(c, box.x0, box.y0, box.x1, box.y1, st.top, st.bottom, cut);
        if (kind != Config.TooltipBackground.VOID) {
            pattern(c, kind, box, first, second, t);
            return;
        }
        // slow clouds of the border's two colours, and stars adrift in front of them
        float reach = Math.max(box.h() * 0.75f, 30);
        for (int i = 0; i < 4; i++) {
            float cx = box.x0 + box.w() * (float) (0.5 + 0.42 * Math.sin(t * (0.23 + 0.07 * i) + i * 1.9));
            float cy = box.y0 + box.h() * (float) (0.5 + 0.40 * Math.cos(t * (0.17 + 0.05 * i) + i * 2.7));
            glow(c, box, cx, cy, reach, ItemStyles.alpha(i % 2 == 0 ? first : second, 0.26f));
        }
        int stars = (int) Math.min(90, box.w() * box.h() / 220);
        for (int i = 0; i < stars; i++) {
            float depth = 0.3f + random(i, 3);
            float px = box.x0 + (float) ((random(i, 1) * box.w() + t * 2.5 * depth) % box.w());
            float py = box.y0 + random(i, 2) * box.h();
            float twinkle = (float) (0.5 + 0.5 * Math.sin(t * (1.5 + 3 * random(i, 4)) + i));
            float size = random(i, 5) > 0.9f ? 1 : 0.5f;
            c.fill(px, py, Math.min(box.x1, px + size), py + size,
                    ItemStyles.alpha(ItemStyles.mix(0xFFFFFFFF, first, random(i, 6) * 0.6f), 0.25f + 0.6f * twinkle));
        }
    }

    /** the user's own picture; false when there is none to show */
    private static boolean picture(Canvas c, Config.TooltipStyle st, Box box) {
        ImageStore.Loaded loaded = ImageStore.get("tooltips", st.picture, 512);
        if (loaded == null) return false;
        String texture = loaded.frame(true);
        float shape = loaded.aspect(), wanted = box.h() / box.w();
        switch (st.fit == null ? Config.PictureFit.COVER : st.fit) {
            case STRETCH -> c.image(texture, box.x0, box.y0, box.w(), box.h(), 0, 0, 1, 1);
            case COVER -> {
                float u = shape > wanted ? 1 : shape / wanted, v = shape > wanted ? wanted / shape : 1;
                c.image(texture, box.x0, box.y0, box.w(), box.h(), (1 - u) / 2, (1 - v) / 2, (1 + u) / 2, (1 + v) / 2);
            }
            case TILE -> {
                float tw = Math.max(16, Math.min(128, loaded.animation().width() / 2f)), th = tw * shape;
                for (float py = box.y0; py < box.y1; py += th) {
                    for (float px = box.x0; px < box.x1; px += tw) {
                        float w = Math.min(tw, box.x1 - px), h = Math.min(th, box.y1 - py);
                        c.image(texture, px, py, w, h, 0, 0, w / tw, h / th);
                    }
                }
            }
        }
        if (st.dim > 0) c.fill(box.x0, box.y0, box.x1, box.y1, Math.round(Math.min(1, st.dim) * 255) << 24);
        return true;
    }

    /** a soft round light, cut off at the edges of the box when one is given */
    private static void glow(Canvas c, Box clip, float cx, float cy, float radius, int argb) {
        blob(c, clip, cx, cy, radius, radius, argb);
    }

    /** a soft oval light with the given half sizes */
    private static void blob(Canvas c, Box clip, float cx, float cy, float rx, float ry, int argb) {
        if (soft == null) {
            int side = 64;
            int[] pixels = new int[side * side];
            for (int y = 0; y < side; y++) {
                for (int x = 0; x < side; x++) {
                    double d = Math.hypot(x - 31.5, y - 31.5) / 31.5;
                    double a = Math.max(0, 1 - d);
                    pixels[y * side + x] = (int) Math.round(255 * a * a) << 24 | 0xFFFFFF;
                }
            }
            soft = game.texture("tooltip/glow", side, side, pixels);
        }
        float x0 = cx - rx, y0 = cy - ry, x1 = cx + rx, y1 = cy + ry;
        float left = x0, top = y0, right = x1, bottom = y1;
        if (clip != null) {
            left = Math.max(x0, clip.x0);
            top = Math.max(y0, clip.y0);
            right = Math.min(x1, clip.x1);
            bottom = Math.min(y1, clip.y1);
        }
        if (right <= left || bottom <= top) return;
        float width = rx * 2, depth = ry * 2;
        c.image(soft, left, top, right - left, bottom - top, (left - x0) / width, (top - y0) / depth,
                (right - x0) / width, (bottom - y0) / depth, argb);
    }

    private static void outline(Canvas c, float x0, float y0, float x1, float y1, float width, int top, int bottom) {
        c.fill(x0, y0, x1, y0 + width, top);
        c.fill(x0, y1 - width, x1, y1, bottom);
        if (top == bottom) {
            c.fill(x0, y0 + width, x0 + width, y1 - width, top);
            c.fill(x1 - width, y0 + width, x1, y1 - width, top);
        } else {
            gradient(c, x0, y0 + width, x0 + width, y1 - width, top, bottom);
            gradient(c, x1 - width, y0 + width, x1, y1 - width, top, bottom);
        }
    }

    private static void frame(Canvas c, Config.TooltipFrame kind, Box b, int first, int second, double t) {
        if (kind == null || kind == Config.TooltipFrame.NONE) return;
        switch (kind) {
            case ROUNDED -> {
                rounded(c, b, first, second);
                return;
            }
            case BEVEL -> {
                bevel(c, b, first, second);
                return;
            }
            case DASHED -> {
                dashed(c, b, first, second, t);
                return;
            }
            case NEON -> {
                neon(c, b, first, second, t);
                return;
            }
            case BRACKETS -> {
                brackets(c, b, first, second);
                return;
            }
            case STITCH -> {
                stitch(c, b, first, second);
                return;
            }
            default -> {
            }
        }
        outline(c, b.x0 - 1, b.y0 - 1, b.x1 + 1, b.y1 + 1, 1, first, second);
        if (kind == Config.TooltipFrame.GLOW) {
            float pulse = (float) (0.75 + 0.25 * Math.sin(t * 2));
            for (int i = 1; i <= 4; i++) {
                float a = pulse * (0.34f - 0.07f * i);
                outline(c, b.x0 - 1 - i, b.y0 - 1 - i, b.x1 + 1 + i, b.y1 + 1 + i, 1,
                        ItemStyles.alpha(first, a), ItemStyles.alpha(second, a));
            }
            return;
        }
        if (kind != Config.TooltipFrame.DOUBLE && kind != Config.TooltipFrame.ORNATE) return;
        outline(c, b.x0 + 1, b.y0 + 1, b.x1 - 1, b.y1 - 1, 0.5f, ItemStyles.alpha(first, 0.45f),
                ItemStyles.alpha(second, 0.45f));
        if (kind != Config.TooltipFrame.ORNATE) return;

        float shine = (float) (0.5 + 0.5 * Math.sin(t * 2.4));
        int bright = ItemStyles.mix(first, 0xFFFFFFFF, 0.35f + 0.45f * shine);
        float[][] corners = {{b.x0 - 1, b.y0 - 1, 1, 1}, {b.x1 + 1, b.y0 - 1, -1, 1}, {b.x0 - 1, b.y1 + 1, 1, -1},
                {b.x1 + 1, b.y1 + 1, -1, -1}};
        for (float[] k : corners) {
            // arms running along both edges from a jewel set on the corner
            span(c, k[0] - k[2] * 2, k[1] - k[3] * 2, k[0] + k[2] * 12, k[1] - k[3], ItemStyles.alpha(first, 0.8f));
            span(c, k[0] - k[2] * 2, k[1] - k[3] * 2, k[0] - k[2], k[1] + k[3] * 12, ItemStyles.alpha(first, 0.8f));
            span(c, k[0] + k[2] * 12, k[1] - k[3] * 2.5f, k[0] + k[2] * 14, k[1] - k[3] * 0.5f, bright);
            span(c, k[0] - k[2] * 2.5f, k[1] + k[3] * 12, k[0] - k[2] * 0.5f, k[1] + k[3] * 14, bright);
            diamond(c, k[0], k[1], 3.5f, bright);
            diamond(c, k[0], k[1], 1.5f, second);
        }
        float middle = (b.x0 + b.x1) / 2;
        for (float edge : new float[] {b.y0 - 0.5f, b.y1 + 0.5f}) {
            diamond(c, middle, edge, 3, bright);
            diamond(c, middle, edge, 1.2f, second);
            c.fill(middle - 14, edge - 0.5f, middle - 5, edge + 0.5f, ItemStyles.alpha(bright, 0.7f));
            c.fill(middle + 5, edge - 0.5f, middle + 14, edge + 0.5f, ItemStyles.alpha(bright, 0.7f));
        }
    }

    /** a rectangle given by any two opposite corners */
    private static void span(Canvas c, float ax, float ay, float bx, float by, int argb) {
        c.fill(Math.min(ax, bx), Math.min(ay, by), Math.max(ax, bx), Math.max(ay, by), argb);
    }

    private static void diamond(Canvas c, float cx, float cy, float radius, int argb) {
        float step = 0.5f;
        for (float dy = -radius; dy < radius; dy += step) {
            float half = radius - Math.abs(dy + step / 2);
            c.fill(cx - half, cy + dy, cx + half, cy + dy + step, argb);
        }
    }

    private static void divider(Canvas c, float x, float y, float w, int colour) {
        int parts = 16;
        for (int i = 0; i < parts; i++) {
            float fade = (float) Math.sin(Math.PI * (i + 0.5) / parts);
            c.fill(x + w * i / parts, y, x + w * (i + 1) / parts, y + 0.5f, ItemStyles.alpha(colour, 0.15f + 0.75f * fade));
        }
    }

    /** a band of light that crosses the box now and then */
    private static void sweep(Canvas c, Box b, double t, float amount) {
        double phase = t * 0.35 % 1.0;
        if (phase > 0.45) return;
        float slant = b.h() * 0.6f;
        float head = b.x0 - 24 + (float) (phase / 0.45) * (b.w() + slant + 48) - slant;
        for (float y = b.y0; y < b.y1; y += 2) {
            float at = head + (b.y1 - y) * 0.6f;
            for (int i = 0; i < 3; i++) {
                float half = 12 - i * 4;
                float from = Math.max(b.x0, at - half), to = Math.min(b.x1, at + half);
                if (to > from) {
                    c.fill(from, y, to, Math.min(b.y1, y + 2), Math.min(255, Math.round(11 * amount)) << 24 | 0xFFFFFF);
                }
            }
        }
    }

    /** a point on the edge of the box, along: 0..1 clockwise from the top left */
    private static float[] edge(Box b, double along) {
        float around = 2 * (b.w() + b.h());
        float d = (float) ((along - Math.floor(along)) * around);
        if (d < b.w()) return new float[] {b.x0 + d, b.y0, 0, -1};
        d -= b.w();
        if (d < b.h()) return new float[] {b.x1, b.y0 + d, 1, 0};
        d -= b.h();
        if (d < b.w()) return new float[] {b.x1 - d, b.y1, 0, 1};
        return new float[] {b.x0, b.y1 - (d - b.w()), -1, 0};
    }

    private static void sparkles(Canvas c, Box b, int colour, double t, float amount) {
        int count = Math.round(12 * amount);
        for (int i = 0; i < count; i++) {
            double life = t * (0.5 + 0.4 * random(i, 1)) + random(i, 2);
            int round = (int) Math.floor(life);
            float age = (float) (life - round);
            float[] at = edge(b, random(i, round * 7 + 3));
            float push = (random(i, round * 7 + 4) - 0.5f) * 8;
            float px = at[0] + at[2] * push, py = at[1] + at[3] * push;
            float size = (float) Math.sin(Math.PI * age) * (1.5f + 2 * random(i, round * 7 + 5));
            int argb = ItemStyles.alpha(ItemStyles.mix(colour, 0xFFFFFFFF, 0.7f), (float) Math.sin(Math.PI * age));
            c.fill(px - size, py - 0.25f, px + size, py + 0.25f, argb);
            c.fill(px - 0.25f, py - size, px + 0.25f, py + size, argb);
        }
    }

    private static void embers(Canvas c, Box b, double t, float amount) {
        int count = Math.round(26 * amount);
        for (int i = 0; i < count; i++) {
            double life = t * (0.25 + 0.35 * random(i, 1)) + random(i, 2);
            int round = (int) Math.floor(life);
            float age = (float) (life - round);
            float px = b.x0 + random(i, round * 5 + 3) * b.w() + (float) Math.sin(age * 9 + i) * 3;
            float py = b.y1 + 2 - age * (b.h() + 14);
            float size = 0.5f + random(i, 4) * (1 - age);
            int argb = ItemStyles.alpha(ItemStyles.mix(0xFFFFD060, 0xFFE03010, age), 1 - age * age);
            c.fill(px, py, px + size, py + size, argb);
        }
    }

    private static void motes(Canvas c, Box b, int colour, double t, float amount) {
        int count = Math.round(34 * amount);
        for (int i = 0; i < count; i++) {
            double life = t * (0.18 + 0.3 * random(i, 1)) + random(i, 2);
            int round = (int) Math.floor(life);
            float age = (float) (life - round);
            float[] at = edge(b, random(i, round * 11 + 3));
            float away = 1 + age * (6 + 10 * random(i, 4));
            float px = at[0] + at[2] * away + (float) Math.sin(age * 7 + i) * 2;
            float py = at[1] + at[3] * away - age * 9;
            float size = 0.5f + 1.2f * random(i, 5) * (1 - age * 0.5f);
            int tone = i % 5 == 0 ? 0xFFFFFFFF : i % 2 == 0 ? colour : 0xFFB070FF;
            c.fill(px, py, px + size, py + size, ItemStyles.alpha(tone, (float) Math.sin(Math.PI * Math.min(1, age * 1.15))));
        }
        // two comets chasing each other round the border
        for (int comet = 0; comet < 2; comet++) {
            double head = t * 0.14 + comet * 0.5;
            for (int tail = 0; tail < 18; tail++) {
                float[] at = edge(b, head - tail * 0.006);
                float fade = 1 - tail / 18f;
                float size = 0.5f + 1.3f * fade;
                c.fill(at[0] + at[2] - size / 2, at[1] + at[3] - size / 2, at[0] + at[2] + size / 2, at[1] + at[3] + size / 2,
                        ItemStyles.alpha(ItemStyles.mix(colour, 0xFFFFFFFF, fade), fade));
            }
            float[] at = edge(b, head);
            glow(c, null, at[0], at[1], 7, ItemStyles.alpha(colour, 0.7f));
        }
    }

    /** texture and movement laid over the two shades of the background */
    private static void pattern(Canvas c, Config.TooltipBackground kind, Box b, int first, int second, double t) {
        int light = ItemStyles.alpha(0xFFFFFFFF, 0.1f), dark = ItemStyles.alpha(0xFF000000, 0.24f);
        switch (kind) {
            case STRIPES -> {
                for (float y = b.y0; y < b.y1; y += 2) {
                    float h = Math.min(2, b.y1 - y);
                    for (float x = b.x0 - 12 + (y - b.y0) % 12; x < b.x1; x += 12) {
                        if (x + 6 > b.x0) c.fill(Math.max(x, b.x0), y, Math.min(x + 6, b.x1), y + h, light);
                    }
                }
            }
            case GRID -> {
                for (float x = b.x0 + 8; x < b.x1; x += 8) c.fill(x, b.y0, x + 0.5f, b.y1, light);
                for (float y = b.y0 + 8; y < b.y1; y += 8) c.fill(b.x0, y, b.x1, y + 0.5f, light);
                float at = b.y0 + (float) (t * 0.3 % 1.0) * b.h();
                c.fill(b.x0, at, b.x1, at + 1, ItemStyles.alpha(first, 0.16f));
            }
            case CHECKER -> {
                int j = 0;
                for (float y = b.y0; y < b.y1; y += 5, j++) {
                    int i = 0;
                    for (float x = b.x0; x < b.x1; x += 5, i++) {
                        if ((i + j) % 2 == 0) c.fill(x, y, Math.min(x + 5, b.x1), Math.min(y + 5, b.y1), light);
                    }
                }
            }
            case BRICKS -> {
                int j = 0;
                for (float y = b.y0; y < b.y1; y += 7, j++) {
                    float bottom = Math.min(y + 7, b.y1);
                    for (float x = b.x0 - (j % 2) * 8; x < b.x1; x += 16) {
                        float x0 = Math.max(x, b.x0), x1 = Math.min(x + 16, b.x1);
                        if (x1 <= x0) continue;
                        float tone = random(j, (int) ((x - b.x0) / 16) + 40);
                        c.fill(x0, y, x1, bottom, ItemStyles.alpha(tone > 0.5f ? 0xFFFFFFFF : 0xFF000000, 0.02f + 0.05f * tone));
                        if (x > b.x0) c.fill(x, y, x + 0.5f, bottom, dark);
                    }
                    if (y > b.y0) c.fill(b.x0, y, b.x1, y + 0.5f, dark);
                }
            }
            case WAVES -> {
                for (int k = 0; k < 4; k++) {
                    float base = b.y0 + b.h() * (k + 0.8f) / 4.6f;
                    for (float x = b.x0; x < b.x1; x += 2) {
                        float y = base + (float) Math.sin(x * 0.15 + t * (0.8 + 0.2 * k) + k) * 2.5f;
                        if (y > b.y0 && y + 0.6f < b.y1) c.fill(x, y, Math.min(x + 2, b.x1), y + 0.6f, ItemStyles.alpha(k % 2 == 0 ? first : second, 0.34f));
                    }
                }
            }
            case LAVA -> {
                for (int k = 0; k < 3; k++) {
                    float cx = b.x0 + b.w() * (float) (0.2 + 0.3 * k + 0.08 * Math.sin(t * (0.7 + 0.3 * k) + k));
                    float reach = b.h() * (float) (0.9 * (0.85 + 0.15 * Math.sin(t * 1.3 + k * 2)));
                    glow(c, b, cx, b.y1, Math.max(12, reach), ItemStyles.alpha(k == 1 ? second : first, 0.6f));
                }
            }
            default -> {
            }
        }
    }

    private static void rounded(Canvas c, Box b, int first, int second) {
        float x0 = b.x0 - 1, y0 = b.y0 - 1, x1 = b.x1 + 1, y1 = b.y1 + 1;
        c.fill(x0 + 3, y0, x1 - 3, y0 + 1, first);
        c.fill(x0 + 3, y1 - 1, x1 - 3, y1, second);
        gradient(c, x0, y0 + 3, x0 + 1, y1 - 3, first, second);
        gradient(c, x1 - 1, y0 + 3, x1, y1 - 3, first, second);
        c.fill(x0 + 2, y0 + 1, x0 + 3, y0 + 2, first);
        c.fill(x0 + 1, y0 + 2, x0 + 2, y0 + 3, first);
        c.fill(x1 - 3, y0 + 1, x1 - 2, y0 + 2, first);
        c.fill(x1 - 2, y0 + 2, x1 - 1, y0 + 3, first);
        c.fill(x0 + 2, y1 - 2, x0 + 3, y1 - 1, second);
        c.fill(x0 + 1, y1 - 3, x0 + 2, y1 - 2, second);
        c.fill(x1 - 3, y1 - 2, x1 - 2, y1 - 1, second);
        c.fill(x1 - 2, y1 - 3, x1 - 1, y1 - 2, second);
    }

    /** a raised edge: light on the top left, shade on the bottom right, the colour between */
    private static void bevel(Canvas c, Box b, int first, int second) {
        int light = ItemStyles.mix(first, 0xFFFFFFFF, 0.55f), dark = ItemStyles.mix(second, 0xFF000000, 0.5f);
        float x0 = b.x0 - 2, y0 = b.y0 - 2, x1 = b.x1 + 2, y1 = b.y1 + 2;
        c.fill(x0, y0, x1, y0 + 1, light);
        c.fill(x0, y0 + 1, x0 + 1, y1, light);
        c.fill(x0 + 1, y1 - 1, x1, y1, dark);
        c.fill(x1 - 1, y0 + 1, x1, y1 - 1, dark);
        outline(c, b.x0 - 1, b.y0 - 1, b.x1 + 1, b.y1 + 1, 1, first, second);
        outline(c, b.x0, b.y0, b.x1, b.y1, 0.5f, ItemStyles.alpha(dark, 0.5f), ItemStyles.alpha(light, 0.4f));
    }

    /** dashes marching round the edge */
    private static void dashed(Canvas c, Box b, int first, int second, double t) {
        float x0 = b.x0 - 1, y0 = b.y0 - 1, x1 = b.x1 + 1, y1 = b.y1 + 1, w = x1 - x0, h = y1 - y0;
        float dash = 6, period = 10, shift = (float) (t * 10 % period);
        outline(c, x0, y0, x1, y1, 1, ItemStyles.alpha(first, 0.2f), ItemStyles.alpha(second, 0.2f));
        for (float p = shift - period; p < Math.max(w, h); p += period) {
            float a = Math.max(0, p), e = Math.min(w, p + dash);
            if (e > a) {
                c.fill(x0 + a, y0, x0 + e, y0 + 1, first);
                c.fill(x1 - e, y1 - 1, x1 - a, y1, second);
            }
            e = Math.min(h, p + dash);
            if (e > a) {
                c.fill(x0, y1 - e, x0 + 1, y1 - a, first);
                c.fill(x1 - 1, y0 + a, x1, y0 + e, second);
            }
        }
    }

    /** a bright core with a flickering light spilling both ways */
    private static void neon(Canvas c, Box b, int first, int second, double t) {
        float flick = (float) (0.88 + 0.12 * Math.sin(t * 9) * Math.sin(t * 2.3));
        if (random((int) (t * 3), 7) > 0.93f) flick *= 0.55f;
        outline(c, b.x0 - 1, b.y0 - 1, b.x1 + 1, b.y1 + 1, 1, ItemStyles.mix(first, 0xFFFFFFFF, 0.7f), ItemStyles.mix(second, 0xFFFFFFFF, 0.6f));
        for (int i = 1; i <= 6; i++) {
            float a = flick * 0.3f * (1 - i / 7f);
            outline(c, b.x0 - 1 - i, b.y0 - 1 - i, b.x1 + 1 + i, b.y1 + 1 + i, 1, ItemStyles.alpha(first, a), ItemStyles.alpha(second, a));
        }
        for (int i = 0; i < 3; i++) {
            float a = flick * 0.22f * (1 - i / 3f);
            outline(c, b.x0 + i, b.y0 + i, b.x1 - i, b.y1 - i, 1, ItemStyles.alpha(first, a), ItemStyles.alpha(second, a));
        }
    }

    private static void brackets(Canvas c, Box b, int first, int second) {
        float x0 = b.x0 - 1, y0 = b.y0 - 1, x1 = b.x1 + 1, y1 = b.y1 + 1, arm = 8;
        outline(c, x0, y0, x1, y1, 1, ItemStyles.alpha(first, 0.25f), ItemStyles.alpha(second, 0.25f));
        span(c, x0 - 1, y0 - 1, x0 + arm, y0 + 1, first);
        span(c, x0 - 1, y0 - 1, x0 + 1, y0 + arm, first);
        span(c, x1 - arm, y0 - 1, x1 + 1, y0 + 1, first);
        span(c, x1 - 1, y0 - 1, x1 + 1, y0 + arm, first);
        span(c, x0 - 1, y1 - 1, x0 + arm, y1 + 1, second);
        span(c, x0 - 1, y1 - arm, x0 + 1, y1 + 1, second);
        span(c, x1 - arm, y1 - 1, x1 + 1, y1 + 1, second);
        span(c, x1 - 1, y1 - arm, x1 + 1, y1 + 1, second);
    }

    /** a line, and a row of stitches inside it */
    private static void stitch(Canvas c, Box b, int first, int second) {
        outline(c, b.x0 - 1, b.y0 - 1, b.x1 + 1, b.y1 + 1, 1, first, second);
        float in = 2.5f;
        for (float x = b.x0 + in; x < b.x1 - in; x += 4) {
            float e = Math.min(x + 2, b.x1 - in);
            c.fill(x, b.y0 + in, e, b.y0 + in + 0.5f, ItemStyles.alpha(first, 0.75f));
            c.fill(x, b.y1 - in - 0.5f, e, b.y1 - in, ItemStyles.alpha(second, 0.75f));
        }
        for (float y = b.y0 + in; y < b.y1 - in; y += 4) {
            float e = Math.min(y + 2, b.y1 - in);
            c.fill(b.x0 + in, y, b.x0 + in + 0.5f, e, ItemStyles.alpha(first, 0.75f));
            c.fill(b.x1 - in - 0.5f, y, b.x1 - in, e, ItemStyles.alpha(second, 0.75f));
        }
    }

    private static void line(Canvas c, float ax, float ay, float bx, float by, float width, int argb) {
        int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(bx - ax), Math.abs(by - ay))));
        for (int i = 0; i <= steps; i++) {
            float px = ax + (bx - ax) * i / steps, py = ay + (by - ay) * i / steps;
            c.fill(px - width / 2, py - width / 2, px + width / 2, py + width / 2, argb);
        }
    }

    /** the effects added after the first few */
    private static void extra(Canvas c, Config.TooltipEffect kind, Box b, int first, int second, double t, float amount) {
        switch (kind) {
            case SNOW -> {
                int count = Math.round(28 * amount);
                for (int i = 0; i < count; i++) {
                    double life = t * (0.16 + 0.2 * random(i, 1)) + random(i, 2);
                    int round = (int) Math.floor(life);
                    float age = (float) (life - round);
                    float px = b.x0 + random(i, round * 3 + 3) * b.w() + (float) Math.sin(age * 6 + i) * 2;
                    float py = b.y0 - 1 + age * (b.h() + 2);
                    float size = 0.6f + 0.9f * random(i, 4);
                    c.fill(px, py, px + size, py + size, ItemStyles.alpha(0xFFFFFFFF, 0.5f + 0.4f * random(i, 5)));
                }
            }
            case RAIN -> {
                int count = Math.round(26 * amount);
                for (int i = 0; i < count; i++) {
                    double life = t * (0.9 + 0.5 * random(i, 1)) + random(i, 2);
                    int round = (int) Math.floor(life);
                    float age = (float) (life - round);
                    float px = b.x0 + random(i, round * 3 + 3) * b.w() + age * 4;
                    float py = b.y0 + age * (b.h() + 6) - 3;
                    if (px < b.x1 && py >= b.y0 && py + 3 <= b.y1) {
                        c.fill(px, py, px + 0.5f, py + 3, ItemStyles.alpha(ItemStyles.mix(first, 0xFFA0C8FF, 0.6f), 0.6f * (1 - age * 0.5f)));
                    }
                }
            }
            case FIREFLIES -> {
                int count = Math.round(9 * amount);
                for (int i = 0; i < count; i++) {
                    float cx = b.x0 + b.w() * (float) (0.5 + 0.45 * Math.sin(t * (0.2 + 0.1 * random(i, 1)) + i * 2.1));
                    float cy = b.y0 + b.h() * (float) (0.5 + 0.42 * Math.cos(t * (0.17 + 0.1 * random(i, 2)) + i * 1.3));
                    float pulse = (float) (0.5 + 0.5 * Math.sin(t * (1.2 + random(i, 3)) + i));
                    int tone = ItemStyles.mix(first, 0xFFFFF080, 0.55f);
                    glow(c, b, cx, cy, 4 + 2 * pulse, ItemStyles.alpha(tone, 0.45f + 0.4f * pulse));
                    c.fill(cx - 0.5f, cy - 0.5f, cx + 0.5f, cy + 0.5f, ItemStyles.alpha(0xFFFFFFFF, 0.6f + 0.4f * pulse));
                }
            }
            case LIGHTNING -> {
                double cycle = t * 0.45;
                int round = (int) Math.floor(cycle);
                float phase = (float) (cycle - round);
                if (phase > 0.22f) return;
                float fade = 1 - phase / 0.22f;
                c.fill(b.x0, b.y0, b.x1, b.y1, ItemStyles.alpha(0xFFFFFFFF, 0.1f * fade * Math.min(2, amount)));
                float x = b.x0 + b.w() * (0.15f + 0.7f * random(round, 1)), y = b.y0;
                int parts = 7;
                for (int k = 0; k < parts; k++) {
                    float nx = Math.max(b.x0 + 2, Math.min(b.x1 - 2, x + (random(round, k + 10) - 0.5f) * b.w() * 0.28f));
                    float ny = b.y0 + b.h() * (k + 1) / parts;
                    line(c, x, y, nx, ny, 2.5f, ItemStyles.alpha(first, 0.3f * fade));
                    line(c, x, y, nx, ny, 1f, ItemStyles.alpha(ItemStyles.mix(first, 0xFFFFFFFF, 0.8f), fade));
                    x = nx;
                    y = ny;
                }
            }
            case AURORA -> {
                for (int k = 0; k < 4; k++) {
                    float cx = b.x0 + b.w() * (float) (0.5 + 0.45 * Math.sin(t * (0.21 + 0.07 * k) + k * 2.0));
                    float cy = b.y0 + b.h() * (float) (0.2 + 0.6 * (k + 0.5) / 4 + 0.12 * Math.sin(t * 0.4 + k));
                    int tone = k % 3 == 0 ? ItemStyles.mix(first, 0xFF40FFB0, 0.5f) : k % 3 == 1 ? first : second;
                    blob(c, b, cx, cy, b.w() * 0.55f, Math.max(8, b.h() * 0.28f), ItemStyles.alpha(tone, Math.min(1, 0.34f * amount)));
                }
            }
            case SCANLINES -> {
                int line = Math.min(255, Math.round(44 * amount)) << 24;
                for (float y = b.y0; y < b.y1; y += 2) c.fill(b.x0, y, b.x1, y + 0.5f, line);
                float at = b.y0 + (float) (t * 0.4 % 1.0) * (b.h() + 8) - 4;
                for (int i = -3; i <= 3; i++) {
                    float y = at + i;
                    if (y >= b.y0 && y + 1 <= b.y1) c.fill(b.x0, y, b.x1, y + 1, ItemStyles.alpha(0xFFFFFFFF, 0.16f * (1 - Math.abs(i) / 4f)));
                }
            }
            case PULSE -> {
                float pulse = (float) (0.5 + 0.5 * Math.sin(t * 2.2));
                c.fill(b.x0, b.y0, b.x1, b.y1, ItemStyles.alpha(first, 0.05f * pulse * amount));
                for (int i = 0; i < 4; i++) {
                    float a = Math.min(1, amount) * 0.24f * pulse * (1 - i / 4f);
                    outline(c, b.x0 + i, b.y0 + i, b.x1 - i, b.y1 - i, 1, ItemStyles.alpha(first, a), ItemStyles.alpha(second, a));
                }
            }
            case BUBBLES -> {
                int count = Math.round(14 * amount);
                for (int i = 0; i < count; i++) {
                    double life = t * (0.2 + 0.25 * random(i, 1)) + random(i, 2);
                    int round = (int) Math.floor(life);
                    float age = (float) (life - round);
                    float size = 1.5f + 2.5f * random(i, 4);
                    float px = b.x0 + random(i, round * 3 + 3) * b.w() + (float) Math.sin(age * 8 + i) * 1.5f;
                    float py = b.y1 - age * (b.h() + 6) + 3;
                    float a = (float) Math.sin(Math.PI * age) * 0.8f;
                    if (py >= b.y0 && py + size <= b.y1) {
                        outline(c, px, py, px + size, py + size, 0.5f, ItemStyles.alpha(0xFFFFFFFF, a), ItemStyles.alpha(first, a));
                    }
                }
            }
            default -> {
            }
        }
    }

    private static void icon(Canvas c, Config.TooltipStyle st, Game.Stack stack, Box b, int first, int second, double t) {
        if (st.icon == null || st.icon == Config.IconPlace.NONE || stack.empty()) return;
        boolean crown = st.icon == Config.IconPlace.CROWN && b.y0 >= 46;
        if (crown) {
            float cx = (b.x0 + b.x1) / 2, cy = b.y0 - 24 + (float) Math.sin(t * 1.8) * 1.5f;
            float pulse = (float) (0.85 + 0.15 * Math.sin(t * 2.6));
            glow(c, null, cx, cy, 34 * pulse, ItemStyles.alpha(second, 0.9f));
            glow(c, null, cx, cy, 20 * pulse, ItemStyles.alpha(first, 0.8f));
            glow(c, null, cx, cy, 13, ItemStyles.alpha(ItemStyles.mix(first, 0xFFFFFFFF, 0.5f), 0.7f));
            // slowly turning rays of light, long and short by turns
            for (int ray = 0; ray < 12; ray++) {
                double a = t * 0.35 + ray * Math.PI / 6;
                float reach = ray % 2 == 0 ? 33 : 26;
                for (float r = 15; r < reach; r += 1) {
                    float px = cx + (float) Math.cos(a) * r, py = cy + (float) Math.sin(a) * r;
                    float fade = (reach - r) / (reach - 15);
                    c.fill(px - 0.5f, py - 0.5f, px + 0.5f, py + 0.5f,
                            ItemStyles.alpha(ItemStyles.mix(first, 0xFFFFFFFF, 0.3f), 0.75f * fade));
                }
            }
            // sparks circling it on a tilted ring: those behind are drawn first
            for (int pass = 0; pass < 2; pass++) {
                if (pass == 1) {
                    c.push(cx - 16, cy - 16, 2);
                    c.item(stack.handle(), 0, 0, false);
                    c.pop();
                }
                for (int i = 0; i < 9; i++) {
                    double a = t * 1.3 + i * Math.PI * 2 / 9;
                    if ((Math.sin(a) > 0) != (pass == 1)) continue;
                    float px = cx + (float) Math.cos(a) * 25, py = cy + (float) Math.sin(a) * 8 + 4;
                    float size = pass == 1 ? 1.6f : 1;
                    c.fill(px - size / 2, py - size / 2, px + size / 2, py + size / 2,
                            ItemStyles.mix(first, 0xFFFFFFFF, i % 3 == 0 ? 0.9f : 0.3f));
                }
            }
            return;
        }
        float side = 22;
        float x = b.x0 - side - 4 >= 0 ? b.x0 - side - 4 : b.x1 + 4, y = Math.max(1, b.y0 - 1);
        c.fill(x, y, x + side, y + side, st.top | 0xE0000000);
        outline(c, x, y, x + side, y + side, 1, first, second);
        c.item(stack.handle(), x + 3, y + 3, false);
    }
}
