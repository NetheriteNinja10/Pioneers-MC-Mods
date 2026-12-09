package org.pioneers.renderer.mixin;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.pioneers.renderer.color.EntityShapes;
import org.pioneers.renderer.color.ShadowState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public abstract class EntityRenderStateMixin implements ShadowState {
    @Unique private int pioneers$id = -1;
    @Unique private double pioneers$x, pioneers$y, pioneers$z;

    @Override
    public void pioneers$entity(int id) {
        pioneers$id = id;
    }

    @Override
    public void pioneers$drawnAt(double x, double y, double z) {
        pioneers$x = x;
        pioneers$y = y;
        pioneers$z = z;
    }

    @Override
    public void pioneers$begin() {
        if (pioneers$id >= 0) EntityShapes.begin(pioneers$id, pioneers$x, pioneers$y, pioneers$z);
    }
}
