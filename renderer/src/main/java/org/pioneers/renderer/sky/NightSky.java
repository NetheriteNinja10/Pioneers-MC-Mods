package org.pioneers.renderer.sky;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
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
        if (level == null || level.effects().skyType() != DimensionSpecialEffects.SkyType.NORMAL) return;
        Camera camera = mc.gameRenderer.getMainCamera();
        // everything that hides vanilla's sky hides this too
        if (camera.getFluidInCamera() != FogType.NONE || mc.gui.getBossOverlay().shouldCreateWorldFog()
                || camera.getEntity() instanceof net.minecraft.world.entity.LivingEntity living
                        && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) {
            return;
        }
        float visible = Math.min(1, level.getStarBrightness(0) * 2) * (1 - level.getRainLevel(0));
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
            int oldProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            int oldVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.depthMask(false);
            GL30.glBindVertexArray(vao);
            GlStateManager._glUseProgram(program);
            float[] matrix = new float[16];
            new Matrix4f(PostProcessor.projection()).invert().get(matrix);
            GL20.glUniformMatrix4fv(inverseProjection, false, matrix);
            float[] rotation = new float[9];
            Util.viewToWorld(camera).get(rotation);
            GL20.glUniformMatrix3fv(viewToWorld, false, rotation);
            // vanilla turns its stars a quarter round the vertical, then with the time of day
            new Matrix3f().rotateY((float) -Math.PI / 2).rotateX((float) (level.getTimeOfDay(0) * Math.PI * 2)).transpose()
                    .get(rotation);
            GL20.glUniformMatrix3fv(worldToSky, false, rotation);
            GL20.glUniform1f(time, (float) EndSky.seconds());
            GL20.glUniform1f(strength, visible);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            GL20.glUseProgram(oldProgram);
            GL30.glBindVertexArray(oldVao);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
        } catch (RuntimeException e) {
            failed = true;
            PioneersRenderer.LOGGER.error("The night sky additions could not be drawn and are turned off for this session", e);
        }
    }
}
