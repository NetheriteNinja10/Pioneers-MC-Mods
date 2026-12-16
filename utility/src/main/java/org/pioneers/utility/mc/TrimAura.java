package org.pioneers.utility.mc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.pioneers.utility.core.Trims;

/**
 * The glowing aura around an armor trim: the trim is drawn again, added on top, once in place and in two rings of small
 * steps across the view, which spill past its edges.
 */
public final class TrimAura {
    /** ring radius in blocks and how strongly each step is added, at full strength and the usual size */
    private static final float[][] RINGS = {{0.024f, 0.11f}, {0.055f, 0.055f}};
    private static final float CORE = 0.3f;
    private static final int STEPS = 8, FULL_BRIGHT = 15728880;

    private TrimAura() {
    }

    public static void draw(PoseStack pose, MultiBufferSource buffers, Model model, ResourceLocation sprite) {
        Trims.Aura aura = TrimTint.look == null ? null : TrimTint.look.aura();
        if (aura == null || sprite == null) return;
        // its own colour, else the custom trim colour, else the colours the trim is drawn in
        int colour = aura.colour() >= 0 ? 0xFF000000 | aura.colour() : TrimTint.colour;
        int[] shades = colour != 0 ? TrimTextures.WHITE : TrimTint.shades();
        ResourceLocation texture = TrimTextures.get(sprite, shades);
        if (texture == null) return;
        int rgb = colour == 0 ? 0xFFFFFF : colour & 0xFFFFFF;
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        pass(pose, buffers, model, texture, camera, new Vector3f(), CORE * aura.strength(), rgb);
        for (int ring = 0; ring < RINGS.length; ring++) {
            float radius = RINGS[ring][0] * aura.size();
            for (int step = 0; step < STEPS; step++) {
                double angle = Math.PI * 2 * (step + ring * 0.5) / STEPS;
                Vector3f offset = new Vector3f(camera.getLeftVector()).mul((float) Math.cos(angle) * radius)
                        .add(new Vector3f(camera.getUpVector()).mul((float) Math.sin(angle) * radius));
                pass(pose, buffers, model, texture, camera, offset, RINGS[ring][1] * aura.strength(), rgb);
            }
        }
    }

    private static void pass(PoseStack pose, MultiBufferSource buffers, Model model, ResourceLocation texture,
            Camera camera, Vector3f offset, float strength, int rgb) {
        // a little towards the eye, so the copy does not fight the armor for depth
        offset.sub(new Vector3f(camera.getLookVector()).mul(0.012f));
        pose.pushPose();
        pose.last().pose().translateLocal(offset.x, offset.y, offset.z);
        VertexConsumer to = new Unshaded(buffers.getBuffer(TrimTextures.glow(texture)));
        // dimmed by colour: the shader throws out pixels that are nearly transparent, so faint layers would vanish
        int dim = Math.round((rgb >> 16 & 255) * strength) << 16 | Math.round((rgb >> 8 & 255) * strength) << 8
                | Math.round((rgb & 255) * strength);
        model.renderToBuffer(pose, to, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFF000000 | dim);
        pose.popPose();
    }

    /** the game shades armor by the way it faces; light does not */
    private record Unshaded(VertexConsumer to) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            to.setColor(r, g, b, a);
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
