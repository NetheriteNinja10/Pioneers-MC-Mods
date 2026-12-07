package org.pioneers.utility.core;

/** Drag HUD elements around; scroll over one to scale it. */
public final class HudEditorView extends UiView {
    private Hud.Element held;
    private float grabX, grabY;
    private Canvas canvas;

    @Override
    public boolean transparent() {
        return true;
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        canvas = c;
        String help = "Drag to move, scroll to resize, R resets all, Esc saves";
        c.text(help, (c.width() - c.textWidth(help)) / 2f, c.height() / 2f - 40, 0xFFFFD45A);
        for (Hud.Element e : Hud.elements()) {
            float[] box = Hud.box(c, e, e.measure(c, true));
            boolean hover = inside(mx, my, box[0], box[1], box[2], box[3]);
            c.fill(box[0] - 1, box[1] - 1, box[0] + box[2] + 1, box[1] + box[3] + 1,
                    e == held || hover ? 0x6055AAFF : 0x30FFFFFF);
            Hud.draw(c, e, true);
            if (hover) c.text(e.title(), mx + 8, my - 8, 0xFFFFFFFF);
        }
    }

    private Hud.Element at(double mx, double my) {
        if (canvas == null) return null;
        var elements = Hud.elements();
        for (int i = elements.size() - 1; i >= 0; i--) {
            Hud.Element e = elements.get(i);
            float[] box = Hud.box(canvas, e, e.measure(canvas, true));
            if (inside(mx, my, box[0], box[1], Math.max(box[2], 8), Math.max(box[3], 8))) {
                grabX = (float) mx - box[0];
                grabY = (float) my - box[1];
                return e;
            }
        }
        return null;
    }

    @Override
    public boolean click(double x, double y, int button) {
        held = at(x, y);
        return held != null;
    }

    @Override
    public void drag(double x, double y, double dx, double dy) {
        if (held == null) return;
        float[] box = Hud.box(canvas, held, held.measure(canvas, true));
        Config.Place p = held.place();
        float freeW = canvas.width() - box[2], freeH = canvas.height() - box[3];
        if (freeW > 0) p.x = Math.clamp(((float) x - grabX) / freeW, 0, 1);
        if (freeH > 0) p.y = Math.clamp(((float) y - grabY) / freeH, 0, 1);
    }

    @Override
    public void release(double x, double y) {
        held = null;
    }

    @Override
    public void scroll(double x, double y, double amount) {
        Hud.Element e = at(x, y);
        if (e != null) e.place().scale = Math.clamp(e.place().scale + (float) amount * 0.1f, 0.5f, 3);
    }

    @Override
    public void key(int code) {
        if (code == 'R') Config.data.hud.clear();
    }
}
