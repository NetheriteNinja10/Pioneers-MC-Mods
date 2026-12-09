package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.SubmitNodeStorage;
import org.pioneers.utility.mc.GlintLooks;
import org.pioneers.utility.mc.GlintTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({SubmitNodeStorage.ItemSubmit.class, SubmitNodeStorage.ModelPartSubmit.class})
abstract class GlintSubmitMixin implements GlintTag {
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

    @Inject(method = "<init>", at = @At("RETURN"))
    private void pioneers$remember(CallbackInfo ci) {
        pioneers$owner = GlintLooks.current();
    }
}
