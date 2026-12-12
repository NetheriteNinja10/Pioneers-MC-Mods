package org.pioneers.renderer.post;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import org.pioneers.renderer.GlSnapshot;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GL45;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;

/**
 * Draws the world into a smaller picture and stretches it back to the window's size, with AMD's FidelityFX Super
 * Resolution 1.0 (edge adaptive upsampling, then contrast adaptive sharpening) or a plain bilinear stretch. The
 * interface is drawn afterwards at the window's own size. While the world is drawn the game's main render target is
 * replaced by the smaller one, so everything inside the world pass, our post effects included, works at the lower size.
 * Render thread only.
 */
public final class Upscaler {
    /** Same texture unit base the post pass uses; nothing else of ours is bound while this runs. */
    private static final int UNIT = 24;
    /** Lowest and highest scale the settings accept. */
    public static final float MIN_SCALE = 0.33f, MAX_SCALE = 1f;

    private static boolean failed;
    private static boolean active;
    private static TextureTarget low;
    private static int vao;
    private static int easu, easuSource, easuScale;
    private static int rcas, rcasSource, rcasSharp;
    private static int midTexture, midFbo, midWidth, midHeight;
    private static int lowFbo, lowColour;

    private Upscaler() {
    }

    /** The smaller target while the world is being drawn, otherwise null. */
    public static RenderTarget redirect() {
        return active ? low : null;
    }

    public static boolean wanted() {
        return RenderConfig.settings.upscaling && PioneersRenderer.enabled() && !failed;
    }

    /** The fraction of the window's size the world is drawn at right now. */
    public static float scale() {
        return wanted() ? Math.max(MIN_SCALE, Math.min(MAX_SCALE, RenderConfig.settings.renderScale)) : 1f;
    }

    /** A panorama is drawn into pictures of its own. */
    private static boolean unsupported(Minecraft mc) {
        return mc.gameRenderer.isPanoramicMode();
    }

    private static boolean sharpening() {
        return RenderConfig.settings.sharpness > 0.01f;
    }

    /** Start of the world pass: from here until {@link #finish} the main target is the small one. */
    public static void begin(Minecraft mc) {
        active = false;
        // a panorama, or another mod's mirror: drawn as it is, and the buffers are kept for the next real frame
        if (mc.gameRenderer.isPanoramicMode()) return;
        if (!wanted() || mc.level == null || unsupported(mc)) {
            if (low != null || midTexture != 0) {
                release();
            }
            return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        float scale = scale();
        if (main.width < 16 || main.height < 16 || scale > 0.995f) {
            if (low != null) release();
            return;
        }
        try {
            int w = Math.max(8, Math.round(main.width * scale)), h = Math.max(8, Math.round(main.height * scale));
            if (low == null) {
                low = new TextureTarget("Pioneers upscale", w, h, true);
            } else if (low.width != w || low.height != h) {
                low.resize(w, h);
            }
            RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(low.getColorTexture(), 0,
                    low.getDepthTexture(), 1.0);
            active = true;
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    /** End of the world pass, after the post effects: put the picture into the real main target at full size. */
    public static void finish(Minecraft mc) {
        boolean scaled = active;
        active = false;
        if (failed) return;
        boolean sharpenOnly = !scaled && wanted() && sharpening() && RenderConfig.settings.fsr && !unsupported(mc)
                && mc.level != null && scale() > 0.995f;
        if (!scaled && !sharpenOnly) return;
        RenderTarget main = mc.getMainRenderTarget();
        try (GlSnapshot state = new GlSnapshot()) {
            PioneersRenderer.glCheck("upscale start");
            if (programs()) {
                GlStateManager._disableBlend();
                GlStateManager._disableDepthTest();
                GlStateManager._disableCull();
                GlStateManager._depthMask(false);
                GL30.glBindVertexArray(vao);
                resolve(main, scaled);
            }
            PioneersRenderer.glCheck("upscale end");
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    private static void resolve(RenderTarget main, boolean scaled) {
        RenderConfig.Data config = RenderConfig.settings;
        int width = main.width, height = main.height;
        boolean sharpen = sharpening() && config.fsr;
        int sourceFbo, sourceTexture;
        if (scaled) {
            if (sharpen) ensureMid(width, height);
            int into = sharpen ? midFbo : PostProcessor.mainFramebuffer(main);
            if (config.fsr) {
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, into);
                GlStateManager._viewport(0, 0, width, height);
                GL20.glUseProgram(easu);
                GL33.glBindSampler(UNIT, 0);
                GL45.glBindTextureUnit(UNIT, PostProcessor.id(low.getColorTexture()));
                GL20.glUniform1i(easuSource, UNIT);
                GL20.glUniform4f(easuScale, (float) low.width / width, (float) low.height / height, low.width, low.height);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            } else {
                GL45.glBlitNamedFramebuffer(lowFramebuffer(), into, 0, 0, low.width, low.height, 0, 0, width, height,
                        GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            }
            if (!sharpen) return;
        } else {
            // native size: sharpen a copy of the picture back into the target
            ensureMid(width, height);
            GL43.glCopyImageSubData(PostProcessor.id(main.getColorTexture()), GL11.GL_TEXTURE_2D, 0, 0, 0, 0, midTexture,
                    GL11.GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1);
        }
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, PostProcessor.mainFramebuffer(main));
        GlStateManager._viewport(0, 0, width, height);
        GL20.glUseProgram(rcas);
        GL33.glBindSampler(UNIT, 0);
        GL45.glBindTextureUnit(UNIT, midTexture);
        GL20.glUniform1i(rcasSource, UNIT);
        // the slider's top is AMD's sharpest setting (0 stops); each fifth of the way down halves it once more
        GL20.glUniform1f(rcasSharp, (float) Math.pow(2.0, -2.0 * (1.0 - Math.min(1f, config.sharpness))));
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    }

    /** Our own framebuffer over the small target's colour texture, rebuilt when the game replaces the texture. */
    private static int lowFramebuffer() {
        int colour = PostProcessor.id(low.getColorTexture());
        if (lowFbo == 0 || colour != lowColour) {
            if (lowFbo != 0) GL30.glDeleteFramebuffers(lowFbo);
            lowFbo = GL45.glCreateFramebuffers();
            GL45.glNamedFramebufferTexture(lowFbo, GL30.GL_COLOR_ATTACHMENT0, colour, 0);
            lowColour = colour;
        }
        return lowFbo;
    }

    private static boolean programs() {
        if (easu != 0) return true;
        easu = PostProcessor.link("fsr_easu.fsh");
        easuSource = GL20.glGetUniformLocation(easu, "u_Source");
        easuScale = GL20.glGetUniformLocation(easu, "u_Scale");
        rcas = PostProcessor.link("fsr_rcas.fsh");
        rcasSource = GL20.glGetUniformLocation(rcas, "u_Source");
        rcasSharp = GL20.glGetUniformLocation(rcas, "u_Sharp");
        vao = GL30.glGenVertexArrays();
        return true;
    }

    private static void ensureMid(int width, int height) {
        if (midTexture != 0 && midWidth == width && midHeight == height) return;
        freeMid();
        midTexture = GL45.glCreateTextures(GL11.GL_TEXTURE_2D);
        GL45.glTextureStorage2D(midTexture, 1, GL11.GL_RGBA8, width, height);
        GL45.glTextureParameteri(midTexture, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL45.glTextureParameteri(midTexture, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL45.glTextureParameteri(midTexture, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL45.glTextureParameteri(midTexture, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        midFbo = GL45.glCreateFramebuffers();
        GL45.glNamedFramebufferTexture(midFbo, GL30.GL_COLOR_ATTACHMENT0, midTexture, 0);
        if (GL45.glCheckNamedFramebufferStatus(midFbo, GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("upscale framebuffer incomplete");
        }
        midWidth = width;
        midHeight = height;
    }

    private static void freeMid() {
        if (midFbo != 0) GL30.glDeleteFramebuffers(midFbo);
        if (midTexture != 0) GL11.glDeleteTextures(midTexture);
        midFbo = midTexture = midWidth = midHeight = 0;
    }

    /** Gives the targets back, for when the feature is switched off. */
    private static void release() {
        if (low != null) {
            low.destroyBuffers();
            low = null;
        }
        if (lowFbo != 0) GL30.glDeleteFramebuffers(lowFbo);
        lowFbo = lowColour = 0;
        freeMid();
    }

    private static void fail(RuntimeException e) {
        failed = true;
        active = false;
        PioneersRenderer.LOGGER.error("Upscaling failed and is turned off for this session", e);
        try {
            release();
        } catch (RuntimeException ignored) {
            // already reported
        }
    }
}
