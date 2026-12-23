package org.pioneers.beta.render;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GLContext;
import org.pioneers.beta.Beta;

/**
 * The renderer: keeps the light volume up to date, draws the world's blocks through its own shaders, and works out the
 * same light for entities and the hand, which the game draws itself.
 */
public final class Renderer {
    private static final int MOST_LIGHTS = 16, MOST_BOXES = 24;

    private record Dynamic(double x, double y, double z, int level, int colour, double near) {
    }

    private static Boolean supported;
    private static Gl terrain;
    private static LightVolume volume;
    private static World volumeWorld;
    static final Sky sky = new Sky();

    private static final FloatBuffer FLOATS = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer LIGHTS = BufferUtils.createFloatBuffer(MOST_LIGHTS * 4);
    private static final FloatBuffer LIGHT_COLOURS = BufferUtils.createFloatBuffer(MOST_LIGHTS * 4);
    private static final List<Dynamic> dynamic = new ArrayList<>();
    private static final List<double[]> boxes = new ArrayList<>();
    private static float seconds;
    private static long started = System.nanoTime();
    private static boolean bound;

    /** the render origin the world is drawn from, this frame */
    static double originX, originY, originZ;

    private Renderer() {
    }

    /** true when the settings and the graphics card both allow it */
    public static boolean on() {
        if (!RenderConfig.settings.enabled) return false;
        if (supported == null) {
            supported = GLContext.getCapabilities().OpenGL30;
            if (!supported) Beta.LOGGER.warn("the renderer needs OpenGL 3.0; drawing the game as it was");
            else {
                terrain = Gl.program("terrain.vsh", "terrain.fsh");
                supported = terrain != null;
            }
        }
        return supported;
    }

    public static void chunkRebuilt(int x, int z) {
        if (volume != null) volume.markDirty(x >> 4, z >> 4);
    }

    public static boolean busy() {
        return volume != null && volume.busy();
    }

    /** once a frame, before the world is drawn */
    public static void frame(float tickDelta) {
        Minecraft mc = Beta.minecraft();
        if (mc.world != volumeWorld) {
            if (volume != null) volume.delete();
            volume = null;
            volumeWorld = mc.world;
        }
        if (mc.world == null || mc.camera == null || !on()) return;
        if (volume == null) volume = new LightVolume();
        RenderConfig.Data cfg = RenderConfig.settings;
        LivingEntity camera = mc.camera;
        originX = camera.lastTickX + (camera.x - camera.lastTickX) * tickDelta;
        originY = camera.lastTickY + (camera.y - camera.lastTickY) * tickDelta;
        originZ = camera.lastTickZ + (camera.z - camera.lastTickZ) * tickDelta;
        seconds = (System.nanoTime() - started) / 1e9f % 3600;
        volume.update(mc.world, (int) Math.floor(originX), (int) Math.floor(originZ), cfg.lightStacking, cfg.colouredLight);
        sky.update(mc.world, tickDelta);
        if (!cfg.skyLight) sky.tintR = sky.tintG = sky.tintB = 1;
        gather(mc, tickDelta);
    }

    private static void gather(Minecraft mc, float tickDelta) {
        RenderConfig.Data cfg = RenderConfig.settings;
        dynamic.clear();
        boxes.clear();
        for (Object o : mc.world.entities) {
            Entity e = (Entity) o;
            double x = e.lastTickX + (e.x - e.lastTickX) * tickDelta;
            double y = e.lastTickY + (e.y - e.lastTickY) * tickDelta;
            double z = e.lastTickZ + (e.z - e.lastTickZ) * tickDelta;
            double near = (x - originX) * (x - originX) + (y - originY) * (y - originY) + (z - originZ) * (z - originZ);
            if (cfg.dynamicLights && near < 48 * 48) {
                int level = 0, colour = Emitters.FIRE;
                if (e.fireTicks > 0) level = 12;
                if (e instanceof PlayerEntity player) {
                    ItemStack held = player.inventory.getSelectedItem();
                    if (held != null && Emitters.itemLevel(held.itemId) > level) {
                        level = Emitters.itemLevel(held.itemId);
                        colour = Emitters.itemColour(held.itemId);
                    }
                } else if (e instanceof ItemEntity item && item.stack != null && Emitters.itemLevel(item.stack.itemId) > level) {
                    level = Emitters.itemLevel(item.stack.itemId);
                    colour = Emitters.itemColour(item.stack.itemId);
                }
                if (!cfg.colouredLight) colour = 0xFFFFFF;
                // heads high, so the floor under a holder is lit from above
                if (level > 0) dynamic.add(new Dynamic(x, y + (e == mc.camera ? -0.4 : e.height * 0.7), z, level, colour, near));
            }
            if (cfg.shadows && cfg.entityShadows && e instanceof LivingEntity && near < 32 * 32) {
                double feet = y - e.standingEyeHeight;
                double half = e.width * 0.42;
                boxes.add(new double[]{x - half, feet, z - half, x + half, feet + e.height * 0.96, z + half, near});
            }
        }
        // the scene editor's lights come before anything that moves
        for (Scene.Light l : Scene.lights()) {
            double away = Math.sqrt((l.x() - originX) * (l.x() - originX) + (l.y() - originY) * (l.y() - originY)
                    + (l.z() - originZ) * (l.z() - originZ));
            if (away < 64) dynamic.add(new Dynamic(l.x(), l.y(), l.z(), l.level(), l.colour(), away - 1000));
        }
        dynamic.sort(Comparator.comparingDouble(Dynamic::near));
        boxes.sort(Comparator.comparingDouble(b -> b[6]));
        while (dynamic.size() > MOST_LIGHTS) dynamic.remove(dynamic.size() - 1);
        while (boxes.size() > MOST_BOXES) boxes.remove(boxes.size() - 1);
    }

    /** the game is about to draw chunk lists, the camera's matrix on the stack */
    public static void beginTerrain(double tickDelta) {
        Minecraft mc = Beta.minecraft();
        if (volume == null || mc.world != volumeWorld || !on()) return;
        RenderConfig.Data cfg = RenderConfig.settings;
        terrain.use();
        bound = true;

        FLOATS.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, FLOATS);
        float[] view = new float[16];
        FLOATS.get(view);
        float[] inverse = invert(view);
        Post.camera(view);
        terrain.matrix("pr_viewInverse", inverse);
        terrain.set("pr_eye", inverse[12], inverse[13], inverse[14]);
        terrain.set("pr_origin", (float) wrap(originX), (float) originY, (float) wrap(originZ));

        terrain.set("u_atlas", 0);
        terrain.set("pr_occupancy", 1);
        terrain.set("pr_levels", 2);
        terrain.set("pr_colour", 3);
        int[] textures = {volume.occupancy, volume.levels, volume.colour};
        for (int i = 0; i < 3; i++) {
            GL13.glActiveTexture(GL13.GL_TEXTURE1 + i);
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, textures[i]);
        }
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        boolean fogged = GL11.glIsEnabled(GL11.GL_FOG);
        float start = fogged ? GL11.glGetFloat(GL11.GL_FOG_START) : 1e6f;
        float end = fogged ? GL11.glGetFloat(GL11.GL_FOG_END) : 2e6f;
        float density = GL11.glGetFloat(GL11.GL_FOG_DENSITY);
        boolean exponential = fogged && GL11.glGetInteger(GL11.GL_FOG_MODE) != GL11.GL_LINEAR;
        terrain.set("pr_fog", start, end, density, exponential ? 1 : 0);
        FLOATS.clear();
        GL11.glGetFloat(GL11.GL_FOG_COLOR, FLOATS);
        terrain.set("pr_fogColour", FLOATS.get(0), FLOATS.get(1), FLOATS.get(2));
        Vec3d above = mc.world.getSkyColor(mc.camera, (float) tickDelta);
        terrain.set("pr_skyColour", (float) above.x, (float) above.y, (float) above.z);

        for (int i = 0; i < 16; i++) terrain.set("pr_table[" + i + "]", mc.world.dimension.lightLevelToLuminance[i]);
        terrain.set("pr_darkness", (float) mc.world.ambientDarkness);
        terrain.set("pr_night", (float) night(mc.world));
        terrain.set("pr_skyTint", sky.tintR, sky.tintG, sky.tintB);
        terrain.set("pr_sunDir", sky.x, sky.y, sky.z);
        terrain.set("pr_sunStrength", cfg.shadows ? sky.strength : 0);
        terrain.set("pr_shadow", cfg.shadowStrength, (float) Math.max(1, Math.min(6, cfg.shadowRays)), cfg.shadowSoftness,
                (float) cfg.shadowDistance);
        terrain.set("pr_pixels", (float) cfg.lightPixels, (float) cfg.shadowPixels, 0, 0);
        terrain.set("pr_flags", cfg.colouredLight ? 1 : 0, cfg.water ? cfg.waterStrength : 0, cfg.netherPortal ? 1 : 0, seconds);

        LIGHTS.clear();
        LIGHT_COLOURS.clear();
        for (Dynamic d : dynamic) {
            LIGHTS.put((float) (d.x - originX)).put((float) (d.y - originY)).put((float) (d.z - originZ)).put(d.level);
            LIGHT_COLOURS.put((d.colour >> 16 & 255) / 255f).put((d.colour >> 8 & 255) / 255f).put((d.colour & 255) / 255f).put(1);
        }
        terrain.set("pr_dynCount", dynamic.size());
        if (!dynamic.isEmpty()) {
            LIGHTS.flip();
            LIGHT_COLOURS.flip();
            terrain.vec4s("pr_dynPos", LIGHTS);
            terrain.vec4s("pr_dynColour", LIGHT_COLOURS);
        }
        terrain.set("pr_boxCount", boxes.size());
        for (int i = 0; i < boxes.size(); i++) {
            double[] b = boxes.get(i);
            terrain.set("pr_boxMin[" + i + "]", (float) (b[0] - originX), (float) (b[1] - originY), (float) (b[2] - originZ), 0);
            terrain.set("pr_boxMax[" + i + "]", (float) (b[3] - originX), (float) (b[4] - originY), (float) (b[5] - originZ), 0);
        }
    }

    public static void endTerrain() {
        if (!bound) return;
        bound = false;
        Gl.none();
    }

    private static double wrap(double v) {
        return v - Math.floor(v / LightVolume.SIZE) * LightVolume.SIZE;
    }

    /** the inverse of a view matrix: any rotation and translation */
    private static float[] invert(float[] m) {
        float[] r = new float[16];
        // the rotation part is orthogonal, apart from whatever scale bobbing and the portal warp put in it
        float a = m[0], b = m[4], c = m[8], d = m[1], e = m[5], f = m[9], g = m[2], h = m[6], i = m[10];
        float det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g);
        if (Math.abs(det) < 1e-9f) det = 1;
        r[0] = (e * i - f * h) / det;
        r[4] = (c * h - b * i) / det;
        r[8] = (b * f - c * e) / det;
        r[1] = (f * g - d * i) / det;
        r[5] = (a * i - c * g) / det;
        r[9] = (c * d - a * f) / det;
        r[2] = (d * h - e * g) / det;
        r[6] = (b * g - a * h) / det;
        r[10] = (a * e - b * d) / det;
        r[12] = -(r[0] * m[12] + r[4] * m[13] + r[8] * m[14]);
        r[13] = -(r[1] * m[12] + r[5] * m[13] + r[9] * m[14]);
        r[14] = -(r[2] * m[12] + r[6] * m[13] + r[10] * m[14]);
        r[15] = 1;
        return r;
    }

    /** the sky light lost to the night as it is to be seen, which the scene editor may hold apart from the world's */
    private static int night(World world) {
        return Scene.settings.holdTime ? world.getAmbientDarkness(1) : world.ambientDarkness;
    }

    /** what the game's white light at a place should be multiplied by, for things the shaders do not draw */
    public static float[] tint(double x, double y, double z) {
        float[] out = {1, 1, 1};
        Minecraft mc = Beta.minecraft();
        if (volume == null || mc.world != volumeWorld || !on()) return out;
        RenderConfig.Data cfg = RenderConfig.settings;
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        if (by < 0 || by >= LightVolume.HEIGHT) return out;
        int skyLevel = mc.world.getBrightness(LightType.SKY, bx, by, bz);
        int blockLevel = mc.world.getBrightness(LightType.BLOCK, bx, by, bz);
        float[] table = mc.world.dimension.lightLevelToLuminance;
        int open = Math.max(skyLevel - mc.world.ambientDarkness, 0);
        float vanilla = Math.max(table[Math.max(open, blockLevel)], 0.04f);
        open = Math.max(skyLevel - night(mc.world), 0);
        float[] block = {table[blockLevel], table[blockLevel], table[blockLevel]};
        int colour = cfg.colouredLight ? volume.colourAt(bx, by, bz) : 0;
        if (colour != 0) {
            int level = Math.min(15, ((colour >>> 24) + 8) / 17);
            float share = Math.min(1, level / Math.max(1f, blockLevel));
            for (int i = 0; i < 3; i++) {
                float hue = (colour >> 16 - i * 8 & 255) / Math.max(1f, colour >>> 24);
                block[i] = Math.max(block[i] * (1 + (hue - 1) * share), table[level] * hue);
            }
        }
        for (Dynamic d : dynamic) {
            double away = Math.sqrt((d.x - x) * (d.x - x) + (d.y - y) * (d.y - y) + (d.z - z) * (d.z - z));
            int level = (int) Math.max(0, Math.min(15, d.level - away));
            for (int i = 0; i < 3; i++) block[i] = Math.max(block[i], table[level] * (d.colour >> 16 - i * 8 & 255) / 255f);
        }
        float shade = 1;
        if (cfg.shadows && sky.strength > 0 && skyLevel > 0 && volume.blocked(x, y, z, sky.x, sky.y, sky.z, cfg.shadowDistance)) {
            shade = 1 - cfg.shadowStrength * sky.strength * Math.min(1, skyLevel / 13f);
        }
        float[] skyColour = {sky.tintR, sky.tintG, sky.tintB};
        for (int i = 0; i < 3; i++) out[i] = Math.max(table[open] * skyColour[i] * shade, block[i]) / vanilla;
        return out;
    }

    /** the tint as the game's two entity lights and its ambient, so that everything lit by them takes it */
    public static void lights(float[] tint) {
        FloatBuffer b = FLOATS;
        b.clear();
        b.put(0.4f * tint[0]).put(0.4f * tint[1]).put(0.4f * tint[2]).put(1).flip();
        GL11.glLightModel(GL11.GL_LIGHT_MODEL_AMBIENT, b);
        b.clear();
        b.put(0.6f * tint[0]).put(0.6f * tint[1]).put(0.6f * tint[2]).put(1).flip();
        GL11.glLight(GL11.GL_LIGHT0, GL11.GL_DIFFUSE, b);
        b.position(0);
        GL11.glLight(GL11.GL_LIGHT1, GL11.GL_DIFFUSE, b);
    }
}
