package org.pioneers.renderer.post;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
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
 * Temporal frame reprojection: between two real frames the world is not drawn again. The last real picture is turned
 * to the view the player has now and shown instead, so the camera answers to the mouse at the full frame rate while
 * the world itself (and its cost) is paid for on every other frame. Only the view's rotation is corrected: things that
 * move, and the hand, are those of the real frame. Render thread only.
 */
public final class TemporalFrames {
    private static final int UNIT = 24;
    /** A turn wider than this (degrees) or a move further than this (blocks) since the real frame is not worth bending. */
    private static final float MOST_TURN = 35f;
    private static final double MOST_MOVE = 2.5;
    /** A real frame older than this is stale: a hitch, or a pause. */
    private static final long MOST_AGE_NANOS = 120_000_000L;

    /** For tests: keep showing the last real frame, turned to the view of now. */
    public static boolean freeze;

    private static boolean failed;
    private static int vao, program, locSource, locRot, locProj;
    private static int texture, width, height;
    private static boolean have;
    private static ClientLevel lastLevel;
    private static float lastYaw, lastPitch, projX, projY;
    private static Vec3 lastPosition = Vec3.ZERO;
    private static long lastRealNanos;
    private static int generatedRow;
    private static boolean generatedNow;
    /** Frames made here and real frames kept, for the tests. */
    public static int generatedCount, realCount;

    private TemporalFrames() {
    }

    public static boolean wanted() {
        return RenderConfig.settings.reprojection && PioneersRenderer.enabled() && !failed;
    }

    /** True while the frame being finished was made from the last real one: nothing else of the world is drawn. */
    public static boolean generatedFrame() {
        return generatedNow;
    }

    private static Quaternionf rotationOf(float yawDegrees, float pitchDegrees) {
        return new Quaternionf().rotationYXZ((float) Math.PI - yawDegrees * ((float) Math.PI / 180f),
                -pitchDegrees * ((float) Math.PI / 180f), 0f);
    }

    /**
     * Start of the world pass. Returns true when this frame was made here, and the world pass must be skipped.
     */
    public static boolean generate(Minecraft mc, float partialTick) {
        generatedNow = false;
        // a panorama or a mirror's view in between must not restart the count of generated frames
        if (mc.gameRenderer.isPanoramicMode()) return false;
        if (!wanted()) {
            if (texture != 0) release();
            return false;
        }
        Entity camera = mc.getCameraEntity();
        if (!have || mc.level == null || mc.level != lastLevel || camera == null || failed
                || !mc.options.getCameraType().isFirstPerson() || mc.gameRenderer.isPanoramicMode()
                || mc.getMainRenderTarget().width != width || mc.getMainRenderTarget().height != height) {
            generatedRow = 0;
            return false;
        }
        long now = System.nanoTime();
        if (!freeze && (generatedRow >= RenderConfig.settings.generatedFrames || now - lastRealNanos > MOST_AGE_NANOS)) {
            generatedRow = 0;
            return false;
        }
        float yaw = camera.getViewYRot(partialTick), pitch = camera.getViewXRot(partialTick);
        Vec3 position = camera.getEyePosition(partialTick);
        float turn = Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - lastYaw)) + Math.abs(pitch - lastPitch);
        if (turn > MOST_TURN || position.distanceToSqr(lastPosition) > MOST_MOVE * MOST_MOVE) {
            generatedRow = 0;
            return false;
        }
        try {
            draw(mc, yaw, pitch);
        } catch (RuntimeException e) {
            failed = true;
            PioneersRenderer.LOGGER.error("Frame reprojection failed and is turned off for this session", e);
            release();
            return false;
        }
        generatedRow++;
        generatedCount++;
        generatedNow = true;
        return true;
    }

    /** End of a real frame's world pass: keep the picture and the view it was drawn from. */
    public static void capture(Minecraft mc, Camera camera) {
        if (!wanted() || mc.level == null || mc.gameRenderer.isPanoramicMode()) return;
        RenderTarget main = mc.getMainRenderTarget();
        if (main.width < 16 || main.height < 16) return;
        try {
            if (texture == 0 || width != main.width || height != main.height) allocate(main.width, main.height);
            GL43.glCopyImageSubData(main.getColorTextureId(), GL11.GL_TEXTURE_2D, 0, 0, 0, 0, texture, GL11.GL_TEXTURE_2D,
                    0, 0, 0, 0, width, height, 1);
            lastLevel = mc.level;
            lastYaw = camera.getYRot();
            lastPitch = camera.getXRot();
            lastPosition = camera.getPosition();
            projX = PostProcessor.projection().m00();
            projY = PostProcessor.projection().m11();
            lastRealNanos = System.nanoTime();
            realCount++;
            have = true;
        } catch (RuntimeException e) {
            failed = true;
            PioneersRenderer.LOGGER.error("Frame reprojection failed and is turned off for this session", e);
            release();
        }
    }

    private static void draw(Minecraft mc, float yaw, float pitch) {
        if (program == 0) {
            program = PostProcessor.link("tfr_reproject.fsh");
            locSource = GL20.glGetUniformLocation(program, "u_Source");
            locRot = GL20.glGetUniformLocation(program, "u_Rot");
            locProj = GL20.glGetUniformLocation(program, "u_Proj");
            vao = GL30.glGenVertexArrays();
        }
        RenderTarget main = mc.getMainRenderTarget();
        int oldProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int oldVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        try {
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.depthMask(false);
            GL30.glBindVertexArray(vao);
            main.bindWrite(true);
            GL20.glUseProgram(program);
            GL33.glBindSampler(UNIT, 0);
            GL45.glBindTextureUnit(UNIT, texture);
            GL20.glUniform1i(locSource, UNIT);
            Quaternionf old = rotationOf(lastYaw, lastPitch), now = rotationOf(yaw, pitch);
            Matrix3f rot = new Matrix3f().rotation(old.conjugate(new Quaternionf()).mul(now));
            float[] values = new float[9];
            rot.get(values);
            GL20.glUniformMatrix3fv(locRot, false, values);
            GL20.glUniform2f(locProj, projX, projY);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        } finally {
            GL30.glBindVertexArray(oldVao);
            GL20.glUseProgram(oldProgram);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            main.bindWrite(true);
        }
    }

    private static void allocate(int w, int h) {
        freeTexture();
        texture = GL45.glCreateTextures(GL11.GL_TEXTURE_2D);
        GL45.glTextureStorage2D(texture, 1, GL11.GL_RGBA8, w, h);
        GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        width = w;
        height = h;
        have = false;
    }

    private static void freeTexture() {
        if (texture != 0) GL11.glDeleteTextures(texture);
        texture = width = height = 0;
        have = false;
    }

    private static void release() {
        freeTexture();
        generatedRow = 0;
        generatedNow = false;
    }
}
