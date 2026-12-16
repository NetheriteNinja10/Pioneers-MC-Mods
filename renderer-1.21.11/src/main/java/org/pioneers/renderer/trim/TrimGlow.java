package org.pioneers.renderer.trim;

import net.minecraft.client.renderer.rendertype.LayeringTransform;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;

/**
 * What makes a glowing trim give off light: it is submitted a second time, unshaded and added onto the first, so its
 * colours come out brighter than any lit surface and the bloom picks them up.
 */
public final class TrimGlow {
    /** how much of the trim's colour is added at full glow strength */
    private static final float MOST = 0.6f;
    private static final Map<Identifier, RenderType> ADDED = new HashMap<>();

    private TrimGlow() {
    }

    public static boolean is(RenderType type) {
        return ADDED.containsValue(type);
    }

    /**
     * draw: submits the trim again with the given pose, type and colour. type and sprite are what the trim itself is
     * drawn with; without a sprite it has a picture of its own, which only whoever made it can name.
     */
    public static void over(PoseStack pose, RenderType type, TextureAtlasSprite sprite, int colour, Draw draw) {
        RenderConfig.Data config = RenderConfig.settings;
        if (!PioneersRenderer.enabled() || !config.trimGlow || config.trimGlowStrength <= 0) return;
        Identifier texture = sprite != null ? Sheets.ARMOR_TRIMS_SHEET : ownPicture(type);
        if (texture == null) return;
        float strength = MOST * Math.min(1f, config.trimGlowStrength);
        int dim = Math.round((colour >> 16 & 255) * strength) << 16 | Math.round((colour >> 8 & 255) * strength) << 8
                | Math.round((colour & 255) * strength);
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        // a little towards the eye, so the copy does not fight the armor for depth
        Vector3f nearer = new Vector3f(camera.forwardVector()).mul(-0.012f);
        pose.pushPose();
        pose.last().pose().translateLocal(nearer.x, nearer.y, nearer.z);
        draw.draw(pose, ADDED.computeIfAbsent(texture, TrimGlow::additive), colour & 0xFF000000 | dim);
        pose.popPose();
    }

    /** the utility mod draws its custom shades from pictures of its own, and says which belongs to which type */
    private static Identifier ownPicture(RenderType type) {
        Object shared = FabricLoader.getInstance().getObjectShare().get("pioneers_utility:trim_textures");
        return shared instanceof Map<?, ?> map && map.get(type) instanceof Identifier id ? id : null;
    }

    /** an unlit pipeline, added onto what is there as strongly as each pixel is opaque */
    private static RenderType additive(Identifier texture) {
        RenderPipeline pipeline = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath("pioneers_renderer", "pipeline/trim_glow"))
                .withBlend(BlendFunction.LIGHTNING)
                .withCull(false)
                // the menu pipelines this starts from skip the depth test: without one it shows through walls
                .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                .withDepthWrite(false)
                .build();
        return RenderType.create("pioneers_trim_glow", RenderSetup.builder(pipeline)
                .withTexture("Sampler0", texture)
                .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).sortOnUpload()
                .createRenderSetup());
    }

    public interface Draw {
        void draw(PoseStack pose, RenderType type, int colour);
    }
}
