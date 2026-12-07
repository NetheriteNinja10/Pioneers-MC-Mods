package org.pioneers.renderer;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.lwjgl.glfw.GLFW;
import org.pioneers.renderer.color.ColorConfig;
import org.pioneers.renderer.color.ColorLighting;
import org.pioneers.renderer.color.LightProps;
import org.pioneers.renderer.gui.LightEditorScreen;
import org.pioneers.renderer.gui.RenderSettingsScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loader independent core. Each loader's entry class calls {@link #init}, registers {@link #EDITOR} and
 * {@link #SETTINGS}, and forwards the client tick, chunk load and resource reload events.
 */
public final class PioneersRenderer {
    public static final String ID = "pioneers_renderer";
    public static final Logger LOGGER = LoggerFactory.getLogger("PioneersRenderer");
    private static final boolean GL_CHECK = Boolean.getBoolean("pioneers.renderer.glcheck");

    /** -Dpioneers.renderer.disable=true turns the mod's rendering off, to compare with and without. */
    public static final boolean DISABLED = Boolean.getBoolean("pioneers.renderer.disable");

    public static final KeyMapping EDITOR = new KeyMapping("key.pioneers_renderer.editor",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_PERIOD, "key.categories.pioneers_renderer");

    public static final KeyMapping SETTINGS = new KeyMapping("key.pioneers_renderer.settings",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_COMMA, "key.categories.pioneers_renderer");

    /** Set by the 1.20.1 build, whose screens do not draw their own background. */
    public static boolean legacyScreens;

    private static Path configDirectory;
    private static boolean autotest;

    private PioneersRenderer() {
    }

    /** Debug aid (-Pglcheck): logs any pending OpenGL error with a label. */
    public static void glCheck(String where) {
        if (!GL_CHECK) return;
        int error = org.lwjgl.opengl.GL11.glGetError();
        if (error != 0) LOGGER.warn("GL error 0x{} at {}", Integer.toHexString(error), where);
    }

    /** The loader's config folder; the mod keeps its files in a "pioneers_renderer" folder inside. */
    public static Path configDir() {
        return configDirectory.resolve("pioneers_renderer");
    }

    public static void init(Path loaderConfigDirectory) {
        configDirectory = loaderConfigDirectory;
        ColorConfig.load();
        RenderConfig.load();
        if (System.getProperty("pioneers.renderer.autotest") != null) {
            autotest = true;
            org.pioneers.renderer.dev.AutoTest.init();
        }
    }

    /** End of every client tick. */
    public static void tick(Minecraft minecraft) {
        if (autotest) org.pioneers.renderer.dev.AutoTest.tick(minecraft);
        while (EDITOR.consumeClick()) {
            if (minecraft.screen == null) minecraft.setScreen(new LightEditorScreen(null));
        }
        while (SETTINGS.consumeClick()) {
            if (minecraft.screen == null) minecraft.setScreen(new RenderSettingsScreen(null));
        }
        // free the volumes once there is no world to draw
        if (minecraft.level == null) ColorLighting.close();
    }

    public static void chunkLoaded(ClientLevel level, int chunkX, int chunkZ) {
        ColorLighting.chunkLoaded(level, chunkX, chunkZ);
    }

    /** Resources were (re)loaded. */
    public static void reload() {
        LightProps.invalidateTextures();
        ColorLighting.refresh();
    }
}
