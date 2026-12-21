package org.pioneers.renderer.compat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.pioneers.renderer.PioneersRenderer;

/**
 * Version specific: patches vanilla core vertex shaders (entities, particles, item frames, the hand) so the light map
 * lookup goes through our coloured light. Anything that does not look like a light map user is left alone.
 */
public final class CoreShaders {
    private static String library;

    private CoreShaders() {
    }

    public static String patch(String name, String source) {
        if (Boolean.getBoolean("pioneers.renderer.glcheck")) {
            PioneersRenderer.LOGGER.info("core shader {} position={} sampler2={}", name, source.contains("in vec3 Position;"),
                    source.contains("Sampler2"));
        }
        if (!PioneersRenderer.enabled() || !source.contains("in vec3 Position;")) return source;
        String normal = source.contains("in vec3 Normal;") ? "Normal" : "vec3(0.0, 1.0, 0.0)";
        // shaders that move their vertices (terrain, moving blocks) work out "pos" first
        String position = source.contains("vec3 pos = ") ? "pos" : "Position";
        String call = "pr_lightmap(Sampler2, UV2, " + position + ", " + normal + ")";
        String out = source
                .replace("texelFetch(Sampler2, UV2 / 16, 0)", call)
                .replace("minecraft_sample_lightmap(Sampler2, UV2)", call);
        if (out.equals(source)) return source;
        int main = out.indexOf("void main");
        if (main < 0) return source;
        PioneersRenderer.LOGGER.info("Patched core shader {}", name);
        return out.substring(0, main) + library() + "\n" + out.substring(main);
    }

    private static synchronized String library() {
        if (library == null) {
            String path = "assets/" + PioneersRenderer.ID + "/shaders/include/colour_light.glsl";
            try (InputStream in = CoreShaders.class.getClassLoader().getResourceAsStream(path)) {
                if (in == null) throw new IOException("missing " + path);
                library = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new RuntimeException("Could not read " + path, e);
            }
        }
        return library;
    }

    /** Fragment shaders of lit geometry, whose light is stepped to texture pixels. */
    private static final java.util.Set<String> STEPPED = java.util.Set.of("core/entity", "core/terrain", "core/block",
            "core/rendertype_item_entity_translucent_cull", "core/rendertype_entity_decal",
            "core/rendertype_translucent_moving_block");

    public static String patchFragment(String path, String source) {
        int main = source.indexOf("void main()");
        if (!PioneersRenderer.enabled() || !STEPPED.contains(path) || main < 0 || !source.contains("in vec2 texCoord0;")
                || !source.contains("uniform sampler2D Sampler0;")) return source;
        StringBuilder added = new StringBuilder(read("include/pixel_light.glsl"));
        // from here on every read of a light colour goes through the stepping
        for (String name : new String[] {"vertexColor", "lightMapColor", "vertexPerFaceColorBack", "vertexPerFaceColorFront"}) {
            if (source.contains("in vec4 " + name + ";")) {
                added.append("#define ").append(name).append(" pr_stepped(").append(name).append(")\n");
            }
        }
        return source.substring(0, main) + added + source.substring(main);
    }

    private static String read(String name) {
        String path = "assets/pioneers_renderer/shaders/" + name;
        try (java.io.InputStream in = CoreShaders.class.getClassLoader().getResourceAsStream(path)) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("missing shader " + path, e);
        }
    }
}
