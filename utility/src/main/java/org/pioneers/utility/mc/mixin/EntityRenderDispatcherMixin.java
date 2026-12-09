package org.pioneers.utility.mc.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.pioneers.utility.mc.GlintLooks;
import org.pioneers.utility.mc.Tracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves only the drawn model; the entity and its hitbox stay where vanilla has them. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private <E extends Entity> void pioneers$ahead(E entity, double x, double y, double z, float yaw, float partial,
            PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        GlintLooks.begin(GlintLooks.of(entity));
        pose.pushPose();
        Vec3 offset = Tracker.renderOffset(entity, partial);
        if (offset != null) pose.translate(offset.x, offset.y, offset.z);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private <E extends Entity> void pioneers$back(E entity, double x, double y, double z, float yaw, float partial,
            PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        pose.popPose();
        GlintLooks.end();
    }
}
