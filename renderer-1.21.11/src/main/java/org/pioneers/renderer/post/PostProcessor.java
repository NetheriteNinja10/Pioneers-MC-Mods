package org.pioneers.renderer.post;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GL45;
import org.pioneers.renderer.GlSnapshot;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;
import org.pioneers.renderer.sky.SkyState;

/**
 * Full screen effects after the world and hand are drawn and before the interface: atmospheric haze, bloom, god rays,
 * lens flare, tone mapping and grading. Render thread only. All GL state it touches is put back afterwards.
 */
public final class PostProcessor {
    private static final int UNIT = 24;
    private static final int LEVELS = 4;

    private static final class Program {
        final int id;
        final Map<String, Integer> uniforms = new HashMap<>();

        Program(int id) {
            this.id = id;
        }

        int loc(String name) {
            return uniforms.computeIfAbsent(name, n -> GL20.glGetUniformLocation(id, n));
        }
    }

    private static boolean failed;
    private static int mainFbo, mainColour, mainDepth;
    /** the game's fog colour this frame */
    private static final float[] FOG = new float[4];
    private static int vao;
    private static Program down, up, rays, composite, occlusion, occlusionBlur;
    private static int width, height;
    private static int sceneTexture;
    private static final int[] BLOOM_TEXTURE = new int[LEVELS];
    private static final int[] BLOOM_FBO = new int[LEVELS];
    private static int raysTexture, raysFbo;
    /** The world's depth, copied before the hand clears the main target's depth. */
    private static int depthTexture, depthFbo;
    /** The depth the hand pass leaves behind, which marks the hand's pixels. */
    private static int handTexture, handFbo;
    private static boolean worldDepthTaken;
    private static int aoTexture, aoFbo, aoBlurTexture, aoBlurFbo;
    private static boolean loggedDepth;
    private static int debugFrames, debugSun;

    private static final Matrix4f PROJECTION = new Matrix4f();

    private PostProcessor() {
    }

    /** The projection the world was drawn with; the mixin hands it over each frame. */
    public static void setFog(Vector4f colour) {
        FOG[0] = colour.x;
        FOG[1] = colour.y;
        FOG[2] = colour.z;
    }

    /** This frame's fog colour, red, green and blue. */
    public static float[] fog() {
        return FOG;
    }

    public static void setProjection(Matrix4f projection) {
        PROJECTION.set(projection);
    }

    public static Matrix4f projection() {
        return PROJECTION;
    }

    /** A program drawing one full screen triangle with a fragment shader from shaders/post. */
    public static int link(String fragment) {
        return program(fragment).id;
    }

    public static boolean wanted() {
        RenderConfig.Data c = RenderConfig.settings;
        return PioneersRenderer.enabled() && !failed && (c.bloom || c.godRays || c.lensFlare || c.fog || c.grading
                || c.ambientOcclusion || c.chromatic || c.grain || c.cryingAura && org.pioneers.renderer.color.Auras.count() > 0
                || org.pioneers.renderer.eventide.Eventide.on());
    }

    public static void render(Minecraft mc, Camera camera) {
        // a panorama is drawn into pictures of its own, which this pass does not reach
        if (mc.gameRenderer.isPanoramicMode()) return;
        if (!wanted() || mc.level == null) {
            if (width != 0) release(); // switched off: give the textures back
            return;
        }
        PioneersRenderer.glCheck("post start");
        try {
            draw(mc, camera);
            PioneersRenderer.glCheck("post end");
        } catch (RuntimeException e) {
            failed = true;
            PioneersRenderer.LOGGER.error("Post processing failed and is turned off for this session", e);
            release();
        }
    }

    /** Called just before the hand is drawn, which clears the depth buffer. */
    public static void captureDepth(Minecraft mc) {
        org.pioneers.renderer.color.Auras.update(mc.level);
        if (!wanted() || mc.level == null || failed || mc.gameRenderer.isPanoramicMode()) return;
        try {
            RenderTarget target = mc.getMainRenderTarget();
            if (target.width < 16 || target.height < 16 || !ensure(target)) return;
            PioneersRenderer.glCheck("depth capture start");
            int mainFramebuffer = mainFramebuffer(target);
            GL45.glBlitNamedFramebuffer(mainFramebuffer, depthFbo, 0, 0, target.width, target.height,
                    0, 0, target.width, target.height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
            PioneersRenderer.glCheck("depth capture end");
            worldDepthTaken = true;
            if (Boolean.getBoolean("pioneers.renderer.glcheck") && !loggedDepth) {
                loggedDepth = true;
                PioneersRenderer.LOGGER.info("depth debug: main {}x{} fbo {} depth bits {} type {} samples? status main {} ours {} depthSize ours {}",
                        target.width, target.height, mainFramebuffer,
                        GL45.glGetNamedFramebufferAttachmentParameteri(mainFramebuffer, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_DEPTH_SIZE),
                        GL45.glGetNamedFramebufferAttachmentParameteri(mainFramebuffer, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE),
                        GL45.glCheckNamedFramebufferStatus(mainFramebuffer, GL30.GL_READ_FRAMEBUFFER),
                        GL45.glCheckNamedFramebufferStatus(depthFbo, GL30.GL_DRAW_FRAMEBUFFER),
                        GL45.glGetNamedFramebufferAttachmentParameteri(depthFbo, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_DEPTH_SIZE));
            }
        } catch (RuntimeException e) {
            failed = true;
            PioneersRenderer.LOGGER.error("Post processing failed and is turned off for this session", e);
        }
    }

    private static final float[] GLOW_PLACES = new float[8 * 4], GLOW_COLOURS = new float[8 * 4];

    private static void draw(Minecraft mc, Camera camera) {
        RenderConfig.Data config = RenderConfig.settings;
        RenderTarget target = mc.getMainRenderTarget();
        if (target.width < 16 || target.height < 16) return;
        if (!ensure(target)) return;

        GlSnapshot state = new GlSnapshot();
        GlStateManager._disableBlend();
        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();
        GlStateManager._depthMask(false);
        GL30.glBindVertexArray(vao);

        // the light on screen
        Vector3f view = new Vector3f(SkyState.LIGHT_DIRECTION[0], SkyState.LIGHT_DIRECTION[1],
                SkyState.LIGHT_DIRECTION[2]);
        org.pioneers.renderer.Util.viewToWorld(camera).transpose().transform(view);
        Vector4f clip = new Vector4f(view.x, view.y, view.z, 0).mul(PROJECTION, new Vector4f());
        boolean front = clip.w > 0.0001f;
        float sunU = front ? clip.x / clip.w * 0.5f + 0.5f : 0.5f;
        float sunV = front ? clip.y / clip.w * 0.5f + 0.5f : 0.5f;
        if (Boolean.getBoolean("pioneers.renderer.glcheck") && (++debugSun % 120) == 0) {
            PioneersRenderer.LOGGER.info("sun debug: dir {} view {} clip {} front {} proj m00 {} m11 {} m22 {} m23 {} m32 {} m33 {}",
                    java.util.Arrays.toString(SkyState.LIGHT_DIRECTION), view, clip, front, PROJECTION.m00(), PROJECTION.m11(),
                    PROJECTION.m22(), PROJECTION.m23(), PROJECTION.m32(), PROJECTION.m33());
        }
        float rain = mc.level.getRainLevel(1.0f);
        // Eventide has no sun of the usual kind; its brightest star, or the Maw, throws the shafts of light instead
        boolean eventide = org.pioneers.renderer.eventide.Eventide.on();
        boolean shafts = SkyState.hasSky || eventide;
        float light = SkyState.hasSky ? SkyState.strength * (1 - rain * 0.7f) : eventide ? 0.45f * config.eventideGlow : 0;

        // copy the picture so the final pass can read it while writing to the same target
        GL43.glCopyImageSubData(id(target.getColorTexture()), GL11.GL_TEXTURE_2D, 0, 0, 0, 0, sceneTexture,
                GL11.GL_TEXTURE_2D, 0, 0, 0, 0, target.width, target.height, 1);

        boolean bloom = config.bloom;
        if (bloom) drawBloom(config, target);
        if (config.godRays && shafts) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, raysFbo);
            GlStateManager._viewport(0, 0, Math.max(1, width / 2), Math.max(1, height / 2));
            use(rays);
            bind(0, depthTexture);
            GL20.glUniform1i(rays.loc("u_Depth"), UNIT);
            GL20.glUniform4f(rays.loc("u_Sun"), sunU, sunV, light, front ? 1 : 0);
            GL20.glUniform1i(rays.loc("u_Steps"), config.godRaySteps);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        }

        // the main target's depth now holds only what the hand pass drew, if the world's was taken before it
        boolean handMask = worldDepthTaken;
        worldDepthTaken = false;
        if (handMask) {
            GL45.glBlitNamedFramebuffer(mainFramebuffer(target), handFbo, 0, 0, target.width, target.height,
                    0, 0, target.width, target.height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        }

        Matrix4f inverse = new Matrix4f(PROJECTION).invert();
        float[] matrix = new float[16];
        inverse.get(matrix);
        if (config.ambientOcclusion && config.aoStrength > 0) {
            GlStateManager._viewport(0, 0, Math.max(1, width / 2), Math.max(1, height / 2));
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, aoFbo);
            use(occlusion);
            bind(0, depthTexture);
            GL20.glUniform1i(occlusion.loc("u_Depth"), UNIT);
            GL20.glUniformMatrix4fv(occlusion.loc("u_InvProj"), false, matrix);
            GL20.glUniform2f(occlusion.loc("u_Ao"), 0.7f, PROJECTION.m11());
            GL20.glUniform2f(occlusion.loc("u_Aspect"), (float) target.width / target.height, 0);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, aoBlurFbo);
            use(occlusionBlur);
            bind(0, aoTexture);
            GL20.glUniform1i(occlusionBlur.loc("u_Source"), UNIT);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        }

        // final pass into the main target
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, mainFramebuffer(target));
        GlStateManager._viewport(0, 0, target.width, target.height);
        use(composite);
        bind(0, sceneTexture);
        bind(1, bloom ? BLOOM_TEXTURE[0] : sceneTexture);
        bind(2, raysTexture);
        bind(3, depthTexture);
        GL20.glUniform1i(composite.loc("u_Scene"), UNIT);
        GL20.glUniform1i(composite.loc("u_Bloom"), UNIT + 1);
        GL20.glUniform1i(composite.loc("u_Rays"), UNIT + 2);
        GL20.glUniform1i(composite.loc("u_Depth"), UNIT + 3);
        boolean flare = config.lensFlare && SkyState.hasSky && front;
        GL20.glUniform4f(composite.loc("u_Effects"), bloom ? config.bloomStrength : 0,
                config.godRays && shafts ? config.godRayStrength : 0, flare ? config.flareStrength : 0,
                config.fog && !eventide && camera.getFluidInCamera() == FogType.NONE ? 1 : 0);
        boolean grade = config.grading;
        GL20.glUniform4f(composite.loc("u_Grade"), grade ? config.exposure : 1, grade ? config.contrast : 1,
                grade ? config.saturation : 1, grade ? config.vignette : 0);
        // flare only for the sun itself: above the horizon, and less in rain
        float sunUp = SkyState.sunHeight > 0 ? Math.min(1f, SkyState.sunHeight / 0.08f) : 0f;
        GL20.glUniform1f(composite.loc("u_FlareVis"), SkyState.hasSky ? sunUp * (1 - rain * 0.9f) : 0f);
        if (Boolean.getBoolean("pioneers.renderer.glcheck") && (++debugFrames % 120) == 0) {
            PioneersRenderer.LOGGER.info("post debug: hasSky {} sunHeight {} sunUp {} rain {} flare {} lensFlare {}", SkyState.hasSky,
                    SkyState.sunHeight, sunUp, rain, RenderConfig.settings.flareStrength, RenderConfig.settings.lensFlare);
        }
        GL20.glUniform1f(composite.loc("u_Tone"), grade ? 0.85f : 0);
        GL20.glUniform4f(composite.loc("u_Fx"), config.ambientOcclusion ? config.aoStrength : 0,
                config.chromatic ? config.chromaticStrength : 0, config.grain ? config.grainStrength : 0,
                (System.nanoTime() / 1_000_000L % 100_000L) / 1000f);
        bind(4, aoBlurTexture);
        bind(5, handTexture);
        GL20.glUniform1i(composite.loc("u_AoTex"), UNIT + 4);
        GL20.glUniform1i(composite.loc("u_Hand"), UNIT + 5);
        GL20.glUniform1f(composite.loc("u_HandMask"), handMask ? 1 : 0);
        GL20.glUniform4f(composite.loc("u_Sun"), sunU, sunV, light, front ? 1 : 0);
        float[] sunColour = eventide ? org.pioneers.renderer.eventide.Eventide.KEY : SkyState.TINT;
        GL20.glUniform3f(composite.loc("u_SunColor"), sunColour[0], sunColour[1], sunColour[2]);
        int glows = eventide ? org.pioneers.renderer.eventide.Eventide.glows(GLOW_PLACES, GLOW_COLOURS) : 0;
        GL20.glUniform1i(composite.loc("u_GlowCount"), glows);
        if (glows > 0) {
            GL20.glUniform4fv(composite.loc("u_GlowPlaces"), GLOW_PLACES);
            GL20.glUniform4fv(composite.loc("u_GlowColours"), GLOW_COLOURS);
            GL20.glUniform1f(composite.loc("u_Glow"), config.eventideGlow);
        }
        GL20.glUniform3f(composite.loc("u_SunView"), view.x, view.y, view.z);
        float[] fog = FOG;
        float density = 0.0035f * config.fogStrength * (1 + rain * 2.5f);
        GL20.glUniform4f(composite.loc("u_Fog"), fog[0], fog[1], fog[2], density);
        GL20.glUniformMatrix4fv(composite.loc("u_InvProj"), false, matrix);
        GL20.glUniform2f(composite.loc("u_Aspect"), (float) target.width / target.height, 0);
        int auras = org.pioneers.renderer.color.Auras.count();
        GL20.glUniform1i(composite.loc("u_AuraCount"), auras);
        if (auras > 0 || glows > 0) {
            float[] turn = new float[9];
            org.pioneers.renderer.Util.viewToWorld(camera).get(turn);
            GL20.glUniformMatrix3fv(composite.loc("u_ViewToWorld"), false, turn);
            net.minecraft.world.phys.Vec3 eye = camera.position();
            for (int i = 0; i < auras; i++) {
                net.minecraft.core.BlockPos at = org.pioneers.renderer.color.Auras.get(i);
                GL20.glUniform3f(composite.loc("u_Auras[" + i + "]"), (float) (at.getX() + 0.5 - eye.x),
                        (float) (at.getY() + 0.5 - eye.y), (float) (at.getZ() + 0.5 - eye.z));
            }
        }
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);

        state.close();
    }

    private static void drawBloom(RenderConfig.Data config, RenderTarget target) {
        int levels = Math.min(LEVELS, config.bloomLevels);
        int source = sceneTexture;
        int sw = target.width, sh = target.height;
        use(down);
        GL20.glUniform1i(down.loc("u_Source"), UNIT);
        for (int i = 0; i < levels; i++) {
            int w = Math.max(1, width >> (i + 1)), h = Math.max(1, height >> (i + 1));
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, BLOOM_FBO[i]);
            GlStateManager._viewport(0, 0, w, h);
            bind(0, source);
            GL20.glUniform2f(down.loc("u_Texel"), 1f / sw, 1f / sh);
            GL20.glUniform2f(down.loc("u_Threshold"), config.bloomThreshold, i == 0 ? 1 : 0);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            source = BLOOM_TEXTURE[i];
            sw = w;
            sh = h;
        }
        use(up);
        GL20.glUniform1i(up.loc("u_Source"), UNIT);
        GL11.glEnable(GL11.GL_BLEND);
        GL14Blend.additive();
        for (int i = levels - 1; i > 0; i--) {
            int w = Math.max(1, width >> i), h = Math.max(1, height >> i);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, BLOOM_FBO[i - 1]);
            GlStateManager._viewport(0, 0, w, h);
            bind(0, BLOOM_TEXTURE[i]);
            int tw = Math.max(1, width >> (i + 1)), th = Math.max(1, height >> (i + 1));
            GL20.glUniform2f(up.loc("u_Texel"), 1f / tw, 1f / th);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        }
        GL11.glDisable(GL11.GL_BLEND);
    }

    /** Raw blend function, kept out of Minecraft's state cache on purpose. */
    private static final class GL14Blend {
        static void additive() {
            org.lwjgl.opengl.GL14.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
        }
    }

    private static void use(Program program) {
        GL20.glUseProgram(program.id);
    }

    private static void bind(int offset, int texture) {
        GL33.glBindSampler(UNIT + offset, 0);
        GL45.glBindTextureUnit(UNIT + offset, texture);
    }

    /** Draw into the game's main picture. */
    public static void bindMain() {
        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, mainFramebuffer(target));
        GlStateManager._viewport(0, 0, target.width, target.height);
    }

    public static int id(com.mojang.blaze3d.textures.GpuTexture texture) {
        return ((GlTexture) texture).glId();
    }

    /** Our own framebuffer over the game's colour and depth textures, rebuilt when it replaces them. */
    public static int mainFramebuffer(RenderTarget target) {
        int colour = id(target.getColorTexture()), depth = id(target.getDepthTexture());
        if (mainFbo == 0 || colour != mainColour || depth != mainDepth) {
            if (mainFbo != 0) GL30.glDeleteFramebuffers(mainFbo);
            mainFbo = GL45.glCreateFramebuffers();
            GL45.glNamedFramebufferTexture(mainFbo, GL30.GL_COLOR_ATTACHMENT0, colour, 0);
            GL45.glNamedFramebufferTexture(mainFbo, GL30.GL_DEPTH_ATTACHMENT, depth, 0);
            mainColour = colour;
            mainDepth = depth;
        }
        return mainFbo;
    }

    private static boolean ensure(RenderTarget target) {
        if (down == null) {
            down = program("down.fsh");
            up = program("up.fsh");
            rays = program("rays.fsh");
            composite = program("composite.fsh");
            occlusion = program("ao.fsh");
            occlusionBlur = program("aoblur.fsh");
            vao = GL45.glCreateVertexArrays();
        }
        if (target.width == width && target.height == height && sceneTexture != 0) return true;
        releaseTargets();
        width = target.width;
        height = target.height;
        sceneTexture = texture(width, height, GL11.GL_RGBA8);
        for (int i = 0; i < LEVELS; i++) {
            BLOOM_TEXTURE[i] = texture(Math.max(1, width >> (i + 1)), Math.max(1, height >> (i + 1)), GL30.GL_RGBA16F);
            BLOOM_FBO[i] = framebuffer(BLOOM_TEXTURE[i]);
        }
        raysTexture = texture(Math.max(1, width / 2), Math.max(1, height / 2), GL30.GL_RGBA16F);
        raysFbo = framebuffer(raysTexture);
        // a depth blit needs the same format as the main target, which differs between setups
        int depthBits = GL45.glGetTextureLevelParameteri(id(target.getDepthTexture()), 0, GL14.GL_TEXTURE_DEPTH_SIZE);
        int depthFormat = GL45.glGetTextureLevelParameteri(id(target.getDepthTexture()), 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
        PioneersRenderer.LOGGER.info("Main target depth bits {}", depthBits);
        depthTexture = depthTexture(depthFormat);
        depthFbo = depthFramebuffer(depthTexture);
        handTexture = depthTexture(depthFormat);
        handFbo = depthFramebuffer(handTexture);
        int halfWidth = Math.max(1, width / 2), halfHeight = Math.max(1, height / 2);
        aoTexture = texture(halfWidth, halfHeight, GL30.GL_RG16F);
        aoFbo = framebuffer(aoTexture);
        aoBlurTexture = texture(halfWidth, halfHeight, GL30.GL_RG16F);
        aoBlurFbo = framebuffer(aoBlurTexture);
        return true;
    }

    private static int depthTexture(int format) {
        int id = texture(width, height, format);
        GL45.glTextureParameteri(id, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL45.glTextureParameteri(id, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        return id;
    }

    private static int depthFramebuffer(int texture) {
        int id = GL45.glCreateFramebuffers();
        GL45.glNamedFramebufferTexture(id, GL30.GL_DEPTH_ATTACHMENT, texture, 0);
        GL45.glNamedFramebufferDrawBuffer(id, GL11.GL_NONE);
        GL45.glNamedFramebufferReadBuffer(id, GL11.GL_NONE);
        return id;
    }

    private static int texture(int w, int h, int format) {
        int id = GL45.glCreateTextures(GL11.GL_TEXTURE_2D);
        GL45.glTextureStorage2D(id, 1, format, w, h);
        GL45.glTextureParameteri(id, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL45.glTextureParameteri(id, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL45.glTextureParameteri(id, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL45.glTextureParameteri(id, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        return id;
    }

    private static int framebuffer(int texture) {
        int id = GL45.glCreateFramebuffers();
        GL45.glNamedFramebufferTexture(id, GL30.GL_COLOR_ATTACHMENT0, texture, 0);
        if (GL45.glCheckNamedFramebufferStatus(id, GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("post framebuffer incomplete");
        }
        return id;
    }

    /** A program of two shaders from shaders/post. */
    public static int link(String vertex, String fragment) {
        return program(vertex, fragment).id;
    }

    private static Program program(String fragment) {
        return program("fullscreen.vsh", fragment);
    }

    private static Program program(String vertexName, String fragment) {
        int vertex = compile(GL20.GL_VERTEX_SHADER, source(vertexName), vertexName);
        int frag = compile(GL20.GL_FRAGMENT_SHADER, source(fragment), fragment);
        int id = GL20.glCreateProgram();
        GL20.glAttachShader(id, vertex);
        GL20.glAttachShader(id, frag);
        GL20.glLinkProgram(id);
        if (GL20.glGetProgrami(id, GL20.GL_LINK_STATUS) == 0) {
            throw new IllegalStateException("link " + fragment + ": " + GL20.glGetProgramInfoLog(id));
        }
        GL20.glDeleteShader(vertex);
        GL20.glDeleteShader(frag);
        return new Program(id);
    }

    private static int compile(int type, String source, String name) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, source);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == 0) {
            throw new IllegalStateException("compile " + name + ": " + GL20.glGetShaderInfoLog(id));
        }
        return id;
    }

    private static String source(String name) {
        // "include/..." is shared with the terrain shaders
        String path = "assets/" + PioneersRenderer.ID + "/shaders/" + (name.startsWith("include/") ? "" : "post/") + name;
        // development only: read from the source folder, so a shader can be changed while the game runs
        String folder = System.getProperty("pioneers.renderer.shaders");
        try (InputStream in = folder != null ? java.nio.file.Files.newInputStream(java.nio.file.Path.of(folder, path))
                : PostProcessor.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) throw new IOException("missing " + path);
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            // shared code: a line of its own reading #include "name"
            return java.util.regex.Pattern.compile("(?m)^#include \"([\\w./]+)\"\\s*$").matcher(text)
                    .replaceAll(m -> java.util.regex.Matcher.quoteReplacement(source(m.group(1))));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void releaseTargets() {
        if (sceneTexture != 0) GL11.glDeleteTextures(sceneTexture);
        sceneTexture = 0;
        for (int i = 0; i < LEVELS; i++) {
            if (BLOOM_TEXTURE[i] != 0) GL11.glDeleteTextures(BLOOM_TEXTURE[i]);
            if (BLOOM_FBO[i] != 0) GL30.glDeleteFramebuffers(BLOOM_FBO[i]);
            BLOOM_TEXTURE[i] = BLOOM_FBO[i] = 0;
        }
        if (raysTexture != 0) GL11.glDeleteTextures(raysTexture);
        if (raysFbo != 0) GL30.glDeleteFramebuffers(raysFbo);
        raysTexture = raysFbo = 0;
        if (depthTexture != 0) GL11.glDeleteTextures(depthTexture);
        if (depthFbo != 0) GL30.glDeleteFramebuffers(depthFbo);
        depthTexture = depthFbo = 0;
        if (handTexture != 0) GL11.glDeleteTextures(handTexture);
        if (handFbo != 0) GL30.glDeleteFramebuffers(handFbo);
        if (aoTexture != 0) GL11.glDeleteTextures(aoTexture);
        if (aoFbo != 0) GL30.glDeleteFramebuffers(aoFbo);
        if (aoBlurTexture != 0) GL11.glDeleteTextures(aoBlurTexture);
        if (aoBlurFbo != 0) GL30.glDeleteFramebuffers(aoBlurFbo);
        handTexture = handFbo = aoTexture = aoFbo = aoBlurTexture = aoBlurFbo = 0;
        worldDepthTaken = false;
    }

    /** Reads the shaders again (test scripts). */
    public static void reload() {
        release();
        failed = false;
        for (Program program : new Program[] {down, up, rays, composite, occlusion, occlusionBlur}) {
            if (program != null) GL20.glDeleteProgram(program.id);
        }
        down = up = rays = composite = occlusion = occlusionBlur = null;
    }

    private static void release() {
        releaseTargets();
        width = height = 0;
    }
}
