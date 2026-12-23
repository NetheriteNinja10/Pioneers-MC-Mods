package org.pioneers.beta.render;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.pioneers.beta.Beta;

/** A shader program and the few GL calls the renderer repeats. */
final class Gl {
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    final int id;
    private final Map<String, Integer> locations = new HashMap<>();

    private Gl(int id) {
        this.id = id;
    }

    /** null, with the reason logged, when the driver will not take it */
    static Gl program(String vertex, String fragment) {
        try {
            int v = shader(GL20.GL_VERTEX_SHADER, vertex);
            int f = shader(GL20.GL_FRAGMENT_SHADER, fragment);
            int program = GL20.glCreateProgram();
            GL20.glAttachShader(program, v);
            GL20.glAttachShader(program, f);
            GL20.glLinkProgram(program);
            GL20.glDeleteShader(v);
            GL20.glDeleteShader(f);
            if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                throw new IOException("link: " + GL20.glGetProgramInfoLog(program, 4096));
            }
            return new Gl(program);
        } catch (IOException | RuntimeException e) {
            Beta.LOGGER.error("shader {} + {} failed: {}", vertex, fragment, e.getMessage());
            return null;
        }
    }

    private static int shader(int type, String name) throws IOException {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source(name));
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            throw new IOException(name + ": " + GL20.glGetShaderInfoLog(shader, 4096));
        }
        return shader;
    }

    private static String source(String name) throws IOException {
        try (InputStream in = Gl.class.getResourceAsStream("/assets/pioneers_beta/shaders/" + name)) {
            if (in == null) throw new IOException("no shader " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    void use() {
        GL20.glUseProgram(id);
    }

    static void none() {
        GL20.glUseProgram(0);
    }

    private int at(String name) {
        return locations.computeIfAbsent(name, n -> GL20.glGetUniformLocation(id, n));
    }

    void set(String name, int value) {
        GL20.glUniform1i(at(name), value);
    }

    void set(String name, float x) {
        GL20.glUniform1f(at(name), x);
    }

    void set(String name, float x, float y) {
        GL20.glUniform2f(at(name), x, y);
    }

    void set(String name, float x, float y, float z) {
        GL20.glUniform3f(at(name), x, y, z);
    }

    void set(String name, float x, float y, float z, float w) {
        GL20.glUniform4f(at(name), x, y, z, w);
    }

    void vec4s(String name, FloatBuffer values) {
        GL20.glUniform4(at(name + "[0]"), values);
    }

    void matrix(String name, float[] m) {
        MATRIX.clear();
        MATRIX.put(m).flip();
        GL20.glUniformMatrix4(at(name), false, MATRIX);
    }

    /** a 3D texture that wraps horizontally */
    static int texture3d(int internal, int format, int width, int height, int depth, boolean smooth) {
        int texture = GL11.glGenTextures();
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + 7);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        int filter = smooth ? GL11.GL_LINEAR : GL11.GL_NEAREST;
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL11.GL_REPEAT);
        unpack();
        ByteBuffer nothing = BufferUtils.createByteBuffer(width * height * depth * (format == GL11.GL_RGBA ? 4 : format == org.lwjgl.opengl.GL30.GL_RG ? 2 : 1));
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, internal, width, height, depth, 0, format, GL11.GL_UNSIGNED_BYTE, nothing);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        return texture;
    }

    /** another upload, the game's included, may have left the unpack state changed */
    static void unpack() {
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_IMAGE_HEIGHT, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_IMAGES, 0);
    }
}
