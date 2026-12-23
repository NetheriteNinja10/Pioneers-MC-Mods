package org.pioneers.beta.mixin;

import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.pioneers.beta.client.Client;
import org.pioneers.beta.client.Keybinds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Sees every key and button the game's loop takes from the queue. */
@Mixin(Minecraft.class)
public class InputMixin {
    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Keyboard;next()Z", remap = false))
    private boolean pioneers$key() {
        if (!Keyboard.next()) return false;
        Client.keyEvent();
        return true;
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;next()Z", remap = false))
    private boolean pioneers$mouse() {
        if (!Mouse.next()) return false;
        int button = Mouse.getEventButton();
        if (button >= 0) Client.input(Keybinds.mouse(button), true, Mouse.getEventButtonState());
        return true;
    }
}
