package org.pioneers.utility.core;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.imageio.ImageIO;

/** Takes the six pictures of a menu panorama where the player stands, and steers how the chosen one turns. */
public final class Panorama {
    private static final long PATIENCE = 60_000;

    private static volatile Path pending;
    private static volatile boolean saving;
    private static volatile String status = "";
    private static long started;
    private static volatile boolean taking;

    private Panorama() {
    }

    /** True while the game draws the six pictures and the player asked for none of the particles in them. */
    public static boolean hideParticles() {
        return taking && Config.data.background.noParticles;
    }

    public static String status() {
        return status;
    }

    /** The direction the first picture looks, as the game counts it (0 is south, 180 north). */
    static float startYaw(Config.Background cfg, float facing) {
        float base = switch (cfg.facing) {
            case WHERE_I_LOOK -> facing;
            case SOUTH -> 0;
            case WEST -> 90;
            case NORTH -> 180;
            case EAST -> -90;
        };
        return wrap(base + cfg.captureTurn);
    }

    private static float wrap(float degrees) {
        float d = degrees % 360;
        return d >= 180 ? d - 360 : d < -180 ? d + 360 : d;
    }

    public static void take(Game game) {
        if (pending != null || saving) return;
        if (game.where() == null) {
            status = "Join a world first, then take it there";
            return;
        }
        try {
            Path temp = Files.createTempDirectory("pioneers-panorama");
            Config.Background cfg = Config.data.background;
            taking = true;
            try {
                game.capturePanorama(temp, startYaw(cfg, game.yaw()), cfg.size.pixels);
            } finally {
                taking = false;
            }
            pending = temp.resolve("screenshots");
            started = System.currentTimeMillis();
            status = "Saving the panorama...";
        } catch (IOException | RuntimeException e) {
            status = "Could not take it: " + e.getMessage();
        }
    }

    /** The game writes the pictures in the background; they are kept once all six are whole. */
    public static void tick(Game game) {
        Path from = pending;
        if (from == null || saving) return;
        if (System.currentTimeMillis() - started > PATIENCE) {
            pending = null;
            status = "Could not take it: the pictures never appeared";
            return;
        }
        for (int i = 0; i < 6; i++) {
            if (!whole(from.resolve("panorama_" + i + ".png"))) return;
        }
        saving = true;
        int size = Config.data.background.size.pixels;
        String name = "taken " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss"));
        Path to = Config.file("panoramas", name);
        Thread worker = new Thread(() -> {
            String problem = keep(from, to, size);
            game.runOnMain(() -> {
                pending = null;
                saving = false;
                if (problem != null) {
                    status = "Could not save it: " + problem;
                    return;
                }
                Config.data.background.panorama = name;
                Config.data.background.mode = Config.BackgroundMode.PANORAMA;
                Config.save();
                status = "Saved as \"" + name + "\" and chosen";
                game.rebuildReplacements();
            });
        }, "pioneers-panorama");
        worker.setDaemon(true);
        worker.start();
    }

    /** A PNG ends with its IEND chunk, so a half written one is told apart. */
    private static boolean whole(Path png) {
        try (var file = new java.io.RandomAccessFile(png.toFile(), "r")) {
            if (file.length() < 24) return false;
            byte[] end = new byte[8];
            file.seek(file.length() - 8);
            file.readFully(end);
            return end[0] == 'I' && end[1] == 'E' && end[2] == 'N' && end[3] == 'D';
        } catch (IOException e) {
            return false;
        }
    }

    private static String keep(Path from, Path to, int size) {
        try {
            Files.createDirectories(to);
            for (int i = 0; i < 6; i++) {
                String name = "panorama_" + i + ".png";
                BufferedImage face = ImageIO.read(from.resolve(name).toFile());
                if (face == null) return name + " is unreadable";
                if (face.getWidth() <= size) {
                    Files.move(from.resolve(name), to.resolve(name), StandardCopyOption.REPLACE_EXISTING);
                } else {
                    // newer versions always render at 4096; shrink in halves for a clean result
                    for (int w = face.getWidth() / 2; face.getWidth() > size; w /= 2) {
                        face = scaled(face, Math.max(size, w));
                    }
                    ImageIO.write(face, "png", to.resolve(name).toFile());
                    Files.delete(from.resolve(name));
                }
            }
            Files.deleteIfExists(from);
            Files.deleteIfExists(from.getParent());
            return null;
        } catch (IOException e) {
            return e.getMessage();
        }
    }

    private static BufferedImage scaled(BufferedImage image, int size) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(image, 0, 0, size, size, null);
        g.dispose();
        return out;
    }

    /** The cube's turn on the menu, in place of the game's own, while one of ours is chosen. */
    public static float turn(float vanilla) {
        Config.Background cfg = Config.data.background;
        if (cfg.mode != Config.BackgroundMode.PANORAMA) return vanilla;
        double spun = System.currentTimeMillis() / 1000.0 * 2 * cfg.spin % 360;
        return -wrap((float) (cfg.viewAngle + spun));
    }

    public static float tilt(float vanilla) {
        Config.Background cfg = Config.data.background;
        return cfg.mode == Config.BackgroundMode.PANORAMA ? cfg.tilt : vanilla;
    }
}
