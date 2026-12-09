package org.pioneers.renderer.sky;

import com.mojang.blaze3d.opengl.GlStateManager;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.pioneers.renderer.GlSnapshot;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;
import org.pioneers.renderer.Util;
import org.pioneers.renderer.post.PostProcessor;

/** Fills out the overworld's night sky, added over what vanilla has just drawn. Render thread only. */
public final class NightSky {
    private static boolean failed;
    private static int program, vao;
    private static int inverseProjection, viewToWorld, worldToSky, time, strength;

    private NightSky() {
    }

    public static void draw() {
        if (failed || !PioneersRenderer.enabled() || !RenderConfig.settings.nightSky) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || level.dimensionType().skybox() != DimensionType.Skybox.OVERWORLD) return;
        Camera camera = mc.gameRenderer.getMainCamera();
        // everything that hides vanilla's sky hides this too
        if (camera.getFluidInCamera() != FogType.NONE || mc.gui.getBossOverlay().shouldCreateWorldFog()
                || camera.entity() instanceof net.minecraft.world.entity.LivingEntity living
                        && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) {
            return;
        }
        float visible = Math.min(1, level.environmentAttributes().getValue(EnvironmentAttributes.STAR_BRIGHTNESS, camera.position()) * 2) * (1 - level.getRainLevel(0));
        if (visible <= 0.001f) return;
        try {
            if (program == 0) {
                program = PostProcessor.link("night_sky.fsh");
                vao = GL30.glGenVertexArrays();
                inverseProjection = GL20.glGetUniformLocation(program, "u_InvProj");
                viewToWorld = GL20.glGetUniformLocation(program, "u_ViewToWorld");
                worldToSky = GL20.glGetUniformLocation(program, "u_WorldToSky");
                time = GL20.glGetUniformLocation(program, "u_Time");
                strength = GL20.glGetUniformLocation(program, "u_Strength");
            }
            GlSnapshot state = new GlSnapshot();
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
            PostProcessor.bindMain();
            GlStateManager._disableDepthTest();
            GlStateManager._disableCull();
            GlStateManager._depthMask(false);
            GL30.glBindVertexArray(vao);
            GlStateManager._glUseProgram(program);
            float[] matrix = new float[16];
            new Matrix4f(PostProcessor.projection()).invert().get(matrix);
            GL20.glUniformMatrix4fv(inverseProjection, false, matrix);
            float[] rotation = new float[9];
            Util.viewToWorld(camera).get(rotation);
            GL20.glUniformMatrix3fv(viewToWorld, false, rotation);
            // vanilla turns its stars a quarter round the vertical, then with the time of day
            new Matrix3f().rotateY((float) -Math.PI / 2).rotateX((float) Math.toRadians(level.environmentAttributes().getValue(EnvironmentAttributes.STAR_ANGLE, camera.position()))).transpose()
                    .get(rotation);
            GL20.glUniformMatrix3fv(worldToSky, false, rotation);
            GL20.glUniform1f(time, (float) EndSky.seconds());
            GL20.glUniform1f(strength, visible);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            state.close();
        } catch (RuntimeException e) {
            failed = true;
            PioneersRenderer.LOGGER.error("The night sky additions could not be drawn and are turned off for this session", e);
        }
    }
}
