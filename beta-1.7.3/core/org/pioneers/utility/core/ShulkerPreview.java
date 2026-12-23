package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What is in the shulker box under the mouse, drawn where its tooltip would be. */
public final class ShulkerPreview {
    private static final int CELL = 18, ACROSS = 9, TOTALS_ACROSS = 3;

    private ShulkerPreview() {
    }

    private static final class Total {
        final Object handle;
        final int limit;
        int count;

        Total(Object handle, int limit) {
            this.handle = handle;
            this.limit = limit;
        }
    }

    /** "75", or as stacks "1×64+11"; things that stack to one are only counted. */
    static String amount(int count, int limit, boolean stacks) {
        if (!stacks || limit <= 1 || count < limit) return Integer.toString(count);
        int extra = count % limit;
        return count / limit + "×" + limit + (extra == 0 ? "" : "+" + extra);
    }

    /** slots are the box's 27 in order; limits the largest stack each of them can be */
    public static void draw(Canvas c, List<Game.Stack> slots, int[] limits, String title, int mx, int my) {
        Config.Shulker cfg = Config.data.shulker;
        Map<String, Total> totals = new LinkedHashMap<>();
        for (int i = 0; i < slots.size(); i++) {
            Game.Stack s = slots.get(i);
            if (s.empty()) continue;
            int limit = limits[i];
            totals.computeIfAbsent(s.id() + " " + s.name(), k -> new Total(s.handle(), limit)).count += s.count();
        }
        List<Total> sorted = new ArrayList<>(totals.values());
        sorted.sort(Comparator.comparingInt((Total t) -> t.count).reversed());

        boolean exact = cfg.show == Config.ShulkerShow.EVERY_SLOT;
        float w, h, column = 0;
        if (exact) {
            w = ACROSS * CELL;
            h = (slots.size() + ACROSS - 1) / ACROSS * CELL;
        } else {
            for (Total t : sorted) column = Math.max(column, CELL + c.textWidth(amount(t.count, t.limit, cfg.stacks)) + 6);
            int across = Math.min(TOTALS_ACROSS, Math.max(1, sorted.size()));
            w = sorted.isEmpty() ? c.textWidth("Empty") : column * across;
            h = sorted.isEmpty() ? 10 : (sorted.size() + across - 1) / across * CELL;
        }
        w = Math.max(w, c.textWidth(title)) + 8;
        h += 18;

        float x = mx + 12, y = my - 12;
        if (x + w > c.width() - 2) x = mx - 12 - w;
        x = Math.max(2, x);
        y = Math.max(2, Math.min(y, c.height() - h - 2));

        c.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF5A3F8C);
        c.fill(x, y, x + w, y + h, 0xF5120F1A);
        c.text(title, x + 4, y + 4, 0xFFFFFFFF);
        float top = y + 15;
        if (exact) {
            for (int i = 0; i < slots.size(); i++) {
                float sx = x + 4 + i % ACROSS * CELL, sy = top + i / ACROSS * CELL;
                c.fill(sx, sy, sx + CELL - 1, sy + CELL - 1, 0x30FFFFFF);
                if (!slots.get(i).empty()) c.item(slots.get(i).handle(), sx + 1, sy + 1, true);
            }
        } else if (sorted.isEmpty()) {
            c.text("Empty", x + 4, top + 1, 0xFF9A9AA8);
        } else {
            for (int i = 0; i < sorted.size(); i++) {
                Total t = sorted.get(i);
                float sx = x + 4 + i % TOTALS_ACROSS * column, sy = top + i / TOTALS_ACROSS * CELL;
                c.item(t.handle, sx, sy, false);
                c.text(amount(t.count, t.limit, cfg.stacks), sx + CELL, sy + 4, 0xFFE8E8F0);
            }
        }
    }
}
