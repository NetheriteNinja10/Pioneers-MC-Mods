package org.pioneers.renderer.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.pioneers.renderer.color.EntityShapes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Minecraft 1.20.1 version of the shared ModelPartMixin: the colour arrives as four floats. */
@Mixin(value = ModelPart.class, priority = 800)
public abstract class ModelPartMixin {
    @Shadow @Final private List<ModelPart.Cube> cubes;

    @Inject(method = "compile", at = @At("HEAD"))
    private void pioneers$shape(PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay, float red,
            float green, float blue, float alpha, CallbackInfo ci) {
        if (!EntityShapes.catching()) return;
        for (ModelPart.Cube cube : cubes) {
            EntityShapes.cube(pose.pose(), cube.minX, cube.minY, cube.minZ, cube.maxX, cube.maxY, cube.maxZ);
        }
    }
}
