package org.pioneers.renderer.far;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GL45;
import org.pioneers.renderer.GlSnapshot;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.Util;
import org.pioneers.renderer.post.PostProcessor;

/**
 * The glow of crying obsidian seen from far away. Where it is gets remembered as chunks are seen (and saved for each
 * world), and each patch is drawn as one small soft disc, so hundreds of them cost next to nothing.
 */
public final class FarGlow {
    /** A patch of crying obsidian: its middle, and roughly how many blocks of it can be seen. */
    record Patch(float x, float y, float z, int blocks) {
    }

    private static final int MOST = 192, NEAR = 24, FULL = 56;
    private static final double REACH = 4096;

    /** By 16-block section, so what a loaded chunk says replaces what was there before. */
    private static final Long2ObjectOpenHashMap<Patch> patches = new Long2ObjectOpenHashMap<>();
    private static Path file;
    private static boolean unsaved;
    private static long savedAt;

    private static int program, vao, framebuffer, colour;
    private static final float[] places = new float[MOST * 4];
    private static final float[] strengths = new float[MOST];
    private static final Map<Long, Float> shown = new HashMap<>();
    private static List<Map.Entry<Long, Patch>> near = List.of();
    private static int tick;

    private FarGlow() {
    }

    static void put(long section, Patch patch) {
        if (patch == null) {
            if (patches.remove(section) != null) unsaved = true;
        } else if (!patch.equals(patches.put(section, patch))) {
            unsaved = true;
        }
    }

    /** From Voxy: only where nothing better is known. */
    static void remember(Patch patch) {
        long section = SectionPos.asLong(SectionPos.posToSectionCoord(patch.x()), SectionPos.posToSectionCoord(patch.y()),
                SectionPos.posToSectionCoord(patch.z()));
        if (patches.containsKey(section)) return;
        // Voxy's patches are coarse: one close to another already known is the same obsidian
        for (Patch known : patches.values()) {
            float dx = known.x() - patch.x(), dy = known.y() - patch.y(), dz = known.z() - patch.z();
            if (dx * dx + dy * dy + dz * dz < 32 * 32) return;
        }
        patches.put(section, patch);
        unsaved = true;
    }

    static void open(Path path) {
        close();
        file = path;
        if (file == null || !Files.isRegularFile(file)) return;
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] parts = line.split(" ");
                if (parts.length != 5) continue;
                patches.put(Long.parseLong(parts[0]), new Patch(Float.parseFloat(parts[1]), Float.parseFloat(parts[2]),
                        Float.parseFloat(parts[3]), Integer.parseInt(parts[4])));
            }
        } catch (IOException | NumberFormatException e) {
            PioneersRenderer.LOGGER.warn("Could not read {}", file, e);
        }
    }

    static void close() {
        save();
        patches.clear();
        shown.clear();
        near = List.of();
        file = null;
    }

    static void saveNowAndThen() {
        if (unsaved && System.nanoTime() - savedAt > 30_000_000_000L) save();
    }

    private static void save() {
        savedAt = System.nanoTime();
        if (!unsaved || file == null) return;
        unsaved = false;
        List<String> lines = new ArrayList<>(patches.size());
        patches.forEach((section, p) -> lines.add(section + " " + p.x() + " " + p.y() + " " + p.z() + " " + p.blocks()));
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            PioneersRenderer.LOGGER.warn("Could not save {}", file, e);
        }
    }

    /** Over the finished terrain, before the hand is drawn and while the depth buffer still holds the world. */
    public static void render(Minecraft mc, Camera camera) {
        if (!Far.glowOn() || patches.isEmpty() || mc.level == null || mc.gameRenderer.isPanoramicMode()) return;
        Vec3 eye = camera.position();
        // which patches are nearest is worked out a few times a second
        if (tick++ % 16 == 0) {
            List<Map.Entry<Long, Patch>> all = new ArrayList<>();
            for (var entry : patches.entrySet()) {
                double d = distance(entry.getValue(), eye);
                // a copy: the map's own entries stop being valid when it changes
                if (d > NEAR && d < REACH) all.add(Map.entry(entry.getKey(), entry.getValue()));
            }
            all.sort(Comparator.comparingDouble(e -> distance(e.getValue(), eye)));
            near = all.size() > MOST ? new ArrayList<>(all.subList(0, MOST)) : all;
        }
        int count = 0;
        float day = Far.daylight();
        for (var entry : near) {
            Patch p = entry.getValue();
            double d = distance(p, eye);
            float target = Far.hidden(eye, p.x(), p.y(), p.z()) ? 0 : 1;
            float fade = shown.merge(entry.getKey(), target, (was, is) -> was + (is - was) * 0.08f);
            float strength = fade * (float) (Util.clamp((d - NEAR) / (FULL - NEAR), 0.0, 1.0)
                    * Util.clamp((REACH - d) / 512, 0.0, 1.0)) * (1.0f - 0.45f * day);
            if (strength <= 0.003f) continue;
            places[count * 4] = (float) (p.x() - eye.x);
            places[count * 4 + 1] = (float) (p.y() - eye.y);
            places[count * 4 + 2] = (float) (p.z() - eye.z);
            places[count * 4 + 3] = 2.5f + (float) Math.min(6, Math.sqrt(p.blocks()));
            strengths[count] = strength;
            count++;
        }
        if (count == 0) return;
        try {
            draw(mc, camera, count);
        } catch (RuntimeException e) {
            PioneersRenderer.LOGGER.error("The far glow failed and is turned off for this session", e);
            Far.glowFailed();
        }
    }

    private static double distance(Patch p, Vec3 eye) {
        return Math.sqrt(eye.distanceToSqr(p.x(), p.y(), p.z()));
    }

    private static void draw(Minecraft mc, Camera camera, int count) {
        RenderTarget target = mc.getMainRenderTarget();
        try (GlSnapshot state = new GlSnapshot()) {
            if (program == 0) {
                program = Far.program("post/far_glow.vsh", "post/far_glow.fsh");
                vao = GL30.glGenVertexArrays();
                framebuffer = GL45.glCreateFramebuffers();
            }
            // colour only, so the depth buffer can be read while drawing
            int id = PostProcessor.id(target.getColorTexture());
            if (id != colour) {
                colour = id;
                GL45.glNamedFramebufferTexture(framebuffer, GL30.GL_COLOR_ATTACHMENT0, id, 0);
            }
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GlStateManager._viewport(0, 0, target.width, target.height);
            GlStateManager._disableDepthTest();
            GlStateManager._disableCull();
            GlStateManager._depthMask(false);
            GlStateManager._enableBlend();
            GL14.glBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glUseProgram(program);
            Matrix4f projection = PostProcessor.projection();
            Matrix3f view = Util.viewToWorld(camera).transpose(new Matrix3f());
            float[] sixteen = new float[16], nine = new float[9];
            GL20.glUniformMatrix4fv(GL20.glGetUniformLocation(program, "u_Projection"), false, projection.get(sixteen));
            GL20.glUniformMatrix3fv(GL20.glGetUniformLocation(program, "u_View"), false, view.get(nine));
            GL20.glUniformMatrix4fv(GL20.glGetUniformLocation(program, "u_InvProjection"), false,
                    new Matrix4f(projection).invert().get(sixteen));
            GL20.glUniform4fv(GL20.glGetUniformLocation(program, "u_Glows"), places);
            GL20.glUniform4fv(GL20.glGetUniformLocation(program, "u_Fade"), strengths);
            GL20.glUniform2f(GL20.glGetUniformLocation(program, "u_Size"), target.width, target.height);
            GL20.glUniform1i(GL20.glGetUniformLocation(program, "u_Depth"), Far.UNIT + 2);
            GL20.glUniform1f(GL20.glGetUniformLocation(program, "u_Day"), Far.daylight());
            GL33.glBindSampler(Far.UNIT + 2, 0);
            GL45.glBindTextureUnit(Far.UNIT + 2, PostProcessor.id(target.getDepthTexture()));
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, count * 6);
            GL45.glBindTextureUnit(Far.UNIT + 2, 0);
        }
        PostProcessor.bindMain();
    }
}
