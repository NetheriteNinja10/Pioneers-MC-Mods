package org.pioneers.renderer.dev;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.pioneers.renderer.PioneersRenderer;

/**
 * Development only: -Dpioneers.renderer.autotest=<script file>. Creates a superflat creative world, then runs the
 * script one line per step: a slash command, "wait <ticks>", "shot <name>", "log <text>" or "quit".
 */
public final class AutoTest {
    private static final Queue<String> STEPS = new ArrayDeque<>();
    private static boolean created;
    private static int waiting;
    private static int settle;
    private static boolean keepScreen;

    private AutoTest() {
    }

    public static void init() {
        String file = System.getProperty("pioneers.renderer.autotest");
        if (file == null) return;
        try {
            for (String line : Files.readAllLines(Path.of(file))) {
                line = line.strip();
                if (!line.isEmpty() && !line.startsWith("#")) STEPS.add(line);
            }
        } catch (IOException e) {
            PioneersRenderer.LOGGER.error("autotest: cannot read {}", file, e);
            return;
        }
    }

    public static void tick(Minecraft mc) {
        mc.options.pauseOnLostFocus = false;
        if (mc.level == null || mc.player == null) {
            if (!created && mc.screen instanceof TitleScreen) {
                created = true;
                create(mc);
            }
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (mc.screen != null && !keepScreen) mc.setScreen(null);
        if (settle < 200) {
            settle++; // let chunks arrive and the light volumes fill
            return;
        }
        if (Perf.busy()) return;
        if (waiting > 0) {
            waiting--;
            return;
        }
        String step = STEPS.poll();
        if (step == null) return;
        PioneersRenderer.LOGGER.info("autotest: {}", step);
        if (step.equals("clear chat")) {
            mc.gui.getChat().clearMessages(true);
            mc.options.hideGui = false;
        } else if (step.equals("screen settings")) {
            keepScreen = true;
            mc.options.hideGui = false;
            mc.setScreen(new org.pioneers.renderer.gui.RenderSettingsScreen(null));
        } else if (step.equals("screen settings sky")) {
            keepScreen = true;
            mc.options.hideGui = false;
            var screen = new org.pioneers.renderer.gui.RenderSettingsScreen(null);
            screen.showSkyPage();
            mc.setScreen(screen);
        } else if (step.equals("tfr stats")) {
            PioneersRenderer.LOGGER.info("autotest: tfr real {} generated {} fps {}", org.pioneers.renderer.post.TemporalFrames.realCount,
                    org.pioneers.renderer.post.TemporalFrames.generatedCount, mc.getFps());
            org.pioneers.renderer.post.TemporalFrames.realCount = 0;
            org.pioneers.renderer.post.TemporalFrames.generatedCount = 0;
        } else if (step.equals("tfr freeze") || step.equals("tfr live")) {
            org.pioneers.renderer.post.TemporalFrames.freeze = step.endsWith("freeze");
        } else if (step.equals("screen settings scale")) {
            keepScreen = true;
            mc.options.hideGui = false;
            var screen = new org.pioneers.renderer.gui.RenderSettingsScreen(null);
            screen.showScalePage();
            mc.setScreen(screen);
        } else if (step.equals("screen settings more")) {
            keepScreen = true;
            mc.options.hideGui = false;
            var screen = new org.pioneers.renderer.gui.RenderSettingsScreen(null);
            screen.showMorePage();
            mc.setScreen(screen);
        } else if (step.equals("screen editor")) {
            keepScreen = true;
            mc.options.hideGui = false;
            mc.setScreen(new org.pioneers.renderer.gui.LightEditorScreen(null));
        } else if (step.startsWith("screen video page ")) {
            keepScreen = true;
            mc.options.hideGui = false;
            var screen = net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen.createScreen(null);
            mc.setScreen(screen);
            int index = Integer.parseInt(step.substring(18).strip());
            for (var mod : net.caffeinemc.mods.sodium.client.config.ConfigManager.CONFIG.getModOptions()) {
                if (mod.configId().equals("pioneers_renderer"))
                    ((net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen) screen).jumpToPage(mod.pages().get(index));
            }
        } else if (step.equals("screen video")) {
            keepScreen = true;
            mc.options.hideGui = false;
            mc.setScreen(net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen.createScreen(null));
        } else if (step.equals("screen vanilla video")) {
            keepScreen = true;
            mc.options.hideGui = false;
            mc.setScreen(new net.minecraft.client.gui.screens.options.VideoSettingsScreen(null, mc, mc.options));
        } else if (step.equals("screen close")) {
            keepScreen = false;
            mc.setScreen(null);
        } else if (step.startsWith("preset ")) {
            org.pioneers.renderer.RenderConfig.apply(org.pioneers.renderer.RenderConfig.Preset.valueOf(step.substring(7).strip()));
        } else if (step.startsWith("set ")) {
            String[] parts = step.substring(4).strip().split("\s+");
            try {
                java.lang.reflect.Field field = org.pioneers.renderer.RenderConfig.Data.class.getField(parts[0]);
                Object data = org.pioneers.renderer.RenderConfig.settings;
                if (field.getType() == int.class) field.setInt(data, Integer.parseInt(parts[1]));
                else if (field.getType() == float.class) field.setFloat(data, Float.parseFloat(parts[1]));
                else if (field.getType() == boolean.class) field.setBoolean(data, Boolean.parseBoolean(parts[1]));
            } catch (ReflectiveOperationException | RuntimeException e) {
                PioneersRenderer.LOGGER.error("autotest: bad set {}", step, e);
            }
        } else if (step.startsWith("skytime ")) {
            org.pioneers.renderer.sky.EndSky.frozen = Double.parseDouble(step.substring(8).strip());
        } else if (step.startsWith("master ")) {
            PioneersRenderer.setEnabled(Boolean.parseBoolean(step.substring(7).strip()));
        } else if (step.startsWith("perf ")) {
            String[] parts = step.substring(5).strip().split("\s+");
            mc.options.enableVsync().set(false);
            mc.options.framerateLimit().set(260);
            Perf.start(parts[0], parts.length > 1 ? Integer.parseInt(parts[1]) : 600);
        } else if (step.startsWith("camera ")) {
            mc.options.setCameraType(net.minecraft.client.CameraType.valueOf(step.substring(7).strip()));
        } else if (step.startsWith("fly ")) {
            Perf.speed = Double.parseDouble(step.substring(4).strip());
        } else if (step.equals("fps")) {
            mc.options.enableVsync().set(false);
            mc.options.framerateLimit().set(260);
            PioneersRenderer.LOGGER.info("autotest: fps {}", mc.getFps());
        } else if (step.equals("log hide gui")) {
            mc.options.hideGui = true;
        } else if (step.startsWith("/")) {
            mc.player.connection.sendCommand(step.substring(1));
        } else if (step.startsWith("wait ")) {
            waiting = Integer.parseInt(step.substring(5).strip());
        } else if (step.startsWith("shot ")) {
            String name = step.substring(5).strip() + ".png";
            Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), 1, msg -> PioneersRenderer.LOGGER
                    .info("autotest: screenshot {}", msg.getString()));
        } else if (step.startsWith("log ")) {
            PioneersRenderer.LOGGER.info("autotest: {}", step.substring(4));
        } else if (step.equals("quit")) {
            mc.stop();
        }
    }

    private static void create(Minecraft mc) {
        String name = "pr_test_" + System.currentTimeMillis();
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.EASY, true,
                new GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures()), WorldDataConfiguration.DEFAULT);
        // -Dpioneers.renderer.autotest.terrain: ordinary land from a fixed seed, for frame time measurements
        boolean terrain = Boolean.getBoolean("pioneers.renderer.autotest.terrain");
        WorldOptions options = terrain ? new WorldOptions(20261221L, true, false) : WorldOptions.defaultWithRandomSeed();
        mc.createWorldOpenFlows().createFreshLevel(name, settings, options,
                registries -> registries.lookupOrThrow(Registries.WORLD_PRESET)
                        .getOrThrow(terrain ? WorldPresets.NORMAL : WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }
}
