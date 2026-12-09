package org.pioneers.renderer.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.pioneers.renderer.color.ShadowState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Models are drawn long after the entity they belong to was looked at, so the render state carries that along. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void pioneers$mark(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> cir) {
        ((ShadowState) cir.getReturnValue()).pioneers$entity(entity.getId());
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private void pioneers$place(EntityRenderState state, CameraRenderState camera, double x, double y, double z,
            PoseStack poseStack, SubmitNodeCollector collector, CallbackInfo ci) {
        ((ShadowState) state).pioneers$drawnAt(x, y, z);
    }
}
