package org.pioneers.beta.mixin;

import net.minecraft.client.InteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.pioneers.beta.client.Client;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InteractionManager.class)
public class InteractionMixin {
    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void pioneers$attack(PlayerEntity player, Entity target, CallbackInfo info) {
        Client.attacked(player, target);
    }
}
