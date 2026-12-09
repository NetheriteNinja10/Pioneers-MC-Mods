package org.pioneers.utility.mc.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.pioneers.utility.mc.Ghosts;
import org.pioneers.utility.mc.Optimizers;
import org.pioneers.utility.mc.Tracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.pioneers.utility.core.Config;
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
        // our own mace hits are handled when we attack
        if (victim != null && packet.getSource(level).getDirectEntity() instanceof Player attacker
                && Tracker.hitOnDamage(attacker)) {
            Tracker.hit(attacker, victim);
        }
    }

    @Inject(method = "handleTeleportEntity", at = @At("HEAD"))
    private void pioneers$pearl(ClientboundTeleportEntityPacket packet, CallbackInfo ci) {
        pioneers$landed(packet.id(), packet.change().position());
    }

    @Inject(method = "handleEntityPositionSync", at = @At("HEAD"))
    private void pioneers$pearlSync(ClientboundEntityPositionSyncPacket packet, CallbackInfo ci) {
        pioneers$landed(packet.id(), packet.position().endPosition());
    }

    /** HEAD also runs on the network thread; only the render thread's pass may look at the level */
    @Unique
    private void pioneers$landed(int id, Vec3 to) {
        if (!Minecraft.getInstance().isSameThread() || level == null) return;
        Entity entity = level.getEntity(id);
        if (entity != null) Tracker.teleported(entity, to.x, to.y, to.z);
    }

    @Inject(method = "handleRemoveEntities", at = @At("TAIL"))
    private void pioneers$removed(ClientboundRemoveEntitiesPacket packet, CallbackInfo ci) {
        packet.entityIds().forEach((int id) -> Optimizers.removedByServer(id));
    }
}
