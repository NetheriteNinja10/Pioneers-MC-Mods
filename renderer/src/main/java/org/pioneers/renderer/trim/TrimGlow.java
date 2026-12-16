package org.pioneers.renderer.trim;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;
import org.pioneers.renderer.color.EntityShapes;

/**
 * What makes a glowing trim give off light: it is drawn a second time, unshaded and added onto the first, so its
 * colours come out brighter than any lit surface and the bloom picks them up. The game's own trim code does the
 * drawing, so whatever sprite, texture or colour it picks glows the same way.
 */
public final class TrimGlow {
    /** how much of the trim's colour is added at full glow strength */
    private static final float MOST = 0.6f;
    private static final int FULL_BRIGHT = 15728880;
    private static final Map<RenderType, RenderType> ADDED = new HashMap<>();
    private static boolean drawing;

    private TrimGlow() {
    }

    /** draw: the game's trim drawing for the same piece, into the buffers and with the light it is given */
    public static void over(PoseStack pose, MultiBufferSource buffers, Draw draw) {
        RenderConfig.Data config = RenderConfig.settings;
        if (drawing || !PioneersRenderer.enabled() || !config.trimGlow || config.trimGlowStrength <= 0) return;
        float by = MOST * Math.min(1f, config.trimGlowStrength);
        drawing = true;
        // the second drawing must not also count as part of the wearer's shadow
        EntityShapes.quiet(true);
        try {
            draw.draw(pose, type -> new Added(buffers.getBuffer(ADDED.computeIfAbsent(type, TrimGlow::additive)), by),
                    FULL_BRIGHT);
        } finally {
            EntityShapes.quiet(false);
            drawing = false;
        }
    }

    /** The same drawing, added onto what is there, as strongly as each pixel is opaque. */
    private static RenderType additive(RenderType base) {
        return new RenderType("pioneers_trim_glow", base.format(), base.mode(), base.bufferSize(), false, false, () -> {
            base.setupRenderState();
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.depthMask(false);
            // the same surfaces drawn another way (Sodium, for one) differ by a rounding: pull these in front
            RenderSystem.enablePolygonOffset();
            RenderSystem.polygonOffset(-1.0f, -10.0f);
        }, () -> {
            RenderSystem.polygonOffset(0.0f, 0.0f);
            RenderSystem.disablePolygonOffset();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            base.clearRenderState();
        }) {
        };
    }

    public interface Draw {
        void draw(PoseStack pose, MultiBufferSource buffers, int light);
    }

    /** dims every colour, and faces every surface up so the game's shading by direction leaves it alone */
    private record Added(VertexConsumer to, float by) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            to.setColor(Math.round(r * by), Math.round(g * by), Math.round(b * by), a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(0f, 1f, 0f);
            return this;
        }
    }
}
