package org.pioneers.utility.core;

/** 2D drawing in scaled GUI pixels; each Minecraft version implements it once. */
public interface Canvas {
    int width();

    int height();

    void fill(float x1, float y1, float x2, float y2, int argb);

    void text(String text, float x, float y, int argb);

    int textWidth(String text);

    /** An item icon (16x16) with its count and durability bar; stack is the version's ItemStack. */
    void item(Object stack, float x, float y, boolean decorations);

    /** A status effect icon of the given size. */
    void effectIcon(Object effect, float x, float y, float size);

    /** The part (u0,v0)-(u1,v1) of a texture, multiplied by a colour (white leaves it as it is). */
    void image(String texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int argb);

    default void image(String texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1) {
        image(texture, x, y, w, h, u0, v0, u1, v1, 0xFFFFFFFF);
    }

    /** a player's face from their skin */
    default void face(String uuid, float x, float y, float size, int argb) {
    }

    /** the picture of what is behind the player, cut to the box's shape; see Game.mirrorShown */
    default void mirror(float x, float y, float w, float h, boolean flip) {
    }

    /** the size of one screen pixel in GUI pixels */
    float pixel();

    void push(float x, float y, float scale);

    void pop();
}
