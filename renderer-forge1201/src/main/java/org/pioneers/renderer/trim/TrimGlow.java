package org.pioneers.renderer.trim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;
import org.pioneers.renderer.color.EntityShapes;

/**
 * What makes a glowing trim give off light: it is drawn a second time, unshaded and at full brightness. (1.20.1's
 * shader forces its own blending, so the copy is laid over rather than added as in the newer versions.)
 */
public final class TrimGlow {
    /** how strongly the copy is laid over at full glow strength */
    private static final float MOST = 0.85f;
    private static RenderType glow;
    private static boolean drawing;

    private TrimGlow() {
    }

    /** draw: the game's trim drawing for the same piece, into the pose and buffers it is given */
    public static void over(PoseStack pose, MultiBufferSource buffers, Draw draw) {
        RenderConfig.Data config = RenderConfig.settings;
        if (drawing || PioneersRenderer.DISABLED || !config.trimGlow || config.trimGlowStrength <= 0) return;
        if (glow == null) glow = RenderType.entityTranslucentEmissive(Sheets.ARMOR_TRIMS_SHEET, false);
        float by = MOST * Math.min(1f, config.trimGlowStrength);
        drawing = true;
        // the second drawing must not also count as part of the wearer's shadow
        EntityShapes.quiet(true);
        try {
            pose.pushPose();
            // 1.20.1's entity poses are already turned to the view: towards the eye, so the copy wins the depth test
            pose.last().pose().translateLocal(0f, 0f, 0.012f);
            draw.draw(pose, type -> new Dimmed(buffers.getBuffer(glow), by));
            pose.popPose();
        } finally {
            EntityShapes.quiet(false);
            drawing = false;
        }
    }

    public interface Draw {
        void draw(PoseStack pose, MultiBufferSource buffers);
    }

    /** thins every vertex, which is how strongly it is laid over */
    private static final class Dimmed implements VertexConsumer {
        private final VertexConsumer to;
        private final float by;

        Dimmed(VertexConsumer to, float by) {
            this.to = to;
            this.by = by;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            to.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            to.color(r, g, b, Math.round(a * by));
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            to.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            to.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            to.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            // the shader still shades by direction: facing up, the glow keeps its full colour on every side
            to.normal(0f, 1f, 0f);
            return this;
        }

        @Override
        public void endVertex() {
            to.endVertex();
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            to.defaultColor(r, g, b, Math.round(a * by));
        }

        @Override
        public void unsetDefaultColor() {
            to.unsetDefaultColor();
        }
    }
}
