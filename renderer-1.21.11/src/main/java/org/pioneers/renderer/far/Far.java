package org.pioneers.renderer.far;

import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GL45;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;
import org.pioneers.renderer.Util;
import org.pioneers.renderer.sky.SkyState;

/**
 * Shadows and crying obsidian glow far past where the ray traced ones end, including on Voxy's terrain. A map of
 * heights is filled from loaded chunks (and from Voxy), turned into a shadow map when the light moves, and each pixel
 * then reads one texel of it.
 */
public final class Far {
    /** Texture units: the shadow map, its numbers, and one for our own drawing. */
    public static final int UNIT = 32;
    public static final boolean VOXY = FabricLoader.getInstance().isModLoaded("voxy");
    private static final int CHUNKS_A_FRAME = 12, INFO = 8;

    private static ClientLevel level;
    private static FarMap map;
    private static ShadowSweep sweep;
    private static int info;
    private static final float[] numbers = new float[INFO * 4];
    /** Outside the Java heap, so the driver is given an address that stays put. */
    private static final FloatBuffer STAGING = BufferUtils.createFloatBuffer(INFO * 4);
    private static final float[] fog = {0.6f, 0.75f, 1f};
    private static int scan;
    private static boolean failed, glowFailed;

    private Far() {
    }

    private static boolean shadowsOn() {
        RenderConfig.Data config = RenderConfig.settings;
        return config.shadows && config.farShadows && SkyState.casts() && !SkyState.end;
    }

    static boolean glowOn() {
        return !glowFailed && PioneersRenderer.enabled() && RenderConfig.settings.farGlow;
    }

    static void glowFailed() {
        glowFailed = true;
    }

    static float daylight() {
        return SkyState.hasSky ? (float) Util.clamp(SkyState.sunHeight * 3.0 + 0.2, 0.0, 1.0) : 0;
    }

    /** The colour distant water mirrors near the horizon, as Voxy was told to fade to. */
    public static void fog(float red, float green, float blue) {
        fog[0] = red;
        fog[1] = green;
        fog[2] = blue;
    }

    /** Stops reading Voxy's data; called before Voxy closes it. */
    public static void voxyClosing() {
        if (VOXY) VoxySource.stop();
    }

    /** Saves what was seen and lets the world go. */
    public static void leftWorld() {
        if (level == null) return;
        close();
        level = null;
        blank();
    }

    /** Once a frame, after the sky's numbers are known and before the world is drawn. */
    public static void frame(ClientLevel current, Vec3 camera) {
        if (failed) return;
        try {
            if (current != level) {
                close();
                level = current;
                if (current != null) FarGlow.open(file(current));
            }
            boolean on = current != null && PioneersRenderer.enabled()
                    && (RenderConfig.settings.farShadows || RenderConfig.settings.farGlow);
            if (!on) {
                if (map != null) {
                    voxyClosing();
                    release();
                }
                blank();
                return;
            }
            if (map == null) create();
            map.follow(Math.floorDiv((int) Math.floor(camera.x), FarMap.CELL),
                    Math.floorDiv((int) Math.floor(camera.z), FarMap.CELL));
            scan(current, camera);
            if (VOXY) {
                VoxySource.frame(current, camera.x, camera.z, map.originX, map.originZ);
                take();
            }
            map.upload(24);
            boolean shadows = shadowsOn();
            if (shadows) sweep.frame(map, SkyState.LIGHT_DIRECTION);
            publish(camera, shadows && sweep.ready());
            FarGlow.saveNowAndThen();
        } catch (RuntimeException e) {
            failed = true;
            PioneersRenderer.LOGGER.error("Far shadows and glow failed and are turned off for this session", e);
            blank();
        }
    }

    private static void create() {
        map = new FarMap();
        sweep = new ShadowSweep();
    }

    private static void release() {
        map.close();
        sweep.close();
        map = null;
        sweep = null;
    }

    private static void close() {
        voxyClosing();
        FarGlow.close();
        if (map != null) release();
        scan = 0;
    }

    /** The numbers the terrain shaders need, in a small texture so Voxy's shaders can read them too. */
    private static void publish(Vec3 camera, boolean shadows) {
        RenderConfig.Data config = RenderConfig.settings;
        java.util.Arrays.fill(numbers, 0);
        double wide = (double) FarMap.SIZE * FarMap.CELL;
        numbers[0] = (float) ((camera.x % wide + wide) % wide / FarMap.CELL);
        numbers[1] = (float) ((camera.z % wide + wide) % wide / FarMap.CELL);
        numbers[2] = (float) camera.y;
        numbers[3] = shadows ? config.shadowStrength * SkyState.strength : 0;
        numbers[4] = SkyState.TINT[0];
        numbers[5] = SkyState.TINT[1];
        numbers[6] = SkyState.TINT[2];
        numbers[7] = (float) (wide / 2 - 640);
        numbers[8] = SkyState.SKY_COLOR[0];
        numbers[9] = SkyState.SKY_COLOR[1];
        numbers[10] = SkyState.SKY_COLOR[2];
        numbers[11] = config.water ? config.waterStrength : 0;
        numbers[12] = SkyState.LIGHT_DIRECTION[0];
        numbers[13] = SkyState.LIGHT_DIRECTION[1];
        numbers[14] = SkyState.LIGHT_DIRECTION[2];
        // Voxy's terrain is left alone in the End, whose light is its own
        numbers[15] = SkyState.end ? 0 : 1;
        numbers[16] = fog[0];
        numbers[17] = fog[1];
        numbers[18] = fog[2];
        upload();
        GL33.glBindSampler(UNIT, 0);
        GL45.glBindTextureUnit(UNIT, sweep.texture());
    }

    /**
     * Switched off: all zeros, which the shaders read as nothing to do. The texture stays bound for good, because
     * reading an empty slot may give ones.
     */
    private static void blank() {
        java.util.Arrays.fill(numbers, 0);
        upload();
    }

    private static void upload() {
        if (info == 0) {
            info = GL45.glCreateTextures(GL11.GL_TEXTURE_2D);
            GL45.glTextureStorage2D(info, 1, GL30.GL_RGBA32F, INFO, 1);
            GL45.glTextureParameteri(info, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL45.glTextureParameteri(info, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        }
        // the game and other mods leave a pixel buffer or an unpack offset behind: with one the driver reads past the
        // end of the numbers, which can crash it
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        STAGING.clear();
        STAGING.put(numbers).flip();
        GL45.glTextureSubImage2D(info, 0, 0, 0, INFO, 1, GL11.GL_RGBA, GL11.GL_FLOAT, STAGING);
        GL33.glBindSampler(UNIT + 1, 0);
        GL45.glBindTextureUnit(UNIT + 1, info);
    }

    /** Reads a few loaded chunks each frame, going round them all every second or so. */
    private static void scan(ClientLevel current, Vec3 camera) {
        int reach = Minecraft.getInstance().options.getEffectiveRenderDistance() + 1;
        int wide = reach * 2 + 1;
        int centreX = SectionPos.posToSectionCoord(camera.x), centreZ = SectionPos.posToSectionCoord(camera.z);
        for (int n = 0; n < CHUNKS_A_FRAME; n++, scan++) {
            if (scan >= wide * wide) scan = 0;
            if (!(current.getChunkSource().getChunk(centreX - reach + scan % wide, centreZ - reach + scan / wide,
                    ChunkStatus.FULL, false) instanceof LevelChunk chunk)) continue;
            int x = chunk.getPos().x, z = chunk.getPos().z;
            for (int cz = 0; cz < 4; cz++) {
                for (int cx = 0; cx < 4; cx++) {
                    int top = Integer.MIN_VALUE;
                    for (int i = 0; i < 16; i++) {
                        top = Math.max(top, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, cx * 4 + (i & 3), cz * 4 + (i >> 2)) + 1);
                    }
                    if (top > current.getMinY()) map.set(x * 4 + cx, z * 4 + cz, (short) top, true);
                }
            }
            glow(current, chunk);
        }
    }

    private static void glow(ClientLevel current, LevelChunk chunk) {
        BlockPos.MutableBlockPos beside = new BlockPos.MutableBlockPos();
        for (int index = 0; index < chunk.getSectionsCount(); index++) {
            LevelChunkSection section = chunk.getSection(index);
            int sectionY = chunk.getSectionYFromSectionIndex(index);
            long key = SectionPos.asLong(chunk.getPos().x, sectionY, chunk.getPos().z);
            if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(Blocks.CRYING_OBSIDIAN))) {
                FarGlow.put(key, null);
                continue;
            }
            int count = 0;
            float x = 0, y = 0, z = 0;
            for (int i = 0; i < 4096; i++) {
                if (!section.getBlockState(i & 15, i >> 8, i >> 4 & 15).is(Blocks.CRYING_OBSIDIAN)) continue;
                BlockPos at = new BlockPos((chunk.getPos().x << 4) + (i & 15), (sectionY << 4) + (i >> 8),
                        (chunk.getPos().z << 4) + (i >> 4 & 15));
                for (Direction side : Direction.values()) {
                    if (!current.getBlockState(beside.setWithOffset(at, side)).isSolidRender()) {
                        count++;
                        x += at.getX() + 0.5f;
                        y += at.getY() + 0.5f;
                        z += at.getZ() + 0.5f;
                        break;
                    }
                }
            }
            FarGlow.put(key, count == 0 ? null : new FarGlow.Patch(x / count, y / count, z / count, count));
        }
    }

    /** What the Voxy thread has read since last frame. */
    private static void take() {
        VoxySource.Column column;
        for (int n = 0; n < 8 && (column = VoxySource.FOUND.poll()) != null; n++) {
            for (int i = 0; i < column.heights().length; i++) {
                short height = column.heights()[i];
                if (height != FarMap.UNKNOWN) map.set(column.x() * 32 + i % 32, column.z() * 32 + i / 32, height, false);
            }
            column.patches().forEach(FarGlow::remember);
        }
    }

    /** Whether land in the height map stands between the eye and a point. */
    static boolean hidden(Vec3 eye, double x, double y, double z) {
        if (map == null) return false;
        double dx = x - eye.x, dy = y - eye.y, dz = z - eye.z;
        double length = Math.sqrt(dx * dx + dz * dz);
        for (double at = 12; at < length - 12; at += Math.max(4, at / 40)) {
            double t = at / length;
            short top = map.at((int) Math.floor(eye.x + dx * t), (int) Math.floor(eye.z + dz * t));
            if (top != FarMap.UNKNOWN && top > eye.y + dy * t + 3) return true;
        }
        return false;
    }

    /** Where this world's glow is remembered. */
    private static Path file(ClientLevel current) {
        Minecraft mc = Minecraft.getInstance();
        String world = mc.getSingleplayerServer() != null
                ? "world-" + mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                        .toAbsolutePath().normalize().getFileName()
                : mc.getCurrentServer() != null ? "server-" + mc.getCurrentServer().ip : null;
        if (world == null) return null;
        String name = (world + "-" + current.dimension().identifier()).replaceAll("[^A-Za-z0-9._-]", "_");
        return FabricLoader.getInstance().getConfigDir().resolve("pioneers_renderer").resolve("glow").resolve(name + ".txt");
    }

    static int program(String vertex, String fragment) {
        int program = GL20.glCreateProgram();
        String[] names = {vertex, fragment};
        for (int i = 0; i < 2; i++) {
            int shader = GL20.glCreateShader(i == 0 ? GL20.GL_VERTEX_SHADER : GL20.GL_FRAGMENT_SHADER);
            String path = "assets/pioneers_renderer/shaders/" + names[i];
            try (InputStream in = Far.class.getClassLoader().getResourceAsStream(path)) {
                GL20.glShaderSource(shader, new String(in.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new IllegalStateException("missing shader " + path, e);
            }
            GL20.glCompileShader(shader);
            if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) {
                throw new IllegalStateException(names[i] + ": " + GL20.glGetShaderInfoLog(shader));
            }
            GL20.glAttachShader(program, shader);
            GL20.glDeleteShader(shader);
        }
        GL20.glLinkProgram(program);
        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == 0) {
            throw new IllegalStateException(fragment + ": " + GL20.glGetProgramInfoLog(program));
        }
        return program;
    }
}
