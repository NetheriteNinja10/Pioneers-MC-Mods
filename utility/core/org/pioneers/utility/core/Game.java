package org.pioneers.utility.core;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** What the core needs to know from the running game. */
public interface Game {
    /** colour: of the item's name, 0xRRGGBB */
    record Stack(Object handle, String id, String name, int count, int damage, int maxDamage, int colour) {
        public boolean empty() {
            return handle == null;
        }

        public static final Stack EMPTY = new Stack(null, "", "", 0, 0, 0, 0xFFFFFF);
    }

    record Effect(Object handle, String name, int amplifier, int ticks, boolean infinite) {
    }

    /** something on the main menu, where the game would put it */
    record MenuItem(String key, String label, float x, float y, float w, float h) {
    }

    /** what was on the main menu when it was last shown */
    List<MenuItem> menuItems();

    record Where(double x, double y, double z, String dimension) {
    }

    record Other(String uuid, String name) {
    }

    /** helmet, chestplate, leggings, boots */
    List<Stack> armour();

    Stack mainHand();

    Stack offHand();

    /** the 27 main inventory slots, row by row */
    List<Stack> inventory();

    /** hotbar, main inventory and off hand */
    List<Stack> carried();

    List<Effect> effects();

    float attackStrength();

    boolean entityInReach();

    boolean itemExists(String id);

    /** ids of the items in the registry, for the size editor */
    Set<String> itemIds();

    Stack stackOf(String id);

    /** (re)loads the custom banner image into textures named by the returned list, one per frame */
    List<String> bannerFrames();

    int[] bannerSize();

    void reloadBanner();

    void openFolder(Path folder);

    void rebuildReplacements();

    /** shows another of our screens; closing it comes back here */
    void open(UiView view);

    /** closes the screen that is open, going back to the one before */
    void back();

    /** registers or replaces a texture and returns the name Canvas.image takes */
    String texture(String name, int width, int height, int[] argb);

    void dropTexture(String texture);

    /** the text of a game resource such as "minecraft:particles/flame.json", or null */
    String resourceText(String id);

    Set<String> soundIds();

    void playSound(String id);

    /** where the player is, or null outside a world */
    Where where();

    /** the account's player name */
    String playerName();

    /** the signed-in account's id, 32 hex digits without dashes (read fresh: an account switcher can change it) */
    String playerId();

    /** whether this version draws the custom trim colour of armor (the menu offers it only where it does) */
    default boolean drawsTrimColours() {
        return false;
    }

    /** a request signed with the account's chat key: what Mojang signed (key, expiry), and the signature of the message */
    record Signed(long expires, byte[] key, byte[] keySignature, byte[] signature) {
    }

    /**
     * Signs a message with the private half of the account's chat key pair, the one Mojang has certified for the
     * account. Blocks. Fails with the reason when there is none (an offline account, or one with chat restricted).
     */
    Signed sign(byte[] message) throws java.io.IOException;

    /** the text under the item's name, lines joined by newlines */
    String lore(Object stack);

    /** the name of a player in the player list (including yourself), or null */
    String nameOf(String uuid);

    boolean chatOpen();

    /** says it in chat, or runs it when it starts with a slash */
    void sendChat(String text);

    /** what to call a key, from the game's name for it */
    String keyName(String key);

    /** what one of the game's key bindings does with this key, or null when none has it */
    String keyUse(String key);

    /** how far the player's attacks reach, in blocks */
    float reach();

    /** how far the spear in the main hand reaches, or 0 when it is not one */
    float spearReach();

    /** whether an effect of this kind on the player comes from a beacon or conduit */
    boolean ambient(Object effect);

    /** 1 for shift, 2 for control, added together */
    int modifiers();

    String clipboard();

    void clipboard(String text);

    /** what reads and changes the held item's data components */
    ComponentsApi components();

    /** the other players in the world */
    List<Other> players();

    void runOnMain(Runnable task);

    /** which way the player faces, as the game counts it */
    float yaw();

    /**
     * Renders the six pictures of a panorama around the player, the first looking towards yaw, into
     * directory/screenshots/panorama_0.png to _5.png. They may be written after this returns; size is a wish.
     */
    void capturePanorama(Path directory, float yaw, int size);

    void playWarning();

    /** health points, two to a heart */
    float health();

    /** drinkable, splash and lingering healing potions carried */
    int healingPotions();

    /** the particles an effect can use */
    Set<String> particleIds();

    void particle(String id, double x, double y, double z, double vx, double vy, double vz, int argb, int argb2, float size);

    /** closes the menu and plays the effect a few blocks ahead */
    void preview(Config.Emitter emitter);
}
