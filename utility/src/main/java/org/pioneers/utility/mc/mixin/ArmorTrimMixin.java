package org.pioneers.utility.mc.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.pioneers.utility.mc.TrimTint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The custom trim colour: armor of an item group the player has coloured is drawn with a trim in that colour. */
@Mixin(HumanoidArmorLayer.class)
abstract class ArmorTrimMixin {
    @Inject(method = "renderArmorPiece", at = @At("HEAD"))
    private void pioneers$begin(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers,
            LivingEntity entity, EquipmentSlot slot, int light, net.minecraft.client.model.HumanoidModel<?> model, CallbackInfo ci) {
        TrimTint.begin(entity, slot);
    }

    @Inject(method = "renderArmorPiece", at = @At("RETURN"))
    private void pioneers$end(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers,
            LivingEntity entity, EquipmentSlot slot, int light, net.minecraft.client.model.HumanoidModel<?> model, CallbackInfo ci) {
        TrimTint.colour = 0;
    }

    @Redirect(method = "renderTrim", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/TextureAtlas;getSprite(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"))
    private TextureAtlasSprite pioneers$palest(TextureAtlas atlas, ResourceLocation sprite) {
        return atlas.getSprite(TrimTint.colour == 0 ? sprite : TrimTint.palest(sprite));
    }

    @Redirect(method = "renderTrim", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;wrap(Lcom/mojang/blaze3d/vertex/VertexConsumer;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private VertexConsumer pioneers$tint(TextureAtlasSprite sprite, VertexConsumer to) {
        VertexConsumer wrapped = sprite.wrap(to);
        return TrimTint.colour == 0 ? wrapped : TrimTint.tinted(wrapped, TrimTint.colour);
    }
}
