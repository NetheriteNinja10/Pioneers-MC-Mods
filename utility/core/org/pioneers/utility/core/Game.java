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

    void editHud();

    void openItemSizes();

    void openCrop();

    void playWarning();

    /** health points, two to a heart */
    float health();

    /** drinkable, splash and lingering healing potions carried */
    int healingPotions();

    /** the particles an effect can use */
    Set<String> particleIds();

    void particle(String id, double x, double y, double z, double vx, double vy, double vz, int argb, int argb2, float size);

    void openParticles(Config.Trigger trigger);

    /** closes the menu and plays the effect a few blocks ahead */
    void preview(Config.Emitter emitter);
}
