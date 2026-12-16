package org.pioneers.renderer.far;

import com.mojang.blaze3d.opengl.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL44;
import org.lwjgl.opengl.GL45;
import org.lwjgl.system.MemoryStack;
import org.pioneers.renderer.GlSnapshot;

/**
 * Turns the height map into the shadow map on the graphics card. It only runs when the light has moved or the land has
 * changed, and then a quarter of one step per frame, so no frame pays more than about a million texels for it.
 */
final class ShadowSweep {
    private static final int STEPS = 11, SLICES = 4;

    private final int program, vao, framebuffer;
    private final int[] textures = new int[3];
    /** Which texture the terrain shaders read. */
    private int front, source, target;
    private int step = -1, slice;
    private boolean ready;
    private float dirX = 1, dirZ, rise = 1;
    private int originX, originZ;
    private long startedAt;

    ShadowSweep() {
        program = Far.program("post/fullscreen.vsh", "post/far_sweep.fsh");
        vao = GL30.glGenVertexArrays();
        framebuffer = GL45.glCreateFramebuffers();
        for (int i = 0; i < textures.length; i++) {
            textures[i] = GL45.glCreateTextures(GL11.GL_TEXTURE_2D);
            GL45.glTextureStorage2D(textures[i], 1, GL30.GL_R16F, FarMap.SIZE, FarMap.SIZE);
            GL45.glTextureParameteri(textures[i], GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL45.glTextureParameteri(textures[i], GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL45.glTextureParameteri(textures[i], GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL45.glTextureParameteri(textures[i], GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                GL44.glClearTexImage(textures[i], 0, GL11.GL_RED, GL11.GL_FLOAT, stack.floats(-10000f));
            }
        }
    }

    int texture() {
        return textures[front];
    }

    boolean ready() {
        return ready;
    }

    /** light: the unit vector towards the main light. */
    void frame(FarMap map, float[] light) {
        float flat = (float) Math.sqrt(light[0] * light[0] + light[2] * light[2]);
        float x = flat < 1.0e-4f ? 1 : light[0] / flat, z = flat < 1.0e-4f ? 0 : light[2] / flat;
        // a very low light would stretch shadows for miles and flicker; hold it a few degrees up
        float up = Math.max(0.06f, light[1]) / Math.max(1.0e-3f, flat);
        if (step < 0) {
            boolean turned = Math.abs(Math.atan(up) - Math.atan(rise)) > Math.toRadians(0.5) || x * dirX + z * dirZ < 0.9999f;
            boolean moved = map.originX != originX || map.originZ != originZ;
            boolean grown = map.changed && System.nanoTime() - startedAt > 2_000_000_000L;
            if (ready && !turned && !moved && !grown) return;
            dirX = x;
            dirZ = z;
            rise = up;
            originX = map.originX;
            originZ = map.originZ;
            startedAt = System.nanoTime();
            map.changed = false;
            step = 0;
            slice = 0;
            source = map.texture;
            target = (front + 1) % 3;
        }
        // the very first time there is nothing to show yet, so do it all at once
        run(ready ? 1 : STEPS * SLICES);
    }

    private void run(int slices) {
        try (GlSnapshot state = new GlSnapshot()) {
            GlStateManager._disableBlend();
            GlStateManager._disableDepthTest();
            GlStateManager._disableCull();
            GlStateManager._depthMask(false);
            GlStateManager._viewport(0, 0, FarMap.SIZE, FarMap.SIZE);
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glUseProgram(program);
            GL20.glUniform1i(GL20.glGetUniformLocation(program, "u_Source"), Far.UNIT + 2);
            GL30.glUniform2i(GL20.glGetUniformLocation(program, "u_Origin"),
                    Math.floorMod(originX, FarMap.SIZE), Math.floorMod(originZ, FarMap.SIZE));
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            for (int i = 0; i < slices && step >= 0; i++) {
                // one cell first, then doubling: after k more steps every cell up to 2^k away has been seen
                int far = step == 0 ? 1 : 1 << step - 1;
                GL30.glUniform2i(GL20.glGetUniformLocation(program, "u_Offset"), Math.round(far * dirX), Math.round(far * dirZ));
                GL20.glUniform1f(GL20.glGetUniformLocation(program, "u_Drop"), far * FarMap.CELL * rise);
                GL20.glUniform1i(GL20.glGetUniformLocation(program, "u_First"), step == 0 ? 1 : 0);
                GL45.glNamedFramebufferTexture(framebuffer, GL30.GL_COLOR_ATTACHMENT0, textures[target], 0);
                GL45.glBindTextureUnit(Far.UNIT + 2, source);
                GL11.glScissor(0, slice * FarMap.SIZE / SLICES, FarMap.SIZE, FarMap.SIZE / SLICES);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
                if (++slice < SLICES) continue;
                slice = 0;
                if (++step < STEPS) {
                    source = textures[target];
                    target = (target + 1) % 3 == front ? (target + 2) % 3 : (target + 1) % 3;
                    continue;
                }
                front = target;
                ready = true;
                step = -1;
            }
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL45.glBindTextureUnit(Far.UNIT + 2, 0);
        }
    }

    void close() {
        GL20.glDeleteProgram(program);
        GL30.glDeleteVertexArrays(vao);
        GL30.glDeleteFramebuffers(framebuffer);
        for (int texture : textures) GL11.glDeleteTextures(texture);
    }
}
