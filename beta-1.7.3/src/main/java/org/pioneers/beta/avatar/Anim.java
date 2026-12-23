package org.pioneers.beta.avatar;

import java.util.ArrayList;
import java.util.List;

/** One animation of a model, and where its playing has got to. */
final class Anim {
    record Key(float time, float[] before, float[] after, String smoothing) {
    }

    record Track(Part part, List<Key> rotation, List<Key> position, List<Key> scale) {
    }

    enum Loop {
        ONCE, HOLD, LOOP
    }

    final String name;
    final float length;
    Loop loop;
    final List<Track> tracks = new ArrayList<>();
    boolean playing, paused;
    float time, speed = 1, blend = 1;

    Anim(String name, float length, Loop loop) {
        this.name = name;
        this.length = length;
        this.loop = loop;
    }

    void play() {
        if (!playing) time = 0;
        playing = true;
        paused = false;
    }

    void stop() {
        playing = false;
        paused = false;
        time = 0;
    }

    /** moves on by so many seconds and adds its offsets to its parts */
    void advance(float seconds) {
        if (!playing) return;
        if (!paused) time += seconds * speed;
        if (length > 0) {
            if (loop == Loop.LOOP) {
                time %= length;
                if (time < 0) time += length;
            } else if (time >= length || time < 0) {
                time = Math.max(0, Math.min(time, length));
                if (loop == Loop.ONCE) {
                    stop();
                    return;
                }
            }
        }
        for (Track track : tracks) {
            float[] r = sample(track.rotation, time);
            if (r != null) for (int i = 0; i < 3; i++) track.part.animRot[i] += r[i] * blend;
            float[] p = sample(track.position, time);
            if (p != null) for (int i = 0; i < 3; i++) track.part.animPos[i] += p[i] * blend;
            float[] s = sample(track.scale, time);
            if (s != null) for (int i = 0; i < 3; i++) track.part.animScale[i] *= 1 + (s[i] - 1) * blend;
        }
    }

    private static float[] sample(List<Key> keys, float time) {
        if (keys.isEmpty()) return null;
        int next = 0;
        while (next < keys.size() && keys.get(next).time <= time) next++;
        if (next == 0) return keys.get(0).before;
        if (next == keys.size()) return keys.get(next - 1).after;
        Key a = keys.get(next - 1), b = keys.get(next);
        if ("step".equals(a.smoothing)) return a.after;
        float t = (time - a.time) / Math.max(1e-6f, b.time - a.time);
        float[] out = new float[3];
        boolean curved = "catmullrom".equals(a.smoothing) || "catmullrom".equals(b.smoothing);
        float[] p0 = next >= 2 ? keys.get(next - 2).after : a.after;
        float[] p3 = next + 1 < keys.size() ? keys.get(next + 1).before : b.before;
        for (int i = 0; i < 3; i++) {
            float p1 = a.after[i], p2 = b.before[i];
            out[i] = !curved ? p1 + (p2 - p1) * t
                    : 0.5f * (2 * p1 + (p2 - p0[i]) * t + (2 * p0[i] - 5 * p1 + 4 * p2 - p3[i]) * t * t
                    + (3 * p1 - p0[i] - 3 * p2 + p3[i]) * t * t * t);
        }
        return out;
    }
}
