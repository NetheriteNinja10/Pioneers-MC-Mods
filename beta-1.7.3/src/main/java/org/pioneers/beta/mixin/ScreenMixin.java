package org.pioneers.beta.mixin;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.pioneers.beta.client.Client;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The "Pioneers Utility" button on the title screen and the pause menu. */
@Mixin(Screen.class)
public class ScreenMixin {
    @Shadow
    protected Minecraft minecraft;
    @Shadow
    protected List buttons;

    @Unique
    private ButtonWidget pioneers$button;

    @Inject(method = "init(Lnet/minecraft/client/Minecraft;II)V", at = @At("TAIL"))
    private void pioneers$add(Minecraft game, int width, int height, CallbackInfo info) {
        Object self = this;
        if (!(self instanceof TitleScreen) && !(self instanceof GameMenuScreen)) return;
        pioneers$button = new ButtonWidget(0x50696F, 6, 6, 100, 20, "Pioneers Utility");
        buttons.add(pioneers$button);
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void pioneers$click(int x, int y, int button, CallbackInfo info) {
        if (button != 0 || pioneers$button == null || !pioneers$button.isMouseOver(minecraft, x, y)) return;
        minecraft.soundManager.playSound("random.click", 1.0f, 1.0f);
        info.cancel();
        Client.openMenu();
    }
}
