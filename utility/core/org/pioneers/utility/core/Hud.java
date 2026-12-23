package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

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
    private static Set<String> warned = new HashSet<>();

    private Hud() {
    }

    public static void init(Game host) {
        game = host;
        ImageStore.init(host);
        Voice.self = host::playerId;
        TooltipArt.init(host);
        Muffler.init(host);
        ELEMENTS.clear();
        ELEMENTS.add(new Element("reach", "Reach", 0.5f, 0.62f, Hud::reach));
        ELEMENTS.add(new Element("inventory", "Inventory", 0.99f, 0.99f, Hud::inventory));
        ELEMENTS.add(new Element("armour", "Armour", 0.01f, 0.7f, Hud::armour));
        ELEMENTS.add(new Element("potions", "Potions", 0.99f, 0.02f, Hud::potions));
        ELEMENTS.add(new Element("warn_healing", "Healing warning", 0.5f, 0.22f, (c, p) -> warnings(c, p, Kind.HEALING)));
        ELEMENTS.add(new Element("warn_potions", "Potion warning", 0.5f, 0.28f, (c, p) -> warnings(c, p, Kind.POTIONS)));
        ELEMENTS.add(new Element("warn_apples", "Golden apple warning", 0.5f, 0.34f, (c, p) -> warnings(c, p, Kind.APPLES)));
        ELEMENTS.add(new Element("warn_armour", "Armour warning", 0.5f, 0.72f, (c, p) -> warnings(c, p, Kind.ARMOUR)));
        ELEMENTS.add(new Element("cooldown", "Attack cooldown", 0.5f, 0.54f, Hud::cooldown));
        ELEMENTS.add(new Element("inputs", "Input timeline", 0.01f, 0.02f, InputTimeline::draw));
        ELEMENTS.add(new Element("flushed", "Handled inputs", 0.99f, 0.45f, InputTimeline::drawFlushed));
        ELEMENTS.add(new Element("warn_effects", "Effect running out warning", 0.5f, 0.4f, (c, p) -> warnings(c, p, Kind.EFFECTS)));
        ELEMENTS.add(new Element("mirror", "Rear view mirror", 0.5f, 0.01f, Hud::mirror));
        ELEMENTS.add(new Element("voice", "Voice visualizer", 0.99f, 0.24f, (c, p) -> Voice.draw(c, game, p)));
    }

    /** the fixed elements, then one for each of the user's pictures */
    static List<Element> elements() {
        if (Config.data.images.isEmpty()) return ELEMENTS;
        List<Element> all = new ArrayList<>(ELEMENTS);
        int n = 0;
        for (Config.HudImage image : Config.data.images) {
            // down the right edge, clear of the warnings and the other displays
            all.add(new Element("image_" + image.id, image.file, 0.99f, 0.25f + 0.2f * (n++ % 4), (c, p) -> picture(c, p, image)));
        }
        return all;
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
        if (Config.data.hudOff) {
            toast(c); // says that it went off
            return;
        }
        for (Element e : elements()) {
            if (screenOpen && e.id.equals("inventory") && Config.data.inventory.hideInScreens) continue;
            draw(c, e, false);
        }
        toast(c);
    }

    /** what is still drawn with the HUD hidden */
    public static void renderHidden(Canvas c) {
        if (Config.data.hudOff || Config.data.voice.respectHudHidden) return;
        for (Element e : elements()) {
            if (e.id.equals("voice")) draw(c, e, false);
        }
    }

    private static String message = "";
    private static long messageAt;

    /** a short note above the middle of the screen */
    static void toast(String text) {
        message = text;
        messageAt = System.currentTimeMillis();
    }

    private static void toast(Canvas c) {
        long age = System.currentTimeMillis() - messageAt;
        if (age > 1500) return;
        int alpha = (int) (255 * Math.min(1, (1500 - age) / 300f));
        if (alpha < 8) return;
        c.text(message, (c.width() - c.textWidth(message)) / 2f, c.height() - 72, alpha << 24 | 0xFFFFFF);
    }

    static String lore(Game.Stack s) {
        return game == null || s.handle() == null ? "" : game.lore(s.handle());
    }

    /** whether the mirror is to be drawn, so the game renders the view behind */
    public static boolean mirrorShown() {
        Config.Mirror cfg = Config.data.mirror;
        if (Config.data.hudOff) return false;
        return cfg.key == Config.MirrorKey.HOLD ? Keys.mirrorHeld() : cfg.enabled;
    }

    private static Size mirror(Canvas c, boolean preview) {
        Config.Mirror cfg = Config.data.mirror;
        if (!preview && !mirrorShown()) return Size.NONE;
        float w = cfg.width, h = cfg.height;
        c.fill(-1, -1, w + 1, h + 1, cfg.border);
        if (preview && !mirrorShown()) {
            c.fill(0, 0, w, h, 0xFF39435C);
            c.text("rear view", (w - c.textWidth("rear view")) / 2, h / 2 - 4, 0xFFFFFFFF);
        } else {
            c.mirror(0, 0, w, h, cfg.flip);
        }
        return new Size(w, h);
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

        public float pixel() {
            return real.pixel();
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

        public void image(String texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1,
                int argb) {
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
                    (cfg.durability == Config.DurabilityText.BAR || cfg.bar) && s.maxDamage() > 0);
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
        Set<String> now = new HashSet<>();
        for (Warning w : warnings()) now.add(w.kind + w.key);
        // a sound only for something that was not already being warned about
        if (!warned.containsAll(now) && Config.data.warnings.sound) game.playWarning();
        warned = now;
    }

    private enum Kind { HEALING, POTIONS, APPLES, ARMOUR, EFFECTS }

    /** key: what tells two warnings of a kind apart; effect: the icon to show, or null */
    private record Warning(Kind kind, String text, Game.Stack item, String key, Object effect) {
        Warning(Kind kind, String text, Game.Stack item) {
            this(kind, text, item, item.empty() ? "" : item.id(), null);
        }
    }

    /** whether a comma separated list of names, empty for all, takes this one */
    static boolean listed(String list, String name) {
        if (list == null || list.isBlank()) return true;
        for (String part : list.split(",")) {
            if (!part.isBlank() && name.toLowerCase(Locale.ROOT).contains(part.trim().toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    private static Warning armourWarning(Game.Stack s, int percent) {
        Config.Warnings cfg = Config.data.warnings;
        String text = cfg.armourName ? s.name() + " durability " + percent + "%"
                : cfg.armourItem ? percent + "%" : "Armour durability " + percent + "%";
        return new Warning(Kind.ARMOUR, text, cfg.armourItem ? s : Game.Stack.EMPTY);
    }

    private static List<Warning> warnings() {
        Config.Warnings cfg = Config.data.warnings;
        List<Warning> out = new ArrayList<>();
        if (cfg.healing) {
            float health = game.health();
            if (health > 0 && health <= cfg.hearts * 2) {
                out.add(new Warning(Kind.HEALING, "Heal! " + String.format("%.1f", health / 2) + " hearts left", Game.Stack.EMPTY));
            }
        }
        // health is 0 in creative and spectator, where nothing needs healing
        if (cfg.potions && game.health() > 0) {
            int potions = game.healingPotions();
            if (potions <= cfg.potionThreshold) {
                out.add(new Warning(Kind.POTIONS, potions == 0 ? "Out of healing potions!" : "Healing potions low: " + potions,
                        Game.Stack.EMPTY));
            }
        }
        if (cfg.apples) {
            int apples = 0;
            for (Game.Stack s : game.carried()) {
                if (s.id().equals("minecraft:golden_apple")
                        || cfg.enchantedApples && s.id().equals("minecraft:enchanted_golden_apple")) apples += s.count();
            }
            if (apples <= cfg.appleThreshold) {
                out.add(new Warning(Kind.APPLES, apples == 0 ? "Out of golden apples!" : "Golden apples low: " + apples,
                        Game.Stack.EMPTY));
            }
        }
        if (cfg.armour) {
            for (Game.Stack s : game.armour()) {
                if (s.empty() || s.maxDamage() <= 0) continue;
                int percent = 100 * (s.maxDamage() - s.damage()) / s.maxDamage();
                if (percent <= cfg.armourPercent) out.add(armourWarning(s, percent));
            }
        }
        if (cfg.effects) {
            for (Game.Effect e : game.effects()) {
                if (e.infinite() || e.ticks() > cfg.effectSeconds * 20 || !listed(cfg.effectFilter, e.name())) continue;
                if (cfg.effectSkipAmbient && game.ambient(e.handle())) continue;
                out.add(effectWarning(e));
            }
        }
        return out;
    }

    private static Warning effectWarning(Game.Effect e) {
        String level = e.amplifier() > 0 ? " " + (e.amplifier() + 1) : "";
        return new Warning(Kind.EFFECTS, e.name() + level + " ends in " + (e.ticks() + 19) / 20 + "s", Game.Stack.EMPTY,
                e.name(), e.handle());
    }

    private static Warning sample(Kind kind) {
        return switch (kind) {
            case HEALING -> new Warning(kind, "Heal! 3.0 hearts left", Game.Stack.EMPTY);
            case POTIONS -> new Warning(kind, "Healing potions low: 1", Game.Stack.EMPTY);
            case APPLES -> new Warning(kind, "Golden apples low: 3", Game.Stack.EMPTY);
            case ARMOUR -> armourWarning(game.stackOf("minecraft:diamond_chestplate"), 12);
            case EFFECTS -> new Warning(kind, "Fire Resistance ends in 9s", Game.Stack.EMPTY, "", null);
        };
    }

    private static Size warnings(Canvas c, boolean preview, Kind kind) {
        List<Warning> lines = new ArrayList<>(warnings());
        lines.removeIf(w -> w.kind != kind);
        if (preview && lines.isEmpty()) lines.add(sample(kind));
        if (lines.isEmpty()) return Size.NONE;
        Config.Warnings cfg = Config.data.warnings;
        int colour = cfg.colour;
        if (cfg.pulse && System.currentTimeMillis() % 1000 > 500) colour = colour & 0xFFFFFF | 0xB0000000;
        float width = 0;
        for (Warning w : lines) width = Math.max(width, c.textWidth(w.text) * 1.5f + (w.item.empty() && w.effect == null ? 0 : 19));
        float y = 0;
        for (Warning w : lines) {
            float icon = w.item.empty() && w.effect == null ? 0 : 19, row = icon == 0 ? 15 : 18;
            float x = (width - c.textWidth(w.text) * 1.5f - icon) / 2;
            if (w.effect != null) c.effectIcon(w.effect, x, y, 17);
            else if (icon > 0) c.item(w.item.handle(), x, y, false);
            c.push(x + icon, y + (icon > 0 ? 2.5f : 0), 1.5f);
            c.text(w.text, 0, 0, colour);
            c.pop();
            y += row;
        }
        return new Size(width, y);
    }

    private static Size picture(Canvas c, boolean preview, Config.HudImage image) {
        if (!preview && !image.enabled) return Size.NONE;
        ImageStore.Loaded loaded = ImageStore.get("images", image.file, 512);
        if (loaded == null) {
            if (!preview) return Size.NONE;
            c.text("missing: " + image.file, 0, 0, 0xFFFF6060);
            return new Size(c.textWidth("missing: " + image.file), 9);
        }
        float w = image.width, h = w * loaded.aspect();
        int alpha = Math.round(Math.clamp(image.opacity, 0, 1) * 255);
        c.image(loaded.frame(image.animate), 0, 0, w, h, 0, 0, 1, 1, alpha << 24 | 0xFFFFFF);
        return new Size(w, h);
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

    /** Draws the user's menu background over the whole screen; false when there is none to draw. */
    public static boolean background(Canvas c) {
        Config.Background cfg = Config.data.background;
        if (cfg.mode != Config.BackgroundMode.IMAGE) return false;
        ImageStore.Loaded picture = ImageStore.get("backgrounds", cfg.file, 2048);
        if (picture == null) return false;
        // cover the screen, cutting off whatever sticks out
        float scale = Math.max(c.width() / (float) picture.animation().width(), c.height() / (float) picture.animation().height());
        float w = picture.animation().width() * scale, h = picture.animation().height() * scale;
        c.fill(0, 0, c.width(), c.height(), 0xFF000000); // behind any see-through parts
        c.image(picture.frame(cfg.animate), (c.width() - w) / 2, (c.height() - h) / 2, w, h, 0, 0, 1, 1);
        c.fill(0, 0, c.width(), c.height(), shade(cfg.dim));
        return true;
    }

    private static float snap(float v, float pixel) {
        return Math.round(v / pixel) * pixel;
    }

    /** The custom crosshair stays on the screen centre, which is where the game aims. */
    public static void crosshair(Canvas c) {
        Config.Crosshair cfg = Config.data.crosshair;
        boolean reachable = cfg.interact && game.entityInReach();
        int colour = reachable && cfg.interactStyle == Config.InteractStyle.RECOLOUR ? cfg.interactColour : cfg.colour;
        // whole screen pixels, so thin lines stay sharp and both arms are the same width
        float p = c.pixel();
        float t = Math.max(p, snap(cfg.thickness, p)), h = t / 2f, gap = snap(cfg.gap, p), len = snap(cfg.length, p);
        float odd = Math.round(t / p) % 2 == 1 ? p / 2 : 0;
        float cx = (float) Math.floor(c.width() / 2f / p) * p + odd, cy = (float) Math.floor(c.height() / 2f / p) * p + odd;
        float extent = gap + len;
        ImageStore.Loaded picture = cfg.image ? ImageStore.get("crosshairs", cfg.imageFile, 512) : null;
        if (picture != null) {
            float scale = cfg.imageSize / Math.max(picture.animation().width(), picture.animation().height());
            float w = picture.animation().width() * scale, ph = picture.animation().height() * scale;
            c.image(picture.frame(true), snap(c.width() / 2f - w / 2, p), snap(c.height() / 2f - ph / 2, p), w, ph, 0, 0, 1, 1,
                    reachable && cfg.interactStyle == Config.InteractStyle.RECOLOUR ? cfg.interactColour
                            : cfg.imageTint ? cfg.colour : 0xFFFFFFFF);
            extent = cfg.imageSize / 2;
        } else {
            shape(c, cfg, cx, cy, t, gap, len, colour);
        }
        if (reachable && cfg.interactStyle == Config.InteractStyle.BRACKETS) {
            float r = extent + 3;
            for (int side = -1; side <= 1; side += 2) {
                float outer = cx + side * r, inner = cx + side * (r - 2);
                c.fill(outer - 0.5f, cy - 4, outer + 0.5f, cy + 4, cfg.interactColour);
                c.fill(Math.min(outer, inner), cy - 4, Math.max(outer, inner), cy - 3, cfg.interactColour);
                c.fill(Math.min(outer, inner), cy + 3, Math.max(outer, inner), cy + 4, cfg.interactColour);
            }
        } else if (reachable && cfg.interactStyle == Config.InteractStyle.DOT_BELOW) {
            c.fill(cx - 1.5f, cy + extent + 3, cx + 1.5f, cy + extent + 6, cfg.interactColour);
        }
    }

    private static void shape(Canvas c, Config.Crosshair cfg, float cx, float cy, float t, float gap, float len, int colour) {
        float h = t / 2f;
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
            // no wider than the line it surrounds
            float o = Math.max(c.pixel(), snap(Math.min(0.5f, t), c.pixel()));
            for (float[] r : rects) c.fill(r[0] - o, r[1] - o, r[0] + r[2] + o, r[1] + r[3] + o, 0xA0000000);
        }
        for (float[] r : rects) c.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], colour);
    }
}
