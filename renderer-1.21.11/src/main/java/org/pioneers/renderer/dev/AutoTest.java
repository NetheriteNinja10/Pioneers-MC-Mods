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
import org.pioneers.renderer.scene.Scenes;

/**
 * Development only: -Dpioneers.renderer.autotest=<script file>. Creates a superflat creative world, then runs the
 * script one line per step: a slash command, "wait <ticks>", "shot <name>", "log <text>" or "quit".
 */
public final class AutoTest {
    private static final Queue<String> STEPS = new ArrayDeque<>();
    private static boolean created;
    private static long settling;
    private static int waiting;
    private static int settle;
    private static boolean keepScreen;

    private AutoTest() {
    }

    public static void init() {
        String file = System.getProperty("pioneers.renderer.autotest");
        if (file == null) return;
        read(file);
    }

    private static int linesRead;
    private static boolean confirmed;

    private static void read(String file) {
        try {
            List<String> lines = Files.readAllLines(Path.of(file));
            for (; linesRead < lines.size(); linesRead++) {
                String line = lines.get(linesRead).strip();
                if (!line.isEmpty() && !line.startsWith("#")) STEPS.add(line);
            }
        } catch (IOException e) {
            PioneersRenderer.LOGGER.error("autotest: cannot read {}", file, e);
        }
    }

    public static void tick(Minecraft mc) {
        mc.options.pauseOnLostFocus = false;
        // -Dpioneers.renderer.autotest.follow: lines added to the script while the game runs are done too
        if (STEPS.isEmpty() && Boolean.getBoolean("pioneers.renderer.autotest.follow")) {
            read(System.getProperty("pioneers.renderer.autotest"));
        }
        if (mc.level == null || mc.player == null) {
            if (!confirmed && mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen) {
                confirmed = true;
                // a test copy of a world with a data pack: no backup needed
                for (var child : mc.screen.children()) {
                    if (child instanceof net.minecraft.client.gui.components.Button button
                            && button.getMessage().equals(Component.translatable("selectWorld.backupJoinSkipButton"))) {
                        button.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
                        break;
                    }
                }
            }
            if (!created && mc.screen instanceof TitleScreen) {
                created = true;
                create(mc);
            }
            return;
        }
        // the client ticks while a replay is exported, which is no time for the next step
        if (org.pioneers.renderer.scene.Replay.exporting()) return;
        mc.options.pauseOnLostFocus = false;
        if (mc.screen != null && !keepScreen) mc.setScreen(null);
        if (settle < 200) {
            settle++; // let chunks arrive and the light volumes fill
            return;
        }
        if (Perf.busy()) return;
        if (settling != 0) {
            if (!org.pioneers.renderer.color.ColorLighting.idle()) return;
            PioneersRenderer.LOGGER.info("autotest: light settled in {} ms", (System.nanoTime() - settling) / 1_000_000);
            settling = 0;
        }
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
        } else if (step.equals("screen keep")) {
            keepScreen = true; // a test that opens screens by hand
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
            org.pioneers.renderer.eventide.Eventide.frozen = org.pioneers.renderer.sky.EndSky.frozen;
        } else if (step.equals("shaders reload")) {
            org.pioneers.renderer.eventide.EventideSky.reload();
            org.pioneers.renderer.post.PostProcessor.reload();
        } else if (step.startsWith("master ")) {
            PioneersRenderer.setEnabled(Boolean.parseBoolean(step.substring(7).strip()));
        } else if (step.startsWith("perf ")) {
            String[] parts = step.substring(5).strip().split("\s+");
            mc.options.enableVsync().set(false);
            mc.options.framerateLimit().set(260);
            Perf.start(parts[0], parts.length > 1 ? Integer.parseInt(parts[1]) : 600);
        } else if (step.startsWith("camera ")) {
            mc.options.setCameraType(net.minecraft.client.CameraType.valueOf(step.substring(7).strip()));
        } else if (step.startsWith("fb ")) {
            FlashbackTest.run(mc, step.substring(3).strip().split("\\s+"));
        } else if (step.startsWith("scene ")) {
            scene(mc, step.substring(6).strip().split("\\s+"));
        } else if (step.startsWith("fly ")) {
            Perf.speed = Double.parseDouble(step.substring(4).strip());
        } else if (step.equals("light wait")) {
            settling = System.nanoTime();
            waiting = 2; // let a change be noticed before asking whether it is done
        } else if (step.equals("fps")) {
            mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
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

    /** Drives the scene editor the way its buttons do. */
    private static void scene(Minecraft mc, String[] p) {
        switch (p[0]) {
            case "open" -> {
                keepScreen = true;
                mc.setScreen(org.pioneers.renderer.gui.SceneEditorScreen.on(Integer.parseInt(p[1])));
            }
            case "set" -> {
                Scenes.edit().values.put(p[1], Float.parseFloat(p[2]));
                Scenes.changed();
            }
            case "lamp" -> {
                org.pioneers.renderer.scene.Scene scene = Scenes.edit();
                var lamp = new org.pioneers.renderer.scene.Scene.Lamp();
                lamp.id = Integer.parseInt(p[1]);
                lamp.x = mc.player.getX() + Double.parseDouble(p[2]);
                lamp.y = mc.player.getY() + Double.parseDouble(p[3]);
                lamp.z = mc.player.getZ() + Double.parseDouble(p[4]);
                lamp.color = Integer.parseInt(p[5], 16);
                lamp.level = Float.parseFloat(p[6]);
                scene.lights.removeIf(l -> l.id == lamp.id);
                scene.lights.add(lamp);
                Scenes.changed();
            }
            case "clear" -> Scenes.reset();
            case "on", "off" -> Scenes.saved().on = p[0].equals("on");
            case "spot" -> {
                if (p[1].equals("save")) Scenes.saveSpot("Spot " + (Scenes.saved().spots.size() + 1));
                else Scenes.goTo(Scenes.saved().spots.get(Integer.parseInt(p[1])));
            }
            case "key" -> Scenes.addKey();
            case "jump" -> org.pioneers.renderer.scene.Replay.jumpTo(Double.parseDouble(p[1]));
            case "picture" -> Scenes.screenshot();
            case "save" -> Scenes.save();
            case "report" -> PioneersRenderer.LOGGER.info("autotest: scene tick {} replay {} timeline {} keys {} values {} lamps {} dayTime {}",
                    Scenes.tick(), Scenes.inReplay(), Scenes.onTimeline(), Scenes.saved().timeline.keys.size(),
                    Scenes.current().values, Scenes.current().lights.size(), mc.level.getDayTime());
            default -> throw new IllegalArgumentException("scene " + p[0]);
        }
    }

    private static void create(Minecraft mc) {
        // -Dpioneers.renderer.autotest.world: a world that is already in the saves folder
        String saved = System.getProperty("pioneers.renderer.autotest.world");
        if (saved != null) {
            mc.createWorldOpenFlows().openWorld(saved, () -> PioneersRenderer.LOGGER.error("autotest: cannot open {}", saved));
            return;
        }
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
