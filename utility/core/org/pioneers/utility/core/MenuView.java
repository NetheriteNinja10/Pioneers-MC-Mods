package org.pioneers.utility.core;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/** The settings menu: pages on the left, the annotated fields of that page on the right. */
public final class MenuView extends UiView {
    private record Page(String name, Object section) {
    }

    private record Row(Object owner, Field field, Opt opt) {
    }

    private record Action(String label, Runnable run) {
    }

    private static final int ROW = 18, SIDE = 92, TOP = 26;
    private static int page;
    private final Game game;
    private final List<Page> pages = new ArrayList<>();
    private float scroll;
    private Row dragging;
    private int channel;
    private float left, listX, listW, height;

    public MenuView(Game game) {
        this.game = game;
        Config.Data d = Config.data;
        add("Reach", d.reach);
        add("View & items", d.view);
        add("Crosshair", d.crosshair);
        add("Inventory HUD", d.inventory);
        add("Armour HUD", d.armour);
        add("Potion HUD", d.potions);
        add("Warnings", d.warnings);
        add("Input visualizer", d.inputs);
        add("Velocity FX", d.velocity);
        add("Hit FX", d.hits);
        add("Totem chams", d.chams);
        add("Shield image", d.banner);
        add("Optimizers", d.optimizers);
        add("Fixes", d.fixes);
        add("Replacements", d.replacements);
    }

    private void add(String name, Object section) {
        pages.add(new Page(name, section));
    }

    public void show(int index) {
        page = Math.floorMod(index, pages.size());
        scroll = 0;
    }

    private List<Row> rows() {
        List<Row> rows = new ArrayList<>();
        Object section = pages.get(page).section;
        for (Field field : section.getClass().getFields()) {
            Opt opt = field.getAnnotation(Opt.class);
            if (opt != null) rows.add(new Row(section, field, opt));
        }
        return rows;
    }

    private List<Action> actions() {
        List<Action> actions = new ArrayList<>();
        switch (pages.get(page).name) {
            case "View & items" -> actions.add(new Action("Edit item sizes...", game::openItemSizes));
            case "Shield image" -> {
                actions.add(new Action("Choose and crop image...", game::openCrop));
                actions.add(new Action("Open banner folder", () -> game.openFolder(Config.dir.resolve("banners"))));
            }
            case "Replacements" -> {
                actions.add(new Action("Open replace folder", () -> game.openFolder(Config.dir.resolve("replace"))));
                actions.add(new Action("Rebuild pack now", game::rebuildReplacements));
            }
            default -> {
            }
        }
        return actions;
    }

    private float pageHeight() {
        return Math.min(15, (height - TOP - 22) / pages.size());
    }

    private float rowHeight(Row row) {
        return ROW + (row.opt.note().isEmpty() ? 0 : 9);
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        float width = Math.min(c.width() - 12, 440);
        left = (c.width() - width) / 2;
        height = c.height() - 12;
        listX = left + SIDE + 6;
        listW = width - SIDE - 6;
        c.fill(left - 4, 4, left + width + 4, 4 + height + 4, 0xD0101218);
        c.text("Pioneers Utility", left + 2, 11, 0xFFFFD45A);

        float pageH = pageHeight();
        for (int i = 0; i < pages.size(); i++) {
            float y = TOP + i * pageH;
            if (i == page) c.fill(left, y, left + SIDE, y + pageH - 1, 0xFF46506A);
            else if (inside(mx, my, left, y, SIDE, pageH)) c.fill(left, y, left + SIDE, y + pageH - 1, 0x60FFFFFF);
            c.text(pages.get(i).name, left + 4, y + (pageH - 9) / 2 + 1, 0xFFFFFFFF);
        }
        button(c, left, height - 14, SIDE, 16, "Edit HUD layout", mx, my);

        float y = TOP - scroll;
        for (Row row : rows()) {
            float h = rowHeight(row);
            if (y >= TOP - 1 && y + h <= height + 4) renderRow(c, row, y, mx, my);
            y += h;
        }
        for (Action action : actions()) {
            if (y >= TOP - 1 && y + ROW <= height + 4) button(c, listX, y + 1, listW, ROW - 2, action.label, mx, my);
            y += ROW;
        }
    }

    private void renderRow(Canvas c, Row row, float y, int mx, int my) {
        float h = rowHeight(row);
        c.fill(listX, y, listX + listW, y + h - 1, inside(mx, my, listX, y, listW, h) ? 0x30FFFFFF : 0x18FFFFFF);
        c.text(row.opt.value(), listX + 4, y + 5, 0xFFFFFFFF);
        String blocked = row.owner instanceof Config.Optimizers && row.field.getName().equals("crystal")
                ? ServerPolicy.crystalReason() : null;
        if (blocked != null) c.text(blocked, listX + 4, y + 15, 0xFFFF6060);
        else if (!row.opt.note().isEmpty()) c.text(row.opt.note(), listX + 4, y + 15, 0xFF9AA4B8);
        float ctlW = 110, x = listX + listW - ctlW - 2;
        Object value = get(row);
        if (value instanceof Boolean on) {
            if (blocked != null) on = false;
            c.fill(x + 70, y + 2, x + ctlW, y + 15, on ? 0xFF2E9E55 : 0xFF6A3038);
            c.text(on ? "ON" : "OFF", x + 90 - c.textWidth(on ? "ON" : "OFF") / 2f, y + 5, 0xFFFFFFFF);
        } else if (value instanceof Enum<?> e) {
            button(c, x, y + 2, ctlW, 13, e.name().replace('_', ' '), mx, my);
        } else if (row.opt.colour()) {
            int argb = (Integer) value;
            int[] parts = {argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24};
            int[] tint = {0xFFD04040, 0xFF40B040, 0xFF4070E0, 0xFFBBBBBB};
            float sw = (ctlW - 16) / 4;
            for (int i = 0; i < 4; i++) {
                c.fill(x + i * sw, y + 4, x + i * sw + sw - 2, y + 13, 0xFF202020);
                c.fill(x + i * sw, y + 4, x + i * sw + (sw - 2) * parts[i] / 255f, y + 13, tint[i]);
            }
            c.fill(x + ctlW - 13, y + 2, x + ctlW, y + 15, argb | 0xFF000000);
        } else if (value instanceof Number n) {
            float t = (n.floatValue() - row.opt.min()) / (row.opt.max() - row.opt.min());
            c.fill(x, y + 2, x + ctlW, y + 15, 0xFF202430);
            c.fill(x, y + 2, x + ctlW * Math.clamp(t, 0f, 1f), y + 15, 0xFF4A6FB0);
            String text = value instanceof Integer ? value.toString() : String.format("%.2f", n.floatValue());
            c.text(text, x + (ctlW - c.textWidth(text)) / 2, y + 5, 0xFFFFFFFF);
        }
    }

    private static Object get(Row row) {
        try {
            return row.field.get(row.owner);
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
    }

    private static void set(Row row, Object value) {
        try {
            row.field.set(row.owner, value);
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
    }

    @Override
    public boolean click(double mx, double my, int button) {
        float pageH = pageHeight();
        if (inside(mx, my, left, TOP, SIDE, pageH * pages.size())) {
            show((int) ((my - TOP) / pageH));
            return true;
        }
        if (inside(mx, my, left, height - 14, SIDE, 16)) {
            game.editHud();
            return true;
        }
        float y = TOP - scroll;
        for (Row row : rows()) {
            float h = rowHeight(row);
            if (y >= TOP - 1 && y + h <= height + 4 && inside(mx, my, listX, y, listW, h)) {
                press(row, mx, button);
                return true;
            }
            y += h;
        }
        for (Action action : actions()) {
            if (inside(mx, my, listX, y, listW, ROW)) {
                action.run.run();
                return true;
            }
            y += ROW;
        }
        return false;
    }

    private void press(Row row, double mx, int button) {
        float x = listX + listW - 112;
        Object value = get(row);
        if (value instanceof Boolean on) {
            set(row, !on);
        } else if (value instanceof Enum<?> e) {
            Object[] all = e.getDeclaringClass().getEnumConstants();
            set(row, all[Math.floorMod(e.ordinal() + (button == 1 ? -1 : 1), all.length)]);
        } else if (mx >= x) {
            dragging = row;
            channel = Math.clamp((int) ((mx - x) / (94f / 4)), 0, 3);
            setFrom(row, mx);
        }
    }

    private void setFrom(Row row, double mx) {
        float x = listX + listW - 112;
        if (row.opt.colour()) {
            float sw = 94f / 4;
            int v = Math.round(255 * (float) Math.clamp((mx - x - channel * sw) / (sw - 2), 0, 1));
            int shift = new int[] {16, 8, 0, 24}[channel];
            set(row, (Integer) get(row) & ~(255 << shift) | v << shift);
            return;
        }
        float t = (float) Math.clamp((mx - x) / 110, 0, 1);
        float v = row.opt.min() + t * (row.opt.max() - row.opt.min());
        v = Math.round(v / row.opt.step()) * row.opt.step();
        if (row.field.getType() == int.class) set(row, Math.round(v));
        else set(row, v);
    }

    @Override
    public void drag(double x, double y, double dx, double dy) {
        if (dragging != null) setFrom(dragging, x);
    }

    @Override
    public void release(double x, double y) {
        dragging = null;
    }

    @Override
    public void scroll(double x, double y, double amount) {
        float total = actions().size() * ROW;
        for (Row row : rows()) total += rowHeight(row);
        scroll = (float) Math.clamp(scroll - amount * ROW, 0, Math.max(0, total - (height - TOP) + ROW));
    }
}
