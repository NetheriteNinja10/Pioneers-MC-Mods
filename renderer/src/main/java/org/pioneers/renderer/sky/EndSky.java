package org.pioneers.renderer.sky;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;
import org.pioneers.renderer.post.PostProcessor;

/** Draws the End's sky in place of vanilla's tiled static. Render thread only. */
public final class EndSky {
    /** Unit vector towards the collapsed star: ahead and above for a player arriving on the obsidian platform. */
    public static final float[] STAR = {-0.72f, 0.58f, 0.39f};

    static {
        float length = (float) Math.sqrt(STAR[0] * STAR[0] + STAR[1] * STAR[1] + STAR[2] * STAR[2]);
        for (int i = 0; i < 3; i++) STAR[i] /= length;
    }

    private static boolean failed;
    private static int program, vao;
    private static int inverseProjection, viewToWorld, star, time;

    private EndSky() {
    }

    /** False when the vanilla sky should be drawn instead. */
    public static boolean draw() {
        if (failed || !PioneersRenderer.enabled() || !RenderConfig.settings.endAtmosphere) return false;
        try {
            if (program == 0) {
                program = PostProcessor.link("end_sky.fsh");
                vao = GL30.glGenVertexArrays();
                inverseProjection = GL20.glGetUniformLocation(program, "u_InvProj");
                viewToWorld = GL20.glGetUniformLocation(program, "u_ViewToWorld");
                star = GL20.glGetUniformLocation(program, "u_Star");
                time = GL20.glGetUniformLocation(program, "u_Time");
            }
            Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            int oldProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            int oldVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.depthMask(false);
            GL30.glBindVertexArray(vao);
            GlStateManager._glUseProgram(program);
            float[] matrix = new float[16];
            new Matrix4f(PostProcessor.projection()).invert().get(matrix);
            GL20.glUniformMatrix4fv(inverseProjection, false, matrix);
            float[] rotation = new float[9];
            org.pioneers.renderer.Util.viewToWorld(camera).get(rotation);
            GL20.glUniformMatrix3fv(viewToWorld, false, rotation);
            GL20.glUniform3f(star, STAR[0], STAR[1], STAR[2]);
            GL20.glUniform1f(time, (float) (System.nanoTime() / 1.0e9 % 4000.0));
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            // Minecraft caches which program it last bound: leave the same one current
            GL20.glUseProgram(oldProgram);
            GL30.glBindVertexArray(oldVao);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            return true;
        } catch (RuntimeException e) {
            failed = true;
            PioneersRenderer.LOGGER.error("The End sky could not be drawn and is turned off for this session", e);
            return false;
        }
    }
}
