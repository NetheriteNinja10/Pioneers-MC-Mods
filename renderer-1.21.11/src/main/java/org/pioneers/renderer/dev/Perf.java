package org.pioneers.renderer.dev;

import java.util.Arrays;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;
import org.pioneers.renderer.PioneersRenderer;

/**
 * Development only: frame time over a fixed camera path (a full turn on the spot). Started by the autotest "perf"
 * step; {@link #frame} is called at the start of every level render. GPU time comes from timestamp queries at four
 * points: level start, world drawn (before the hand), before the post pass and after it.
 */
public final class Perf {
    private static final int WARMUP = 30;
    private static boolean running;
    private static String label;
    private static long[] times;
    private static int count, total;
    private static long last;
    private static float startYaw;
    /** Blocks per second to travel while measuring, so that new land keeps loading; set by the "fly" step. */
    static double speed;
    private static final int MARKS = 4;
    private static int[] queries;
    private static boolean[] issued;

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
        queries = new int[frames * MARKS];
        issued = new boolean[frames * MARKS];
        GL15.glGenQueries(queries);
        running = true;
    }

    public static void frame(Minecraft mc) {
        if (!running || mc.player == null) return;
        long now = System.nanoTime();
        if (count == 0) startYaw = mc.player.getYRot();
        if (last != 0 && count >= 0) times[count] = now - last;
        if (speed > 0 && last != 0 && count >= 0) {
            mc.player.setPos(mc.player.getX() + speed * (now - last) / 1e9, mc.player.getY(), mc.player.getZ());
        }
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
        mark(0);
    }

    /** A GPU timestamp for the frame being drawn. */
    public static void mark(int point) {
        if (!running || count < 1) return;
        int slot = (count - 1) * MARKS + point;
        GL33.glQueryCounter(queries[slot], GL33.GL_TIMESTAMP);
        issued[slot] = true;
    }

    /** Average and 95th percentile of the GPU time between two marks, over every frame that has both. */
    private static String span(int from, int to) {
        double[] ms = new double[total];
        int n = 0;
        for (int f = 0; f < total; f++) {
            int a = f * MARKS + from, b = f * MARKS + to;
            if (!issued[a] || !issued[b]) continue;
            ms[n++] = (GL33.glGetQueryObjecti64(queries[b], GL15.GL_QUERY_RESULT)
                    - GL33.glGetQueryObjecti64(queries[a], GL15.GL_QUERY_RESULT)) / 1e6;
        }
        if (n == 0) return "-";
        Arrays.sort(ms, 0, n);
        double sum = 0;
        for (int i = 0; i < n; i++) sum += ms[i];
        return String.format("%.3f (p95 %.3f)", sum / n, ms[n * 95 / 100]);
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
        int slow = 0;
        for (long t : sorted) if (t > 8_333_333L) slow++;
        PioneersRenderer.LOGGER.info("autotest: STUTTER {} frames over 8.3 ms {}, worst {} ms, seconds {}", label, slow,
                String.format("%.1f", sorted[sorted.length - 1] / 1e6), String.format("%.1f", sum / 1e9));
        PioneersRenderer.LOGGER.info("autotest: GPU {} ms: world {}, post {}, total {}", label, span(0, 1), span(2, 3),
                span(0, 3));
        GL15.glDeleteQueries(queries);
    }
}
