package org.pioneers.renderer.dev;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import org.pioneers.renderer.PioneersRenderer;

/** The scripted test's hands in Flashback: record a replay, open it, export part of it. By name, like scene/Replay. */
final class FlashbackTest {
    private FlashbackTest() {
    }

    static void run(Minecraft mc, String[] p) {
        try {
            Class<?> flashback = Class.forName("com.moulberry.flashback.Flashback");
            switch (p[0]) {
                case "record" -> {
                    Object config = flashback.getMethod("getConfig").invoke(null);
                    Object controls = config.getClass().getField("recordingControls").get(config);
                    controls.getClass().getField("quicksave").setBoolean(controls, true);
                    flashback.getMethod("startRecordingReplay").invoke(null);
                }
                case "finish" -> flashback.getMethod("finishRecordingReplay").invoke(null);
                case "open" -> {
                    Path folder = (Path) flashback.getMethod("getReplayFolder").invoke(null);
                    Path newest;
                    try (var files = Files.list(folder)) {
                        newest = files.filter(f -> f.toString().endsWith(".zip"))
                                .max(Comparator.comparingLong(f -> f.toFile().lastModified())).orElseThrow();
                    }
                    PioneersRenderer.LOGGER.info("autotest: opening replay {}", newest);
                    flashback.getMethod("openReplayWorld", Path.class).invoke(null, newest);
                }
                case "look" -> mc.player.snapTo(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                        Float.parseFloat(p[4]), Float.parseFloat(p[5]));
                case "export" -> export(mc, flashback, Integer.parseInt(p[1]), Integer.parseInt(p[2]), Double.parseDouble(p[3]));
                default -> throw new IllegalArgumentException("fb " + p[0]);
            }
        } catch (ReflectiveOperationException | IOException e) {
            PioneersRenderer.LOGGER.error("autotest: Flashback step failed", e);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void export(Minecraft mc, Class<?> flashback, int start, int end, double rate)
            throws ReflectiveOperationException, IOException {
        Class<?> settings = Class.forName("com.moulberry.flashback.exporting.ExportSettings");
        Constructor<?> make = settings.getConstructors()[0];
        Class<?>[] types = make.getParameterTypes();
        Object state = Class.forName("com.moulberry.flashback.state.EditorStateManager").getMethod("getCurrent").invoke(null);
        Path out = mc.gameDirectory.toPath().resolve("fbexport");
        Files.createDirectories(out);
        Object[] args = {"autotest", state.getClass().getMethod("copy").invoke(state), mc.player.position(),
                mc.player.getYRot(), mc.player.getXRot(), 1280, 720, start, end, rate, false,
                Enum.valueOf((Class) types[11], "PNG_SEQUENCE"), Enum.valueOf((Class) types[12], "H264"), "png", 0, false, false,
                true, false, false, Enum.valueOf((Class) types[20], "AAC"), out, "%04d"};
        Class<?> job = Class.forName("com.moulberry.flashback.exporting.ExportJob");
        flashback.getField("EXPORT_JOB").set(null, job.getConstructor(settings).newInstance(make.newInstance(args)));
    }
}
