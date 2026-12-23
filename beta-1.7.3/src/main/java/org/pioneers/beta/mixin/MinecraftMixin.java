package org.pioneers.beta.mixin;

import net.minecraft.client.Minecraft;
import org.pioneers.beta.Beta;
import org.pioneers.beta.client.Client;
import org.pioneers.beta.dev.AutoTest;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void pioneers$started(CallbackInfo info) {
        Beta.started((Minecraft) (Object) this);
        Client.start();
        AutoTest.init();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void pioneers$tick(CallbackInfo info) {
        Client.tick((Minecraft) (Object) this);
        AutoTest.tick((Minecraft) (Object) this);
    }

    /** the ownership check asks a server that is gone */
    @Inject(method = "startSessionCheck", at = @At("HEAD"), cancellable = true)
    private void pioneers$noSessionCheck(CallbackInfo info) {
        info.cancel();
    }
}
