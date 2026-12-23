package org.pioneers.beta.client;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** The pictures the shared code makes, as plain GL textures under their names. */
public final class Textures {
    private static final Map<String, Integer> IDS = new HashMap<>();

    private Textures() {
    }

    public static String put(String name, int width, int height, int[] argb) {
        String key = "pioneers:" + name;
        int id = IDS.computeIfAbsent(key, k -> GL11.glGenTextures());
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        for (int i = 0; i < width * height; i++) {
            int c = argb[i];
            pixels.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24));
        }
        pixels.flip();
        // another texture upload may have left the unpack state changed
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        return key;
    }

    public static int id(String name) {
        return IDS.getOrDefault(name, 0);
    }

    public static void drop(String name) {
        Integer id = IDS.remove(name);
        if (id != null) GL11.glDeleteTextures(id);
    }
}
