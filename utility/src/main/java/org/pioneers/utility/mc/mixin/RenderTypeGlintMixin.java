package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.RenderType;
import org.pioneers.utility.mc.GlintLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** hands out a recoloured glint while the things of someone with their own colour are drawn */
@Mixin(RenderType.class)
abstract class RenderTypeGlintMixin {
    @Inject(method = "glint", at = @At("RETURN"), cancellable = true)
    private static void pioneers$glint(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), false, false));
    }

    @Inject(method = "glintTranslucent", at = @At("RETURN"), cancellable = true)
    private static void pioneers$glintTranslucent(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), false, false));
    }

    @Inject(method = "entityGlint", at = @At("RETURN"), cancellable = true)
    private static void pioneers$entityGlint(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), false, true));
    }

    @Inject(method = "entityGlintDirect", at = @At("RETURN"), cancellable = true)
    private static void pioneers$entityGlintDirect(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), false, true));
    }

    @Inject(method = "armorEntityGlint", at = @At("RETURN"), cancellable = true)
    private static void pioneers$armorEntityGlint(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), true, true));
    }
}
