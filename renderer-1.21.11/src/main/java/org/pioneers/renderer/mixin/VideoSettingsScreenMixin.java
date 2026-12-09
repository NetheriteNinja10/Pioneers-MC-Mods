package org.pioneers.renderer.mixin;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.network.chat.Component;
import org.pioneers.renderer.gui.RenderSettingsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fallback when Sodium's own Video Settings screen is not in use: the vanilla screen gets a button
 * that opens the renderer's settings.
 */
@Mixin(VideoSettingsScreen.class)
public abstract class VideoSettingsScreenMixin extends OptionsSubScreen {
    private VideoSettingsScreenMixin(Screen parent, net.minecraft.client.Options options, Component title) {
        super(parent, options, title);
    }

    @Inject(method = "addOptions", at = @At("HEAD"))
    private void pioneers$button(CallbackInfo ci) {
        OptionsList list = this.list;
        Screen self = this;
        list.addSmall(Button.builder(Component.literal("Pioneers Renderer..."),
                button -> this.minecraft.setScreen(new RenderSettingsScreen(self))).build(), null);
    }
}
