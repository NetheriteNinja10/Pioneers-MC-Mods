package org.pioneers.utility.mc;

import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;
import org.pioneers.utility.core.Canvas;

public record McCanvas(GuiGraphicsExtractor graphics) implements Canvas {
    @Override
    public int width() {
        return graphics.guiWidth();
    }

    @Override
    public int height() {
        return graphics.guiHeight();
    }

    @Override
    public void fill(float x1, float y1, float x2, float y2, int argb) {
        if (x2 <= x1 || y2 <= y1 || argb >>> 24 == 0) return;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x1, y1);
        graphics.pose().scale(x2 - x1, y2 - y1);
        graphics.fill(0, 0, 1, 1, argb);
        graphics.pose().popMatrix();
    }

    @Override
    public void text(String text, float x, float y, int argb) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.text(Minecraft.getInstance().font, text, 0, 0, argb, true);
        graphics.pose().popMatrix();
    }

    @Override
    public int textWidth(String text) {
        return Minecraft.getInstance().font.width(text);
    }

    @Override
    public void item(Object stack, float x, float y, boolean decorations) {
        if (!(stack instanceof ItemStack item)) return;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.item(item, 0, 0);
        if (decorations) graphics.itemDecorations(Minecraft.getInstance().font, item, 0, 0);
        graphics.pose().popMatrix();
    }

    @Override
    @SuppressWarnings("unchecked")
    public void effectIcon(Object effect, float x, float y, float size) {
        if (effect == null) return;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(size / 18, size / 18);
        graphics.blitSprite(GuiPipeline.TEXTURED, Hud.getMobEffectSprite((Holder<MobEffect>) effect), 0, 0, 18, 18);
        graphics.pose().popMatrix();
    }

    @Override
    public void image(String texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int argb) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(w / 1024, h / 1024);
        graphics.blit(GuiPipeline.TEXTURED, Identifier.parse(texture), 0, 0, u0 * 1024, v0 * 1024, 1024, 1024,
                Math.round((u1 - u0) * 1024), Math.round((v1 - v0) * 1024), 1024, 1024, argb);
        graphics.pose().popMatrix();
    }

    @Override
    public void face(String uuid, float x, float y, float size, int argb) {
        Minecraft mc = Minecraft.getInstance();
        java.util.UUID id = java.util.UUID.fromString(uuid);
        var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(id);
        var skin = info != null ? info.getSkin() : net.minecraft.client.resources.DefaultPlayerSkin.get(id);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(size / 8, size / 8);
        net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(graphics, skin, 0, 0, 8, argb);
        graphics.pose().popMatrix();
    }

    @Override
    public void mirror(float x, float y, float w, float h, boolean flip) {
        if (!MirrorView.ready()) return;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(w / 1024, h / 1024);
        // the copy has its rows bottom up, and the sky's alpha is nothing: draw it turned over and unblended
        ((org.pioneers.utility.mc.mixin.GuiBlitAccessor) graphics).pioneers$blit(GuiPipeline.OPAQUE_TEXTURED_BACKGROUND,
                MirrorView.view(), MirrorView.sampler(), 0, 0, 1024, 1024, flip ? 1 : 0, flip ? 0 : 1, 1, 0, -1);
        graphics.pose().popMatrix();
    }

    @Override
    public float pixel() {
        return (float) (1.0 / Minecraft.getInstance().getWindow().getGuiScale());
    }

    @Override
    public void push(float x, float y, float scale) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
    }

    @Override
    public void pop() {
        graphics.pose().popMatrix();
    }
}
