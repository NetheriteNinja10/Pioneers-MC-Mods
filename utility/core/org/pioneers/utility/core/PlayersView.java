package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.List;

/** Hide the cosmetics of particular players. */
public final class PlayersView extends UiView {
    private static final int ROW = 18;
    private final Game game;
    private int scroll;
    private float left, width, height;

    public PlayersView(Game game) {
        this.game = game;
    }

    private record Line(String id, String name) {
    }

    private List<Line> lines() {
        List<Line> out = new ArrayList<>();
        List<String> here = new ArrayList<>();
        for (Game.Other other : game.players()) {
            String id = other.uuid().replace("-", "").toLowerCase();
            here.add(id);
            out.add(new Line(id, other.name()));
        }
        for (String id : Config.data.sync.hidden) {
            if (!here.contains(id)) out.add(new Line(id, id.substring(0, Math.min(12, id.length())) + "... (not here)"));
        }
        return out;
    }

    private int rows() {
        return Math.max(1, (int) ((height - 36) / ROW));
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        width = Math.min(c.width() - 12, 300);
        left = (c.width() - width) / 2;
        height = c.height() - 12;
        c.fill(left - 4, 4, left + width + 4, height + 8, 0xD0101218);
        c.text("Other players' cosmetics", left + 2, 11, 0xFFFFD45A);
        List<Line> lines = lines();
        for (int i = 0; i < rows() && i + scroll < lines.size(); i++) {
            Line line = lines.get(i + scroll);
            float y = 26 + i * ROW;
            boolean hidden = Config.data.sync.hidden.contains(line.id);
            c.fill(left, y, left + width, y + ROW - 2, 0x18FFFFFF);
            c.text(line.name, left + 4, y + 4, hidden ? 0xFF808080 : 0xFFFFFFFF);
            button(c, left + width - 60, y + 1, 60, 14, hidden ? "Hidden" : "Shown", mx, my);
        }
        if (lines.isEmpty()) c.text("No other players here.", left + 4, 30, 0xFF9AA4B8);
    }

    @Override
    public boolean click(double mx, double my, int button) {
        List<Line> lines = lines();
        for (int i = 0; i < rows() && i + scroll < lines.size(); i++) {
            if (inside(mx, my, left + width - 60, 26 + i * ROW + 1, 60, 14)) {
                String id = lines.get(i + scroll).id;
                if (!Config.data.sync.hidden.remove(id)) Config.data.sync.hidden.add(id);
                return true;
            }
        }
        return false;
    }

    @Override
    public void scroll(double x, double y, double amount) {
        scroll = Math.max(0, Math.min(Math.max(0, lines().size() - rows()), scroll - (int) Math.signum(amount)));
    }
}
