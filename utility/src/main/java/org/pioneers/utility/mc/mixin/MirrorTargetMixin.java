package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import org.pioneers.utility.mc.MirrorView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class MirrorTargetMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void pioneers$mirrorTarget(CallbackInfo ci) {
        MirrorView.rebind();
    }
}
