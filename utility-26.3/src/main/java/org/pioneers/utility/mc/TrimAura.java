package org.pioneers.utility.mc;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.pioneers.utility.core.Trims;

/**
 * The glowing aura around an armor trim: the trim is submitted again, added on top, once in place and in two rings of
 * small steps across the view, which spill past its edges.
 */
public final class TrimAura {
    /** ring radius in blocks and how strongly each step is added, at full strength and the usual size */
    private static final float[][] RINGS = {{0.024f, 0.11f}, {0.055f, 0.055f}};
    private static final float CORE = 0.3f;
    private static final int STEPS = 8, FULL_BRIGHT = 15728880;

    private TrimAura() {
    }

    public static <S> void draw(SubmitNodeCollector collector, Model<? super S> model, S state, PoseStack pose,
            TrimTextures.Picture picture) {
        Trims.Aura aura = TrimTint.look == null ? null : TrimTint.look.aura();
        if (aura == null || picture == null) return;
        // its own colour, else the custom trim colour, else the colours the trim is drawn in
        int colour = aura.colour() >= 0 ? 0xFF000000 | aura.colour() : TrimTint.colour;
        int[] shades = colour != 0 ? TrimTextures.WHITE : TrimTint.shades();
        Identifier texture = TrimTextures.get(picture, shades);
        if (texture == null) return;
        int rgb = colour == 0 ? 0xFFFFFF : colour & 0xFFFFFF;
        Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        pass(collector, model, state, pose, texture, camera, new Vector3f(), CORE * aura.strength(), rgb);
        for (int ring = 0; ring < RINGS.length; ring++) {
            float radius = RINGS[ring][0] * aura.size();
            for (int step = 0; step < STEPS; step++) {
                double angle = Math.PI * 2 * (step + ring * 0.5) / STEPS;
                Vector3f offset = new Vector3f(camera.leftVector()).mul((float) Math.cos(angle) * radius)
                        .add(new Vector3f(camera.upVector()).mul((float) Math.sin(angle) * radius));
                pass(collector, model, state, pose, texture, camera, offset, RINGS[ring][1] * aura.strength(), rgb);
            }
        }
    }

    private static <S> void pass(SubmitNodeCollector collector, Model<? super S> model, S state, PoseStack pose,
            Identifier texture, Camera camera, Vector3f offset, float strength, int rgb) {
        // a little towards the eye, so the copy does not fight the armor for depth
        offset.sub(new Vector3f(camera.forwardVector()).mul(0.012f));
        pose.pushPose();
        pose.last().pose().translateLocal(offset.x, offset.y, offset.z);
        int dim = Math.round((rgb >> 16 & 255) * strength) << 16 | Math.round((rgb >> 8 & 255) * strength) << 8
                | Math.round((rgb & 255) * strength);
        collector.submitModel(model, state, pose, TrimTextures.glow(texture), FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                0xFF000000 | dim, (UvMapping) null, 0);
        pose.popPose();
    }
}
