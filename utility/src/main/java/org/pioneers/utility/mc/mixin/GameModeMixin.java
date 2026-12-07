package org.pioneers.utility.mc.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import org.pioneers.utility.core.Hud;
import org.pioneers.utility.mc.Optimizers;
import org.pioneers.utility.mc.Tracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class GameModeMixin {
    @Inject(method = "attack", at = @At("HEAD"))
    private void pioneers$measure(Player player, Entity target, CallbackInfo ci) {
        // eye position to the point on the hitbox the attack ray landed on
        if (Minecraft.getInstance().hitResult instanceof EntityHitResult hit && hit.getEntity() == target) {
            Hud.hit(player.getEyePosition(1).distanceTo(hit.getLocation()));
        }
        Tracker.hit(player, target);
    }

    @Inject(method = "attack", at = @At("TAIL"))
    private void pioneers$crystal(Player player, Entity target, CallbackInfo ci) {
        if (player instanceof LocalPlayer local) Optimizers.attacked(local, target);
    }
}
