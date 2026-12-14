package org.pioneers.utility.mc.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.pioneers.utility.core.InputTimeline;
import org.pioneers.utility.core.Macros;
import org.pioneers.utility.mc.Utility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyMapping.class)
abstract class KeyMappingMixin {
    @Unique
    private static final Set<InputConstants.Key> pioneers$down = new HashSet<>();

    @Inject(method = "set", at = @At("HEAD"))
    private static void pioneers$record(InputConstants.Key key, boolean down, CallbackInfo ci) {
        // macros only fire in play; letting go counts wherever it happens
        if (!down || Minecraft.getInstance().gui.screen() == null && Minecraft.getInstance().player != null) {
            Macros.key(Utility.GAME, key.getName(), down);
        }
        // set() also fires for key repeats; only changes are inputs
        if (down ? pioneers$down.add(key) : pioneers$down.remove(key)) {
            boolean mouse = key.getType() == InputConstants.Type.MOUSE;
            String name = mouse && key.getValue() < 3 ? new String[] {"LMB", "RMB", "MMB"}[key.getValue()]
                    : key.getDisplayName().getString();
            InputTimeline.input(name, mouse, down);
        }
    }

    @Inject(method = "releaseAll", at = @At("HEAD"))
    private static void pioneers$releaseMacros(CallbackInfo ci) {
        Macros.releaseAll();
    }
}
