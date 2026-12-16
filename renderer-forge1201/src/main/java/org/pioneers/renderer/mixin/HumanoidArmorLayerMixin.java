package org.pioneers.renderer.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.armortrim.ArmorTrim;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;
import org.pioneers.renderer.trim.TrimGlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Minecraft 1.20.1 version: armor trims glow, their light pulled towards full brightness by trimGlowStrength, and drawn once more at full brightness. */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
    private static final String TRIM_ARGS = "(Lnet/minecraft/world/item/ArmorMaterial;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/armortrim/ArmorTrim;";

    /** Forge's overload taking a plain Model: it has no mapping of its own, so both spellings are listed. */
    @Shadow(remap = false, aliases = "m_289604_")
    private void renderTrim(ArmorMaterial material, PoseStack pose, MultiBufferSource buffers, int light,
            ArmorTrim trim, Model model, boolean inner) {
        throw new AssertionError();
    }

    /** The vanilla overload, with a HumanoidModel (remapped to SRG names by the refmap). */
    @ModifyVariable(method = "renderTrim" + TRIM_ARGS + "Lnet/minecraft/client/model/HumanoidModel;Z)V",
            at = @At("HEAD"), argsOnly = true)
    private int pioneers$trimLight(int packedLight) {
        return glow(packedLight);
    }

    /**
     * Forge adds a renderTrim overload taking a plain Model, which has no vanilla mapping, so it is matched by
     * name without remapping (both the dev and the SRG spelling are listed); optional if it is not there.
     */
    @ModifyVariable(method = {
            "renderTrim" + TRIM_ARGS + "Lnet/minecraft/client/model/Model;Z)V",
            "m_289604_" + TRIM_ARGS + "Lnet/minecraft/client/model/Model;Z)V"
    }, at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private int pioneers$trimLightForge(int packedLight) {
        return glow(packedLight);
    }

    /** Only the plain Model overload draws: Forge never calls the HumanoidModel one, which would call itself. */
    @Inject(method = {
            "renderTrim" + TRIM_ARGS + "Lnet/minecraft/client/model/Model;Z)V",
            "m_289604_" + TRIM_ARGS + "Lnet/minecraft/client/model/Model;Z)V"
    }, at = @At("TAIL"), remap = false, require = 0)
    private void pioneers$glow(ArmorMaterial material, PoseStack pose, MultiBufferSource buffers, int light,
            ArmorTrim trim, Model model, boolean inner, CallbackInfo ci) {
        TrimGlow.over(pose, buffers, (at, into) -> renderTrim(material, at, into, light, trim, model, inner));
    }

    private static int glow(int packedLight) {
        RenderConfig.Data config = RenderConfig.settings;
        if (PioneersRenderer.DISABLED || !config.trimGlow || config.trimGlowStrength <= 0) return packedLight;
        float s = Math.min(1f, config.trimGlowStrength);
        int block = Math.round(LightTexture.block(packedLight) + (15 - LightTexture.block(packedLight)) * s);
        int sky = Math.round(LightTexture.sky(packedLight) + (15 - LightTexture.sky(packedLight)) * s);
        return LightTexture.pack(block, sky);
    }
}
