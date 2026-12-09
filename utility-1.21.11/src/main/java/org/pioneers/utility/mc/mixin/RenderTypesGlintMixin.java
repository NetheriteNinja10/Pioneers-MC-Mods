package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.pioneers.utility.mc.GlintLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderTypes.class)
abstract class RenderTypesGlintMixin {
    @Inject(method = "glint", at = @At("RETURN"), cancellable = true)
    private static void pioneers$glint(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), false));
    }

    @Inject(method = "glintTranslucent", at = @At("RETURN"), cancellable = true)
    private static void pioneers$glintTranslucent(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), false));
    }

    @Inject(method = "entityGlint", at = @At("RETURN"), cancellable = true)
    private static void pioneers$entityGlint(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), false));
    }

    @Inject(method = "armorEntityGlint", at = @At("RETURN"), cancellable = true)
    private static void pioneers$armorEntityGlint(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), true));
    }
}
