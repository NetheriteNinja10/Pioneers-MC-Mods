package org.pioneers.utility.mc.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.pioneers.utility.mc.Optimizers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    /** no more munching once the food is done */
    @Inject(method = "shouldTriggerItemUseEffects", at = @At("HEAD"), cancellable = true)
    private void pioneers$quietWhenFinished(CallbackInfoReturnable<Boolean> cir) {
        if (Optimizers.finishedEating((LivingEntity) (Object) this)) cir.setReturnValue(false);
    }
}
