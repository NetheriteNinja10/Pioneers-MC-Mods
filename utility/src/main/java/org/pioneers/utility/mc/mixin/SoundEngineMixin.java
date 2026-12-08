package org.pioneers.utility.mc.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.pioneers.utility.core.Muffler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
    @Inject(method = "play", at = @At("HEAD"))
    private void pioneers$heard(SoundInstance sound, CallbackInfo ci) {
        Muffler.heard(sound.getLocation().toString());
    }

    @Inject(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"),
            cancellable = true)
    private void pioneers$muffle(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
        float factor = Muffler.factor(sound.getLocation().toString(), sound.getX(), sound.getY(), sound.getZ(),
                sound.isRelative());
        if (factor < 1) cir.setReturnValue(cir.getReturnValueF() * factor);
    }
}
