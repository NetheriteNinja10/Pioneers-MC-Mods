package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who is talking in Simple Voice Chat, as a list on the screen. Behaves like Voice Chat Visualizer by Maciej
 * Borkowski (MIT), written here from a description of what it does. Sound arrives on the voice thread.
 */
public final class Voice {
    private static final class Speaker {
        volatile long first, last;
        volatile float level;
        volatile boolean whisper;
        volatile float distance;
        /** the shape of the last packet, -1 to 1; replaced whole, never changed */
        volatile float[] wave;
    }

    private record Row(UUID id, String name, float alpha, float appear, float level, boolean whisper, float distance, long first,
            float[] wave, long last) {
    }

    private static final Map<UUID, Speaker> SPEAKERS = new ConcurrentHashMap<>();
    /** set by the running game, for the player's own voice; here because the plugin class needs the voice mod */
    static volatile java.util.function.Supplier<String> self = () -> null;

    private Voice() {
    }

    /** a packet of 16 bit audio from a player */
    public static void heard(UUID id, boolean whisper, float distance, short[] audio) {
        if (id == null) return;
        long now = System.currentTimeMillis();
        float raw = level(audio);
        Speaker s = SPEAKERS.computeIfAbsent(id, k -> new Speaker());
        if (now - s.last > 500) {
            s.first = now;
            s.level = raw;
        } else {
            // quick to rise, slow to fall
            s.level += (raw - s.level) * (raw > s.level ? 0.5f : 0.2f);
        }
        s.wave = shape(audio);
        s.last = now;
        s.whisper = whisper;
        s.distance = distance;
    }

    static float level(short[] audio) {
        if (audio == null || audio.length == 0) return 0;
        double sum = 0;
        for (short sample : audio) {
            double v = sample / 32768.0;
            sum += v * v;
        }
        return (float) Math.min(1, Math.sqrt(sum / audio.length) * 3.2);
    }

    public static void clear() {
        SPEAKERS.clear();
    }

    /** how visible a speaker still is, 1 while speaking */
    private static float alpha(Config.Voice cfg, Speaker s, long now) {
        long since = now - s.last - cfg.speakingTimeoutMs - cfg.holdMs;
        float out = since <= 0 ? 1 : cfg.fadeOutMs <= 0 ? 0 : 1 - since / (float) cfg.fadeOutMs;
        float in = cfg.fadeInMs <= 0 ? 1 : (now - s.first) / (float) cfg.fadeInMs;
        return Math.max(0, Math.min(1, Math.min(in, out)));
    }

    private static final int POINTS = 96;
    /** samples shown at once: 12.5 ms of 48 kHz audio, a few swings of a speaking voice */
    private static final int SPAN = 600;

    /**
     * A stretch of the packet as the line draws it. It starts where the sound next rises through zero, as an
     * oscilloscope would, so a steady tone stands still instead of jumping about.
     */
    private static float[] shape(short[] audio) {
        float[] out = new float[POINTS];
        if (audio == null || audio.length == 0) return out;
        int span = Math.min(SPAN, audio.length), start = 0;
        for (int i = 1; i <= audio.length - span; i++) {
            if (audio[i - 1] < 0 && audio[i] >= 0) {
                start = i;
                break;
            }
        }
        for (int p = 0; p < POINTS; p++) {
            int from = start + p * span / POINTS, to = Math.max(from + 1, start + (p + 1) * span / POINTS);
            float sum = 0;
            for (int i = from; i < to; i++) sum += audio[i];
            out[p] = sum / (to - from) / 32768f;
        }
        return out;
    }

    /** the sound itself; it settles to a flat line when packets stop */
    private static void scope(Canvas c, float x, float y, int w, int h, float[] wave, long last, float gain, int colour) {
        long silent = System.currentTimeMillis() - last;
        float keep = silent <= 40 ? 1 : Math.max(0, 1 - (silent - 40) / 120f);
        float step = Math.max(c.pixel(), 0.25f), thick = Math.max(step, 0.6f);
        float mid = y + h / 2f, reach = h / 2f - thick / 2;
        int columns = Math.round(w / step);
        float previous = mid;
        for (int i = 0; i < columns; i++) {
            float v = wave == null ? 0 : wave[i * wave.length / columns] * gain * keep;
            float at = mid - reach * Math.max(-1, Math.min(1, v));
            float from = i == 0 ? at : previous;
            c.fill(x + i * step, Math.min(from, at) - thick / 2, x + (i + 1) * step, Math.max(from, at) + thick / 2, colour);
            previous = at;
        }
    }

    private static List<Row> rows(Game game, boolean preview) {
        Config.Voice cfg = Config.data.voice;
        List<Row> rows = new ArrayList<>();
        long now = System.currentTimeMillis();
        if (preview) {
            String[] names = {"Steve", "Alex", "Notch", "Whisperer"};
            for (int i = 0; i < 4; i++) {
                float level = (float) Math.max(0.05, 0.4 + 0.45 * Math.sin(now / 260.0 + i * 1.3));
                float[] wave = new float[POINTS];
                for (int p = 0; p < POINTS; p++) {
                    double t = p / 9.0 + now / 90.0 + i;
                    wave[p] = (float) (level * 0.3 * (Math.sin(t) + 0.5 * Math.sin(t * 2.7 + now / 70.0)));
                }
                rows.add(new Row(new UUID(0, i), names[i], 1, 1, level, i == 3, 4 + i * 3, i, wave, now));
            }
            return rows;
        }
        SPEAKERS.entrySet().removeIf(e -> now - e.getValue().last
                > cfg.speakingTimeoutMs + cfg.holdMs + cfg.fadeOutMs + 250);
        String self = game.playerId();
        for (Map.Entry<UUID, Speaker> e : SPEAKERS.entrySet()) {
            Speaker s = e.getValue();
            float alpha = alpha(cfg, s, now);
            if (alpha <= 0) continue;
            String id = e.getKey().toString();
            if (!cfg.showSelf && id.replace("-", "").equals(self)) continue;
            // only real players: radios and other sound sources have no entry in the player list
            String name = game.nameOf(id);
            if (name == null) continue;
            float appear = cfg.fadeInMs <= 0 ? 1 : Math.min(1, (now - s.first) / (float) cfg.fadeInMs);
            rows.add(new Row(e.getKey(), name, alpha, appear, s.level, s.whisper, s.distance, s.first, s.wave, s.last));
        }
        Comparator<Row> order = switch (cfg.sort) {
            case DISTANCE -> Comparator.comparingDouble(Row::distance);
            case ALPHABETICAL -> Comparator.comparing(r -> r.name.toLowerCase(Locale.ROOT));
            case RECENT -> Comparator.comparingLong(Row::first);
        };
        rows.sort(order.thenComparing(Row::id));
        return rows;
    }

    private static int fade(int rgb, float alpha) {
        return Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb & 0xFFFFFF;
    }

    /** The HUD element: one row for each speaker. */
    static Hud.Size draw(Canvas c, Game game, boolean preview) {
        Config.Voice cfg = Config.data.voice;
        if (!preview && (!cfg.enabled || cfg.hideWhenChatOpen && game.chatOpen())) return Hud.Size.NONE;
        List<Row> rows = rows(game, preview);
        if (rows.isEmpty()) return Hud.Size.NONE;
        int hidden = Math.max(0, rows.size() - cfg.maxEntries);
        if (hidden > 0) rows = rows.subList(0, cfg.maxEntries);

        int pad = cfg.innerPadding, gap = Math.max(2, pad);
        int icon = cfg.showFace ? cfg.iconSize : 0;
        int textHeight = cfg.showName ? Math.round(9 * cfg.nameScale) : 0;
        int content = Math.max(icon, textHeight);
        int indicatorW = 0, indicatorH = 0;
        if (cfg.showIndicator) {
            indicatorW = switch (cfg.indicator) {
                case WAVE -> cfg.followAudio ? cfg.waveWidth : cfg.iconSize + 6;
                case BARS -> Math.max(6, Math.round(cfg.iconSize * 0.7f));
                case DOT -> Math.max(6, Math.round(cfg.iconSize * 0.6f));
            };
            indicatorH = Math.max(6, Math.round(cfg.iconSize * 0.62f));
            // a shape needs more height than a level does
            if (cfg.indicator == Config.Indicator.WAVE && cfg.followAudio) indicatorH = Math.max(10, cfg.iconSize);
            content = Math.max(content, indicatorH);
        }
        int rowH = content + 2 * pad;

        List<String> labels = new ArrayList<>();
        List<Integer> widths = new ArrayList<>();
        int widest = 0;
        for (Row row : rows) {
            String label = "";
            if (cfg.showName) {
                label = row.name;
                if (cfg.distance == Config.VoiceDistance.BLOCKS && row.distance > 0.01f) label += " " + Math.round(row.distance) + "m";
                if (c.textWidth(label) > cfg.maxNameWidth) {
                    while (!label.isEmpty() && c.textWidth(label + "...") > cfg.maxNameWidth) label = label.substring(0, label.length() - 1);
                    label += "...";
                }
            }
            labels.add(label);
            int width = pad;
            for (int part : new int[] {icon, cfg.showName ? Math.round(c.textWidth(label) * cfg.nameScale) : 0, indicatorW}) {
                if (part > 0) width += part + (width > pad ? gap : 0);
            }
            width += pad;
            widths.add(width);
            widest = Math.max(widest, width);
        }

        int height = rows.size() * rowH + (rows.size() - 1) * cfg.entrySpacing;
        int overflowH = hidden > 0 ? 10 : 0;
        boolean up = cfg.stack == Config.VoiceStack.UP;
        boolean right = cfg.alignment == Config.VoiceAlign.RIGHT;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            float y = up ? overflowH + height - rowH - i * (rowH + cfg.entrySpacing) : i * (rowH + cfg.entrySpacing);
            float x = right ? widest - widths.get(i) : 0;
            if (cfg.slideIn && cfg.fadeInMs > 0) x += (right ? 1 : -1) * Math.round((1 - row.appear) * 12);
            row(c, cfg, row, labels.get(i), x, y, widths.get(i), rowH, icon, indicatorW, indicatorH);
        }
        if (hidden > 0) {
            String more = "+" + hidden;
            float x = right ? widest - pad - c.textWidth(more) : pad;
            c.text(more, x, up ? 0 : height + 2, fade(cfg.nameColour, 0.85f));
        }
        return new Hud.Size(widest, height + overflowH);
    }

    private static void row(Canvas c, Config.Voice cfg, Row row, String label, float x, float y, int w, int h, int icon,
            int indicatorW, int indicatorH) {
        float alpha = row.alpha;
        int pad = cfg.innerPadding, gap = Math.max(2, pad), radius = Math.min(cfg.cornerRadius, h / 2);
        if (cfg.background) rounded(c, x, y, w, h, radius, fade(cfg.backgroundColour, cfg.backgroundOpacity * alpha), true);
        if (cfg.border) rounded(c, x, y, w, h, radius, fade(cfg.borderColour, alpha), false);
        float at = x + pad;
        if (icon > 0) {
            c.face(row.id.toString(), at, y + (h - icon) / 2f, icon, fade(0xFFFFFF, alpha));
            at += icon + gap;
        }
        if (cfg.showName) {
            c.push(at, y + (h - 8 * cfg.nameScale) / 2f, cfg.nameScale);
            c.text(label, 0, 0, fade(cfg.nameColour, Math.max(alpha, 0.02f)));
            c.pop();
            at += Math.round(c.textWidth(label) * cfg.nameScale) + gap;
        }
        if (indicatorW > 0) {
            boolean whisper = cfg.whisperDistinct && row.whisper;
            int colour = fade(whisper ? cfg.whisperColour : cfg.speakingColour, alpha * (whisper ? cfg.whisperDim : 1));
            float level = Math.min(1, row.level * cfg.sensitivity);
            float top = y + (h - indicatorH) / 2f;
            if (cfg.indicator == Config.Indicator.WAVE && cfg.followAudio) {
                // speech rarely passes a third of full scale
                scope(c, at, top, indicatorW, indicatorH, row.wave, row.last, 3 * cfg.sensitivity, colour);
            } else {
                indicator(c, cfg.indicator, at, top, indicatorW, indicatorH, level, colour);
            }
        }
    }

    private static void indicator(Canvas c, Config.Indicator style, float x, float y, int w, int h, float level, int colour) {
        long now = System.currentTimeMillis() % 1_000_000L;
        switch (style) {
            case WAVE -> {
                float mid = y + h / 2f;
                float amp = (h / 2f - 1) * (0.2f + 0.8f * level);
                double freq = Math.PI * 4 / w, t = now / 130.0;
                int last = 0;
                for (int i = 0; i < w; i++) {
                    int at = (int) Math.round(mid + amp * Math.sin(t + i * freq));
                    int from = i == 0 ? at : last;
                    c.fill(x + i, Math.min(from, at), x + i + 1, Math.max(from, at) + 1, colour);
                    last = at;
                }
            }
            case BARS -> {
                int bar = Math.max(1, (w - 3) / 4);
                for (int i = 0; i < 4; i++) {
                    double v = level * (0.45 + 0.55 * Math.abs(Math.sin(now / 150.0 + i * 0.7)));
                    int tall = Math.max(2, (int) Math.round(h * (0.18 + 0.82 * v)));
                    c.fill(x + i * (bar + 1), y + h - tall, x + i * (bar + 1) + bar, y + h, colour);
                }
            }
            case DOT -> {
                double pulse = 0.5 + 0.5 * Math.sin(now / 170.0);
                double size = (0.45 + 0.55 * level) * (0.7 + 0.3 * pulse);
                int side = Math.max(2, (int) Math.round(Math.min(w, h) * size));
                float left = x + (w - side) / 2f, top = y + (h - side) / 2f;
                c.fill(left, top, left + side, top + side, colour);
            }
        }
    }

    /** a rectangle with rounded corners, filled or only its outline */
    private static void rounded(Canvas c, float x, float y, int w, int h, int radius, int argb, boolean filled) {
        if (argb >>> 24 == 0) return;
        for (int row = 0; row < h; row++) {
            int from = Math.min(row, h - 1 - row);
            int inset = 0;
            if (from < radius) {
                double dy = radius - from - 0.5;
                inset = (int) Math.round(radius - Math.sqrt(Math.max(0, radius * radius - dy * dy)));
            }
            if (filled || row == 0 || row == h - 1) {
                c.fill(x + inset, y + row, x + w - inset, y + row + 1, argb);
            } else {
                int step = 1;
                if (from < radius) {
                    double dy = radius - from + 0.5;
                    int above = (int) Math.round(radius - Math.sqrt(Math.max(0, radius * radius - dy * dy)));
                    step = Math.max(1, above - inset);
                }
                c.fill(x + inset, y + row, x + inset + step, y + row + 1, argb);
                c.fill(x + w - inset - step, y + row, x + w - inset, y + row + 1, argb);
            }
        }
    }
}
