package org.pioneers.beta.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.platform.Lighting;
import net.minecraft.client.util.ScreenScaler;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.pioneers.beta.Beta;
import org.pioneers.beta.skin.Skins;
import org.pioneers.utility.core.Canvas;

/** The shared code's drawing, in beta's GUI pixels. */
public final class BetaCanvas implements Canvas {
    private static final ItemRenderer ITEMS = new ItemRenderer();
    private final Minecraft mc = Beta.minecraft();
    private final ScreenScaler scale = new ScreenScaler(mc.options, mc.displayWidth, mc.displayHeight);

    @Override
    public int width() {
        return scale.getScaledWidth();
    }

    @Override
    public int height() {
        return scale.getScaledHeight();
    }

    @Override
    public float pixel() {
        return 1f / Math.max(1, scale.scaleFactor);
    }

    @Override
    public void fill(float x1, float y1, float x2, float y2, int argb) {
        if (x2 <= x1 || y2 <= y1 || (argb >>> 24) == 0) return;
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Tessellator t = Tessellator.INSTANCE;
        t.startQuads();
        t.color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
        t.vertex(x1, y2, 0);
        t.vertex(x2, y2, 0);
        t.vertex(x2, y1, 0);
        t.vertex(x1, y1, 0);
        t.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1, 1, 1, 1);
    }

    @Override
    public void text(String text, float x, float y, int argb) {
        if ((argb >>> 24) < 8 && (argb >>> 24) != 0) return;
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        mc.textRenderer.drawWithShadow(text, 0, 0, argb);
        GL11.glPopMatrix();
        GL11.glColor4f(1, 1, 1, 1);
    }

    @Override
    public int textWidth(String text) {
        return mc.textRenderer.getWidth(text);
    }

    @Override
    public void item(Object stack, float x, float y, boolean decorations) {
        if (!(stack instanceof ItemStack item)) return;
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0);
        GL11.glPushMatrix();
        GL11.glRotatef(120, 1, 0, 0);
        Lighting.turnOn();
        GL11.glPopMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        ITEMS.renderGuiItem(mc.textRenderer, mc.textureManager, item, 0, 0);
        if (decorations) ITEMS.renderGuiItemDecoration(mc.textRenderer, mc.textureManager, item, 0, 0);
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        Lighting.turnOff();
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPopMatrix();
        GL11.glColor4f(1, 1, 1, 1);
    }

    @Override
    public void effectIcon(Object effect, float x, float y, float size) {
        // beta has no status effects
    }

    @Override
    public void image(String texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int argb) {
        int id = Textures.id(texture);
        if (id == 0) return;
        quad(id, x, y, w, h, u0, v0, u1, v1, argb);
    }

    @Override
    public void face(String uuid, float x, float y, float size, int argb) {
        if (mc.player == null) return;
        int id = Skins.skinTexture(mc.player.name);
        quad(id, x, y, size, size, 8 / 64f, 8 / 64f, 16 / 64f, 16 / 64f, argb);
        quad(id, x, y, size, size, 40 / 64f, 8 / 64f, 48 / 64f, 16 / 64f, argb);
    }

    private static void quad(int id, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int argb) {
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        Tessellator t = Tessellator.INSTANCE;
        t.startQuads();
        t.color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
        t.vertex(x, y + h, 0, u0, v1);
        t.vertex(x + w, y + h, 0, u1, v1);
        t.vertex(x + w, y, 0, u1, v0);
        t.vertex(x, y, 0, u0, v0);
        t.draw();
        GL11.glColor4f(1, 1, 1, 1);
    }

    @Override
    public void push(float x, float y, float s) {
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0);
        GL11.glScalef(s, s, 1);
    }

    @Override
    public void pop() {
        GL11.glPopMatrix();
    }
}
