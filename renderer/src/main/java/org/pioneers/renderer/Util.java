package org.pioneers.renderer;

/** Small helpers so the shared code also compiles for Java 17 (Minecraft 1.20.1). */
public final class Util {
    private Util() {
    }

    /**
     * View space to world space, built from the camera's look, up and left vectors rather than its rotation
     * quaternion, whose convention differs between Minecraft versions. View space is x right, y up, z backwards.
     */
    public static org.joml.Matrix3f viewToWorld(net.minecraft.client.Camera camera) {
        org.joml.Vector3f right = new org.joml.Vector3f(camera.getLeftVector()).negate();
        org.joml.Vector3f up = new org.joml.Vector3f(camera.getUpVector());
        org.joml.Vector3f back = new org.joml.Vector3f(camera.getLookVector()).negate();
        return new org.joml.Matrix3f(right, up, back);
    }

    public static int clamp(long value, int min, int max) {
        return (int) Math.min(max, Math.max(value, min));
    }

    public static double clamp(double value, double min, double max) {
        return Math.min(max, Math.max(value, min));
    }

    public static float clamp(float value, float min, float max) {
        return Math.min(max, Math.max(value, min));
    }
}
