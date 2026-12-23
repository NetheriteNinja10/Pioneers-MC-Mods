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
        @Opt("Item sizes apply to dropped items") public boolean sizesDropped = false;
        @Opt(value = "Particle cosmetics", note = "yours and other players'") public boolean particles = true;
        @Opt(value = "Ping numbers", note = "in the player list") public boolean pingNumbers = false;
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
        @Opt("Durability bar as well") public boolean bar = false;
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
        @Opt("Potion effect running out") public boolean effects = false;
        @Opt(value = "Warn this many seconds before", min = 1, max = 120, step = 1, hard = 3600) public int effectSeconds = 15;
        @Opt(value = "Only these effects", note = "names with commas, empty: all") public String effectFilter = "";
        @Opt("Skip beacon and conduit effects") public boolean effectSkipAmbient = true;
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

    public static final class HitRange {
        @Opt(value = "Hit range circle", note = "has its own key binding") public boolean enabled = false;
        @Opt(value = "Colour", colour = true) public int colour = 0xC0FF5555;
        @Opt(value = "Change colour when you can hit", note = "while you aim at something in reach") public boolean highlight = true;
        @Opt(value = "Colour when you can hit", colour = true) public int hitColour = 0xE055FF55;
        @Opt(value = "Line width", min = 0.01f, max = 0.2f, step = 0.01f) public float width = 0.04f;
        @Opt("Spear reach circle") public boolean spear = false;
        @Opt("Spear circle only with a spear in hand") public boolean spearOnlyHeld = true;
        @Opt(value = "Spear circle colour", colour = true) public int spearColour = 0xC055C8FF;
    }

    public enum MirrorKey { TOGGLE, HOLD }

    /** a chat message or command sent when its key is pressed */
    public static final class Macro {
        public String text = "";
        /** the game's name for the key, such as "key.keyboard.g"; empty when unbound */
        public String key = "";
        /** switched off, it keeps its text and key but sends nothing */
        public boolean enabled = true;
    }

    public static final class Mirror {
        @Opt("Rear view mirror") public boolean enabled = false;
        @Opt(value = "Its key", note = "toggles it, or shows it while held") public MirrorKey key = MirrorKey.TOGGLE;
        @Opt(value = "Width", min = 60, max = 320, step = 4, hard = 1000) public int width = 160;
        @Opt(value = "Height", min = 24, max = 160, step = 2, hard = 600) public int height = 50;
        @Opt(value = "Pictures per second", min = 5, max = 60, step = 5, hard = 240) public int rate = 30;
        @Opt("Mirrored, like a real one") public boolean flip = true;
        @Opt(value = "Border colour", colour = true) public int border = 0xFF15171C;
    }

    public enum VoiceSort { RECENT, DISTANCE, ALPHABETICAL }

    public enum VoiceAlign { LEFT, RIGHT }

    public enum VoiceStack { DOWN, UP }

    public enum Indicator { WAVE, BARS, DOT }

    public enum VoiceDistance { OFF, BLOCKS }

    public static final class Voice {
        @Opt(value = "Voice visualizer", note = "needs Simple Voice Chat") public boolean enabled = false;
        @Opt("Show yourself") public boolean showSelf = true;
        @Opt("Order") public VoiceSort sort = VoiceSort.RECENT;
        @Opt(value = "Most shown", min = 1, max = 32, step = 1) public int maxEntries = 8;
        @Opt("Alignment") public VoiceAlign alignment = VoiceAlign.RIGHT;
        @Opt("List grows") public VoiceStack stack = VoiceStack.DOWN;
        @Opt(value = "Space between rows", min = 0, max = 40, step = 1) public int entrySpacing = 0;
        @Opt("Face") public boolean showFace = true;
        @Opt(value = "Face size", min = 4, max = 48, step = 1) public int iconSize = 8;
        @Opt("Name") public boolean showName = true;
        @Opt(value = "Name scale", min = 0.5f, max = 2, step = 0.05f) public float nameScale = 1;
        @Opt(value = "Longest name", min = 20, max = 260, step = 5) public int maxNameWidth = 120;
        @Opt("Distance") public VoiceDistance distance = VoiceDistance.OFF;
        @Opt("Speaking indicator") public boolean showIndicator = true;
        @Opt("Indicator style") public Indicator indicator = Indicator.WAVE;
        @Opt(value = "Wave follows the voice", note = "draws the sound itself; off: a sine as tall as it is loud")
        public boolean followAudio = true;
        @Opt(value = "Width of the voice wave", min = 14, max = 96, step = 2) public int waveWidth = 40;
        @Opt(value = "Level sensitivity", min = 0.2f, max = 3, step = 0.1f) public float sensitivity = 1;
        @Opt("Show whispering differently") public boolean whisperDistinct = true;
        @Opt(value = "Whisper dimming", min = 0.1f, max = 1, step = 0.05f) public float whisperDim = 0.55f;
        @Opt("Row background") public boolean background = false;
        @Opt(value = "Background colour", colour = true) public int backgroundColour = 0xFF000000;
        @Opt(value = "Background opacity", min = 0, max = 1) public float backgroundOpacity = 0.45f;
        @Opt("Row border") public boolean border = false;
        @Opt(value = "Border colour", colour = true) public int borderColour = 0xFFFFFFFF;
        @Opt(value = "Corner radius", min = 0, max = 8, step = 1) public int cornerRadius = 3;
        @Opt(value = "Padding", min = 0, max = 16, step = 1) public int innerPadding = 4;
        @Opt(value = "Name colour", colour = true) public int nameColour = 0xFFFFFFFF;
        @Opt(value = "Speaking colour", colour = true) public int speakingColour = 0xFF55FF55;
        @Opt(value = "Whisper colour", colour = true) public int whisperColour = 0xFFAAAAAA;
        @Opt(value = "Stays after the last sound (ms)", min = 50, max = 2000, step = 50) public int speakingTimeoutMs = 300;
        @Opt(value = "Holds (ms)", min = 0, max = 2000, step = 50) public int holdMs = 150;
        @Opt(value = "Fade in (ms)", min = 0, max = 2000, step = 20) public int fadeInMs = 120;
        @Opt(value = "Fade out (ms)", min = 0, max = 4000, step = 50) public int fadeOutMs = 400;
        @Opt("Slide in") public boolean slideIn = true;
        @Opt("Hide with the HUD (F1)") public boolean respectHudHidden = true;
        @Opt("Hide while chat is open") public boolean hideWhenChatOpen = false;
    }

    public static final class Banner {
        @Opt("Custom shield image") public boolean enabled = false;
        @Opt("Animate GIFs") public boolean animate = true;
        public String file = "";
        /** crop rectangle in image fractions */
        public float x = 0, y = 0, w = 1, h = 1;
    }

    public static final class Velocity {
        @Opt("Velocity effects") public boolean enabled = false;
        @Opt(value = "Minimum speed (blocks/tick)", min = 0.2f, max = 3, step = 0.05f) public float minSpeed = 0.7f;
        @Opt("With mace") public boolean mace = true;
        @Opt("With spear") public boolean spear = true;
        @Opt("Lightning arcs") public boolean lightning = true;
        @Opt(value = "Lightning colour", colour = true) public int lightningColour = 0xFF8FD8FF;
        @Opt("Breeze dash lines") public boolean breeze = true;
        @Opt(value = "Dash line colour", colour = true) public int breezeColour = 0xFFFFFFFF;
        @Opt("Ember spiral") public boolean spiral = false;
        @Opt(value = "Spiral colour", colour = true) public int spiralColour = 0xFFFFA030;
        @Opt("Wake rings") public boolean rings = false;
        @Opt(value = "Ring colour", colour = true) public int ringsColour = 0xFFB080FF;
    }

    public static final class Hits {
        @Opt("Mace and spear hit effects") public boolean enabled = false;
        @Opt(value = "Only above speed (blocks/tick)", min = 0, max = 3, step = 0.05f) public float minSpeed = 0.5f;
        @Opt(value = "Effect size", min = 0.3f, max = 3, step = 0.1f, hard = 50) public float size = 1;
        @Opt("Shockwave") public boolean shockwave = true;
        @Opt(value = "Shockwave colour", colour = true) public int shockwaveColour = 0xFFE8F4FF;
        @Opt("Shard burst") public boolean shards = true;
        @Opt(value = "Burst colour", colour = true) public int shardsColour = 0xFFFFD860;
        @Opt("Skyfall pillar") public boolean pillar = false;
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
        @Opt("Totem pop chams") public boolean enabled = false;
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
        /** only an effect another player shares reaches other players: yours is shown on you alone */
        public Who who = Who.EVERYONE;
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
        @Opt(value = "Panorama: spin speed", min = 0, max = 5, step = 0.25f) public float spin = 1;
        @Opt(value = "Panorama: view angle", min = -180, max = 180, step = 5) public float viewAngle = 0;
        @Opt(value = "Panorama: tilt", min = -90, max = 90, step = 1, note = "positive looks down") public float tilt = 10;
        @Opt("Take it facing") public Facing facing = Facing.WHERE_I_LOOK;
        @Opt(value = "Take it turned by", min = -180, max = 180, step = 5) public float captureTurn = 0;
        @Opt("Take it at size") public FaceSize size = FaceSize.MEDIUM;
        @Opt(value = "Take it without particles", note = "frozen smoke and sparks look odd on a menu that turns") public boolean noParticles = true;
    }

    public static final class Shulker {
        @Opt("Preview shulker boxes") public boolean enabled = true;
        @Opt("Show") public ShulkerShow show = ShulkerShow.EVERY_SLOT;
        @Opt(value = "Totals as stacks + extra", note = "1×64+11 instead of 75") public boolean stacks = false;
    }

    public enum ShulkerShow { EVERY_SLOT, TOTALS }

    public static final class MainMenu {
        @Opt("Customise the main menu") public boolean enabled = false;
        @Opt("Buttons") public ButtonStyle style = ButtonStyle.VANILLA;
        @Opt(value = "Flat button colour", colour = true) public int colour = 0xC0101218;
        @Opt(value = "Flat button text", colour = true) public int textColour = 0xFFFFFFFF;
        @Opt("Logo") public Logo logo = Logo.VANILLA;
        @Opt("Logo text") public String title = "Pioneers";
        @Opt(value = "Logo size", min = 0.3f, max = 3, step = 0.1f, hard = 8) public float logoSize = 1;
        @Opt("Splash text") public boolean splash = true;
        @Opt("Show who is on your servers") public boolean ping = true;
        public String logoFile = "";
        public Map<String, Placement> places = new LinkedHashMap<>();
        public List<Server> servers = new ArrayList<>();
    }

    public static final class Placement {
        /** centre, as a share of the screen; used once moved */
        public float x, y;
        public boolean moved, hidden;
        /** 0 keeps the usual width */
        public float width;
    }

    public static final class Server {
        public String name = "";
        public String address = "";
    }

    public enum ButtonStyle { VANILLA, FLAT }

    public enum Logo { VANILLA, PICTURE, TEXT, HIDDEN }

    public enum Facing { WHERE_I_LOOK, NORTH, EAST, SOUTH, WEST }

    public enum FaceSize {
        SMALL(512), MEDIUM(1024), LARGE(2048);

        public final int pixels;

        FaceSize(int pixels) {
            this.pixels = pixels;
        }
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
    public enum GlintColours { ONE, TWO, RAINBOW }

    /** the enchantment shimmer on your own things; what you see on others' comes from player sync */
    public static final class Glint {
        @Opt(value = "Colour my enchant glint", note = "others see it with player sync") public boolean enabled = false;
        @Opt("Colours") public GlintColours colours = GlintColours.ONE;
        @Opt(value = "Colour", colour = true) public int colour = 0xFF40E0FF;
        @Opt(value = "Second", colour = true, note = "used by TWO") public int colour2 = 0xFFFF40B0;
        @Opt(value = "Brightness", min = 0.2f, max = 2, step = 0.05f) public float brightness = 1;
        @Opt("In inventories and hotbar") public boolean inventories = true;
        @Opt("On items in hand") public boolean held = true;
        @Opt("On worn armour and elytra") public boolean armour = true;
    }

    public static final class Sync {
        @Opt(value = "Player sync", note = "needs a server address") public boolean enabled = false;
        @Opt("Server") public String server = "";
        @Opt("Show others' particle effects") public boolean showFx = true;
        @Opt("Show others' shield images") public boolean showShields = true;
        @Opt("Show others' enchant glint") public boolean showGlints = true;
        @Opt(value = "Most particles/s from one", min = 0, max = 600, step = 10, hard = 2000) public int perPlayer = 150;
        @Opt(value = "Most particles/s from all", min = 0, max = 3000, step = 50, hard = 8000) public int total = 600;
        @Opt(value = "Most effects per player", min = 0, max = 8, step = 1, hard = 8) public int effects = 4;
        @Opt("Share my particle effects") public boolean shareFx = true;
        @Opt("Share my shield image") public boolean shareShield = true;
        @Opt("Share my enchant glint") public boolean shareGlint = true;
        @Opt("Show others' trim colours") public boolean showTrims = true;
        @Opt("Share my trim colours") public boolean shareTrim = true;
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

    /** What a rule for item borders or tooltips looks at. The most particular wins: item, then name, then colour. */
    public enum MatchBy { ITEM, GROUP, NAME, NAME_IN_GROUP, COLOUR }

    /** A named set of items that border and tooltip rules and item sizes can take as one. */
    public static final class ItemGroup {
        public String name = "";
        /** item ids, and patterns such as *_sword (with no namespace they match the items of every mod) */
        public List<String> items = new ArrayList<>();
        public TrimStyle trim = new TrimStyle();
    }

    /** The custom trim colour of an item group; only an account the admin granted it to can switch it on. */
    public static final class TrimStyle {
        @Opt("Custom trim colour") public boolean enabled = false;
        @Opt(value = "A colour for each shade", note = "trim pictures have 8 shades") public boolean perShade = false;
        @Opt(value = "Colour", colour = true) public int colour = 0xFFB46CFF;
        @Opt(value = "Fade into", colour = true, note = "alpha 0: one colour") public int colour2 = 0;
        @Opt(value = "Shade 1 (lightest)", colour = true) public int shade1 = 0xFFFFF0FF;
        @Opt(value = "Shade 2", colour = true) public int shade2 = 0xFFF0C0FF;
        @Opt(value = "Shade 3", colour = true) public int shade3 = 0xFFD890FF;
        @Opt(value = "Shade 4", colour = true) public int shade4 = 0xFFB46CFF;
        @Opt(value = "Shade 5", colour = true) public int shade5 = 0xFF9050E0;
        @Opt(value = "Shade 6", colour = true) public int shade6 = 0xFF7038B8;
        @Opt(value = "Shade 7", colour = true) public int shade7 = 0xFF522888;
        @Opt(value = "Shade 8 (darkest)", colour = true) public int shade8 = 0xFF361860;
        @Opt("Glowing aura") public boolean aura = false;
        @Opt(value = "Aura colour", colour = true, note = "alpha 0: the trim's colours") public int auraColour = 0;
        @Opt(value = "Aura strength", min = 0.1f, max = 1f, step = 0.05f) public float auraStrength = 0.7f;
        @Opt(value = "Aura size", min = 0.3f, max = 2.5f, step = 0.1f) public float auraSize = 1f;

        /** the 8 shades as RRGGBB, lightest first */
        public int[] shades() {
            return new int[] {shade1 & 0xFFFFFF, shade2 & 0xFFFFFF, shade3 & 0xFFFFFF, shade4 & 0xFFFFFF,
                    shade5 & 0xFFFFFF, shade6 & 0xFFFFFF, shade7 & 0xFFFFFF, shade8 & 0xFFFFFF};
        }
    }

    public enum ColourFrom { ITEM_NAME, CUSTOM, RAINBOW }

    public enum BorderShape { FRAME, ROUNDED, DOUBLE, CORNERS, GLOW, UNDERLINE }

    public enum BorderAnim { NONE, PULSE, CHASE }

    public static final class BorderStyle {
        @Opt("Show a border") public boolean show = true;
        @Opt("Shape") public BorderShape shape = BorderShape.FRAME;
        @Opt("Colour from") public ColourFrom colourFrom = ColourFrom.ITEM_NAME;
        @Opt(value = "Colour", colour = true) public int colour = 0xFFFFD45A;
        @Opt(value = "Fade into", colour = true, note = "alpha 0: one colour") public int colour2 = 0;
        @Opt(value = "Opacity", min = 0.1f, max = 1) public float opacity = 0.9f;
        @Opt(value = "Thickness", min = 0.25f, max = 3, step = 0.25f) public float thickness = 1;
        @Opt(value = "Tinted background", min = 0, max = 1) public float fill = 0.15f;
        @Opt("Animation") public BorderAnim animation = BorderAnim.NONE;
        @Opt(value = "Animation speed", min = 0.1f, max = 4, step = 0.1f) public float speed = 1;
        @Opt("Also on plain white names") public boolean white = true;
    }

    public enum TooltipBackground { PANEL, VOID, PICTURE, SOLID, GLASS, STRIPES, GRID, CHECKER, BRICKS, WAVES, LAVA }

    public enum PictureFit { COVER, STRETCH, TILE }

    public enum TooltipFrame { LINE, DOUBLE, ORNATE, GLOW, NONE, ROUNDED, BEVEL, DASHED, NEON, BRACKETS, STITCH }

    public enum NameLook { PLAIN, GRADIENT, RAINBOW, SHINE }

    public enum IconPlace { BESIDE, CROWN, NONE }

    public enum TooltipEffect { SWEEP, SPARKLES, EMBERS, END_MOTES, NONE, SNOW, RAIN, FIREFLIES, LIGHTNING, AURORA, SCANLINES, PULSE, BUBBLES }

    public static final class TooltipStyle {
        @Opt("Style this tooltip") public boolean show = true;
        @Opt("Background") public TooltipBackground background = TooltipBackground.PANEL;
        @Opt(value = "Top shade", colour = true) public int top = 0xF01A1A2C;
        @Opt(value = "Low shade", colour = true) public int bottom = 0xF00A0A14;
        @Opt("Picture: how it fits") public PictureFit fit = PictureFit.COVER;
        @Opt(value = "Picture: darken", min = 0, max = 0.9f, hard = 1) public float dim = 0.35f;
        public String picture = "";
        @Opt("Border") public TooltipFrame frame = TooltipFrame.DOUBLE;
        @Opt("Border colour from") public ColourFrom colourFrom = ColourFrom.ITEM_NAME;
        @Opt(value = "Edge colour", colour = true) public int colour = 0xFFFFD45A;
        @Opt(value = "Fade into", colour = true, note = "alpha 0: a darker shade") public int colour2 = 0;
        @Opt("Name") public NameLook name = NameLook.PLAIN;
        @Opt("Line under the name") public boolean divider = true;
        @Opt("Show the item") public IconPlace icon = IconPlace.BESIDE;
        @Opt("Effect") public TooltipEffect effect = TooltipEffect.SWEEP;
        @Opt(value = "Effect amount", min = 0.2f, max = 3, step = 0.1f) public float amount = 1;
        @Opt(value = "Animation speed", min = 0, max = 4, step = 0.1f) public float speed = 1;
        @Opt("Extra line under the name") public String subtitle = "";
    }

    public static class Rule {
        public MatchBy by = MatchBy.ITEM;
        /** an item id, the name of an item group, part of a name, or a name colour as RRGGBB */
        public String match = "";
        /** name rules: also look in the item's lore */
        public boolean lore;
        /** NAME_IN_GROUP rules: the group the item must be in too */
        public String group = "";
    }

    /** One rule for both looks; a null style leaves that look to the rules below it, then to the global style. */
    public static final class ItemRule extends Rule {
        public TooltipStyle tooltip;
        public BorderStyle border;
    }

    public static final class BorderRule extends Rule {
        public BorderStyle style = new BorderStyle();
    }

    public static final class TooltipRule extends Rule {
        public TooltipStyle style = new TooltipStyle();
    }

    public static final class Borders {
        @Opt("Item borders") public boolean enabled = false;
        @Opt("In inventories and chests") public boolean inventories = true;
        @Opt("On the hotbar") public boolean hotbar = true;
        public BorderStyle style = new BorderStyle();
        /** only read from settings of older versions; see Data.rules */
        public List<BorderRule> rules;
    }

    public static final class Tooltips {
        @Opt("Fancy item tooltips") public boolean enabled = false;
        public TooltipStyle style = new TooltipStyle();
        /** only read from settings of older versions; see Data.rules */
        public List<TooltipRule> rules;
    }

    /** The one rule that comes ready made; it can be changed or removed like any other. */
    static ItemRule dragonEgg() {
        ItemRule rule = new ItemRule();
        rule.match = "minecraft:dragon_egg";
        TooltipStyle s = rule.tooltip = new TooltipStyle();
        s.background = TooltipBackground.VOID;
        s.top = 0xF61B0632;
        s.bottom = 0xF6030108;
        s.frame = TooltipFrame.ORNATE;
        s.colourFrom = ColourFrom.CUSTOM;
        s.colour = 0xFFF08CFF;
        s.colour2 = 0xFF6A33E0;
        s.name = NameLook.SHINE;
        s.icon = IconPlace.CROWN;
        s.effect = TooltipEffect.END_MOTES;
        s.subtitle = "The last of the dragon's line";
        return rule;
    }

    public static final class Data {
        /** settings layout, so changed defaults can be moved on once in an existing file */
        public int version;
        /** every HUD element hidden at once, by its key; their own settings stay as they are */
        public boolean hudOff;
        public Muffler sounds = new Muffler();
        public Background background = new Background();
        public Shulker shulker = new Shulker();
        public List<ItemGroup> groups = new ArrayList<>();
        /** item borders and tooltips, the first that fits an item wins */
        public List<ItemRule> rules = new ArrayList<>(List.of(dragonEgg()));
        public HitRange hitRange = new HitRange();
        public Mirror mirror = new Mirror();
        public List<Macro> macros = new ArrayList<>();
        public Voice voice = new Voice();
        public Borders borders = new Borders();
        public Tooltips tooltips = new Tooltips();
        public Glint glint = new Glint();
        public MainMenu menu = new MainMenu();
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
    private static final int VERSION = 4;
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
        if (d.version < 3) {
            // cosmetic effects now start off; turning one on again is remembered
            d.velocity.enabled = false;
            d.hits.enabled = false;
            d.chams.enabled = false;
        }
        if (d.version < 4) combineRules(d);
        d.version = VERSION;
        return d;
    }

    /** Border and tooltip rules were two lists ranked by kind; now one list in order, tooltip rules first. */
    private static void combineRules(Data d) {
        d.rules = new ArrayList<>();
        if (d.tooltips.rules == null) d.rules.add(dragonEgg());
        for (MatchBy by : MatchBy.values()) {
            if (d.tooltips.rules == null) break;
            for (TooltipRule old : d.tooltips.rules) {
                if (old.by != by) continue;
                ItemRule rule = new ItemRule();
                rule.by = old.by;
                rule.match = old.match;
                rule.tooltip = old.style;
                d.rules.add(rule);
            }
        }
        for (MatchBy by : MatchBy.values()) {
            if (d.borders.rules == null) break;
            for (BorderRule old : d.borders.rules) {
                if (old.by != by) continue;
                ItemRule same = null;
                for (ItemRule rule : d.rules) {
                    if (rule.by == by && rule.border == null && rule.match.equalsIgnoreCase(old.match)) same = rule;
                }
                if (same == null) {
                    same = new ItemRule();
                    same.by = old.by;
                    same.match = old.match;
                    d.rules.add(same);
                }
                same.border = old.style;
            }
        }
        d.tooltips.rules = null;
        d.borders.rules = null;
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
