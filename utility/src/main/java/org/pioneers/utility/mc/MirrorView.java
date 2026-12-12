package org.pioneers.utility.mc;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Hud;

/** The rear view mirror: before the frame's world, one more looking backwards, kept as a picture for the HUD. */
public final class MirrorView {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Utility.ID, "mirror");
    private static TextureTarget target;
    private static long drawnAt;
    private static boolean rendering, ready;

    private MirrorView() {
    }

    static boolean ready() {
        return ready && target != null;
    }

    public static void capture(GameRenderer renderer, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (rendering) return;
        if (!Hud.mirrorShown() || mc.level == null || mc.player == null || mc.getCameraEntity() != mc.player
                || mc.options.hideGui || renderer.isPanoramicMode()) {
            ready = false;
            return;
        }
        Config.Mirror cfg = Config.data.mirror;
        long now = System.nanoTime();
        if (ready && now - drawnAt < 1_000_000_000L / Math.max(1, cfg.rate)) return;
        drawnAt = now;

        LocalPlayer p = mc.player;
        float yaw = p.getYRot(), yawO = p.yRotO, pitch = p.getXRot(), pitchO = p.xRotO, head = p.yHeadRot, headO = p.yHeadRotO;
        CameraType camera = mc.options.getCameraType();
        rendering = true;
        try {
            p.setYRot(yaw + 180);
            p.yRotO = yawO + 180;
            p.yHeadRot = head + 180;
            p.yHeadRotO = headO + 180;
            // a mirror stays level
            p.setXRot(0);
            p.xRotO = 0;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            renderer.setRenderBlockOutline(false);
            renderer.setPanoramicMode(true);
            mc.getMainRenderTarget().bindWrite(true);
            renderer.renderLevel(delta);
            keep(mc, cfg);
        } finally {
            renderer.setPanoramicMode(false);
            renderer.setRenderBlockOutline(true);
            mc.options.setCameraType(camera);
            p.setYRot(yaw);
            p.yRotO = yawO;
            p.setXRot(pitch);
            p.xRotO = pitchO;
            p.yHeadRot = head;
            p.yHeadRotO = headO;
            mc.getMainRenderTarget().bindWrite(true);
            rendering = false;
        }
    }

    /** Another mod may leave something else bound on the way into the world (an upscaler letting its buffers go). */
    public static void rebind() {
        if (rendering) Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    /** copies the middle band of the picture just drawn, shaped like the mirror */
    private static void keep(Minecraft mc, Config.Mirror cfg) {
        RenderTarget main = mc.getMainRenderTarget();
        double scale = mc.getWindow().getGuiScale();
        int w = Math.max(8, Math.min(main.width, (int) (cfg.width * scale)));
        int h = Math.max(8, Math.min(main.height, (int) (cfg.height * scale)));
        if (target == null) {
            target = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            target.setFilterMode(GL11.GL_LINEAR);
            mc.getTextureManager().register(TEXTURE, new AbstractTexture() {
                @Override
                public int getId() {
                    return target.getColorTextureId();
                }

                @Override
                public void load(ResourceManager manager) {
                }
            });
        } else if (target.width != w || target.height != h) {
            target.resize(w, h, Minecraft.ON_OSX);
            target.setFilterMode(GL11.GL_LINEAR);
        }
        int bandHeight = Math.min(main.height, main.width * h / w);
        int bandWidth = bandHeight * w / h;
        int x = (main.width - bandWidth) / 2, y = (main.height - bandHeight) / 2;
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target.frameBufferId);
        // textures count rows from the top of the picture, framebuffers from the bottom: turn it over while copying
        GlStateManager._glBlitFrameBuffer(x, y, x + bandWidth, y + bandHeight, cfg.flip ? w : 0, h, cfg.flip ? 0 : w, 0,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        // the sky is drawn see-through; the picture must not be
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, target.frameBufferId);
        RenderSystem.colorMask(false, false, false, true);
        RenderSystem.clearColor(0, 0, 0, 1);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.colorMask(true, true, true, true);
        ready = true;
    }
}
