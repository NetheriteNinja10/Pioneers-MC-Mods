package org.pioneers.renderer.far;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.pioneers.renderer.PioneersRenderer;

/**
 * Voxy draws its distant terrain with shaders of its own. Two of them are changed as they are loaded so that terrain
 * gets our lighting; if a future Voxy words them differently they are left as they are.
 */
public final class VoxyShaders {
    private static final String VERTEX = "voxy:lod/gl46/quads3.vert", FRAGMENT = "voxy:lod/gl46/quads.frag";
    private static final String VERTEX_AT = "interData = quad.attributeData;", FRAGMENT_AT = "outColour = colour;";
    private static boolean vertexPatched;

    private VoxyShaders() {
    }

    public static String patch(String id, String source) {
        int main = source.indexOf("void main()");
        if (VERTEX.equals(id)) {
            vertexPatched = main >= 0 && source.contains(VERTEX_AT) && source.contains("cameraSubPos");
            if (!vertexPatched) {
                PioneersRenderer.LOGGER.warn("Voxy's vertex shader is not as expected; its terrain keeps its own lighting");
                return source;
            }
            String outs = "layout(location = 3) out vec3 pr_position;\nlayout(location = 4) out flat uint pr_light;\n";
            String body = VERTEX_AT + "\n    {\n"
                    + "        vec2 pr_mask = vec2((cornerId>>1)&1u, cornerId&1u)*quad.lodScale;\n"
                    + "        pr_position = quad.basePoint + swizzelDataAxis(quad.axis, vec3(quad.quadSizeAddin*pr_mask, 0)) - cameraSubPos;\n"
                    + "        pr_light = extractLightId(quadData[uint(gl_VertexID)>>2]);\n"
                    + "    }\n";
            return (source.substring(0, main) + outs + source.substring(main)).replace(VERTEX_AT, body);
        }
        if (FRAGMENT.equals(id)) {
            // the two go together: the fragment shader reads what the vertex shader hands over
            if (!vertexPatched || main < 0 || !source.contains(FRAGMENT_AT)) return source;
            String added = "#ifndef PATCHED_SHADER\n" + read("include/eventide.glsl")
                    + "layout(binding = 34) uniform sampler2D pr_evData;\nlayout(binding = 35) uniform sampler2D pr_evCells;\n"
                    + read("include/eventide_surface.glsl") + read("voxy/lod.glsl") + "#endif\n";
            return (source.substring(0, main) + added + source.substring(main))
                    .replace(FRAGMENT_AT, "outColour = pr_lod(colour);");
        }
        return source;
    }

    private static String read(String name) {
        String path = "assets/pioneers_renderer/shaders/" + name;
        try (InputStream in = VoxyShaders.class.getClassLoader().getResourceAsStream(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("missing shader " + path, e);
        }
    }
}
