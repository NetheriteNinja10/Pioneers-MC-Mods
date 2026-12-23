package org.pioneers.renderer.scene;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Scenes at moments of a replay, and what lies between them. Kept apart from Flashback's own timeline: it cannot read
 * a keyframe type it does not know, so ours in there would break replays once this mod was removed.
 */
public final class Timeline {
    public static final class Key {
        public double tick;
        /** Ease into the next key; off holds this one until the next arrives. */
        public boolean blend = true;
        public Scene scene = new Scene();
    }

    public List<Key> keys = new ArrayList<>();

    /** Adds a key, or replaces the one at (very nearly) the same tick. */
    public Key put(double tick, Scene scene) {
        Key key = at(tick);
        if (key == null) {
            key = new Key();
            key.tick = tick;
            keys.add(key);
            keys.sort(Comparator.comparingDouble(k -> k.tick));
        }
        key.scene = scene.copy();
        return key;
    }

    public Key at(double tick) {
        for (Key key : keys) {
            if (Math.abs(key.tick - tick) < 0.75) return key;
        }
        return null;
    }

    /** The scene at a moment. {@code game} says what a value is when a scene leaves it alone. */
    public Scene sample(double tick, java.util.function.Function<Param, Float> game) {
        if (keys.isEmpty()) return new Scene();
        Key before = keys.get(0), after = null;
        for (Key key : keys) {
            if (key.tick <= tick) before = key;
            else {
                after = key;
                break;
            }
        }
        if (after == null || tick <= before.tick || !before.blend) return before.scene;
        float t = (float) ((tick - before.tick) / (after.tick - before.tick));
        t = t * t * (3 - 2 * t);
        return mix(before.scene, after.scene, t, game);
    }

    static Scene mix(Scene a, Scene b, float t, java.util.function.Function<Param, Float> game) {
        Scene out = new Scene();
        for (Param param : Param.values()) {
            Float from = a.values.get(param.name()), to = b.values.get(param.name());
            if (from == null && to == null) continue;
            out.values.put(param.name(), param.mix(from != null ? from : game.apply(param), to != null ? to : game.apply(param), t));
        }
        Set<Integer> ids = new LinkedHashSet<>();
        for (Scene.Lamp lamp : a.lights) ids.add(lamp.id);
        for (Scene.Lamp lamp : b.lights) ids.add(lamp.id);
        for (int id : ids) {
            Scene.Lamp from = a.light(id), to = b.light(id);
            // a light that is in only one of the two fades in or out where it stands
            if (from == null) {
                from = to.copy();
                from.level = 0;
            }
            if (to == null) {
                to = from.copy();
                to.level = 0;
            }
            Scene.Lamp lamp = from.copy();
            lamp.x += (to.x - from.x) * t;
            lamp.y += (to.y - from.y) * t;
            lamp.z += (to.z - from.z) * t;
            lamp.level += (to.level - from.level) * t;
            lamp.color = 0;
            for (int shift = 0; shift <= 16; shift += 8) {
                int c = from.color >> shift & 0xFF, d = to.color >> shift & 0xFF;
                lamp.color |= Math.round(c + (d - c) * t) << shift;
            }
            out.lights.add(lamp);
        }
        return out;
    }
}
