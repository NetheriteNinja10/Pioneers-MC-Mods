package org.pioneers.renderer.color;

import java.nio.FloatBuffer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL45;

/**
 * The nearby entities that cast sun shadows, as boxes relative to the camera for the shader to test rays against.
 * Each entity has a bounding box and, inside it, the boxes of its model parts (see {@link EntityShapes}); the shader
 * only looks at the parts of entities a ray passes through. The data goes to a one row float texture.
 */
final class Casters {
    static final int MAX = 32;
    static final int WIDTH = 2048;
    /** Texel 0 holds the count, then two texels per entity (bounds), then two per part. */
    private static final int PART_BASE = 1 + 2 * MAX;
    private static final float[] DATA = new float[WIDTH * 4];
    private static final FloatBuffer BUFFER = BufferUtils.createFloatBuffer(WIDTH * 4);
    private static final Entity[] CHOSEN = new Entity[MAX];
    private static final double[] DISTANCES = new double[MAX];

    static int count;
    private static int used;
    static int texture;

    private Casters() {
    }

    /** The renderer is off: stop catching model shapes and forget the ones caught. */
    static void disable() {
        count = 0;
        EntityShapes.frame(false);
    }

    static void update(ClientLevel level, Camera camera, float partialTick, double maxDistance, boolean enabled) {
        EntityShapes.frame(enabled);
        count = 0;
        if (!enabled) return;
        Vec3 eye = camera.getPosition();
        boolean modelShapes = org.pioneers.renderer.RenderConfig.settings.entityModelShadows;
        double limit = maxDistance * maxDistance;
        // keep the nearest MAX when more are around
        for (Entity entity : level.entitiesForRendering()) {
            if (entity.isInvisible() || entity instanceof ItemEntity) continue;
            if (entity == camera.getEntity() && !camera.isDetached()) continue;
            AABB box = entity.getBoundingBox();
            if (box.getXsize() > 16 || box.getYsize() > 16 || box.getXsize() * box.getYsize() * box.getZsize() < 0.02) continue;
            Vec3 shift = entity.getPosition(partialTick).subtract(entity.position());
            double dx = box.getCenter().x + shift.x - eye.x, dy = box.getCenter().y + shift.y - eye.y,
                    dz = box.getCenter().z + shift.z - eye.z;
            double distance = dx * dx + dy * dy + dz * dz;
            if (distance > limit) continue;
            int slot = count;
            if (count < MAX) {
                count++;
            } else {
                slot = 0;
                for (int i = 1; i < MAX; i++) if (DISTANCES[i] > DISTANCES[slot]) slot = i;
                if (DISTANCES[slot] <= distance) continue;
            }
            DISTANCES[slot] = distance;
            CHOSEN[slot] = entity;
        }
        int next = PART_BASE;
        int written = 0;
        for (int i = 0; i < count; i++) {
            Entity entity = CHOSEN[i];
            CHOSEN[i] = null;
            Vec3 at = entity.getPosition(partialTick).subtract(eye);
            EntityShapes.Shape shape = modelShapes ? EntityShapes.get(entity.getId()) : null;
            int parts = shape != null ? shape.count : 1;
            if (next + parts * 2 > WIDTH) continue;
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, minZ = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
            int first = next;
            for (int part = 0; part < parts; part++) {
                float x0, y0, z0, x1, y1, z1;
                if (shape != null) {
                    float[] b = shape.boxes;
                    int k = part * 6;
                    x0 = (float) at.x + b[k];
                    y0 = (float) at.y + b[k + 1];
                    z0 = (float) at.z + b[k + 2];
                    x1 = (float) at.x + b[k + 3];
                    y1 = (float) at.y + b[k + 4];
                    z1 = (float) at.z + b[k + 5];
                } else {
                    AABB box = entity.getBoundingBox();
                    Vec3 shift = entity.getPosition(partialTick).subtract(entity.position());
                    x0 = (float) (box.minX + shift.x - eye.x);
                    y0 = (float) (box.minY + shift.y - eye.y);
                    z0 = (float) (box.minZ + shift.z - eye.z);
                    x1 = (float) (box.maxX + shift.x - eye.x);
                    y1 = (float) (box.maxY + shift.y - eye.y);
                    z1 = (float) (box.maxZ + shift.z - eye.z);
                }
                set(next++, x0, y0, z0, 0);
                set(next++, x1, y1, z1, 0);
                minX = Math.min(minX, x0);
                minY = Math.min(minY, y0);
                minZ = Math.min(minZ, z0);
                maxX = Math.max(maxX, x1);
                maxY = Math.max(maxY, y1);
                maxZ = Math.max(maxZ, z1);
            }
            set(1 + written * 2, minX, minY, minZ, first);
            set(2 + written * 2, maxX, maxY, maxZ, parts);
            written++;
        }
        count = written;
        set(0, written, 0, 0, 0);
        used = next;
    }

    private static void set(int texel, float x, float y, float z, float w) {
        int at = texel * 4;
        DATA[at] = x;
        DATA[at + 1] = y;
        DATA[at + 2] = z;
        DATA[at + 3] = w;
    }

    /** Sends this frame's boxes to the texture. */
    static void upload() {
        if (texture == 0) {
            texture = GL45.glCreateTextures(GL11.GL_TEXTURE_2D);
            GL45.glTextureStorage2D(texture, 1, GL30.GL_RGBA32F, WIDTH, 1);
            GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        int texels = count == 0 ? 1 : used;
        BUFFER.clear();
        BUFFER.put(DATA, 0, texels * 4).flip();
        // another mod may have left a pixel buffer or an unpack offset bound
        org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL45.glTextureSubImage2D(texture, 0, 0, 0, texels, 1, GL11.GL_RGBA, GL11.GL_FLOAT, BUFFER);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    static void close() {
        if (texture != 0) GL11.glDeleteTextures(texture);
        texture = 0;
        count = 0;
    }
}
