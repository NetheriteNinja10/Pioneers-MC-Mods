package org.pioneers.renderer.eventide;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GL45;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;

/**
 * The Eventide dimension: whether the player is in it, what lights the place they are at, and the numbers its shaders
 * read. The galaxy is the same in every Eventide, so its stars and planets are known without their blocks being there.
 * Render thread only.
 */
public final class Eventide {
    /** Texture units of the numbers, the map from places to bodies (Voxy's shader names these two) and the finished sky. */
    public static final int UNIT = 34;
    /** Radius of the black hole's shadow a little outside the built horizon, so its bright rim shows around the blocks. */
    private static final double SHADOW = 224.5;
    private static final int WIDE = 64, HIGH = 11, CELLS = 160, CELL = 32;
    private static final float[] MAW_LIGHT = {1.00f, 0.62f, 0.34f};
    private static final long START = System.nanoTime();

    /** Holds the clock still at this many seconds when not negative (test scripts). */
    public static double frozen = -1;

    static Body[] bodies;
    private static ClientLevel level;
    private static boolean named, inside, on, failed;
    private static int asked;
    private static int data, cells;
    private static final FloatBuffer STAGING = BufferUtils.createFloatBuffer(WIDE * HIGH * 4);
    private static final float[] numbers = new float[WIDE * HIGH * 4];

    /** From the camera to the middle of the Maw. */
    static final float[] MAW = new float[3];
    /** Unit vector towards what lights this place the most, its colour, and the dim light from everywhere else. */
    public static final float[] KEY_DIRECTION = {0, 1, 0}, KEY = new float[3], DUSK = new float[3];
    /** Colour of the star system the camera is in, and how much it is in one. */
    static final float[] LOCAL = new float[4];

    private Eventide() {
    }

    /** In Eventide with its look switched on, this frame. */
    public static boolean on() {
        return on;
    }

    static double seconds() {
        return frozen >= 0 ? frozen : (System.nanoTime() - START) / 1.0e9 % 14400.0;
    }

    /** The plugin's dimension by its name, the single player world by its biome. */
    private static boolean here(ClientLevel current, Vec3 camera) {
        if (current != level) {
            level = current;
            named = current.dimension().identifier().getNamespace().equals("eventide");
            inside = named;
            asked = 0;
        }
        if (!named && asked++ % 40 == 0) {
            inside = current.getBiome(BlockPos.containing(camera)).unwrapKey()
                    .map(key -> key.identifier().getNamespace().equals("eventide")).orElse(false);
        }
        return inside;
    }

    /** Once a frame, before anything of the world is lit or drawn. */
    public static void frame(ClientLevel current, Vec3 camera) {
        on = false;
        if (failed) return;
        try {
            if (current == null) {
                level = null;
            } else if (PioneersRenderer.enabled() && RenderConfig.settings.eventide && here(current, camera)) {
                if (bodies == null) bodies = Body.all();
                on = true;
                light(camera);
            }
            if (!on) EventideSky.release();
            if (on || data == 0 || numbers[0] != 0) publish(camera);
            bind();
        } catch (RuntimeException e) {
            on = false;
            failed = true;
            PioneersRenderer.LOGGER.error("Eventide's look failed and is turned off for this session", e);
        }
    }

    /** What lights the place the camera is at: every star and the Maw's disc, by how large they are in the sky. */
    private static void light(Vec3 camera) {
        MAW[0] = (float) -camera.x;
        MAW[1] = (float) -camera.y;
        MAW[2] = (float) -camera.z;
        double away = Math.max(camera.length(), 1);
        double weight = Math.pow(430 / Math.max(away, 260), 2), all = 0;
        double[] to = {0, 0, 0}, colour = {0, 0, 0};
        double part = weight * weight;
        all += part;
        for (int i = 0; i < 3; i++) {
            to[i] = MAW[i] / away * part;
            colour[i] = MAW_LIGHT[i] * part;
        }
        java.util.Arrays.fill(LOCAL, 0);
        double tinted = 0;
        for (Body body : bodies) {
            if (!body.shines()) continue;
            double dx = body.x - camera.x, dy = body.y - camera.y, dz = body.z - camera.z;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double size = body.radius * (body.type == Body.NEUTRON ? 5.0 : 2.4) / Math.max(distance, body.radius);
            part = size * size * size * size;
            all += part;
            weight += size * size;
            to[0] += dx / distance * part;
            to[1] += dy / distance * part;
            to[2] += dz / distance * part;
            double near = Math.exp(-Math.pow(distance / (240 + 4.2 * body.radius), 2));
            tinted += near;
            for (int i = 0; i < 3; i++) {
                colour[i] += (body.colours[i] + body.colours[3 + i]) * 0.5 * part;
                LOCAL[i] += (float) (body.colours[3 + i] * near);
            }
        }
        double length = Math.sqrt(to[0] * to[0] + to[1] * to[1] + to[2] * to[2]);
        // far from everything there is only a faint light, and between two suns they share the work
        float strength = (float) (Math.min(1, 0.35 + Math.sqrt(weight) * 1.1));
        for (int i = 0; i < 3; i++) {
            if (length > 1e-9) KEY_DIRECTION[i] = (float) (to[i] / length);
            KEY[i] = (float) (colour[i] / all) * 0.98f * strength;
            if (tinted > 0) LOCAL[i] /= (float) tinted;
        }
        LOCAL[3] = (float) Math.min(1, tinted);
        float[] cold = {0.50f, 0.47f, 0.70f};
        for (int i = 0; i < 3; i++) DUSK[i] = cold[i] * (1 - 0.35f * LOCAL[3]) + LOCAL[i] * 0.55f * 0.35f * LOCAL[3];
    }

    private static void put(int x, int y, double a, double b, double c, double d) {
        int at = (y * WIDE + x) * 4;
        numbers[at] = (float) a;
        numbers[at + 1] = (float) b;
        numbers[at + 2] = (float) c;
        numbers[at + 3] = (float) d;
    }

    /** All zeros when switched off, which the shaders read as nothing to do. */
    private static void publish(Vec3 camera) {
        java.util.Arrays.fill(numbers, 0);
        if (on) {
            put(0, 0, 1, seconds(), Math.min(1.5f, RenderConfig.settings.eventideGlow), bodies.length);
            put(1, 0, MAW[0], MAW[1], MAW[2], lens(camera.length()));
            put(2, 0, KEY_DIRECTION[0], KEY_DIRECTION[1], KEY_DIRECTION[2], 0);
            put(3, 0, KEY[0], KEY[1], KEY[2], 0);
            put(4, 0, DUSK[0], DUSK[1], DUSK[2], 0);
            for (int i = 0; i < bodies.length; i++) {
                Body b = bodies[i];
                put(i, 1, b.x - camera.x, b.y - camera.y, b.z - camera.z, b.radius);
                put(i, 2, b.colours[0], b.colours[1], b.colours[2], b.type);
                put(i, 3, b.colours[3], b.colours[4], b.colours[5], b.style);
                put(i, 4, b.colours[6], b.colours[7], b.colours[8], 0);
                float[] shade = {0, 0, 0};
                if (b.light >= 0) {
                    Body star = bodies[b.light];
                    put(i, 5, star.x - camera.x, star.y - camera.y, star.z - camera.z, b.light);
                    for (int k = 0; k < 3; k++) shade[k] = (star.colours[k] + star.colours[3 + k]) * 0.5f * 0.98f;
                }
                put(i, 6, shade[0], shade[1], shade[2], b.reach);
                put(i, 10, b.air[0], b.air[1], b.air[2], b.air[3]);
                put(i, 7, b.axis[0], b.axis[1], b.axis[2], b.ring[1] > 0 ? b.ring[0] : 0);
            }
        }
        if (data == 0) data = texture(GL30.GL_RGBA32F, WIDE, HIGH);
        unpack();
        STAGING.clear();
        STAGING.put(numbers).flip();
        GL45.glTextureSubImage2D(data, 0, 0, 0, WIDE, HIGH, GL11.GL_RGBA, GL11.GL_FLOAT, STAGING);
        if (cells == 0) cells = map();
    }

    /** The true horizon of a black hole whose shadow looks as wide as a ball of the built horizon's size from here. */
    static float lens(double distance) {
        double away = Math.max(distance, SHADOW * 1.02), wide = Math.min(1, SHADOW / away), radius = SHADOW / 2.598;
        for (int i = 0; i < 12; i++) {
            // of the paths the sky shader follows, the last one that gets away, as seen from here
            double sine = 2.598 * radius / (away * Math.sqrt(1 + 6.75 * Math.pow(radius / away, 3)));
            radius *= Math.pow(wide / sine, 0.7);
            radius = Math.max(70, Math.min(110, radius));
        }
        return (float) radius;
    }

    private static int texture(int format, int width, int height) {
        int id = GL45.glCreateTextures(GL11.GL_TEXTURE_2D);
        GL45.glTextureStorage2D(id, 1, format, width, height);
        GL45.glTextureParameteri(id, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL45.glTextureParameteri(id, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        return id;
    }

    /** The game and other mods leave a pixel buffer or an unpack offset behind, with which a driver reads out of bounds. */
    private static void unpack() {
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    /** Which body, if any, the blocks over a square of the galaxy's plane belong to: its number and one. */
    private static int map() {
        if (bodies == null) bodies = Body.all();
        ByteBuffer owners = BufferUtils.createByteBuffer(CELLS * CELLS);
        for (int j = 0; j < CELLS; j++) {
            for (int i = 0; i < CELLS; i++) {
                double x = (i - CELLS / 2 + 0.5) * CELL, z = (j - CELLS / 2 + 0.5) * CELL, best = 1;
                int owner = 0;
                for (int b = 0; b < bodies.length; b++) {
                    double share = Math.hypot(bodies[b].x - x, bodies[b].z - z) / (bodies[b].reach + CELL * 0.71);
                    if (share < best) {
                        best = share;
                        owner = b + 1;
                    }
                }
                owners.put((byte) owner);
            }
        }
        owners.flip();
        int id = texture(GL30.GL_R8, CELLS, CELLS);
        unpack();
        GL45.glTextureSubImage2D(id, 0, 0, 0, CELLS, CELLS, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, owners);
        return id;
    }

    /** They stay bound for good: reading an empty slot may give ones. */
    private static void bind() {
        GL33.glBindSampler(UNIT, 0);
        GL45.glBindTextureUnit(UNIT, data);
        GL33.glBindSampler(UNIT + 1, 0);
        GL45.glBindTextureUnit(UNIT + 1, cells);
    }

    /** Inside the Maw's horizon: no light gets in from anywhere. */
    static boolean swallowed() {
        return MAW[0] * MAW[0] + MAW[1] * MAW[1] + MAW[2] * MAW[2] < 218 * 218;
    }

    /** Fills in the lights that glow in the air: centre from the camera and radius, then colour and strength. */
    public static int glows(float[] places, float[] colours) {
        if (swallowed()) return 0;
        int most = places.length / 4, count = 1;
        put(places, 0, MAW[0], MAW[1], MAW[2], 470);
        put(colours, 0, 1.0f, 0.36f, 0.11f, 0.42f);
        double[] size = new double[most];
        size[0] = Double.MAX_VALUE;
        for (Body b : bodies) {
            if (!b.shines()) continue;
            float x = (float) (b.x + MAW[0]), y = (float) (b.y + MAW[1]), z = (float) (b.z + MAW[2]);
            double large = b.radius / Math.max(Math.sqrt(x * x + y * y + z * z), b.radius);
            if (large < 0.012) continue;
            int at = count;
            while (at > 1 && size[at - 1] < large) at--;
            if (at >= most) continue;
            for (int k = Math.min(count, most - 1); k > at; k--) {
                size[k] = size[k - 1];
                System.arraycopy(places, (k - 1) * 4, places, k * 4, 4);
                System.arraycopy(colours, (k - 1) * 4, colours, k * 4, 4);
            }
            size[at] = large;
            put(places, at, x, y, z, b.radius);
            put(colours, at, b.colours[3], b.colours[4], b.colours[5], b.type == Body.NEUTRON ? 1.1f : 0.8f);
            count = Math.min(count + 1, most);
        }
        return count;
    }

    private static void put(float[] to, int at, float a, float b, float c, float d) {
        to[at * 4] = a;
        to[at * 4 + 1] = b;
        to[at * 4 + 2] = c;
        to[at * 4 + 3] = d;
    }
}
