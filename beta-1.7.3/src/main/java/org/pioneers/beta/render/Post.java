package org.pioneers.beta.render;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.pioneers.beta.Beta;

/**
 * The finished world picture, taken off the screen before the hand is drawn: glow, occlusion, haze, light shafts and
 * grading, then the scale up to the window when the world was drawn smaller.
 */
public final class Post {
    private static final int LEVELS = 4;

    private static final class Image {
        final int texture, framebuffer, width, height;

        Image(int width, int height) {
            this.width = width;
            this.height = height;
            texture = texture(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, width, height, GL11.GL_LINEAR);
            framebuffer = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        }

        void delete() {
            GL30.glDeleteFramebuffers(framebuffer);
            GL11.glDeleteTextures(texture);
        }
    }

    private static Gl bright, blur, composite, easu, rcas, copy;
    private static boolean failed, loaded;
    private static int width, height, fullWidth, fullHeight;
    private static int colour, depth;
    private static Image[] bloom;
    private static Image graded, scaled;

    /** the view and projection the world was drawn with, for placing the sun on the screen */
    private static final float[] VIEW = new float[16], PROJECTION = new float[16];

    private Post() {
    }

    private static boolean wanted() {
        RenderConfig.Data c = RenderConfig.settings;
        return c.bloom || c.ambientOcclusion || c.godRays || c.haze || c.grading || c.chromatic || c.grain || scaling();
    }

    private static boolean scaling() {
        return RenderConfig.settings.upscaling && RenderConfig.settings.renderScale < 0.999f;
    }

    private static boolean ready() {
        if (failed || !Renderer.on() || !wanted() || Beta.minecraft().options.anaglyph3d) return false;
        if (!loaded) {
            loaded = true;
            bright = Gl.program("fullscreen.vsh", "bright.fsh");
            blur = Gl.program("fullscreen.vsh", "blur.fsh");
            composite = Gl.program("fullscreen.vsh", "composite.fsh");
            easu = Gl.program("fullscreen.vsh", "fsr_easu.fsh");
            rcas = Gl.program("fullscreen.vsh", "fsr_rcas.fsh");
            copy = Gl.program("fullscreen.vsh", "copy.fsh");
            failed = bright == null || blur == null || composite == null || easu == null || rcas == null || copy == null;
        }
        return !failed;
    }

    /** the size the world should be drawn at this frame */
    public static int[] viewport(int displayWidth, int displayHeight) {
        if (!scaling() || !ready()) return new int[]{displayWidth, displayHeight};
        float s = Math.max(0.33f, Math.min(1, RenderConfig.settings.renderScale));
        return new int[]{Math.max(1, Math.round(displayWidth * s)), Math.max(1, Math.round(displayHeight * s))};
    }

    /** remembers the camera while its matrices are up */
    static void camera(float[] view) {
        System.arraycopy(view, 0, VIEW, 0, 16);
        FloatBuffer b = BufferUtils.createFloatBuffer(16);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, b);
        b.get(PROJECTION);
    }

    private static int texture(int internal, int format, int type, int width, int height, int filter) {
        int texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        Gl.unpack();
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internal, width, height, 0, format, type, (ByteBuffer) null);
        return texture;
    }

    private static void resize(int w, int h, int fullW, int fullH) {
        if (w == width && h == height && fullW == fullWidth && fullH == fullHeight) return;
        delete();
        width = w;
        height = h;
        fullWidth = fullW;
        fullHeight = fullH;
        colour = texture(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, w, h, GL11.GL_LINEAR);
        depth = texture(GL14.GL_DEPTH_COMPONENT24, GL11.GL_DEPTH_COMPONENT, GL11.GL_UNSIGNED_INT, w, h, GL11.GL_NEAREST);
        bloom = new Image[LEVELS];
        for (int i = 0; i < LEVELS; i++) bloom[i] = new Image(Math.max(1, w >> i + 1), Math.max(1, h >> i + 1));
        graded = new Image(w, h);
        scaled = new Image(fullW, fullH);
    }

    private static void delete() {
        if (width == 0) return;
        GL11.glDeleteTextures(colour);
        GL11.glDeleteTextures(depth);
        for (Image i : bloom) i.delete();
        graded.delete();
        scaled.delete();
        width = 0;
    }

    private static void target(Image image, int w, int h) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, image == null ? 0 : image.framebuffer);
        GL11.glViewport(0, 0, image == null ? w : image.width, image == null ? h : image.height);
    }

    private static void bind(int unit, int texture) {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    private static void quad() {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0, 0);
        GL11.glVertex2f(-1, -1);
        GL11.glTexCoord2f(1, 0);
        GL11.glVertex2f(1, -1);
        GL11.glTexCoord2f(1, 1);
        GL11.glVertex2f(1, 1);
        GL11.glTexCoord2f(0, 1);
        GL11.glVertex2f(-1, 1);
        GL11.glEnd();
    }

    /** takes the world off the screen, works it over and puts it back at the window's size */
    public static void apply(float tickDelta) {
        Minecraft mc = Beta.minecraft();
        if (mc.world == null || mc.camera == null || !ready()) return;
        RenderConfig.Data cfg = RenderConfig.settings;
        int[] size = viewport(mc.displayWidth, mc.displayHeight);
        resize(size[0], size[1], mc.displayWidth, mc.displayHeight);

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDepthMask(false);
        GL11.glColorMask(true, true, true, true);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, colour);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, depth);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);

        if (cfg.bloom) glow(cfg);

        // the sun's place on the screen, when it is in front
        Sky sky = Renderer.sky;
        float sunX = -10, sunY = -10, shafts = 0, flare = 0;
        float[] eye = new float[4];
        for (int r = 0; r < 4; r++) eye[r] = VIEW[4 + r] * sky.sunY + VIEW[8 + r] * sky.sunZ;
        float[] clip = new float[4];
        for (int r = 0; r < 4; r++) {
            clip[r] = PROJECTION[r] * eye[0] + PROJECTION[4 + r] * eye[1] + PROJECTION[8 + r] * eye[2];
        }
        boolean open = !mc.world.dimension.isNether && sky.sunY > -0.05f;
        float clear = 1 - mc.world.getRainGradient(tickDelta);
        if (open && clip[3] > 0.01f) {
            sunX = clip[0] / clip[3] * 0.5f + 0.5f;
            sunY = clip[1] / clip[3] * 0.5f + 0.5f;
            float strong = Math.min(1, Math.max(0, (sky.sunY + 0.05f) * 6)) * clear;
            if (cfg.godRays && sunX > -0.6f && sunX < 1.6f && sunY > -0.6f && sunY < 1.6f) shafts = cfg.godRayStrength * strong;
            if (cfg.godRays) flare = strong;
        }
        float low = 1 - Math.min(1, Math.abs(sky.sunY) * 2.5f);

        composite.use();
        composite.set("u_Source", 0);
        composite.set("u_Depth", 1);
        composite.set("u_Bloom", 2);
        composite.set("u_Texel", 1f / width, 1f / height);
        boolean water = mc.camera.isInFluid(Material.WATER);
        composite.set("u_Depths", PROJECTION[10], PROJECTION[14], (System.nanoTime() / 1_000_000 % 100000) / 1000f, water ? 1 : 0);
        composite.set("u_Sun", sunX, sunY, shafts, flare);
        composite.set("u_SunColour", 1.0f, 0.93f - low * 0.28f, 0.75f - low * 0.4f);
        Vec3d fog = mc.world.getFogColor(tickDelta);
        composite.set("u_Haze", (float) fog.x, (float) fog.y, (float) fog.z,
                cfg.haze && !water && !mc.world.dimension.isNether ? cfg.hazeStrength : 0);
        composite.set("u_Effects", cfg.bloom ? cfg.bloomStrength : 0, cfg.ambientOcclusion ? cfg.aoStrength * 0.7f : 0,
                cfg.grading ? cfg.vignette : 0, cfg.chromatic ? 0.5f : 0);
        composite.set("u_Grade", cfg.grading ? cfg.exposure : 1, cfg.grading ? cfg.contrast : 1, cfg.grading ? cfg.saturation : 1,
                cfg.grain ? 0.4f : 0);
        bind(0, colour);
        bind(1, depth);
        bind(2, bloom[0].texture);
        boolean scale = width != fullWidth || height != fullHeight;
        if (!scale) {
            target(null, fullWidth, fullHeight);
            quad();
        } else {
            target(graded, 0, 0);
            quad();
            upscale(cfg);
        }

        Gl.none();
        for (int unit = 2; unit >= 0; unit--) bind(unit, 0);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        GL11.glViewport(0, 0, fullWidth, fullHeight);
        GL11.glPopAttrib();
    }

    private static void glow(RenderConfig.Data cfg) {
        bright.use();
        bright.set("u_Source", 0);
        bright.set("u_Depth", 1);
        bind(1, depth);
        bright.set("u_Texel", 1f / width, 1f / height);
        bright.set("u_Threshold", cfg.bloomThreshold);
        bind(0, colour);
        target(bloom[0], 0, 0);
        quad();
        blur.use();
        blur.set("u_Source", 0);
        for (int i = 1; i < LEVELS; i++) {
            blur.set("u_Texel", 1f / bloom[i - 1].width, 1f / bloom[i - 1].height);
            bind(0, bloom[i - 1].texture);
            target(bloom[i], 0, 0);
            quad();
        }
        // back up, each size adding its spread to the one above
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
        for (int i = LEVELS - 2; i >= 0; i--) {
            blur.set("u_Texel", 1f / bloom[i + 1].width, 1f / bloom[i + 1].height);
            bind(0, bloom[i + 1].texture);
            target(bloom[i], 0, 0);
            quad();
        }
        GL11.glDisable(GL11.GL_BLEND);
    }

    private static void upscale(RenderConfig.Data cfg) {
        if (cfg.fsr) {
            boolean sharpen = cfg.sharpness > 0.01f;
            easu.use();
            easu.set("u_Source", 0);
            easu.set("u_Scale", (float) width / fullWidth, (float) height / fullHeight, (float) width, (float) height);
            bind(0, graded.texture);
            target(sharpen ? scaled : null, fullWidth, fullHeight);
            quad();
            if (sharpen) {
                rcas.use();
                rcas.set("u_Source", 0);
                rcas.set("u_Sharp", (float) Math.pow(2, -2 * (1 - Math.min(1, cfg.sharpness))));
                bind(0, scaled.texture);
                target(null, fullWidth, fullHeight);
                quad();
            }
        } else {
            copy.use();
            copy.set("u_Source", 0);
            bind(0, graded.texture);
            target(null, fullWidth, fullHeight);
            quad();
        }
    }
}
