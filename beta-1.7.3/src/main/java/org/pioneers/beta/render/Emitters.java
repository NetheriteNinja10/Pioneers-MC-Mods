package org.pioneers.beta.render;

/** What each of beta's glowing blocks and items shines: a colour, and the game's level. */
final class Emitters {
    private Emitters() {
    }

    static final int WARM = 0xFFB066, FIRE = 0xFFA04A, LAVA = 0xFF6A1C, REDSTONE = 0xFF3524;

    /** 0 for a block that keeps vanilla's white */
    static int colour(int block) {
        return switch (block) {
            case 50 -> WARM; // torch
            case 10, 11 -> LAVA;
            case 51 -> FIRE;
            case 62 -> FIRE; // lit furnace
            case 89 -> 0xFFC470; // glowstone
            case 91 -> 0xFFAE4A; // jack o'lantern
            case 90 -> 0xA444FF; // nether portal
            case 76, 74, 94 -> REDSTONE; // torch, ore, repeater
            case 39 -> 0xC8A884; // brown mushroom
            default -> 0;
        };
    }

    /** the light an item gives when held or lying on the ground, 0 for none */
    static int itemLevel(int item) {
        return switch (item) {
            case 50, 89, 91 -> 14;
            case 327 -> 15; // lava bucket
            case 76 -> 9;
            case 348 -> 8; // glowstone dust
            case 259 -> 0;
            default -> 0;
        };
    }

    static int itemColour(int item) {
        return switch (item) {
            case 327 -> LAVA;
            case 348 -> 0xFFC470;
            default -> {
                int colour = item < 256 ? colour(item) : 0;
                yield colour == 0 ? WARM : colour;
            }
        };
    }
}
