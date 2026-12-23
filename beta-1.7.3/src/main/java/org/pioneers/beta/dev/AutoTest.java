package org.pioneers.beta.dev;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Queue;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SingleplayerInteractionManager;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.item.ItemStack;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.pioneers.beta.Beta;

/**
 * Development only: -Dpioneers.beta.autotest=<script file>. Creates a world, then runs the script one line per step.
 * Beta has no commands, so the steps act on the world directly.
 */
public final class AutoTest {
    private static final Queue<String> STEPS = new ArrayDeque<>();
    private static boolean created;
    private static int settle;
    private static int waiting;
    private static String shot;
    private static boolean active;
    static boolean keepScreen;

    private AutoTest() {
    }

    public static void init() {
        String file = System.getProperty("pioneers.beta.autotest");
        if (file == null) return;
        try {
            for (String line : Files.readAllLines(Path.of(file))) {
                line = line.strip();
                if (!line.isEmpty() && !line.startsWith("#")) STEPS.add(line);
            }
            active = true;
        } catch (IOException e) {
            Beta.LOGGER.error("autotest: cannot read {}", file, e);
        }
    }

    public static boolean active() {
        return active;
    }

    private static int frames;
    private static long since;
    private static boolean report;

    public static void tick(Minecraft mc) {
        if (!active) return;
        if (mc.world == null || mc.player == null) {
            if (!created && mc.currentScreen instanceof TitleScreen) {
                created = true;
                mc.options.difficulty = 0;
                mc.options.viewDistance = 1;
                mc.interactionManager = new SingleplayerInteractionManager(mc);
                mc.startGame("autotest" + System.currentTimeMillis(), "autotest", 12345L);
                mc.setScreen(null);
            }
            return;
        }
        mc.options.debugHud = false;
        if (mc.currentScreen != null && !keepScreen) mc.setScreen(null);
        if (settle < 100) {
            settle++;
            return;
        }
        if (waiting > 0) {
            waiting--;
            return;
        }
        if (report) {
            report = false;
            Beta.LOGGER.info("autotest: {} fps", Math.round(frames / ((System.nanoTime() - since) / 1e9)));
        }
        if (shot != null) return; // the frame has not been drawn yet
        String step = STEPS.poll();
        if (step == null) return;
        Beta.LOGGER.info("autotest: {}", step);
        try {
            run(mc, step.split("\\s+"));
        } catch (RuntimeException e) {
            Beta.LOGGER.error("autotest: bad step {}", step, e);
        }
    }

    private static void run(Minecraft mc, String[] p) {
        int[] n = Arrays.stream(p, 1, p.length).filter(s -> s.matches("-?\\d+")).mapToInt(Integer::parseInt).toArray();
        switch (p[0]) {
            case "wait" -> waiting = n[0];
            case "time" -> mc.world.setTime(n[0]);
            case "pos" -> mc.player.setPositionAndAngles(Double.parseDouble(p[1]), Double.parseDouble(p[2]),
                    Double.parseDouble(p[3]), Float.parseFloat(p[4]), Float.parseFloat(p[5]));
            case "block" -> mc.world.setBlock(n[0], n[1], n[2], n[3], n.length > 4 ? n[4] : 0);
            case "fill" -> {
                for (int x = n[0]; x <= n[3]; x++) {
                    for (int y = n[1]; y <= n[4]; y++) {
                        for (int z = n[2]; z <= n[5]; z++) mc.world.setBlock(x, y, z, n[6], n.length > 7 ? n[7] : 0);
                    }
                }
            }
            case "third" -> mc.options.thirdPerson = p[1].equals("on");
            case "hud" -> mc.options.hideHud = p[1].equals("off");
            case "hold" -> {
                mc.player.inventory.main[mc.player.inventory.selectedSlot] = new ItemStack(n[0], n.length > 1 ? n[1] : 1, 0);
            }
            case "shot" -> shot = p[1];
            case "inventory" -> {
                keepScreen = true;
                mc.setScreen(new InventoryScreen(mc.player));
            }
            case "close" -> {
                keepScreen = false;
                mc.setScreen(null);
            }
            // fps <ticks>: logs the frame rate over that long
            case "fps" -> {
                frames = 0;
                since = System.nanoTime();
                waiting = n[0];
                report = true;
            }
            case "quit" -> mc.scheduleStop();
            default -> Steps.run(mc, p);
        }
    }

    /** called when a frame is complete, before it is shown */
    public static void frame(Minecraft mc) {
        frames++;
        if (shot == null) return;
        String name = shot;
        shot = null;
        int w = mc.displayWidth;
        int h = mc.displayHeight;
        ByteBuffer pixels = BufferUtils.createByteBuffer(w * h * 3);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
        GL11.glReadPixels(0, 0, w, h, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, pixels);
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = (y * w + x) * 3;
                image.setRGB(x, h - 1 - y, (pixels.get(i) & 255) << 16 | (pixels.get(i + 1) & 255) << 8 | (pixels.get(i + 2) & 255));
            }
        }
        try {
            Path dir = Beta.gameDir().resolve("screenshots");
            Files.createDirectories(dir);
            ImageIO.write(image, "png", dir.resolve(name + ".png").toFile());
        } catch (IOException e) {
            Beta.LOGGER.error("autotest: cannot save {}", name, e);
        }
    }
}
