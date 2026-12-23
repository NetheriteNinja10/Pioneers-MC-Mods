package org.pioneers.renderer.scene;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** How one shot is lit: the settings it changes and the lights it adds. Anything not listed follows the game. */
public final class Scene {
    /** {@link Param} name to value. */
    public Map<String, Float> values = new LinkedHashMap<>();
    public List<Lamp> lights = new ArrayList<>();

    /** A light that is only there to be seen: no block, and nothing on the server knows of it. */
    public static final class Lamp {
        public int id;
        public double x, y, z;
        public int color = 0xFFD9A0;
        /** Block light levels, up to 23: how far it reaches. */
        public float level = 14;

        public Lamp copy() {
            Lamp lamp = new Lamp();
            lamp.id = id;
            lamp.x = x;
            lamp.y = y;
            lamp.z = z;
            lamp.color = color;
            lamp.level = level;
            return lamp;
        }
    }

    public Scene copy() {
        Scene copy = new Scene();
        copy.values.putAll(values);
        for (Lamp lamp : lights) copy.lights.add(lamp.copy());
        return copy;
    }

    public boolean isEmpty() {
        return values.isEmpty() && lights.isEmpty();
    }

    public Lamp light(int id) {
        for (Lamp lamp : lights) {
            if (lamp.id == id) return lamp;
        }
        return null;
    }

    public int freeId() {
        int id = 1;
        while (light(id) != null) id++;
        return id;
    }
}
