package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.List;

/** The settings menu: pages on the left, the annotated fields of that page on the right. */
public final class MenuView extends UiView {
    private record Page(String name, Object section) {
    }

    private static final int SIDE = 92, TOP = 26;
    private static int page;
    private final Game game;
    private final List<Page> pages = new ArrayList<>();
    private final OptionList list = new OptionList();
    private float left, height;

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
        bind();
    }

    private void add(String name, Object section) {
        pages.add(new Page(name, section));
    }

    public void show(int index) {
        page = Math.floorMod(index, pages.size());
        bind();
    }

    private void bind() {
        List<OptionList.Action> actions = new ArrayList<>();
        switch (pages.get(page).name) {
            case "View & items" -> actions.add(new OptionList.Action("Edit item sizes...", game::openItemSizes));
            case "Velocity FX" -> actions.add(new OptionList.Action("Particle effects...",
                    () -> game.openParticles(Config.Trigger.VELOCITY)));
            case "Hit FX" -> actions.add(new OptionList.Action("Particle effects...",
                    () -> game.openParticles(Config.Trigger.HIT)));
            case "Shield image" -> {
                actions.add(new OptionList.Action("Choose and crop image...", game::openCrop));
                actions.add(new OptionList.Action("Open banner folder", () -> game.openFolder(Config.dir.resolve("banners"))));
            }
            case "Replacements" -> {
                actions.add(new OptionList.Action("Open replace folder", () -> game.openFolder(Config.dir.resolve("replace"))));
                actions.add(new OptionList.Action("Rebuild pack now", game::rebuildReplacements));
            }
            default -> {
            }
        }
        list.bind(pages.get(page).section, name -> false, actions);
    }

    private float pageHeight() {
        return Math.min(15, (height - TOP - 22) / pages.size());
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        float width = Math.min(c.width() - 12, 440);
        left = (c.width() - width) / 2;
        height = c.height() - 12;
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
        list.render(c, left + SIDE + 6, TOP, width - SIDE - 6, height + 4, mx, my);
    }

    @Override
    public boolean click(double mx, double my, int button) {
        float pageH = pageHeight();
        if (inside(mx, my, left, TOP, SIDE, pageH * pages.size())) {
            show((int) ((my - TOP) / pageH));
            return true;
        }
        if (inside(mx, my, left, height - 14, SIDE, 16)) {
            list.commit();
            game.editHud();
            return true;
        }
        return list.click(mx, my, button);
    }

    @Override
    public void drag(double x, double y, double dx, double dy) {
        list.drag(x);
    }

    @Override
    public void release(double x, double y) {
        list.release();
    }

    @Override
    public void scroll(double x, double y, double amount) {
        list.scroll(amount);
    }

    @Override
    public void typed(char ch) {
        list.typed(ch);
    }

    @Override
    public void key(int code) {
        list.key(code);
    }

    @Override
    public boolean typing() {
        return list.typing();
    }

    @Override
    public void closed() {
        list.commit();
        super.closed();
    }
}
