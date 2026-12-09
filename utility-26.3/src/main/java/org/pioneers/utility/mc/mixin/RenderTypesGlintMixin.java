package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.pioneers.utility.mc.GlintLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderTypes.class)
abstract class RenderTypesGlintMixin {
    @Inject(method = "armorCutoutNoCullGlint", at = @At("RETURN"), cancellable = true)
    private static void pioneers$armorCutoutNoCullGlint(Identifier texture, CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), true));
    }

    @Inject(method = "trimmedArmorGlint", at = @At("RETURN"), cancellable = true)
    private static void pioneers$trimmedArmorGlint(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), true));
    }

    @Inject(method = "entitySolidGlint", at = @At("RETURN"), cancellable = true)
    private static void pioneers$entitySolidGlint(Identifier texture, CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), false));
    }

    @Inject(method = "patternedShieldGlint", at = @At("RETURN"), cancellable = true)
    private static void pioneers$patternedShieldGlint(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), false));
    }
}
