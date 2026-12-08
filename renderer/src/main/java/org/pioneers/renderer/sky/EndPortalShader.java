package org.pioneers.renderer.sky;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL20;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;
import org.pioneers.renderer.Util;

/**
 * Replaces vanilla's end portal shader with a deeper one. The vertex format and vanilla's two matrices are kept; the
 * few values ours needs on top are set here after the game binds the program. Render thread only.
 */
public final class EndPortalShader {
    private static final String NAME = "rendertype_end_portal";
    /** program id to its uniform locations */
    private static final Map<Integer, int[]> UNIFORMS = new HashMap<>();

    private EndPortalShader() {
    }

    public static boolean wanted() {
        return PioneersRenderer.enabled() && RenderConfig.settings.endPortalEffect;
    }

    /** Our source for one of vanilla's shader files, or null to leave it as it is. */
    public static String source(String name, boolean fragment) {
        if (!wanted() || name == null || !name.endsWith(NAME)) return null;
        String path = "assets/" + PioneersRenderer.ID + "/shaders/core/end_portal." + (fragment ? "fsh" : "vsh");
        try (InputStream in = EndPortalShader.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) throw new IOException("missing " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            PioneersRenderer.LOGGER.error("Could not read {}; the vanilla end portal stays", path, e);
            return null;
        }
    }

    public static void apply(String name, int program) {
        // the gateway is drawn by the same two files under its own name
        if (name == null || !name.endsWith(NAME) && !name.endsWith("rendertype_end_gateway")) return;
        int[] at = UNIFORMS.computeIfAbsent(program, id -> new int[] {GL20.glGetUniformLocation(id, "u_ViewToWorld"),
                GL20.glGetUniformLocation(id, "u_Camera"), GL20.glGetUniformLocation(id, "u_Time")});
        if (at[0] < 0) return; // vanilla's own shader is loaded
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        float[] rotation = new float[9];
        Util.viewToWorld(camera).get(rotation);
        GL20.glUniformMatrix3fv(at[0], false, rotation);
        Vec3 where = camera.getPosition();
        GL20.glUniform3f(at[1], (float) Math.floorMod((long) Math.floor(where.x), 1024L) + (float) (where.x - Math.floor(where.x)),
                (float) where.y, (float) Math.floorMod((long) Math.floor(where.z), 1024L) + (float) (where.z - Math.floor(where.z)));
        GL20.glUniform1f(at[2], (float) EndSky.seconds());
    }

    /** Program ids are reused once a shader is closed. */
    public static void forget(int program) {
        UNIFORMS.remove(program);
    }
}
