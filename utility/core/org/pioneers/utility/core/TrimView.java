package org.pioneers.utility.core;

import java.util.List;

/** The custom trim of one item group: only what the account has been granted is offered. */
public final class TrimView extends UiView {
    private final Game game;
    private final String title;
    private final OptionList list = new OptionList();
    private float left, width, height;

    public TrimView(Game game, String title, Config.TrimStyle style) {
        this.game = game;
        this.title = title;
        list.bind(style, name -> {
            if (name.startsWith("aura")) return !Sync.auraGranted() || !name.equals("aura") && !style.aura;
            if (!Sync.granted() || !name.equals("enabled") && !style.enabled) return true;
            if (name.startsWith("shade")) return !style.perShade;
            return name.startsWith("colour") && style.perShade;
        }, List.of());
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        width = Math.min(c.width() - 12, 360);
        left = (c.width() - width) / 2;
        height = c.height() - 12;
        c.fill(left - 4, 4, left + width + 4, height + 8, 0xD0101218);
        c.text("Trim: " + title, left + 2, 11, 0xFFFFD45A);
        c.text("For armor trims on this group's items.", left + 2, 23, 0xFF9A9AA8);
        list.render(c, left, 38, width, height - 20, mx, my);
        button(c, left, height - 12, width, 14, "Done", mx, my);
    }

    @Override
    public boolean click(double mx, double my, int button) {
        if (inside(mx, my, left, height - 12, width, 14)) {
            list.commit();
            game.back();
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
