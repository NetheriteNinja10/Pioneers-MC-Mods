package org.pioneers.renderer.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.pioneers.renderer.scene.Scenes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A scene's time of day and weather, seen only: the client's own world is asked, never a server's. */
@Mixin(Level.class)
public abstract class LevelTimeMixin {
    @Inject(method = "getDayTime", at = @At("HEAD"), cancellable = true)
    private void pioneers$sceneTime(CallbackInfoReturnable<Long> cir) {
        if (Scenes.time() >= 0 && (Object) this instanceof ClientLevel) cir.setReturnValue(Scenes.time());
    }

    @Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
    private void pioneers$sceneRain(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (Scenes.rain() >= 0 && (Object) this instanceof ClientLevel) cir.setReturnValue(Scenes.rain());
    }

    @Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
    private void pioneers$sceneThunder(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (Scenes.rain() >= 0 && (Object) this instanceof ClientLevel) cir.setReturnValue(0f);
    }
}
