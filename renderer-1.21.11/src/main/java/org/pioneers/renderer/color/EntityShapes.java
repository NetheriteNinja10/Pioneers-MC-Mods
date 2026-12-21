package org.pioneers.renderer.color;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What an entity's model looks like to the sun: while the game draws an entity, every model cuboid it emits is
 * caught with its pose and kept as one or a few boxes (a rotated cuboid is cut into slices so its box stays tight).
 * The boxes are kept relative to the entity, so the next frame's shadow follows the entity even though the terrain is
 * drawn before the entities. Entities that were not drawn recently fall back to their bounding box in {@link Casters}.
 */
public final class EntityShapes {
    /** Most boxes one entity keeps. */
    public static final int MAX_PARTS = 24;

    public static final class Shape {
        /** Per box: minimum corner then maximum corner, relative to the entity's drawn position. */
        public final float[] boxes = new float[MAX_PARTS * 6];
        public int count;
        long frame;
    }

    private static final Int2ObjectOpenHashMap<Shape> SHAPES = new Int2ObjectOpenHashMap<>();
    private static long frame;
    private static boolean capturing;
    /** True while the world is drawn; the same models also appear in menus, far from where their entity is. */
    private static boolean inLevel;

    private static Shape current;
    private static float originX, originY, originZ;
    private static final Vector3f TMP = new Vector3f();

    private EntityShapes() {
    }

    public static void level(boolean drawing) {
        inLevel = drawing;
        current = null;
    }

    /** Once per frame, before the level is drawn. Off means the hooks below do nothing. */
    static void frame(boolean enabled) {
        capturing = enabled;
        frame++;
        if (!enabled) {
            if (!SHAPES.isEmpty()) SHAPES.clear();
        } else if (frame % 600 == 0) {
            SHAPES.values().removeIf(shape -> frame - shape.frame > 600);
        }
    }

    /** The shape caught for an entity in the last few frames, or null. */
    static Shape get(int entityId) {
        Shape shape = SHAPES.get(entityId);
        return shape != null && shape.count > 0 && frame - shape.frame < 300 ? shape : null;
    }

    /** True while an entity is being drawn and its cuboids are wanted. */
    public static boolean catching() {
        return current != null;
    }

    /** The game starts drawing an entity at x, y, z relative to the camera. */
    public static void begin(int entityId, double x, double y, double z) {
        if (!capturing || !inLevel) return;
        Shape shape = SHAPES.computeIfAbsent(entityId, id -> new Shape());
        if (shape.frame != frame) {
            shape.frame = frame;
            shape.count = 0;
        }
        current = shape;
        originX = (float) x;
        originY = (float) y;
        originZ = (float) z;
    }

    public static void end() {
        current = null;
    }

    /** A model cuboid is about to be drawn. Sizes are in sixteenths of a block, the matrix puts it in place. */
    public static void cube(Matrix4f pose, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        Shape shape = current;
        if (shape == null) return;
        float dx = (maxX - minX) / 16f, dy = (maxY - minY) / 16f, dz = (maxZ - minZ) / 16f;
        if (dx * dy * dz < 0.0015f) return; // ears, noses and the like
        // how loosely an axis aligned box fits the turned cuboid decides how many slices it is cut into
        float[] whole = bounds(pose, minX, minY, minZ, maxX, maxY, maxZ);
        float inflate = volume(whole) / (dx * dy * dz);
        if (inflate < 1.7f) {
            add(shape, whole);
            return;
        }
        int axis = dx >= dy && dx >= dz ? 0 : dy >= dz ? 1 : 2;
        int slices = Math.min(4, (int) Math.ceil(inflate / 1.5f));
        float lo = axis == 0 ? minX : axis == 1 ? minY : minZ;
        float hi = axis == 0 ? maxX : axis == 1 ? maxY : maxZ;
        for (int i = 0; i < slices; i++) {
            float a = lo + (hi - lo) * i / slices, b = lo + (hi - lo) * (i + 1) / slices;
            float[] part = axis == 0 ? bounds(pose, a, minY, minZ, b, maxY, maxZ)
                    : axis == 1 ? bounds(pose, minX, a, minZ, maxX, b, maxZ)
                    : bounds(pose, minX, minY, a, maxX, maxY, b);
            add(shape, part);
        }
    }

    private static final float[] BOUNDS = new float[6];

    private static float[] bounds(Matrix4f pose, float x0, float y0, float z0, float x1, float y1, float z1) {
        // one array for every cuboid of every entity: add() copies what it keeps
        float[] box = BOUNDS;
        box[0] = box[1] = box[2] = Float.MAX_VALUE;
        box[3] = box[4] = box[5] = -Float.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            pose.transformPosition((i & 1) == 0 ? x0 / 16f : x1 / 16f, (i & 2) == 0 ? y0 / 16f : y1 / 16f,
                    (i & 4) == 0 ? z0 / 16f : z1 / 16f, TMP);
            box[0] = Math.min(box[0], TMP.x - originX);
            box[1] = Math.min(box[1], TMP.y - originY);
            box[2] = Math.min(box[2], TMP.z - originZ);
            box[3] = Math.max(box[3], TMP.x - originX);
            box[4] = Math.max(box[4], TMP.y - originY);
            box[5] = Math.max(box[5], TMP.z - originZ);
        }
        return box;
    }

    private static float volume(float[] b) {
        return Math.max(0, b[3] - b[0]) * Math.max(0, b[4] - b[1]) * Math.max(0, b[5] - b[2]);
    }

    private static float overlap(float[] a, int at, float[] b) {
        float x = Math.min(a[at + 3], b[3]) - Math.max(a[at], b[0]);
        float y = Math.min(a[at + 4], b[4]) - Math.max(a[at + 1], b[1]);
        float z = Math.min(a[at + 5], b[5]) - Math.max(a[at + 2], b[2]);
        return x > 0 && y > 0 && z > 0 ? x * y * z : 0;
    }

    /** Adds a box unless the entity already has one that covers most of it (armor over the body, a sleeve over an arm). */
    private static void add(Shape shape, float[] box) {
        float volume = volume(box);
        if (volume <= 0) return;
        for (int i = 0; i < shape.count; i++) {
            int at = i * 6;
            float existing = (shape.boxes[at + 3] - shape.boxes[at]) * (shape.boxes[at + 4] - shape.boxes[at + 1])
                    * (shape.boxes[at + 5] - shape.boxes[at + 2]);
            float shared = overlap(shape.boxes, at, box);
            if (shared > 0.7f * volume) {
                // the new box is mostly inside this one: keep the bigger of the two
                if (volume > existing) System.arraycopy(box, 0, shape.boxes, at, 6);
                return;
            }
            if (shared > 0.7f * existing) {
                System.arraycopy(box, 0, shape.boxes, at, 6);
                return;
            }
        }
        if (shape.count < MAX_PARTS) {
            System.arraycopy(box, 0, shape.boxes, shape.count * 6, 6);
            shape.count++;
        }
    }
}
