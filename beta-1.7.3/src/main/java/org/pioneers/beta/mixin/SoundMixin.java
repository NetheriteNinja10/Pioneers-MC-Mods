package org.pioneers.beta.mixin;

import net.minecraft.client.sound.SoundManager;
import org.pioneers.utility.core.Muffler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The sound muffler: turns a chosen sound down as it starts. */
@Mixin(SoundManager.class)
public class SoundMixin {
    @Unique
    private float pioneers$factor = 1;

    @Inject(method = "playSound(Ljava/lang/String;FFFFF)V", at = @At("HEAD"))
    private void pioneers$placed(String id, float x, float y, float z, float volume, float pitch, CallbackInfo info) {
        if (id == null) return;
        Muffler.heard(id);
        pioneers$factor = Muffler.factor(id, x, y, z, false);
    }

    @Inject(method = "playSound(Ljava/lang/String;FF)V", at = @At("HEAD"))
    private void pioneers$flat(String id, float volume, float pitch, CallbackInfo info) {
        if (id == null) return;
        Muffler.heard(id);
        pioneers$factor = Muffler.factor(id, 0, 0, 0, true);
    }

    @ModifyArg(method = {"playSound(Ljava/lang/String;FFFFF)V", "playSound(Ljava/lang/String;FF)V"}, index = 1,
            at = @At(value = "INVOKE", target = "Lpaulscode/sound/SoundSystem;setVolume(Ljava/lang/String;F)V", remap = false))
    private float pioneers$volume(float volume) {
        return volume * pioneers$factor;
    }
}
