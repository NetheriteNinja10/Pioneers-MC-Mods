package org.pioneers.renderer.dev;

import java.util.Arrays;
import net.minecraft.client.Minecraft;
import org.pioneers.renderer.PioneersRenderer;

/**
 * Development only: frame time over a fixed camera path (a full turn on the spot). Started by the autotest "perf"
 * step; {@link #frame} is called at the start of every level render.
 */
public final class Perf {
    private static final int WARMUP = 30;
    private static boolean running;
    private static String label;
    private static long[] times;
    private static int count, total;
    private static long last;
    private static float startYaw;

    private Perf() {
    }

    public static boolean busy() {
        return running;
    }

    public static void start(String name, int frames) {
        label = name;
        total = frames;
        times = new long[frames];
        count = -WARMUP;
        last = 0;
        startYaw = 0;
        running = true;
    }

    public static void frame(Minecraft mc) {
        if (!running || mc.player == null) return;
        long now = System.nanoTime();
        if (count == 0) startYaw = mc.player.getYRot();
        if (last != 0 && count >= 0) times[count] = now - last;
        last = now;
        count++;
        if (count >= total) {
            running = false;
            report();
            return;
        }
        // the same turn every run: the yaw is a function of the frame number only
        float yaw = (count < 0 ? 0 : count / (float) total * 360f);
        mc.player.setYRot(yaw);
        mc.player.setXRot(12f);
    }

    private static void report() {
        long[] sorted = Arrays.copyOfRange(times, 1, total);
        Arrays.sort(sorted);
        double sum = 0;
        for (long t : sorted) sum += t;
        double avgMs = sum / sorted.length / 1e6;
        int worst = Math.max(1, sorted.length / 100);
        double worstSum = 0;
        for (int i = 0; i < worst; i++) worstSum += sorted[sorted.length - 1 - i];
        double lowMs = worstSum / worst / 1e6;
        PioneersRenderer.LOGGER.info("autotest: PERF {} avg {} ms ({} fps), median {} ms, 1% low {} ms ({} fps), {} frames",
                label, String.format("%.3f", avgMs), String.format("%.0f", 1000 / avgMs),
                String.format("%.3f", sorted[sorted.length / 2] / 1e6), String.format("%.3f", lowMs),
                String.format("%.0f", 1000 / lowMs), sorted.length);
    }
}
