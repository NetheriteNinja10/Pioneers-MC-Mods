package org.pioneers.beta.mixin;

import net.minecraft.world.World;
import net.minecraft.world.dimension.Dimension;
import org.pioneers.beta.render.Scene;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The scene editor's held time and clear weather, while a frame is being drawn. */
@Mixin(World.class)
public class SceneSkyMixin {
    @Shadow
    public Dimension dimension;

    @Inject(method = "getTime", at = @At("HEAD"), cancellable = true)
    private void pioneers$time(float tickDelta, CallbackInfoReturnable<Float> info) {
        if (Scene.drawing && Scene.settings.holdTime) info.setReturnValue(dimension.getTimeOfDay(Scene.settings.time, 0));
    }

    @Inject(method = {"getRainGradient", "getThunderGradient"}, at = @At("HEAD"), cancellable = true)
    private void pioneers$weather(float tickDelta, CallbackInfoReturnable<Float> info) {
        if (Scene.drawing && Scene.settings.clearWeather) info.setReturnValue(0f);
    }
}
