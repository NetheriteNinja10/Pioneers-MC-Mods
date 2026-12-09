package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.pioneers.utility.mc.GlintLooks;
import org.pioneers.utility.mc.GlintTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
abstract class GlintStateMixin implements GlintTag {
    @Unique
    private GlintLooks.Owner pioneers$owner;

    @Override
    public GlintLooks.Owner pioneers$glint() {
        return pioneers$owner;
    }

    @Override
    public void pioneers$glint(GlintLooks.Owner owner) {
        pioneers$owner = owner;
    }
}
