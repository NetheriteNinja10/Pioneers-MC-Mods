package org.pioneers.renderer.eventide;

import com.mojang.blaze3d.opengl.GlStateManager;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GL45;
import org.pioneers.renderer.GlSnapshot;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;
import org.pioneers.renderer.Util;
import org.pioneers.renderer.post.PostProcessor;

/**
 * Eventide's sky: nebulae, the galaxy's arms and the Maw in one full screen pass, then its stars and planets, each at
 * its own place. All of it goes in before the terrain, so blocks and Voxy's distant terrain cover what they stand for.
 */
public final class EventideSky {
    /** Texture units of our own, past those the terrain shaders keep bound. */
    private static final int KEPT_UNIT = Eventide.UNIT + 2, NEBULA_UNIT = 37, ARMS_UNIT = 38;
    private static final int ARMS_SIZE = 1024, TILE = 256;

    private static boolean failed;
    private static int vao, baker, tile;
    private static int nebula, nebulaSize, arms;
    private static int kept, keptWidth, keptHeight;
    private static long ready;
    private static Shader nebulaShader, armsShader, sky, body;

    private static final class Shader {
        final int id;
        private final Map<String, Integer> places = new HashMap<>();

        Shader(String vertex, String fragment) {
            id = PostProcessor.link(vertex, fragment);
        }

        int at(String name) {
            return places.computeIfAbsent(name, n -> GL20.glGetUniformLocation(id, n));
        }
    }

    private EventideSky() {
    }

    /** False when the game's own sky should be drawn instead. */
    public static boolean draw() {
        if (failed || !Eventide.on()) return false;
        try {
            Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            GlSnapshot state = new GlSnapshot();
            prepare();
            GlStateManager._disableBlend();
            GlStateManager._disableDepthTest();
            GlStateManager._disableCull();
            GlStateManager._depthMask(false);
            GL30.glBindVertexArray(vao);
            bake();
            PostProcessor.bindMain();
            Matrix3f viewToWorld = Util.viewToWorld(camera);
            Matrix4f projection = new Matrix4f(PostProcessor.projection());
            float pixel = 2f / (projection.m11() * Math.max(1, Minecraft.getInstance().getMainRenderTarget().height));
            background(projection, viewToWorld, pixel);
            if (!Eventide.swallowed()) bodies(projection, viewToWorld, pixel);
            keep();
            state.close();
            return true;
        } catch (RuntimeException e) {
            failed = true;
            PioneersRenderer.LOGGER.error("Eventide's sky could not be drawn and is turned off for this session", e);
            return false;
        }
    }

    private static void prepare() {
        if (sky == null) {
            nebulaShader = new Shader("fullscreen.vsh", "eventide_nebula.fsh");
            armsShader = new Shader("fullscreen.vsh", "eventide_arms.fsh");
            sky = new Shader("fullscreen.vsh", "eventide_sky.fsh");
            body = new Shader("eventide_body.vsh", "eventide_body.fsh");
            if (vao == 0) {
                vao = GL30.glGenVertexArrays();
                baker = GL45.glCreateFramebuffers();
            }
        }
        int size = RenderConfig.settings.eventideDetail <= 0 ? 512 : 1024;
        if (nebula != 0 && nebulaSize != size) release();
        if (nebula == 0) {
            nebulaSize = size;
            nebula = GL45.glCreateTextures(GL30.GL_TEXTURE_2D_ARRAY);
            GL45.glTextureStorage3D(nebula, 1, GL11.GL_RGBA8, size, size, 6);
            smooth(nebula, GL11.GL_LINEAR);
            arms = GL45.glCreateTextures(GL11.GL_TEXTURE_2D);
            GL45.glTextureStorage2D(arms, 8, GL11.GL_RGBA8, ARMS_SIZE, ARMS_SIZE);
            smooth(arms, GL11.GL_LINEAR_MIPMAP_LINEAR);
            tile = -1;
            ready = 0;
        }
    }

    private static void smooth(int texture, int smaller) {
        GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_MIN_FILTER, smaller);
        GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }

    /** The clouds take far too long for one frame, so they are worked out a tile at a time on arrival, and then kept. */
    private static void bake() {
        int across = nebulaSize / TILE, tiles = 6 * across * across;
        if (tile >= tiles) return;
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, baker);
        if (tile < 0) {
            GL45.glNamedFramebufferTexture(baker, GL30.GL_COLOR_ATTACHMENT0, arms, 0);
            GlStateManager._viewport(0, 0, ARMS_SIZE, ARMS_SIZE);
            GlStateManager._glUseProgram(armsShader.id);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            GL45.glGenerateTextureMipmap(arms);
        } else {
            int face = tile / (across * across), place = tile % (across * across);
            GL45.glNamedFramebufferTextureLayer(baker, GL30.GL_COLOR_ATTACHMENT0, nebula, 0, face);
            GlStateManager._viewport(0, 0, nebulaSize, nebulaSize);
            GlStateManager._glUseProgram(nebulaShader.id);
            GL20.glUniform1i(nebulaShader.at("u_Face"), face);
            GL20.glUniform1f(nebulaShader.at("u_Size"), nebulaSize);
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(place % across * TILE, place / across * TILE, TILE, TILE);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
        if (++tile >= tiles) ready = System.nanoTime();
    }

    /** True once the clouds are there and have faded in (test scripts wait for it). */
    public static boolean settled() {
        return ready != 0 && System.nanoTime() - ready > 2_500_000_000L;
    }

    private static void background(Matrix4f projection, Matrix3f viewToWorld, float pixel) {
        GlStateManager._glUseProgram(sky.id);
        GL20.glUniformMatrix4fv(sky.at("u_InvProj"), false, new Matrix4f(projection).invert().get(new float[16]));
        GL20.glUniformMatrix3fv(sky.at("u_ViewToWorld"), false, viewToWorld.get(new float[9]));
        float[] maw = Eventide.MAW;
        GL20.glUniform3f(sky.at("u_Maw"), maw[0], maw[1], maw[2]);
        GL20.glUniform1f(sky.at("u_Lens"), Eventide.lens(Math.sqrt(maw[0] * maw[0] + maw[1] * maw[1] + maw[2] * maw[2])));
        GL20.glUniform1f(sky.at("u_Time"), (float) Eventide.seconds());
        int detail = Math.max(0, Math.min(3, RenderConfig.settings.eventideDetail));
        float[] step = {0.20f, 0.14f, 0.10f, 0.07f};
        int[] most = {40, 64, 96, 150}, samples = {6, 10, 16, 26};
        GL20.glUniform4f(sky.at("u_Detail"), step[detail], most[detail], samples[detail], pixel);
        GL20.glUniform4f(sky.at("u_Local"), Eventide.LOCAL[0], Eventide.LOCAL[1], Eventide.LOCAL[2], Eventide.LOCAL[3]);
        GL20.glUniform1f(sky.at("u_Ready"), ready == 0 ? 0 : Math.min(1, (System.nanoTime() - ready) / 2.5e9f));
        GL20.glUniform1f(sky.at("u_Glow"), 0.55f + 0.45f * RenderConfig.settings.eventideGlow);
        bind(NEBULA_UNIT, nebula);
        bind(ARMS_UNIT, arms);
        GL20.glUniform1i(sky.at("u_Nebula"), NEBULA_UNIT);
        GL20.glUniform1i(sky.at("u_Arms"), ARMS_UNIT);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    }

    private static void bind(int unit, int texture) {
        GL33.glBindSampler(unit, 0);
        GL45.glBindTextureUnit(unit, texture);
    }

    /** Far ones first, so nearer ones cover them. */
    private static void bodies(Matrix4f projection, Matrix3f viewToWorld, float pixel) {
        Body[] all = Eventide.bodies;
        Integer[] order = new Integer[all.length];
        double[] away = new double[all.length];
        float[] maw = Eventide.MAW;
        for (int i = 0; i < all.length; i++) {
            order[i] = i;
            away[i] = Math.sqrt(square(all[i].x + maw[0]) + square(all[i].y + maw[1]) + square(all[i].z + maw[2]));
        }
        java.util.Arrays.sort(order, (a, b) -> Double.compare(away[b], away[a]));
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
        GlStateManager._glUseProgram(body.id);
        GL20.glUniformMatrix4fv(body.at("u_Projection"), false, projection.get(new float[16]));
        GL20.glUniformMatrix3fv(body.at("u_WorldToView"), false, new Matrix3f(viewToWorld).transpose().get(new float[9]));
        GL20.glUniform3f(body.at("u_Maw"), maw[0], maw[1], maw[2]);
        GL20.glUniform1f(body.at("u_Time"), (float) Eventide.seconds());
        GL20.glUniform1f(body.at("u_Glow"), 0.4f + 0.6f * RenderConfig.settings.eventideGlow);
        GL20.glUniform1f(body.at("u_Pixel"), pixel);
        for (int i : order) {
            Body b = all[i];
            // inside it there is nothing to see of it from outside
            if (away[i] < b.radius * 1.02) continue;
            float extent = switch (b.type) {
                case Body.STAR -> 3.4f;
                case Body.NEUTRON -> 12f;
                default -> Math.max(1.4f, b.ring[1] * 1.05f / b.radius);
            };
            // built from blocks it is a little lumpy: smaller than that, so it does not show through
            float x = (float) (b.x + maw[0]), y = (float) (b.y + maw[1]), z = (float) (b.z + maw[2]);
            GL20.glUniform4f(body.at("u_Body"), x, y, z, b.radius * 0.975f);
            GL20.glUniform1f(body.at("u_Extent"), extent);
            GL20.glUniform1i(body.at("u_Type"), b.type);
            GL20.glUniform1i(body.at("u_Style"), b.style);
            GL20.glUniform3fv(body.at("u_Colours"), b.colours);
            GL20.glUniform4f(body.at("u_Air"), b.air[0], b.air[1], b.air[2], b.air[3]);
            GL20.glUniform3f(body.at("u_Axis"), b.axis[0], b.axis[1], b.axis[2]);
            GL20.glUniform4f(body.at("u_Ring"), b.ring[0], b.ring[1], b.ring[5], 0);
            GL20.glUniform3f(body.at("u_RingColour"), b.ring[2], b.ring[3], b.ring[4]);
            GL20.glUniform1f(body.at("u_Seed"), i * 3.17f + 1);
            GL20.glUniform2f(body.at("u_Look"), b.spots, b.bands);
            if (b.light >= 0) {
                Body star = all[b.light];
                GL20.glUniform3f(body.at("u_ToLight"), (float) (star.x - b.x), (float) (star.y - b.y), (float) (star.z - b.z));
                GL20.glUniform3f(body.at("u_LightColour"), (star.colours[0] + star.colours[3]) / 2,
                        (star.colours[1] + star.colours[4]) / 2, (star.colours[2] + star.colours[5]) / 2);
            }
            GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
        }
    }

    /** A copy of the finished sky, which terrain at the edge of the render distance fades to. */
    private static void keep() {
        com.mojang.blaze3d.pipeline.RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        if (kept == 0 || keptWidth != target.width || keptHeight != target.height) {
            if (kept != 0) GL11.glDeleteTextures(kept);
            keptWidth = target.width;
            keptHeight = target.height;
            kept = GL45.glCreateTextures(GL11.GL_TEXTURE_2D);
            GL45.glTextureStorage2D(kept, 1, GL11.GL_RGBA8, keptWidth, keptHeight);
            smooth(kept, GL11.GL_LINEAR);
        }
        org.lwjgl.opengl.GL43.glCopyImageSubData(PostProcessor.id(target.getColorTexture()), GL11.GL_TEXTURE_2D, 0, 0, 0, 0, kept,
                GL11.GL_TEXTURE_2D, 0, 0, 0, 0, keptWidth, keptHeight, 1);
        bind(KEPT_UNIT, kept);
    }

    private static double square(double v) {
        return v * v;
    }

    /** Gives the textures back when the player leaves; the programs are small and stay. */
    static void release() {
        if (nebula == 0) return;
        GL11.glDeleteTextures(nebula);
        GL11.glDeleteTextures(arms);
        if (kept != 0) GL11.glDeleteTextures(kept);
        nebula = arms = kept = 0;
        ready = 0;
    }

    /** Reads the shaders again (test scripts, with -Dpioneers.renderer.shaders pointing at the sources). */
    public static void reload() {
        for (Shader shader : new Shader[] {nebulaShader, armsShader, sky, body}) if (shader != null) GL20.glDeleteProgram(shader.id);
        nebulaShader = armsShader = sky = body = null;
        failed = false;
        release();
    }
}
