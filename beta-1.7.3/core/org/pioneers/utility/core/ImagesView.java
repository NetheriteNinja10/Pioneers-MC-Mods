package org.pioneers.utility.core;

import java.util.List;

/** The pictures on the HUD: which ones, and the settings of the chosen one. Move them in the HUD editor. */
public final class ImagesView extends UiView {
    private static final int SIDE = 112, TOP = 26, LINE = 13;
    private final Game game;
    private final OptionList list = new OptionList();
    private Config.HudImage selected;
    private float left, width, height;

    public ImagesView(Game game) {
        this.game = game;
        select(Config.data.images.isEmpty() ? null : Config.data.images.get(0));
    }

    private void select(Config.HudImage image) {
        selected = image;
        list.bind(image, name -> false, List.of(new OptionList.Action("Move it in the HUD editor...",
                () -> game.open(new HudEditorView()))));
    }

    private void add(String file) {
        Config.HudImage image = new Config.HudImage();
        image.id = Long.toString(System.currentTimeMillis(), 36) + Config.data.images.size();
        image.file = file;
        Config.data.images.add(image);
        select(image);
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        width = Math.min(c.width() - 12, 440);
        left = (c.width() - width) / 2;
        height = c.height() - 12;
        c.fill(left - 4, 4, left + width + 4, height + 8, 0xD0101218);
        c.text("HUD pictures", left + 2, 11, 0xFFFFD45A);
        List<Config.HudImage> images = Config.data.images;
        for (int i = 0; i < images.size() && TOP + (i + 1) * LINE <= height - 32; i++) {
            Config.HudImage image = images.get(i);
            float y = TOP + i * LINE;
            c.fill(left, y, left + SIDE, y + LINE - 1,
                    image == selected ? 0xFF46506A : inside(mx, my, left, y, SIDE, LINE) ? 0x60FFFFFF : 0x18FFFFFF);
            String name = image.file;
            while (name.length() > 4 && c.textWidth(name) > SIDE - 6) name = name.substring(0, name.length() - 1);
            c.text(name, left + 3, y + 2, image.enabled ? 0xFFFFFFFF : 0xFF808080);
        }
        button(c, left, height - 28, SIDE, 14, "Add...", mx, my);
        button(c, left, height - 12, SIDE, 14, "Remove", mx, my);
        if (selected == null) c.text("No pictures yet: press Add.", left + SIDE + 10, TOP + 5, 0xFF9AA4B8);
        else list.render(c, left + SIDE + 6, TOP, width - SIDE - 6, height + 4, mx, my);
    }

    @Override
    public boolean click(double mx, double my, int button) {
        if (inside(mx, my, left, height - 28, SIDE, 14)) {
            list.commit();
            game.open(new FilesView(game, "Add a picture", "images", false, () -> "", this::add));
            return true;
        }
        if (inside(mx, my, left, height - 12, SIDE, 14)) {
            if (selected != null) {
                Config.data.images.remove(selected);
                Config.data.hud.remove("image_" + selected.id);
                select(Config.data.images.isEmpty() ? null : Config.data.images.get(0));
            }
            return true;
        }
        for (int i = 0; i < Config.data.images.size(); i++) {
            if (inside(mx, my, left, TOP + i * LINE, SIDE, LINE)) {
                list.commit();
                select(Config.data.images.get(i));
                return true;
            }
        }
        return selected != null && list.click(mx, my, button);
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
