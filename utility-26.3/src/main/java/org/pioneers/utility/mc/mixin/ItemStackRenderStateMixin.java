package org.pioneers.utility.mc.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.pioneers.utility.mc.Holder;
import org.pioneers.utility.mc.ItemInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStackRenderState.class)
abstract class ItemStackRenderStateMixin implements ItemInfo {
    @Unique
    private float pioneers$scale = 1;
    @Unique
    private LivingEntity pioneers$holder;

    @Override
    public void pioneers$set(float scale, LivingEntity holder) {
        pioneers$scale = scale;
        pioneers$holder = holder;
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private void pioneers$begin(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline,
            CallbackInfo ci) {
        Holder.entity = pioneers$holder;
        pose.pushPose();
        // models are centred on the origin of this space, so scaling here keeps them in place
        if (pioneers$scale != 1) pose.scale(pioneers$scale, pioneers$scale, pioneers$scale);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void pioneers$end(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline,
            CallbackInfo ci) {
        pose.popPose();
        Holder.entity = null;
    }
}
