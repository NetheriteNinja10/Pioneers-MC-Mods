package org.pioneers.utility.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Every setting of the mod. Each nested object is one menu page. */
public final class Config {
    /** Whose entities an effect is drawn for. */
    public enum Who {
        SELF, EVERYONE, OTHERS;

        public boolean allows(boolean self) {
            return this == EVERYONE || (this == SELF) == self;
        }
    }

    public enum CrosshairShape { CROSS, T_SHAPE, DOT, CIRCLE, SQUARE, CHEVRON }

    public enum CooldownStyle { BAR, ARC, PERCENT, OFF }

    public enum InteractStyle { RECOLOUR, BRACKETS, DOT_BELOW }

    public enum DurabilityText { VALUE, PERCENT, BAR, NONE }

    public static final class Reach {
        @Opt("Hit reach indicator") public boolean enabled = false;
        @Opt(value = "Seconds shown", min = 0.5f, max = 10, step = 0.5f) public float seconds = 3;
        @Opt("Show \"blocks\" label") public boolean label = true;
        @Opt(value = "Colour", colour = true) public int colour = 0xFFFFFFFF;
    }

    public static final class View {
        @Opt(value = "Shield height", min = -0.6f, max = 0.4f, step = 0.02f, note = "first person; negative lowers it")
        public float shieldHeight = 0;
        @Opt(value = "Shield height while blocking", min = -0.6f, max = 0.4f, step = 0.02f) public float shieldBlockingHeight = 0;
        @Opt(value = "Fire height", min = -0.8f, max = 0.2f, step = 0.02f, note = "first person burning overlay")
        public float fireHeight = 0;
        @Opt("Hide fire overlay") public boolean hideFire = false;
        @Opt("Show your totem pop animation") public boolean totemAnimation = true;
        @Opt("Custom item sizes") public boolean itemSizes = true;
        @Opt("Item sizes apply in third person") public boolean sizesThirdPerson = false;
        @Opt(value = "Item sizes shown for", note = "third person and dropped items") public Who sizesWho = Who.SELF;
        @Opt("Item sizes apply to dropped items") public boolean sizesDropped = false;
        /** item id to scale, edited on its own screen */
        public Map<String, Float> sizes = new LinkedHashMap<>();
    }

    public static final class Inventory {
        @Opt("Inventory HUD") public boolean enabled = false;
        @Opt("Mini (small icons)") public boolean mini = false;
        @Opt("Vertical") public boolean vertical = false;
        @Opt(value = "Background opacity") public float opacity = 0.35f;
        @Opt("Animate item changes") public boolean animate = true;
        @Opt("Hide while a screen is open") public boolean hideInScreens = true;
    }

    public static final class Armour {
        @Opt("Armour HUD") public boolean enabled = false;
        @Opt("Helmet") public boolean helmet = true;
        @Opt("Chestplate") public boolean chest = true;
        @Opt("Leggings") public boolean legs = true;
        @Opt("Boots") public boolean boots = true;
        @Opt("Main hand") public boolean mainHand = true;
        @Opt("Off hand") public boolean offHand = true;
        @Opt("Horizontal") public boolean horizontal = false;
        @Opt("Durability display") public DurabilityText durability = DurabilityText.VALUE;
        @Opt("Arrow count") public boolean arrows = true;
        @Opt("Free inventory slots") public boolean freeSlots = true;
        @Opt("Background opacity") public float opacity = 0;
    }

    public static final class Potions {
        @Opt("Potion HUD") public boolean enabled = false;
        @Opt("Mini (duration bar)") public boolean mini = false;
        @Opt("Horizontal") public boolean horizontal = false;
        @Opt(value = "Gap between effects", min = 0, max = 12, step = 1) public int gap = 2;
        @Opt("Background opacity") public float opacity = 0.35f;
        @Opt("Hide vanilla effect icons") public boolean hideVanilla = true;
    }

    public static final class Warnings {
        @Opt("Golden apple warning") public boolean apples = false;
        @Opt(value = "Warn at this many apples or fewer", min = 0, max = 64, step = 1) public int appleThreshold = 8;
        @Opt("Count enchanted golden apples") public boolean enchantedApples = true;
        @Opt("Armour durability warning") public boolean armour = false;
        @Opt(value = "Warn below durability %", min = 1, max = 90, step = 1) public int armourPercent = 15;
        @Opt("Armour warning: show the item") public boolean armourItem = true;
        @Opt("Armour warning: show its name") public boolean armourName = true;
        @Opt("Warning sound") public boolean sound = true;
        @Opt("Pulse the message") public boolean pulse = true;
        @Opt(value = "Colour", colour = true) public int colour = 0xFFFF5555;
        @Opt("Healing warning (low health)") public boolean healing = false;
        @Opt(value = "Warn at this many hearts or fewer", min = 0.5f, max = 20, step = 0.5f) public float hearts = 5;
        @Opt("Low healing potion warning") public boolean potions = false;
        @Opt(value = "Warn at this many potions or fewer", min = 0, max = 36, step = 1) public int potionThreshold = 2;
    }

    public static final class Crosshair {
        @Opt("Custom crosshair") public boolean enabled = false;
        @Opt("Shape") public CrosshairShape shape = CrosshairShape.CROSS;
        @Opt(value = "Length", min = 1, max = 20, step = 1, hard = 500) public int length = 5;
        @Opt(value = "Gap", min = 0, max = 12, step = 1, hard = 500) public int gap = 2;
        @Opt(value = "Thickness", min = 0.25f, max = 5, step = 0.25f, hard = 100) public float thickness = 1;
        @Opt(value = "Use an image instead", note = "pick one below") public boolean image = false;
        @Opt(value = "Image size", min = 3, max = 64, step = 1, hard = 512) public float imageSize = 15;
        @Opt("Tint the image with the colour") public boolean imageTint = false;
        public String imageFile = "";
        @Opt("Centre dot") public boolean dot = false;
        @Opt("Dark outline") public boolean outline = true;
        @Opt(value = "Colour", colour = true) public int colour = 0xFFFFFFFF;
        @Opt("Attack cooldown indicator") public CooldownStyle cooldown = CooldownStyle.BAR;
        @Opt(value = "Cooldown colour", colour = true) public int cooldownColour = 0xFFFFFFFF;
        @Opt(value = "Cooldown ready colour", colour = true) public int readyColour = 0xFF55FF55;
        @Opt(value = "Cooldown size", min = 4, max = 40, step = 1) public int cooldownSize = 16;
        @Opt("Keep indicator visible when ready") public boolean showReady = false;
        @Opt(value = "Interact indicator", note = "an entity is in reach") public boolean interact = true;
        @Opt("Interact style") public InteractStyle interactStyle = InteractStyle.RECOLOUR;
        @Opt(value = "Interact colour", colour = true) public int interactColour = 0xFFFF5555;
    }

    public static final class Optimizers {
        @Opt(value = "Consumable optimizer", note = "some servers disallow optimizers") public boolean consumable = false;
        @Opt(value = "Crossbow optimizer", note = "some servers disallow optimizers") public boolean crossbow = false;
        @Opt(value = "Crystal optimizer", note = "some servers disallow optimizers") public boolean crystal = false;
    }

    public static final class Fixes {
        @Opt(value = "Shield bug fix", note = "other players' raised shields, disable sound") public boolean shield = true;
        @Opt("Show shields raised only once they block (5 ticks)") public boolean shieldDelay = false;
        @Opt(value = "Shield banner fix", note = "full-detail banner patterns") public boolean shieldBanner = true;
        @Opt("No pearl interpolation") public boolean noPearl = false;
        @Opt("Pearl: ghost at the real hitbox") public boolean pearlGhost = true;
        @Opt(value = "Raw input buffer", note = "Windows only") public boolean rawInput = false;
    }

    public static final class Banner {
        @Opt("Custom shield image") public boolean enabled = false;
        @Opt("Shown on shields of") public Who who = Who.SELF;
        @Opt("Animate GIFs") public boolean animate = true;
        public String file = "";
        /** crop rectangle in image fractions */
        public float x = 0, y = 0, w = 1, h = 1;
    }

    public static final class Velocity {
        @Opt("Velocity effects") public boolean enabled = true;
        @Opt(value = "Minimum speed (blocks/tick)", min = 0.2f, max = 3, step = 0.05f) public float minSpeed = 0.7f;
        @Opt("With mace") public boolean mace = true;
        @Opt("With spear") public boolean spear = true;
        @Opt("Lightning arcs") public boolean lightning = true;
        @Opt("Lightning shown for") public Who lightningWho = Who.EVERYONE;
        @Opt(value = "Lightning colour", colour = true) public int lightningColour = 0xFF8FD8FF;
        @Opt("Breeze dash lines") public boolean breeze = true;
        @Opt("Dash lines shown for") public Who breezeWho = Who.EVERYONE;
        @Opt(value = "Dash line colour", colour = true) public int breezeColour = 0xFFFFFFFF;
        @Opt("Ember spiral") public boolean spiral = false;
        @Opt("Spiral shown for") public Who spiralWho = Who.EVERYONE;
        @Opt(value = "Spiral colour", colour = true) public int spiralColour = 0xFFFFA030;
        @Opt("Wake rings") public boolean rings = false;
        @Opt("Rings shown for") public Who ringsWho = Who.EVERYONE;
        @Opt(value = "Ring colour", colour = true) public int ringsColour = 0xFFB080FF;
    }

    public static final class Hits {
        @Opt("Mace and spear hit effects") public boolean enabled = true;
        @Opt(value = "Only above speed (blocks/tick)", min = 0, max = 3, step = 0.05f) public float minSpeed = 0.5f;
        @Opt(value = "Effect size", min = 0.3f, max = 3, step = 0.1f, hard = 50) public float size = 1;
        @Opt("Shockwave") public boolean shockwave = true;
        @Opt("Shockwave shown for") public Who shockwaveWho = Who.EVERYONE;
        @Opt(value = "Shockwave colour", colour = true) public int shockwaveColour = 0xFFE8F4FF;
        @Opt("Shard burst") public boolean shards = true;
        @Opt("Burst shown for") public Who shardsWho = Who.EVERYONE;
        @Opt(value = "Burst colour", colour = true) public int shardsColour = 0xFFFFD860;
        @Opt("Skyfall pillar") public boolean pillar = false;
        @Opt("Pillar shown for") public Who pillarWho = Who.EVERYONE;
        @Opt(value = "Pillar colour", colour = true) public int pillarColour = 0xFFFF6070;
        @Opt(value = "Impact frames", note = "FLASHES THE SCREEN; off by default") public boolean impact = false;
        @Opt(value = "Impact intensity", min = 0.1f, max = 1, step = 0.05f, hard = 1) public float impactIntensity = 0.4f;
        @Opt("Impact frames for hits by") public Who impactWho = Who.SELF;
    }

    public static final class Inputs {
        @Opt("Tick input visualizer") public boolean enabled = false;
        @Opt(value = "Ticks shown", min = 5, max = 40, step = 1, hard = 40) public int ticks = 20;
        @Opt(value = "Rows", min = 1, max = 12, step = 1, hard = 20) public int rows = 8;
        @Opt("Release markers") public boolean releases = false;
        @Opt("Handled-inputs list") public boolean flushed = false;
        @Opt(value = "Keyboard colour", colour = true) public int keyColour = 0xFF55FFFF;
        @Opt(value = "Mouse colour", colour = true) public int mouseColour = 0xFFFFAA00;
    }

    public static final class Chams {
        @Opt("Totem pop chams") public boolean enabled = true;
        @Opt("Shown for") public Who who = Who.OTHERS;
        @Opt(value = "Colour", colour = true) public int colour = 0x9955FF99;
        @Opt(value = "Seconds", min = 0.2f, max = 5, step = 0.1f) public float seconds = 1.5f;
        @Opt("Fade out") public boolean fade = true;
        @Opt(value = "Rise (blocks)", min = 0, max = 4, step = 0.25f) public float rise = 0;
        @Opt("Disperse") public boolean disperse = false;
        @Opt(value = "Disperse distance", min = 0.2f, max = 8, step = 0.2f) public float disperseDistance = 3;
    }

    public static final class Replacements {
        @Opt(value = "Build pack from replace folder", note = "textures (.png) and sounds (.ogg)")
        public boolean enabled = true;
    }

    public enum Trigger { HIT, VELOCITY }

    public enum Holding { MACE_OR_SPEAR, ANYTHING }

    public enum Shape { POINT, SPHERE, BALL, RING, FACING_RING, DISC, COLUMN, SPIRAL, CONE, TRAIL, BOX }

    public enum Motion { NONE, OUTWARD, INWARD, UP, DOWN, FORWARD, BACKWARD, SWIRL, RANDOM }

    /** One vanilla-particle effect. */
    public static final class Emitter {
        public Trigger trigger = Trigger.HIT;
        public String particle = "minecraft:flame";
        @Opt("Enabled") public boolean enabled = true;
        @Opt("Shown for") public Who who = Who.EVERYONE;
        @Opt("While holding") public Holding holding = Holding.MACE_OR_SPEAR;
        @Opt(value = "Only above speed (blocks/tick)", min = 0, max = 3, step = 0.05f) public float minSpeed = 0;
        @Opt("Shape") public Shape shape = Shape.SPHERE;
        @Opt(value = "Particles", min = 1, max = 200, step = 1, hard = 5000) public int count = 30;
        @Opt("More when faster") public boolean scale = false;
        @Opt(value = "Radius (blocks)", min = 0, max = 8, step = 0.1f, hard = 64) public float radius = 1;
        @Opt(value = "Height / length", min = 0, max = 10, step = 0.1f, hard = 64) public float height = 2;
        @Opt(value = "Raise from feet", min = -3, max = 5, step = 0.1f) public float offsetY = 1;
        @Opt("Motion") public Motion motion = Motion.OUTWARD;
        @Opt(value = "Particle speed", min = 0, max = 2, step = 0.01f, hard = 20) public float speed = 0.15f;
        @Opt(value = "Random spread", min = 0, max = 3, step = 0.05f, hard = 20) public float spread = 0;
        @Opt(value = "Turn per tick (degrees)", min = 0, max = 90, step = 1) public float spin = 0;
        @Opt(value = "Spiral turns", min = 0.5f, max = 10, step = 0.5f, hard = 200) public float turns = 3;
        @Opt(value = "Every N ticks", min = 1, max = 40, step = 1) public int every = 1;
        @Opt(value = "Bursts per hit", min = 1, max = 20, step = 1, hard = 200) public int repeats = 1;
        @Opt(value = "Ticks between bursts", min = 1, max = 20, step = 1) public int delay = 3;
        @Opt(value = "Dust / spell colour", colour = true) public int colour = 0xFFFF4040;
        @Opt(value = "Dust fades to", colour = true) public int colour2 = 0xFFFFD040;
        @Opt(value = "Dust size", min = 0.1f, max = 4, step = 0.1f, hard = 4) public float size = 1;

        public Emitter copy() {
            return GSON.fromJson(GSON.toJson(this), Emitter.class);
        }
    }

    /** A place where its own sounds are turned down, as a circle around a point. */
    public static final class Area {
        public String dimension = "";
        public double x, y, z;
        @Opt(value = "Radius (blocks)", min = 2, max = 64, step = 1) public float radius = 16;
        /** sound id to volume, 0 to 1 */
        public Map<String, Float> volumes = new LinkedHashMap<>();
    }

    public static final class Muffler {
        @Opt("Sound muffler") public boolean enabled = true;
        /** sound id to volume, 0 to 1, everywhere */
        public Map<String, Float> volumes = new LinkedHashMap<>();
        public List<Area> areas = new ArrayList<>();
    }

    public enum BackgroundMode { VANILLA, IMAGE, PANORAMA }

    public static final class Background {
        @Opt("Menu background") public BackgroundMode mode = BackgroundMode.VANILLA;
        @Opt("Animate GIFs") public boolean animate = true;
        @Opt(value = "Darken", min = 0, max = 0.9f, hard = 1) public float dim = 0;
        public String file = "";
        public String panorama = "";
    }

    /** A picture of the player's own on the HUD. */
    public static final class HudImage {
        public String id = "";
        public String file = "";
        @Opt("Shown") public boolean enabled = true;
        @Opt(value = "Width", min = 8, max = 320, step = 1, hard = 4000) public float width = 64;
        @Opt("Opacity") public float opacity = 1;
        @Opt("Animate GIFs") public boolean animate = true;
    }

    /** Sharing cosmetics with other players through a sync server. */
    public static final class Sync {
        @Opt(value = "Player sync", note = "needs a server address") public boolean enabled = false;
        @Opt("Server") public String server = "";
        @Opt("Show others' particle effects") public boolean showFx = true;
        @Opt("Show others' shield images") public boolean showShields = true;
        @Opt(value = "Most particles/s from one", min = 0, max = 600, step = 10, hard = 2000) public int perPlayer = 150;
        @Opt(value = "Most particles/s from all", min = 0, max = 3000, step = 50, hard = 8000) public int total = 600;
        @Opt(value = "Most effects per player", min = 0, max = 8, step = 1, hard = 8) public int effects = 4;
        @Opt("Share my particle effects") public boolean shareFx = true;
        @Opt("Share my shield image") public boolean shareShield = true;
        /** player ids whose cosmetics are never shown */
        public List<String> hidden = new ArrayList<>();
    }

    /** HUD element placement: x and y are fractions of the screen for the element's own anchor point. */
    public static final class Place {
        public float x, y, scale = 1;

        public Place() {
        }

        public Place(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    public static final class Data {
        /** settings layout, so changed defaults can be moved on once in an existing file */
        public int version;
        public Muffler sounds = new Muffler();
        public Background background = new Background();
        public Sync sync = new Sync();
        public List<HudImage> images = new ArrayList<>();
        public Reach reach = new Reach();
        public View view = new View();
        public Crosshair crosshair = new Crosshair();
        public Inventory inventory = new Inventory();
        public Armour armour = new Armour();
        public Potions potions = new Potions();
        public Warnings warnings = new Warnings();
        public Inputs inputs = new Inputs();
        public Velocity velocity = new Velocity();
        public Hits hits = new Hits();
        public Chams chams = new Chams();
        public Banner banner = new Banner();
        public Optimizers optimizers = new Optimizers();
        public Fixes fixes = new Fixes();
        public Replacements replacements = new Replacements();
        public List<Emitter> particles = new ArrayList<>();
        public Map<String, Place> hud = new LinkedHashMap<>();
    }

    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int VERSION = 2;
    public static Data data = new Data();
    public static Path dir;

    private Config() {
    }

    public static void load(Path configDir) {
        dir = configDir;
        Path file = dir.resolve("config.json");
        try {
            Files.createDirectories(dir);
            if (Files.exists(file)) {
                Data read = GSON.fromJson(Files.readString(file), Data.class);
                if (read != null) data = upgrade(read);
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("pioneers_utility: config unreadable, using defaults: " + e);
        }
    }

    /** Moves settings from an older layout on; the new defaults replace the old ones, other choices are kept. */
    static Data upgrade(Data d) {
        if (d.version < 2) {
            d.reach.enabled = false;
            if (d.chams.disperseDistance == 1.2f) d.chams.disperseDistance = 3;
            // the one list of warnings became one element for each kind
            Place all = d.hud.remove("warnings");
            if (all != null) {
                String[] kinds = {"warn_healing", "warn_potions", "warn_apples", "warn_armour"};
                for (int i = 0; i < kinds.length; i++) {
                    // the armour list grows with the pieces worn, so it keeps clear of the others
                    Place p = new Place(all.x, Math.max(0, Math.min(1, i == 3 ? all.y + 0.44f : all.y + (i - 1) * 0.06f)));
                    p.scale = all.scale;
                    d.hud.put(kinds[i], p);
                }
            }
        }
        d.version = VERSION;
        return d;
    }

    /** A file the user named, inside one of our folders; null when the name is not a plain file name. */
    public static Path file(String folder, String name) {
        if (dir == null || name == null || name.isEmpty() || name.startsWith(".") || name.indexOf('/') >= 0
                || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0) return null;
        return dir.resolve(folder).resolve(name);
    }

    public static void save() {
        if (dir == null) return;
        data.version = VERSION;
        try {
            Files.writeString(dir.resolve("config.json"), GSON.toJson(data));
        } catch (IOException e) {
            System.err.println("pioneers_utility: cannot save config: " + e);
        }
    }
}
