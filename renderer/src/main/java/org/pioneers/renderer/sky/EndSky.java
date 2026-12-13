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
    /** Radians a second that the black hole circles the sky; the stars behind it take more than three times as long. */
    private static final double ORBIT = 0.012;
    /** Where it starts: ahead and above for a player arriving on the obsidian platform. */
    private static final float[] HOME = {-0.72f, 0.58f, 0.39f};
    private static final long START = System.nanoTime();

    /** Unit vector towards the black hole, where the End's light comes from; see {@link #update}. */
    public static final float[] STAR = new float[3];

    /** Holds the sky's clock still at this many seconds when not negative (test scripts). */
    public static double frozen = -1;

    static {
        update();
    }

    /** Seconds on the sky's clock. */
    public static double seconds() {
        return frozen >= 0 ? frozen : (System.nanoTime() - START) / 1.0e9 % 36000.0;
    }

    /** Moves the black hole to where it is now. */
    public static void update() {
        double length = Math.sqrt(HOME[0] * HOME[0] + HOME[1] * HOME[1] + HOME[2] * HOME[2]);
        double turn = seconds() * ORBIT, c = Math.cos(turn), s = Math.sin(turn);
        STAR[0] = (float) ((HOME[0] * c - HOME[2] * s) / length);
        STAR[1] = (float) (HOME[1] / length);
        STAR[2] = (float) ((HOME[0] * s + HOME[2] * c) / length);
    }

    private static boolean failed;
    private static int program, vao;
    private static int inverseProjection, viewToWorld, star, time, dramatic, fog, fogColour;

    /** The dragon's fog colour, and how far the sky has turned to it. */
    public static final float[] FOG_COLOUR = new float[3];
    private static float fogged;
    private static long lastDraw;

    private EndSky() {
    }

    private static boolean bossFog() {
        return Minecraft.getInstance().gui.getBossOverlay().shouldCreateWorldFog();
    }

    /** Vanilla draws no sky in a boss's fog; true when ours is to be drawn, distorted, all the same. */
    public static boolean throughBossFog() {
        var level = Minecraft.getInstance().level;
        return !failed && PioneersRenderer.enabled() && RenderConfig.settings.endAtmosphere && bossFog()
                && level != null
                && level.effects().skyType() == net.minecraft.client.renderer.DimensionSpecialEffects.SkyType.END;
    }

    /** Eases in and out of the fog over a second and a half; a sky not drawn lately starts where it should be. */
    private static float fogAmount() {
        long now = System.nanoTime();
        float passed = (now - lastDraw) / 1.0e9f, target = bossFog() ? 1 : 0;
        lastDraw = now;
        if (passed > 0.5f) fogged = target;
        else fogged += Math.max(-passed / 1.5f, Math.min(target - fogged, passed / 1.5f));
        return fogged;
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
                dramatic = GL20.glGetUniformLocation(program, "u_Dramatic");
                fog = GL20.glGetUniformLocation(program, "u_Fog");
                fogColour = GL20.glGetUniformLocation(program, "u_FogColour");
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
            update();
            GL20.glUniform3f(star, STAR[0], STAR[1], STAR[2]);
            GL20.glUniform1f(time, (float) seconds());
            GL20.glUniform1f(dramatic, RenderConfig.settings.endDramatic ? 1 : 0);
            float[] colour = RenderSystem.getShaderFogColor();
            System.arraycopy(colour, 0, FOG_COLOUR, 0, 3);
            GL20.glUniform1f(fog, fogAmount());
            GL20.glUniform3f(fogColour, FOG_COLOUR[0], FOG_COLOUR[1], FOG_COLOUR[2]);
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
