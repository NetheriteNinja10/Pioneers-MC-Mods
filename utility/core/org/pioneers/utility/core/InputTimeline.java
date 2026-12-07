package org.pioneers.utility.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where inside each client tick keys and buttons went down or up. The behaviour follows Walksy's VisualInputs (MIT);
 * this is an independent implementation.
 */
public final class InputTimeline {
    private record Event(String key, boolean mouse, boolean down, long nanos) {
    }

    private record Tick(long start, long end, List<Event> events) {
    }

    private static final Deque<Tick> TICKS = new ArrayDeque<>();
    private static final List<Event> PENDING = new ArrayList<>();
    private static List<Event> flushed = List.of();
    private static long tickStart = System.nanoTime();

    private InputTimeline() {
    }

    public static synchronized void input(String key, boolean mouse, boolean down) {
        if (!Config.data.inputs.enabled) return;
        PENDING.add(new Event(key, mouse, down, System.nanoTime()));
    }

    /** called at the start of each client tick: what was gathered is what this tick handles */
    public static synchronized void tick() {
        long now = System.nanoTime();
        TICKS.addLast(new Tick(tickStart, now, List.copyOf(PENDING)));
        if (!PENDING.isEmpty()) flushed = List.copyOf(PENDING);
        PENDING.clear();
        tickStart = now;
        while (TICKS.size() > 40) TICKS.removeFirst();
    }

    static synchronized Hud.Size draw(Canvas c, boolean preview) {
        Config.Inputs cfg = Config.data.inputs;
        if (!preview && !cfg.enabled) return Hud.Size.NONE;
        List<Tick> ticks = new ArrayList<>(TICKS);
        ticks = ticks.subList(Math.max(0, ticks.size() - cfg.ticks), ticks.size());
        Map<String, Boolean> lanes = new LinkedHashMap<>();
        for (int i = ticks.size() - 1; i >= 0; i--) {
            for (Event e : ticks.get(i).events) {
                if (lanes.size() < cfg.rows) lanes.putIfAbsent(e.key, e.mouse);
            }
        }
        float label = 46, cell = 10, row = 10;
        float width = label + cfg.ticks * cell, height = cfg.rows * row;
        c.fill(0, 0, width, height, 0x60000000);
        for (int t = 0; t <= cfg.ticks; t++) c.fill(label + t * cell, 0, label + t * cell + 0.5f, height, 0x40FFFFFF);
        int line = 0;
        for (Map.Entry<String, Boolean> lane : lanes.entrySet()) {
            int colour = lane.getValue() ? cfg.mouseColour : cfg.keyColour;
            String name = lane.getKey();
            while (c.textWidth(name) > label - 3 && name.length() > 1) name = name.substring(0, name.length() - 1);
            c.text(name, 2, line * row + 1, colour);
            for (int t = 0; t < ticks.size(); t++) {
                Tick tick = ticks.get(t);
                float x = label + (cfg.ticks - ticks.size() + t) * cell;
                for (Event e : tick.events) {
                    if (!e.key.equals(lane.getKey()) || !e.down && !cfg.releases) continue;
                    float at = Math.clamp((e.nanos - tick.start) / (float) Math.max(1, tick.end - tick.start), 0, 1);
                    float px = x + at * (cell - 1.5f);
                    c.fill(px, line * row + 1, px + 1.5f, line * row + row - 1, e.down ? colour : colour & 0xFFFFFF | 0x70000000);
                }
            }
            line++;
        }
        return new Hud.Size(width, height);
    }

    static synchronized Hud.Size drawFlushed(Canvas c, boolean preview) {
        Config.Inputs cfg = Config.data.inputs;
        if (!preview && (!cfg.enabled || !cfg.flushed)) return Hud.Size.NONE;
        List<String> lines = new ArrayList<>();
        List<Integer> colours = new ArrayList<>();
        for (Event e : flushed) {
            if (!e.down && !cfg.releases) continue;
            lines.add((lines.size() + 1) + ". " + e.key + (e.down ? "" : " up"));
            colours.add(e.mouse ? cfg.mouseColour : cfg.keyColour);
            if (lines.size() == 8) break;
        }
        if (lines.isEmpty()) lines.add("Handled inputs");
        float width = 90;
        c.fill(0, 0, width, lines.size() * 10, 0x60000000);
        for (int i = 0; i < lines.size(); i++) c.text(lines.get(i), 2, i * 10 + 1, i < colours.size() ? colours.get(i) : 0xFFAAAAAA);
        return new Hud.Size(width, lines.size() * 10);
    }
}
