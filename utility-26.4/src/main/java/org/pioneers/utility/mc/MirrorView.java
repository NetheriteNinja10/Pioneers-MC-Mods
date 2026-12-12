package org.pioneers.utility.mc;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Hud;

/** The rear view mirror: before the frame's world, one more looking backwards, kept as a picture for the HUD. */
public final class MirrorView {
    private static Picture target;
    private static boolean flip = true;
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
                || mc.gui.hud.isHidden() || renderer.mainCamera().isPanoramicMode()) {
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
            renderer.mainCamera().enablePanoramicMode();
            // as the game takes its own panoramas: aim, gather, draw; the frame proper follows and does so again
            renderer.update(delta);
            renderer.extract(delta, true);
            RenderTarget main = renderer.mainRenderTarget();
            RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(main.getColorTexture(),
                    new org.joml.Vector4f(), main.getDepthTexture(), 0.0);
            renderer.renderLevel();
            keep(mc, cfg);
        } finally {
            renderer.mainCamera().disablePanoramicMode();
            renderer.setRenderBlockOutline(true);
            mc.options.setCameraType(camera);
            p.setYRot(yaw);
            p.yRotO = yawO;
            p.setXRot(pitch);
            p.xRotO = pitchO;
            p.yHeadRot = head;
            p.yHeadRotO = headO;
            rendering = false;
        }
    }

    /** copies the middle band of the picture just drawn, shaped like the mirror */
    private static void keep(Minecraft mc, Config.Mirror cfg) {
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        int h = Math.max(8, Math.min(main.height, main.width * cfg.height / Math.max(1, cfg.width)));
        int w = Math.max(8, Math.min(main.width, h * cfg.width / Math.max(1, cfg.height)));
        if (target == null) target = new Picture();
        target.size(w, h);
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(main.getColorTexture(), target.texture, 0, 0, 0,
                (main.width - w) / 2, (main.height - h) / 2, w, h);
        flip = cfg.flip;
        ready = true;
    }

    static boolean flipped() {
        return flip;
    }

    static GpuTextureView view() {
        return target.view;
    }

    static GpuSampler sampler() {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
    }

    /** a texture the GUI can draw, filled by copying */
    private static final class Picture {
        private GpuTexture texture;
        private GpuTextureView view;
        private int width, height;

        void size(int w, int h) {
            if (texture != null && w == width && h == height) return;
            if (texture != null) {
                view.close();
                texture.close();
            }
            width = w;
            height = h;
            var device = RenderSystem.getDevice();
            texture = device.createTexture(() -> "pioneers mirror", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                    GpuFormat.RGBA8_UNORM, w, h, 1, 1);
            view = device.createTextureView(texture);
        }
    }
}
