package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** All HUD elements of the mod. Each one is placed by a screen fraction and can be dragged in HudEditorView. */
public final class Hud {
    /** width and height of what an element would draw right now; 0 means nothing */
    public record Size(float w, float h) {
        static final Size NONE = new Size(0, 0);
    }

    private interface Painter {
        Size draw(Canvas c, boolean preview);
    }

    record Element(String id, String title, float x, float y, Painter painter) {
        Config.Place place() {
            return Config.data.hud.computeIfAbsent(id, k -> new Config.Place(x, y));
        }

        Size measure(Canvas c, boolean preview) {
            return painter.draw(new Measure(c), preview);
        }
    }

    private static final Map<Integer, Long> SLOT_CHANGED = new HashMap<>();
    private static final Map<Integer, String> SLOT_ITEM = new HashMap<>();
    private static final Map<String, Integer> LONGEST = new HashMap<>();
    private static final List<Element> ELEMENTS = new ArrayList<>();
    private static Game game;
    private static double reach = -1;
    private static long reachTime;
    private static String warned = "";

    private Hud() {
    }

    public static void init(Game host) {
        game = host;
        ELEMENTS.clear();
        ELEMENTS.add(new Element("reach", "Reach", 0.5f, 0.62f, Hud::reach));
        ELEMENTS.add(new Element("inventory", "Inventory", 0.99f, 0.99f, Hud::inventory));
        ELEMENTS.add(new Element("armour", "Armour", 0.01f, 0.7f, Hud::armour));
        ELEMENTS.add(new Element("potions", "Potions", 0.99f, 0.02f, Hud::potions));
        ELEMENTS.add(new Element("warnings", "Warnings", 0.5f, 0.28f, Hud::warnings));
        ELEMENTS.add(new Element("cooldown", "Attack cooldown", 0.5f, 0.54f, Hud::cooldown));
        ELEMENTS.add(new Element("inputs", "Input timeline", 0.01f, 0.02f, InputTimeline::draw));
        ELEMENTS.add(new Element("flushed", "Handled inputs", 0.99f, 0.45f, InputTimeline::drawFlushed));
    }

    static List<Element> elements() {
        return ELEMENTS;
    }

    public static void hit(double distance) {
        reach = distance;
        reachTime = System.currentTimeMillis();
    }

    public static double lastReach() {
        return reach;
    }

    /** Draws every element where it was placed. */
    public static void render(Canvas c, boolean screenOpen) {
        for (Element e : ELEMENTS) {
            if (screenOpen && e.id.equals("inventory") && Config.data.inventory.hideInScreens) continue;
            draw(c, e, false);
        }
    }

    /** the element's rectangle in screen coordinates */
    static float[] box(Canvas c, Element e, Size size) {
        Config.Place p = e.place();
        float w = size.w * p.scale, h = size.h * p.scale;
        // the anchor slides from the left/top edge to the right/bottom edge with the position, so nothing leaves the screen
        return new float[] {p.x * (c.width() - w), p.y * (c.height() - h), w, h};
    }

    static void draw(Canvas c, Element e, boolean preview) {
        // measuring pass first: the anchor depends on the size
        Size size = e.measure(c, preview);
        if (size.w <= 0) return;
        float[] box = box(c, e, size);
        c.push(box[0], box[1], e.place().scale);
        e.painter.draw(c, preview);
        c.pop();
    }

    /** swallows drawing so an element can be measured */
    record Measure(Canvas real) implements Canvas {
        public int width() {
            return real.width();
        }

        public int height() {
            return real.height();
        }

        public void fill(float x1, float y1, float x2, float y2, int argb) {
        }

        public void text(String text, float x, float y, int argb) {
        }

        public int textWidth(String text) {
            return real.textWidth(text);
        }

        public void item(Object stack, float x, float y, boolean decorations) {
        }

        public void effectIcon(Object effect, float x, float y, float size) {
        }

        public void image(String texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1) {
        }

        public void push(float x, float y, float scale) {
        }

        public void pop() {
        }
    }

    private static int shade(float opacity) {
        return Math.round(Math.clamp(opacity, 0, 1) * 255) << 24;
    }

    private static Size reach(Canvas c, boolean preview) {
        Config.Reach cfg = Config.data.reach;
        boolean fresh = reach >= 0 && System.currentTimeMillis() - reachTime < cfg.seconds * 1000;
        if (!preview && (!cfg.enabled || !fresh)) return Size.NONE;
        String text = String.format("%.2f", fresh ? reach : 2.99) + (cfg.label ? " blocks" : "");
        c.text(text, 0, 0, cfg.colour);
        return new Size(c.textWidth(text), 9);
    }

    private static Size inventory(Canvas c, boolean preview) {
        Config.Inventory cfg = Config.data.inventory;
        if (!preview && !cfg.enabled) return Size.NONE;
        float cell = cfg.mini ? 10 : 18;
        int cols = cfg.vertical ? 3 : 9, rows = cfg.vertical ? 9 : 3;
        Size size = new Size(cols * cell, rows * cell);
        c.fill(0, 0, size.w, size.h, shade(cfg.opacity));
        List<Game.Stack> slots = game.inventory();
        long now = System.currentTimeMillis();
        for (int i = 0; i < slots.size() && i < 27; i++) {
            int col = cfg.vertical ? i / 9 : i % 9, row = cfg.vertical ? i % 9 : i / 9;
            Game.Stack s = slots.get(i);
            String key = s.empty() ? "" : s.id() + s.count();
            if (!(c instanceof Measure) && !key.equals(SLOT_ITEM.put(i, key))) SLOT_CHANGED.put(i, now);
            if (s.empty()) continue;
            float pop = 1;
            if (cfg.animate) pop += 0.35f * Math.max(0, 1 - (now - SLOT_CHANGED.getOrDefault(i, 0L)) / 220f);
            float scale = (cfg.mini ? 0.5f : 1) * pop;
            c.push(col * cell + cell / 2 - 8 * scale, row * cell + cell / 2 - 8 * scale, scale);
            c.item(s.handle(), 0, 0, true);
            c.pop();
        }
        return size;
    }

    private record Entry(Game.Stack stack, String text) {
    }

    private static Size armour(Canvas c, boolean preview) {
        Config.Armour cfg = Config.data.armour;
        if (!preview && !cfg.enabled) return Size.NONE;
        List<Game.Stack> shown = new ArrayList<>();
        List<Game.Stack> worn = game.armour();
        boolean[] use = {cfg.helmet, cfg.chest, cfg.legs, cfg.boots};
        for (int i = 0; i < 4; i++) if (use[i] && !worn.get(i).empty()) shown.add(worn.get(i));
        if (cfg.mainHand && !game.mainHand().empty()) shown.add(game.mainHand());
        if (cfg.offHand && !game.offHand().empty()) shown.add(game.offHand());
        if (preview && shown.isEmpty()) shown.add(game.stackOf("minecraft:diamond_chestplate"));

        int arrows = 0, free = 0;
        for (Game.Stack s : game.carried()) if (!s.empty() && s.id().endsWith("arrow")) arrows += s.count();
        // free slots count the hotbar and the main inventory
        List<Game.Stack> carried = game.carried();
        for (int i = 0; i < Math.min(36, carried.size()); i++) if (carried.get(i).empty()) free++;

        List<Entry> entries = new ArrayList<>();
        for (Game.Stack s : shown) entries.add(new Entry(s, durability(s, cfg.durability)));
        if (cfg.arrows) entries.add(new Entry(game.stackOf("minecraft:arrow"), String.valueOf(arrows)));
        if (cfg.freeSlots) entries.add(new Entry(game.stackOf("minecraft:chest"), String.valueOf(free)));
        float x = 0, y = 0, width = 0, height = 0;
        for (Entry entry : entries) {
            Game.Stack s = entry.stack;
            String text = entry.text;
            float textW = text.isEmpty() ? 0 : c.textWidth(text) + 3;
            float w = cfg.horizontal ? Math.max(16, textW) + 3 : 18 + textW;
            float h = cfg.horizontal ? 28 : 18;
            c.fill(x, y, x + w, y + h, shade(cfg.opacity));
            c.item(s.handle(), cfg.horizontal ? x + (w - 16) / 2 : x + 1, y + 1,
                    cfg.durability == Config.DurabilityText.BAR && s.maxDamage() > 0);
            if (!text.isEmpty()) {
                int colour = 0xFFFFFFFF;
                if (s.maxDamage() > 0) {
                    float left = 1 - s.damage() / (float) s.maxDamage();
                    colour = left < 0.15f ? 0xFFFF5555 : left < 0.4f ? 0xFFFFDD55 : 0xFFFFFFFF;
                }
                if (cfg.horizontal) c.text(text, x + (w - c.textWidth(text)) / 2, y + 19, colour);
                else c.text(text, x + 20, y + 5, colour);
            }
            width = Math.max(width, x + w);
            height = Math.max(height, y + h);
            if (cfg.horizontal) x += w;
            else y += h;
        }
        return new Size(width, height);
    }

    private static String durability(Game.Stack s, Config.DurabilityText mode) {
        if (s.maxDamage() <= 0) return s.count() > 1 ? String.valueOf(s.count()) : "";
        int left = s.maxDamage() - s.damage();
        return switch (mode) {
            case VALUE -> String.valueOf(left);
            case PERCENT -> (100 * left / s.maxDamage()) + "%";
            default -> "";
        };
    }

    private static Size potions(Canvas c, boolean preview) {
        Config.Potions cfg = Config.data.potions;
        if (!preview && !cfg.enabled) return Size.NONE;
        List<Game.Effect> effects = new ArrayList<>(game.effects());
        if (preview && effects.isEmpty()) effects.add(new Game.Effect(null, "Speed", 1, 1800, false));
        if (effects.isEmpty()) return Size.NONE;
        float w = cfg.mini ? 22 : 110, h = cfg.mini ? 25 : 22;
        float x = 0, y = 0;
        for (Game.Effect e : effects) {
            c.fill(x, y, x + w, y + h, shade(cfg.opacity));
            c.effectIcon(e.handle(), x + 2, y + 2, 18);
            int seconds = e.ticks() / 20;
            String time = e.infinite() ? "infinite" : String.format("%d:%02d", seconds / 60, seconds % 60);
            if (cfg.mini) {
                float left = e.infinite() ? 1 : Math.min(1, e.ticks() / (float) longest(e));
                c.fill(x + 2, y + 21, x + 2 + 18 * left, y + 23, left < 0.15f ? 0xFFFF5555 : 0xFF55FF55);
            } else {
                String level = e.amplifier() > 0 ? " " + (e.amplifier() + 1) : "";
                c.text(e.name() + level, x + 23, y + 2, 0xFFFFFFFF);
                c.text(time, x + 23, y + 12, seconds < 10 && !e.infinite() ? 0xFFFF5555 : 0xFFAAAAAA);
            }
            if (cfg.horizontal) x += w + cfg.gap;
            else y += h + cfg.gap;
        }
        return cfg.horizontal ? new Size(x - cfg.gap, h) : new Size(w, y - cfg.gap);
    }

    /** the longest remaining time seen since the effect appeared, as the duration bar's full length */
    private static int longest(Game.Effect e) {
        return Math.max(1, LONGEST.merge(e.name() + e.amplifier(), e.ticks(), Math::max));
    }

    /** called once per tick while in a world */
    public static void tick() {
        if (!LONGEST.isEmpty()) {
            List<String> active = game.effects().stream().map(e -> e.name() + e.amplifier()).toList();
            LONGEST.keySet().retainAll(active);
        }
        List<String> lines = warnings();
        String keys = String.join(",", lines).replaceAll("[0-9.]+%?", "");
        if (keys.length() > warned.length() && Config.data.warnings.sound) game.playWarning();
        warned = keys;
    }

    private static List<String> warnings() {
        Config.Warnings cfg = Config.data.warnings;
        List<String> out = new ArrayList<>();
        if (cfg.healing) {
            float health = game.health();
            if (health > 0 && health <= cfg.hearts * 2) {
                out.add("Heal! " + String.format("%.1f", health / 2) + " hearts left");
            }
        }
        // health is 0 in creative and spectator, where nothing needs healing
        if (cfg.potions && game.health() > 0) {
            int potions = game.healingPotions();
            if (potions <= cfg.potionThreshold) out.add(potions == 0 ? "Out of healing potions!" : "Healing potions low: " + potions);
        }
        if (cfg.apples) {
            int apples = 0;
            for (Game.Stack s : game.carried()) {
                if (s.id().equals("minecraft:golden_apple")
                        || cfg.enchantedApples && s.id().equals("minecraft:enchanted_golden_apple")) apples += s.count();
            }
            if (apples <= cfg.appleThreshold) out.add(apples == 0 ? "Out of golden apples!" : "Golden apples low: " + apples);
        }
        if (cfg.armour) {
            for (Game.Stack s : game.armour()) {
                if (s.empty() || s.maxDamage() <= 0) continue;
                int percent = 100 * (s.maxDamage() - s.damage()) / s.maxDamage();
                if (percent <= cfg.armourPercent) out.add(s.name() + " durability " + percent + "%");
            }
        }
        return out;
    }

    private static Size warnings(Canvas c, boolean preview) {
        List<String> lines = warnings();
        if (preview && lines.isEmpty()) lines = List.of("Golden apples low: 3");
        if (lines.isEmpty()) return Size.NONE;
        Config.Warnings cfg = Config.data.warnings;
        int colour = cfg.colour;
        if (cfg.pulse && System.currentTimeMillis() % 1000 > 500) colour = colour & 0xFFFFFF | 0xB0000000;
        float width = 0;
        for (String line : lines) width = Math.max(width, c.textWidth(line) * 1.5f);
        float y = 0;
        for (String line : lines) {
            c.push((width - c.textWidth(line) * 1.5f) / 2, y, 1.5f);
            c.text(line, 0, 0, colour);
            c.pop();
            y += 15;
        }
        return new Size(width, y);
    }

    private static Size cooldown(Canvas c, boolean preview) {
        Config.Crosshair cfg = Config.data.crosshair;
        if (!preview && (!cfg.enabled || cfg.cooldown == Config.CooldownStyle.OFF)) return Size.NONE;
        float strength = preview ? 0.6f : game.attackStrength();
        boolean ready = strength >= 1;
        if (!preview && ready && !cfg.showReady) return Size.NONE;
        int colour = ready ? cfg.readyColour : cfg.cooldownColour;
        float size = cfg.cooldownSize;
        switch (cfg.cooldown) {
            case ARC -> {
                float r = size / 2;
                for (int i = 0; i < 48; i++) {
                    double a = i / 48.0 * Math.PI * 2 - Math.PI / 2;
                    float px = (float) (r + Math.cos(a) * r), py = (float) (r + Math.sin(a) * r);
                    c.fill(px, py, px + 1.5f, py + 1.5f, i / 48f < strength ? colour : 0x60000000);
                }
                return new Size(size + 2, size + 2);
            }
            case PERCENT -> {
                String text = Math.round(Math.min(1, strength) * 100) + "%";
                c.text(text, 0, 0, colour);
                return new Size(c.textWidth("100%"), 9);
            }
            default -> {
                c.fill(0, 0, size, 3, 0x80000000);
                c.fill(0, 0, size * Math.min(1, strength), 3, colour);
                return new Size(size, 3);
            }
        }
    }

    /** The custom crosshair stays on the screen centre, which is where the game aims. */
    public static void crosshair(Canvas c) {
        Config.Crosshair cfg = Config.data.crosshair;
        boolean reachable = cfg.interact && game.entityInReach();
        int colour = reachable && cfg.interactStyle == Config.InteractStyle.RECOLOUR ? cfg.interactColour : cfg.colour;
        float cx = c.width() / 2f, cy = c.height() / 2f;
        float t = cfg.thickness, h = t / 2f, gap = cfg.gap, len = cfg.length;
        List<float[]> rects = new ArrayList<>();
        switch (cfg.shape) {
            case CROSS, T_SHAPE -> {
                rects.add(new float[] {cx - h - gap - len, cy - h, len, t});
                rects.add(new float[] {cx + h + gap, cy - h, len, t});
                rects.add(new float[] {cx - h, cy + h + gap, t, len});
                if (cfg.shape == Config.CrosshairShape.CROSS) rects.add(new float[] {cx - h, cy - h - gap - len, t, len});
            }
            case DOT -> rects.add(new float[] {cx - t, cy - t, t * 2, t * 2});
            case CIRCLE -> {
                float r = gap + len;
                int steps = Math.max(12, (int) (r * 7));
                for (int i = 0; i < steps; i++) {
                    double a = i * Math.PI * 2 / steps;
                    rects.add(new float[] {(float) (cx + Math.cos(a) * r) - h, (float) (cy + Math.sin(a) * r) - h, t, t});
                }
            }
            case SQUARE -> {
                float r = gap + len;
                rects.add(new float[] {cx - r, cy - r, r * 2, t});
                rects.add(new float[] {cx - r, cy + r - t, r * 2, t});
                rects.add(new float[] {cx - r, cy - r, t, r * 2});
                rects.add(new float[] {cx + r - t, cy - r, t, r * 2});
            }
            case CHEVRON -> {
                for (float i = 0; i < len; i += 0.5f) {
                    rects.add(new float[] {cx - i - h, cy + gap + i, t, t});
                    rects.add(new float[] {cx + i - h, cy + gap + i, t, t});
                }
            }
        }
        if (cfg.dot && cfg.shape != Config.CrosshairShape.DOT) rects.add(new float[] {cx - h, cy - h, t, t});
        if (cfg.outline) {
            for (float[] r : rects) c.fill(r[0] - 0.5f, r[1] - 0.5f, r[0] + r[2] + 0.5f, r[1] + r[3] + 0.5f, 0xA0000000);
        }
        for (float[] r : rects) c.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], colour);
        if (reachable && cfg.interactStyle == Config.InteractStyle.BRACKETS) {
            float r = gap + len + 3;
            for (int side = -1; side <= 1; side += 2) {
                float outer = cx + side * r, inner = cx + side * (r - 2);
                c.fill(outer - 0.5f, cy - 4, outer + 0.5f, cy + 4, cfg.interactColour);
                c.fill(Math.min(outer, inner), cy - 4, Math.max(outer, inner), cy - 3, cfg.interactColour);
                c.fill(Math.min(outer, inner), cy + 3, Math.max(outer, inner), cy + 4, cfg.interactColour);
            }
        } else if (reachable && cfg.interactStyle == Config.InteractStyle.DOT_BELOW) {
            c.fill(cx - 1.5f, cy + gap + len + 3, cx + 1.5f, cy + gap + len + 6, cfg.interactColour);
        }
    }
}
