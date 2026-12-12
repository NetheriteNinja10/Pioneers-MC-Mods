package org.pioneers.utility.mc;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;
import org.pioneers.utility.core.Canvas;

public record McCanvas(GuiGraphics graphics) implements Canvas {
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
        graphics.pose().pushPose();
        graphics.pose().translate(x1, y1, 0);
        graphics.pose().scale(x2 - x1, y2 - y1, 1);
        graphics.fill(0, 0, 1, 1, argb);
        graphics.pose().popPose();
    }

    @Override
    public void text(String text, float x, float y, int argb) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.drawString(Minecraft.getInstance().font, text, 0, 0, argb, true);
        graphics.pose().popPose();
    }

    @Override
    public int textWidth(String text) {
        return Minecraft.getInstance().font.width(text);
    }

    @Override
    public void item(Object stack, float x, float y, boolean decorations) {
        if (!(stack instanceof ItemStack item)) return;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.renderItem(item, 0, 0);
        if (decorations) graphics.renderItemDecorations(Minecraft.getInstance().font, item, 0, 0);
        graphics.pose().popPose();
        // text and fills drawn afterwards must land on top of the item
        graphics.flush();
    }

    @Override
    @SuppressWarnings("unchecked")
    public void effectIcon(Object effect, float x, float y, float size) {
        if (effect == null) return;
        TextureAtlasSprite sprite = Minecraft.getInstance().getMobEffectTextures().get((Holder<MobEffect>) effect);
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(size / 18, size / 18, 1);
        RenderSystem.enableBlend();
        graphics.blit(0, 0, 0, 18, 18, sprite);
        graphics.pose().popPose();
    }

    @Override
    public void image(String texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int argb) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(w / 1024, h / 1024, 1);
        graphics.setColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
        // after setColor, which draws what is waiting and leaves blending off behind it
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(ResourceLocation.parse(texture), 0, 0, 1024, 1024, u0 * 1024, v0 * 1024,
                Math.round((u1 - u0) * 1024), Math.round((v1 - v0) * 1024), 1024, 1024);
        graphics.setColor(1, 1, 1, 1);
        graphics.pose().popPose();
    }

    @Override
    public void face(String uuid, float x, float y, float size, int argb) {
        Minecraft mc = Minecraft.getInstance();
        java.util.UUID id = java.util.UUID.fromString(uuid);
        var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(id);
        var skin = info != null ? info.getSkin() : net.minecraft.client.resources.DefaultPlayerSkin.get(id);
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(size / 8, size / 8, 1);
        RenderSystem.enableBlend();
        graphics.setColor(1, 1, 1, (argb >>> 24) / 255f);
        net.minecraft.client.gui.components.PlayerFaceRenderer.draw(graphics, skin, 0, 0, 8);
        graphics.setColor(1, 1, 1, 1);
        graphics.pose().popPose();
    }

    @Override
    public void mirror(float x, float y, float w, float h, boolean flip) {
        if (!MirrorView.ready()) return;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(w / 1024, h / 1024, 1);
        RenderSystem.disableBlend();
        graphics.blit(MirrorView.TEXTURE, 0, 0, 0, 0, 1024, 1024, 1024, 1024);
        RenderSystem.enableBlend();
        graphics.pose().popPose();
    }

    @Override
    public float pixel() {
        return (float) (1 / Minecraft.getInstance().getWindow().getGuiScale());
    }

    @Override
    public void push(float x, float y, float scale) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1);
    }

    @Override
    public void pop() {
        graphics.pose().popPose();
    }
}
