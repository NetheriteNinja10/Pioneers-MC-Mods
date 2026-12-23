package org.pioneers.beta;

import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** What the parts of the beta mod share. */
public final class Beta {
    public static final Logger LOGGER = LoggerFactory.getLogger("pioneers_beta");
    private static Minecraft minecraft;

    private Beta() {
    }

    public static Minecraft minecraft() {
        return minecraft;
    }

    public static Path gameDir() {
        return FabricLoader.getInstance().getGameDir();
    }

    public static Path configDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("pioneers_beta");
    }

    /** the game is up: textures, options and fonts exist */
    public static void started(Minecraft game) {
        minecraft = game;
    }
}
