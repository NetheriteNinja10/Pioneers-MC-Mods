package org.pioneers.utility.core;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** What the core needs to know from the running game. */
public interface Game {
    record Stack(Object handle, String id, String name, int count, int damage, int maxDamage) {
        public boolean empty() {
            return handle == null;
        }

        public static final Stack EMPTY = new Stack(null, "", "", 0, 0, 0);
    }

    record Effect(Object handle, String name, int amplifier, int ticks, boolean infinite) {
    }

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

    /**
     * Tells Mojang that this account is joining a server of the given id, which that server can then check. Blocks.
     * Returns null on success, otherwise why it failed (an offline account always fails).
     */
    String joinSession(String serverId);

    /** the other players in the world */
    List<Other> players();

    void runOnMain(Runnable task);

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
