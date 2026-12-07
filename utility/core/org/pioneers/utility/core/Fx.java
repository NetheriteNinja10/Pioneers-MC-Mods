package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Mace and spear effects as short-lived world-space line segments; the host draws them depth-tested. */
public final class Fx {
    /** a camera-facing ribbon of the given width, in world coordinates */
    public interface Sink {
        void line(double x1, double y1, double z1, double x2, double y2, double z2, float width, int argb);
    }

    private record Line(double x1, double y1, double z1, double x2, double y2, double z2, float width, int argb) {
    }

    private interface Drawing {
        void draw(Sink sink, float age);
    }

    private record Piece(long born, int life, Drawing drawing) {
    }

    private static final List<Piece> PIECES = new ArrayList<>();
    private static final Random RANDOM = new Random();
    private static long impactStart;
    private static float impactStrength;

    private Fx() {
    }

    public static int count() {
        return PIECES.size();
    }

    private static void add(int life, Drawing drawing) {
        if (PIECES.size() < 600) PIECES.add(new Piece(System.currentTimeMillis(), life, drawing));
    }

    private static int fade(int argb, float alpha) {
        return argb & 0xFFFFFF | Math.round((argb >>> 24) * Math.clamp(alpha, 0, 1)) << 24;
    }

    /** a fixed set of segments that fades out */
    private static void lines(int life, List<Line> lines) {
        add(life, (sink, age) -> {
            for (Line l : lines) sink.line(l.x1, l.y1, l.z1, l.x2, l.y2, l.z2, l.width, fade(l.argb, 1 - age));
        });
    }

    /**
     * One tick of velocity effects for a player holding a mace or spear. (x,y,z) is the feet position and (vx,vy,vz)
     * the movement during the last tick.
     */
    public static void velocity(double x, double y, double z, double vx, double vy, double vz, boolean self, int tick) {
        Config.Velocity cfg = Config.data.velocity;
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (!cfg.enabled || speed < cfg.minSpeed) return;
        double dx = vx / speed, dy = vy / speed, dz = vz / speed;
        // for yourself in first person, keep clear of the camera
        double near = self ? 1.0 : 0.55;
        if (cfg.lightning && cfg.lightningWho.allows(self)) {
            for (int bolt = 0; bolt < 3; bolt++) {
                double a = RANDOM.nextDouble() * Math.PI * 2;
                double r = near + RANDOM.nextDouble() * 0.4;
                double px = x + Math.cos(a) * r, py = y + RANDOM.nextDouble() * 1.8, pz = z + Math.sin(a) * r;
                List<Line> lines = new ArrayList<>();
                for (int i = 0; i < 5; i++) {
                    double nx = px - dx * 0.22 + (RANDOM.nextDouble() - 0.5) * 0.45;
                    double ny = py - dy * 0.22 + (RANDOM.nextDouble() - 0.5) * 0.45;
                    double nz = pz - dz * 0.22 + (RANDOM.nextDouble() - 0.5) * 0.45;
                    lines.add(new Line(px, py, pz, nx, ny, nz, 0.045f, cfg.lightningColour));
                    lines.add(new Line(px, py, pz, nx, ny, nz, 0.012f, 0xFFFFFFFF));
                    px = nx;
                    py = ny;
                    pz = nz;
                }
                lines(160, lines);
            }
        }
        if (cfg.breeze && cfg.breezeWho.allows(self)) {
            List<Line> lines = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                double a = RANDOM.nextDouble() * Math.PI * 2;
                double r = near + RANDOM.nextDouble() * 1.1;
                double px = x + Math.cos(a) * r + vx, py = y + RANDOM.nextDouble() * 2.4 - 0.2 + vy;
                double pz = z + Math.sin(a) * r + vz;
                double len = 0.5 + RANDOM.nextDouble() * 0.9;
                lines.add(new Line(px, py, pz, px - dx * len, py - dy * len, pz - dz * len, 0.025f, cfg.breezeColour));
            }
            lines(260, lines);
        }
        if (cfg.spiral && cfg.spiralWho.allows(self)) {
            List<Line> lines = new ArrayList<>();
            for (int strand = 0; strand < 2; strand++) {
                for (int i = 0; i < 6; i++) {
                    double t0 = i / 6.0, t1 = (i + 1) / 6.0;
                    double a0 = (tick + t0) * 1.6 + strand * Math.PI, a1 = (tick + t1) * 1.6 + strand * Math.PI;
                    lines.add(new Line(x - vx * (1 - t0) + Math.cos(a0) * near, y + 0.9 - vy * (1 - t0),
                            z - vz * (1 - t0) + Math.sin(a0) * near, x - vx * (1 - t1) + Math.cos(a1) * near,
                            y + 0.9 - vy * (1 - t1), z - vz * (1 - t1) + Math.sin(a1) * near, 0.07f, cfg.spiralColour));
                }
            }
            lines(500, lines);
        }
        if (cfg.rings && cfg.ringsWho.allows(self) && tick % 3 == 0) {
            ring(x, y + 0.9, z, dx, dy, dz, near * 0.8, near * 1.9, 450, 0.05f, cfg.ringsColour);
        }
    }

    /** a ring in the plane with unit normal (nx,ny,nz) that grows from r0 to r1 */
    private static void ring(double x, double y, double z, double nx, double ny, double nz, double r0, double r1,
            int life, float width, int colour) {
        // any vector not parallel to the normal, made orthogonal to it
        double ux = Math.abs(nx) < 0.9 ? 1 : 0, uy = 0, uz = Math.abs(nx) < 0.9 ? 0 : 1;
        double dot = ux * nx + uy * ny + uz * nz;
        ux -= dot * nx;
        uy -= dot * ny;
        uz -= dot * nz;
        double len = Math.sqrt(ux * ux + uy * uy + uz * uz);
        double ax = ux / len, ay = uy / len, az = uz / len;
        double bx = ny * az - nz * ay, by = nz * ax - nx * az, bz = nx * ay - ny * ax;
        add(life, (sink, age) -> {
            double r = r0 + (r1 - r0) * (1 - (1 - age) * (1 - age));
            int steps = 40;
            for (int i = 0; i < steps; i++) {
                double a = i * Math.PI * 2 / steps, b = (i + 1) * Math.PI * 2 / steps;
                sink.line(x + (ax * Math.cos(a) + bx * Math.sin(a)) * r, y + (ay * Math.cos(a) + by * Math.sin(a)) * r,
                        z + (az * Math.cos(a) + bz * Math.sin(a)) * r, x + (ax * Math.cos(b) + bx * Math.sin(b)) * r,
                        y + (ay * Math.cos(b) + by * Math.sin(b)) * r, z + (az * Math.cos(b) + bz * Math.sin(b)) * r,
                        width, fade(colour, 1 - age));
            }
        });
    }

    /** A mace or spear hit. (x,y,z) is the victim's feet, height the victim's height, speed the attacker's speed. */
    public static void hit(double x, double y, double z, double height, double speed, boolean self) {
        Config.Hits cfg = Config.data.hits;
        if (!cfg.enabled || speed < cfg.minSpeed) return;
        double s = cfg.size;
        if (cfg.shockwave && cfg.shockwaveWho.allows(self)) {
            ring(x, y + 0.08, z, 0, 1, 0, 0.3 * s, 4.5 * s, 520, 0.16f, cfg.shockwaveColour);
            ring(x, y + 0.08, z, 0, 1, 0, 0.1 * s, 2.8 * s, 420, 0.07f, cfg.shockwaveColour);
        }
        if (cfg.shards && cfg.shardsWho.allows(self)) {
            double cy = y + height * 0.6;
            double[][] rays = new double[26][];
            for (int i = 0; i < rays.length; i++) {
                double a = RANDOM.nextDouble() * Math.PI * 2, u = RANDOM.nextDouble() * 1.6 - 0.8;
                double flat = Math.sqrt(1 - u * u);
                rays[i] = new double[] {Math.cos(a) * flat, u, Math.sin(a) * flat, (1.2 + RANDOM.nextDouble() * 1.4) * s};
            }
            int colour = cfg.shardsColour;
            add(380, (sink, age) -> {
                for (double[] r : rays) {
                    double outer = r[3] * (1 - (1 - age) * (1 - age)) + 0.2, inner = r[3] * age * age;
                    sink.line(x + r[0] * inner, cy + r[1] * inner, z + r[2] * inner, x + r[0] * outer,
                            cy + r[1] * outer, z + r[2] * outer, 0.05f, fade(colour, 1 - age * age));
                }
            });
        }
        if (cfg.pillar && cfg.pillarWho.allows(self)) {
            int colour = cfg.pillarColour;
            add(600, (sink, age) -> {
                double r = 0.5 * s * (1 - age);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4 + age * 3;
                    sink.line(x + Math.cos(a) * r, y, z + Math.sin(a) * r, x + Math.cos(a) * r, y + 9 * s,
                            z + Math.sin(a) * r, 0.09f, fade(colour, 1 - age));
                }
            });
        }
        if (cfg.impact && cfg.impactWho.allows(self)) {
            // never re-flash faster than about once a second
            long now = System.currentTimeMillis();
            if (now - impactStart > 1000) {
                impactStart = now;
                impactStrength = cfg.impactIntensity;
            }
        }
    }

    public static void render(Sink sink) {
        long now = System.currentTimeMillis();
        PIECES.removeIf(p -> now - p.born >= p.life);
        for (Piece p : PIECES) p.drawing.draw(sink, (now - p.born) / (float) p.life);
    }

    public static void clear() {
        PIECES.clear();
        impactStart = 0;
    }

    /** the screen overlay of an impact frame: a dark frame, then a light one, with speed lines */
    public static void impactOverlay(Canvas c) {
        long age = System.currentTimeMillis() - impactStart;
        if (age >= 180 || !Config.data.hits.impact) return;
        float k = impactStrength * (age < 130 ? 1 : (180 - age) / 50f);
        boolean dark = age < 60;
        int w = c.width(), h = c.height();
        c.fill(0, 0, w, h, Math.round(170 * k) << 24 | (dark ? 0 : 0xFFFFFF));
        int ink = Math.round(255 * k) << 24 | (dark ? 0xFFFFFF : 0);
        Random seeded = new Random(impactStart);
        float cx = w / 2f, cy = h / 2f, reach = (float) Math.hypot(cx, cy);
        for (int i = 0; i < 70; i++) {
            double a = seeded.nextDouble() * Math.PI * 2;
            float from = reach * (0.45f + seeded.nextFloat() * 0.3f);
            float thick = 1 + seeded.nextFloat() * 2.5f;
            for (float r = from; r < reach; r += 3) {
                float px = (float) (cx + Math.cos(a) * r), py = (float) (cy + Math.sin(a) * r);
                float t = thick * (r - from) / (reach - from) + 0.5f;
                c.fill(px - t, py - t, px + t, py + t, ink);
            }
        }
    }
}
