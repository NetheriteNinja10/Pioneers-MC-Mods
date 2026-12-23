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
    public static final boolean GL_CHECK = Boolean.getBoolean("pioneers.renderer.glcheck");

    /** -Dpioneers.renderer.disable=true turns the mod's rendering off, to compare with and without. */
    public static final boolean DISABLED = Boolean.getBoolean("pioneers.renderer.disable");

    public static final KeyMapping EDITOR = new KeyMapping("key.pioneers_renderer.editor",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_PERIOD, KeyMapping.Category.MISC);

    public static final KeyMapping SETTINGS = new KeyMapping("key.pioneers_renderer.settings",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_COMMA, KeyMapping.Category.MISC);

    public static final KeyMapping SCENE = new KeyMapping("key.pioneers_renderer.scene",
            InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC);

    public static final KeyMapping TOGGLE = new KeyMapping("key.pioneers_renderer.toggle",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_SEMICOLON, KeyMapping.Category.MISC);

    /** Set by the 1.20.1 build, whose screens do not draw their own background. */
    public static boolean legacyScreens;

    private static Path configDirectory;
    private static boolean autotest;
    private static boolean shadersStale;
    /** whether the loaded end portal shader is ours; null until the first tick */
    private static Boolean portalLoaded;

    /** The master switch: false means no shader replaced, no extra pass, no volume built, nothing hooked doing work. */
    public static boolean enabled() {
        return !DISABLED && RenderConfig.settings.enabled;
    }

    /**
     * Turns the whole renderer on or off while the game runs. The shaders it replaced are reloaded on the next tick
     * (vanilla's and Sodium's, and the terrain is rebuilt for Sodium), so off really is the unmodified renderer.
     */
    public static void setEnabled(boolean on) {
        if (RenderConfig.settings.enabled == on) return;
        RenderConfig.settings.enabled = on;
        RenderConfig.save();
        shadersStale = true;
    }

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
        org.pioneers.renderer.scene.Scenes.init(loaderConfigDirectory.resolve(ID));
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
        boolean portal = org.pioneers.renderer.sky.EndPortalShader.wanted();
        if (portalLoaded != null && portalLoaded != portal) shadersStale = true;
        portalLoaded = portal;
        if (shadersStale) {
            shadersStale = false;
            reloadShaders(minecraft);
        }
        while (TOGGLE.consumeClick()) {
            setEnabled(!RenderConfig.settings.enabled);
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "Pioneers Renderer " + (RenderConfig.settings.enabled ? "on" : "off")), true);
            }
        }
        org.pioneers.renderer.scene.Scenes.clientTick(minecraft);
        while (SCENE.consumeClick()) {
            if (minecraft.screen == null && minecraft.level != null) {
                minecraft.setScreen(new org.pioneers.renderer.gui.SceneEditorScreen());
            }
        }
        while (EDITOR.consumeClick()) {
            if (minecraft.screen == null) minecraft.setScreen(new LightEditorScreen(null));
        }
        while (SETTINGS.consumeClick()) {
            if (minecraft.screen == null) minecraft.setScreen(new RenderSettingsScreen(null));
        }
        // free the volumes once there is no world to draw
        if (minecraft.level == null) {
            ColorLighting.close();
            org.pioneers.renderer.far.Far.leftWorld();
        }
    }

    /** Recompiles every shader (ours are swapped in or out as the master switch says) and rebuilds the terrain. */
    private static void reloadShaders(Minecraft minecraft) {
        try {
            com.mojang.blaze3d.systems.RenderSystem.getDevice().clearPipelineCache();
            if (minecraft.level != null) minecraft.levelRenderer.allChanged();
            LOGGER.info("Renderer {}: shaders reloaded", enabled() ? "on" : "off");
        } catch (RuntimeException e) {
            LOGGER.error("Could not reload the shaders; restart the game to apply the master switch", e);
        }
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
