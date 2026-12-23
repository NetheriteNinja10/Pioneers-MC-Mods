package org.pioneers.beta.mixin;

import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** gives the player renderer's mixin the model field it inherits */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererAccess {
    @Shadow
    protected EntityModel model;
}
