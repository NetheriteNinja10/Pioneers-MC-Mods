package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.state.level.CameraRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.pioneers.utility.mc.GlintLooks;
import org.pioneers.utility.mc.GlintTag;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.pioneers.utility.mc.Tracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Moves only the drawn model; the entity and its hitbox stay where vanilla has them. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @Inject(method = "extractEntity", at = @At("RETURN"))
    private <E extends Entity> void pioneers$ahead(E entity, float partial,
            CallbackInfoReturnable<EntityRenderState> cir) {
        Vec3 offset = Tracker.renderOffset(entity, partial);
        if (offset == null) return;
        EntityRenderState state = cir.getReturnValue();
        state.x += offset.x;
        state.y += offset.y;
        state.z += offset.z;
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private <S extends EntityRenderState> void pioneers$glintOn(S state, CameraRenderState camera, double x, double y,
            double z, PoseStack pose, SubmitNodeCollector collector, CallbackInfo ci) {
        GlintLooks.begin(((GlintTag) state).pioneers$glint());
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private <S extends EntityRenderState> void pioneers$glintOff(S state, CameraRenderState camera, double x, double y,
            double z, PoseStack pose, SubmitNodeCollector collector, CallbackInfo ci) {
        GlintLooks.end();
    }
}
