package org.pioneers.utility.mc.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.mc.Ghosts;
import org.pioneers.utility.mc.Optimizers;
import org.pioneers.utility.mc.Tracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** All of these run at TAIL: HEAD would still be on the network thread. Packets are only observed. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
    @Shadow
    private ClientLevel level;

    @Inject(method = "handleEntityEvent", at = @At("TAIL"))
    private void pioneers$events(ClientboundEntityEventPacket packet, CallbackInfo ci) {
        Entity entity = packet.getEntity(level);
        if (!(entity instanceof AbstractClientPlayer player)) return;
        byte id = packet.getEventId();
        if (id == 35) {
            Ghosts.totemPopped(player);
        } else if ((id == 29 || id == 30) && Config.data.fixes.shield && player != Minecraft.getInstance().player) {
            // MC-105068: Player.playSound only plays on a client for that client's own player
            level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                    id == 29 ? SoundEvents.SHIELD_BLOCK : SoundEvents.SHIELD_BREAK, player.getSoundSource(),
                    id == 29 ? 1 : 0.8f, 0.8f + level.random.nextFloat() * 0.4f, false);
        }
    }

    /** your own totem's burst of particles, which fills the view, goes with its animation */
    @Redirect(method = "handleEntityEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/ParticleEngine;createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;I)V"))
    private void pioneers$totemBurst(ParticleEngine engine, Entity entity, ParticleOptions particle, int ticks) {
        if (Config.data.view.totemAnimation || entity != Minecraft.getInstance().player) {
            engine.createTrackingEmitter(entity, particle, ticks);
        }
    }

    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void pioneers$hitEffects(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        Entity victim = level.getEntity(packet.entityId());
        // our own hits are handled when we attack
        if (victim != null && packet.getSource(level).getDirectEntity() instanceof Player attacker
                && attacker != Minecraft.getInstance().player) {
            Tracker.hit(attacker, victim);
        }
    }

    @Inject(method = "handleTeleportEntity", at = @At("TAIL"))
    private void pioneers$pearl(ClientboundTeleportEntityPacket packet, CallbackInfo ci) {
        Entity entity = level.getEntity(packet.getId());
        if (entity != null) Tracker.teleported(entity, packet.getX(), packet.getY(), packet.getZ());
    }

    @Inject(method = "handleRemoveEntities", at = @At("TAIL"))
    private void pioneers$removed(ClientboundRemoveEntitiesPacket packet, CallbackInfo ci) {
        packet.getEntityIds().forEach((int id) -> Optimizers.removedByServer(id));
    }
}
