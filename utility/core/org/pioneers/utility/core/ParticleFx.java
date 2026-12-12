package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** The player's own vanilla-particle effects for fast movement and hits. */
public final class ParticleFx {
    public record Spawn(double x, double y, double z, double vx, double vy, double vz) {
    }

    /** owner is another player whose shared effect this is, held to our allowance; null for our own settings */
    private record Burst(int due, Config.Emitter e, String owner, double x, double y, double z, double mx, double my,
            double mz, double speed) {
    }

    /** the most particles started in one tick, so a heavy setup cannot stall the game */
    private static final int BUDGET = 8000;
    private static final List<Burst> PENDING = new ArrayList<>();
    private static final Random RANDOM = new Random();
    private static int now, used;

    private ParticleFx() {
    }

    public static void tick(Game game) {
        now++;
        used = 0;
        for (Iterator<Burst> it = PENDING.iterator(); it.hasNext(); ) {
            Burst b = it.next();
            if (b.due > now) continue;
            it.remove();
            emit(game, b.e, b.owner, b.x, b.y, b.z, b.mx, b.my, b.mz, b.speed);
        }
    }

    public static void clear() {
        PENDING.clear();
    }

    private static boolean wants(Config.Emitter e, Config.Trigger trigger, boolean self, boolean weapon, double speed) {
        return Config.data.view.particles && e.enabled && e.trigger == trigger && e.who.allows(self) && (weapon || e.holding == Config.Holding.ANYTHING)
                && speed >= e.minSpeed;
    }

    /**
     * Once per tick per player; (mx, my, mz) is that tick's movement and other is that player's id, or null for
     * ourselves. Another player is shown with the effects they share, or none: ours are shown on us alone.
     */
    public static void velocity(Game game, String other, double x, double y, double z, double mx, double my, double mz,
            boolean weapon) {
        double speed = Math.sqrt(mx * mx + my * my + mz * mz);
        List<Config.Emitter> theirs = other == null ? null : Sync.effects(other);
        if (other != null && theirs == null) return; // your own effects are shown on you alone
        for (Config.Emitter e : theirs == null ? Config.data.particles : theirs) {
            if (wants(e, Config.Trigger.VELOCITY, other == null, weapon, speed) && now % Math.max(1, e.every) == 0) {
                emit(game, e, theirs == null ? null : other, x, y, z, mx, my, mz, speed);
            }
        }
    }

    /** (x, y, z) is the victim's feet; (mx, my, mz) the attacker's movement; other as for velocity */
    public static void hit(Game game, String other, double x, double y, double z, double mx, double my, double mz,
            double speed, boolean weapon) {
        List<Config.Emitter> theirs = other == null ? null : Sync.effects(other);
        if (other != null && theirs == null) return; // your own effects are shown on you alone
        for (Config.Emitter e : theirs == null ? Config.data.particles : theirs) {
            if (!wants(e, Config.Trigger.HIT, other == null, weapon, speed)) continue;
            play(game, e, theirs == null ? null : other, x, y, z, mx, my, mz, speed);
        }
    }

    /** One effect with all its repeats, whatever its conditions. */
    public static void play(Game game, Config.Emitter e, double x, double y, double z, double mx, double my, double mz,
            double speed) {
        play(game, e, null, x, y, z, mx, my, mz, speed);
    }

    private static void play(Game game, Config.Emitter e, String owner, double x, double y, double z, double mx, double my,
            double mz, double speed) {
        emit(game, e, owner, x, y, z, mx, my, mz, speed);
        for (int i = 1; i < e.repeats && PENDING.size() < 400; i++) {
            PENDING.add(new Burst(now + i * Math.max(1, e.delay), e, owner, x, y, z, mx, my, mz, speed));
        }
    }

    private static void emit(Game game, Config.Emitter e, String owner, double x, double y, double z, double mx, double my,
            double mz, double speed) {
        for (Spawn s : plan(e, x, y, z, mx, my, mz, speed, now, RANDOM)) {
            if (used >= BUDGET || owner != null && !Sync.allow(owner)) return;
            used++;
            game.particle(e.particle, s.x, s.y, s.z, s.vx, s.vy, s.vz, e.colour, e.colour2, e.size);
        }
    }

    /** Where the particles of one burst start and how they move. */
    static List<Spawn> plan(Config.Emitter e, double x, double y, double z, double mx, double my, double mz, double speed,
            int tick, Random r) {
        int n = e.count;
        if (e.scale) n = (int) Math.round(n * Math.max(0.5, Math.min(3, speed)));
        n = Math.max(1, Math.min(5000, n));
        y += e.offsetY;
        double len = Math.sqrt(mx * mx + my * my + mz * mz);
        double fx = len < 1e-6 ? 0 : mx / len, fy = len < 1e-6 ? 1 : my / len, fz = len < 1e-6 ? 0 : mz / len;
        // two unit vectors across the movement, for rings that face it
        double ax = Math.abs(fy) < 0.9 ? -fz : 0, ay = Math.abs(fy) < 0.9 ? 0 : fz, az = Math.abs(fy) < 0.9 ? fx : -fy;
        double al = Math.sqrt(ax * ax + ay * ay + az * az);
        ax /= al;
        ay /= al;
        az /= al;
        double bx = fy * az - fz * ay, by = fz * ax - fx * az, bz = fx * ay - fy * ax;
        double phase = Math.toRadians(e.spin) * tick;
        double radius = e.radius, tall = e.height;

        List<Spawn> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            double t = (i + 0.5) / n;
            double angle = phase + 2 * Math.PI * i / n;
            double px = 0, py = 0, pz = 0;
            switch (e.shape) {
                case POINT -> {
                }
                case SPHERE -> {
                    // evenly spread (golden angle)
                    double up = 1 - 2 * t, across = Math.sqrt(1 - up * up), a = phase + i * 2.399963;
                    px = Math.cos(a) * across * radius;
                    py = up * radius;
                    pz = Math.sin(a) * across * radius;
                }
                case BALL -> {
                    double up = 2 * r.nextDouble() - 1, across = Math.sqrt(1 - up * up), a = 2 * Math.PI * r.nextDouble();
                    double d = Math.cbrt(r.nextDouble()) * radius;
                    px = Math.cos(a) * across * d;
                    py = up * d;
                    pz = Math.sin(a) * across * d;
                }
                case RING -> {
                    px = Math.cos(angle) * radius;
                    pz = Math.sin(angle) * radius;
                }
                case FACING_RING -> {
                    px = (ax * Math.cos(angle) + bx * Math.sin(angle)) * radius;
                    py = (ay * Math.cos(angle) + by * Math.sin(angle)) * radius;
                    pz = (az * Math.cos(angle) + bz * Math.sin(angle)) * radius;
                }
                case DISC -> {
                    double d = Math.sqrt(r.nextDouble()) * radius, a = 2 * Math.PI * r.nextDouble();
                    px = Math.cos(a) * d;
                    pz = Math.sin(a) * d;
                }
                case COLUMN -> {
                    double d = Math.sqrt(r.nextDouble()) * radius, a = 2 * Math.PI * r.nextDouble();
                    px = Math.cos(a) * d;
                    py = t * tall;
                    pz = Math.sin(a) * d;
                }
                case SPIRAL -> {
                    double a = phase + t * e.turns * 2 * Math.PI;
                    px = Math.cos(a) * radius;
                    py = t * tall;
                    pz = Math.sin(a) * radius;
                }
                case CONE -> {
                    double a = phase + i * 2.399963;
                    px = Math.cos(a) * radius * t;
                    py = t * tall;
                    pz = Math.sin(a) * radius * t;
                }
                case TRAIL -> {
                    px = -fx * tall * t;
                    py = -fy * tall * t;
                    pz = -fz * tall * t;
                }
                case BOX -> {
                    px = (2 * r.nextDouble() - 1) * radius;
                    py = (2 * r.nextDouble() - 1) * radius;
                    pz = (2 * r.nextDouble() - 1) * radius;
                }
            }

            double ox = px, oy = py, oz = pz;
            double away = Math.sqrt(ox * ox + oy * oy + oz * oz);
            if (away < 1e-6) {
                ox = r.nextGaussian();
                oy = r.nextGaussian();
                oz = r.nextGaussian();
                away = Math.sqrt(ox * ox + oy * oy + oz * oz);
            }
            ox /= away;
            oy /= away;
            oz /= away;
            double vx = 0, vy = 0, vz = 0;
            switch (e.motion) {
                case NONE -> {
                }
                case OUTWARD -> {
                    vx = ox;
                    vy = oy;
                    vz = oz;
                }
                case INWARD -> {
                    vx = -ox;
                    vy = -oy;
                    vz = -oz;
                }
                case UP -> vy = 1;
                case DOWN -> vy = -1;
                case FORWARD -> {
                    vx = fx;
                    vy = fy;
                    vz = fz;
                }
                case BACKWARD -> {
                    vx = -fx;
                    vy = -fy;
                    vz = -fz;
                }
                case SWIRL -> {
                    vx = -oz;
                    vz = ox;
                }
                case RANDOM -> {
                    vx = r.nextGaussian() * 0.6;
                    vy = r.nextGaussian() * 0.6;
                    vz = r.nextGaussian() * 0.6;
                }
            }
            if (e.spread > 0) {
                px += r.nextGaussian() * e.spread / 2;
                py += r.nextGaussian() * e.spread / 2;
                pz += r.nextGaussian() * e.spread / 2;
            }
            out.add(new Spawn(x + px, y + py, z + pz, vx * e.speed, vy * e.speed, vz * e.speed));
        }
        return out;
    }
}
