package org.pioneers.utility.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.level.GameType;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Hud;

public final class GuiHooks {
    private GuiHooks() {
    }

    /** true when the custom crosshair took the place of the vanilla one */
    public static boolean crosshair(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        // spectators and the debug crosshair keep vanilla behaviour
        if (Config.data.hudOff || !Config.data.crosshair.enabled || mc.getDebugOverlay().showDebugScreen()
                || mc.gameMode.getPlayerMode() == GameType.SPECTATOR) return false;
        if (mc.options.getCameraType().isFirstPerson()) Hud.crosshair(new McCanvas(graphics));
        return true;
    }

    public static boolean hideEffects() {
        return !Config.data.hudOff && Config.data.potions.enabled && Config.data.potions.hideVanilla;
    }
}
