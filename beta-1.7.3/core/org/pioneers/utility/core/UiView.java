package org.pioneers.utility.core;

import java.nio.file.Path;
import java.util.List;

/** A screen written against Canvas; the host wraps it in a Minecraft Screen. */
public abstract class UiView {
    public abstract void render(Canvas c, int mouseX, int mouseY);

    public boolean click(double x, double y, int button) {
        return false;
    }

    public void drag(double x, double y, double dx, double dy) {
    }

    public void release(double x, double y) {
    }

    public void scroll(double x, double y, double amount) {
    }

    /** GLFW key code */
    public void key(int code) {
    }

    public void typed(char ch) {
    }

    /** true while the screen waits for a key to bind: the next key or mouse button goes to {@link #captured} */
    public boolean capturing() {
        return false;
    }

    /** the game's name for the key or button pressed, such as "key.keyboard.g"; null when it was called off */
    public void captured(String key) {
    }

    public void dropped(List<Path> files) {
    }

    /** text pasted whole; false to have it typed letter by letter instead */
    public boolean paste(String text) {
        return false;
    }

    /** true while a text box is open, so Escape closes the box and not the screen */
    public boolean typing() {
        return false;
    }

    /** true when the world should stay visible without a dim background */
    public boolean transparent() {
        return false;
    }

    public void closed() {
        Config.save();
    }

    static void button(Canvas c, float x, float y, float w, float h, String label, int mx, int my) {
        c.fill(x, y, x + w, y + h, inside(mx, my, x, y, w, h) ? 0xE0505A70 : 0xE0303440);
        c.text(label, x + (w - c.textWidth(label)) / 2, y + (h - 8) / 2, 0xFFFFFFFF);
    }

    static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }
}
