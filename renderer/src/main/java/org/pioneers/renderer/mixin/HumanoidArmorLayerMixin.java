package org.pioneers.renderer.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.core.Holder;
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

/** Armor trims glow: their light is pulled towards full brightness by the trimGlow setting, and drawn once more, added on top. */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
    /** set once NeoForge's plain Model overload has run: the HumanoidModel one hands over to it there */
    private static boolean pioneers$plainModel;

    @Shadow
    private void renderTrim(Holder<ArmorMaterial> material, PoseStack pose, MultiBufferSource buffers, int light,
            ArmorTrim trim, HumanoidModel<?> model, boolean inner) {
        throw new AssertionError();
    }

    @Inject(method = "renderTrim" + TRIM_ARGS + "Lnet/minecraft/client/model/HumanoidModel;Z)V", at = @At("TAIL"))
    private void pioneers$glow(Holder<ArmorMaterial> material, PoseStack pose, MultiBufferSource buffers, int light,
            ArmorTrim trim, HumanoidModel<?> model, boolean inner, CallbackInfo ci) {
        if (pioneers$plainModel) return;
        TrimGlow.over(pose, buffers, (at, into, full) -> renderTrim(material, at, into, full, trim, model, inner));
    }

    @Inject(method = "renderTrim" + TRIM_ARGS + "Lnet/minecraft/client/model/Model;Z)V", at = @At("TAIL"), require = 0)
    private void pioneers$glowPlain(Holder<ArmorMaterial> material, PoseStack pose, MultiBufferSource buffers, int light,
            ArmorTrim trim, Model model, boolean inner, CallbackInfo ci) {
        pioneers$plainModel = true;
        if (model instanceof HumanoidModel<?> humanoid) {
            TrimGlow.over(pose, buffers, (at, into, full) -> renderTrim(material, at, into, full, trim, humanoid, inner));
        }
    }

    private static final String TRIM_ARGS = "(Lnet/minecraft/core/Holder;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/armortrim/ArmorTrim;";

    /** NeoForge adds a renderTrim overload taking a plain Model next to the HumanoidModel one. */
    @ModifyVariable(method = {
            "renderTrim" + TRIM_ARGS + "Lnet/minecraft/client/model/HumanoidModel;Z)V",
            "renderTrim" + TRIM_ARGS + "Lnet/minecraft/client/model/Model;Z)V"
    }, at = @At("HEAD"), argsOnly = true)
    private int pioneers$trimLight(int packedLight) {
        RenderConfig.Data config = RenderConfig.settings;
        if (!PioneersRenderer.enabled() || !config.trimGlow || config.trimGlowStrength <= 0) return packedLight;
        float s = Math.min(1f, config.trimGlowStrength);
        int block = Math.round(LightTexture.block(packedLight) + (15 - LightTexture.block(packedLight)) * s);
        int sky = Math.round(LightTexture.sky(packedLight) + (15 - LightTexture.sky(packedLight)) * s);
        return LightTexture.pack(block, sky);
    }
}
