package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** The settings menu: pages on the left, the annotated fields of that page on the right. */
public final class MenuView extends UiView {
    private record Page(String name, Function<Config.Data, Object> section) {
    }

    private static final int SIDE = 92, TOP = 26, LINE = 13;
    private static int page;
    private static int pageScroll;
    private final Game game;
    private final List<Page> pages = new ArrayList<>();
    private final OptionList list = new OptionList();
    private float left, height;
    /** the renderer's settings object, its presets and its save, set by the beta adapter */
    public static java.util.function.Supplier<Object> renderer = () -> null;
    public static java.util.function.Consumer<String> rendererPreset = name -> {
    };
    public static Runnable rendererSave = () -> {
    };
    /** the scene editor's settings and what its buttons do, set by the beta adapter */
    public static java.util.function.Supplier<Object> scene = () -> null;
    public static java.util.function.Supplier<java.util.Map<String, Runnable>> sceneActions = java.util.Map::of;
    /** the avatar page's buttons, set by the beta adapter */
    public static java.util.function.Supplier<java.util.Map<String, Runnable>> avatarActions = java.util.Map::of;
    /** the key being set */
    private Keys.Action waiting;

    public MenuView(Game game) {
        this.game = game;
        add("Reach", d -> d.reach);
        add("View & items", d -> d.view);
        add("Crosshair", d -> d.crosshair);
        add("Inventory HUD", d -> d.inventory);
        add("Armour HUD", d -> d.armour);
        add("Warnings", d -> d.warnings);
        add("Input visualizer", d -> d.inputs);
        add("Hit range circle", d -> d.hitRange);
        add("HUD pictures", d -> null);
        add("Sound muffler", d -> d.sounds);
        add("Chat macros", d -> null);
        add("Particle effects", d -> null);
        add("Keys", d -> null);
        add("Renderer", d -> renderer.get());
        add("Scene editor", d -> scene.get());
        add("Avatar", d -> null);
        add("Presets", d -> null);
        bind();
    }

    /** the menu opened on one of its pages */
    public static MenuView at(Game game, String name) {
        MenuView menu = new MenuView(game);
        for (int i = 0; i < menu.pages.size(); i++) {
            if (menu.pages.get(i).name.equals(name)) menu.show(i);
        }
        return menu;
    }

    private void add(String name, Function<Config.Data, Object> section) {
        pages.add(new Page(name, section));
    }

    public void show(int index) {
        list.commit();
        page = Math.floorMod(index, pages.size());
        bind();
    }

    /** (re)reads the page's settings; also picks up settings that a preset replaced */
    private void bind() {
        List<OptionList.Action> actions = new ArrayList<>();
        switch (pages.get(page).name) {
            case "View & items" -> actions.add(new OptionList.Action("Edit item sizes...", () -> game.open(new ItemSizeView(game))));
            case "Particle effects" -> {
                actions.add(new OptionList.Action("When moving fast...", () -> game.open(new ParticleView(game, Config.Trigger.VELOCITY))));
                actions.add(new OptionList.Action("When hitting...", () -> game.open(new ParticleView(game, Config.Trigger.HIT))));
            }
            case "Renderer" -> {
                for (String preset : new String[]{"LOW", "MEDIUM", "HIGH", "ULTRA"}) {
                    actions.add(new OptionList.Action("Use the " + preset.toLowerCase(java.util.Locale.ROOT) + " preset",
                            () -> rendererPreset.accept(preset)));
                }
            }
            case "Avatar" -> avatarActions.get().forEach((label, run) -> actions.add(new OptionList.Action(label, run)));
            case "Scene editor" -> sceneActions.get().forEach((label, run) -> actions.add(new OptionList.Action(label, run)));
            case "Keys" -> {
                for (Keys.Action key : Keys.Action.values()) {
                    String now = waiting == key ? "press a key (Esc: none)" : Keys.label.apply(Keys.bound.apply(key));
                    actions.add(new OptionList.Action(key.label + ": " + now, () -> waiting = key));
                }
            }
            case "Crosshair" -> actions.add(new OptionList.Action(
                    Config.data.crosshair.imageFile.isEmpty() ? "Choose a crosshair image..."
                            : "Crosshair image: " + Config.data.crosshair.imageFile,
                    () -> game.open(new FilesView(game, "Crosshair image", "crosshairs", false,
                            () -> Config.data.crosshair.imageFile, name -> {
                                Config.data.crosshair.imageFile = name;
                                Config.data.crosshair.image = true;
                                Config.data.crosshair.enabled = true;
                            }))));
            case "Item borders", "Item tooltips" -> {
                boolean tooltips = pages.get(page).name.equals("Item tooltips");
                actions.add(new OptionList.Action(tooltips ? "Global tooltip style..." : "Global border style...",
                        () -> game.open(tooltips ? new StyleView(game, "Global tooltip style", Config.data.tooltips.style, null)
                                : new StyleView(game, "Global border style", Config.data.borders.style, null))));
                actions.add(new OptionList.Action("Rules for borders and tooltips: " + Config.data.rules.size() + "...",
                        () -> game.open(new RulesView(game))));
                actions.add(new OptionList.Action("Item groups: " + ItemGroups.all().size() + "...", () -> game.open(new GroupsView(game))));
            }
            case "Velocity FX" -> actions.add(new OptionList.Action("Particle effects...",
                    () -> game.open(new ParticleView(game, Config.Trigger.VELOCITY))));
            case "Hit FX" -> actions.add(new OptionList.Action("Particle effects...",
                    () -> game.open(new ParticleView(game, Config.Trigger.HIT))));
            case "Shield image" -> {
                actions.add(new OptionList.Action("Choose and crop image...", () -> game.open(new CropView(game))));
                actions.add(new OptionList.Action("Open banner folder", () -> game.openFolder(Config.dir.resolve("banners"))));
            }
            case "Main menu" -> {
                actions.add(new OptionList.Action("Move, resize or hide things...", () -> game.open(new MenuLayoutView(game))));
                actions.add(new OptionList.Action("Server buttons...", () -> game.open(new ServersView(game))));
                actions.add(new OptionList.Action("Logo picture: " + named(Config.data.menu.logoFile),
                        () -> game.open(new FilesView(game, "Logo picture", "logos", false,
                                () -> Config.data.menu.logoFile, name -> {
                                    Config.data.menu.logoFile = name;
                                    Config.data.menu.logo = Config.Logo.PICTURE;
                                    Config.data.menu.enabled = true;
                                }))));
            }
            case "Menu background" -> {
                actions.add(new OptionList.Action("Take a panorama where I stand", () -> Panorama.take(game)));
                if (!Panorama.status().isEmpty()) actions.add(new OptionList.Action(Panorama.status(), () -> {
                }));
                actions.add(new OptionList.Action("Picture or GIF: " + named(Config.data.background.file),
                        () -> game.open(new FilesView(game, "Background picture", "backgrounds", false,
                                () -> Config.data.background.file, name -> {
                                    Config.data.background.file = name;
                                    Config.data.background.mode = Config.BackgroundMode.IMAGE;
                                }))));
                actions.add(new OptionList.Action("Panorama: " + named(Config.data.background.panorama),
                        () -> game.open(new FilesView(game, "Panorama", "panoramas", true,
                                () -> Config.data.background.panorama, name -> {
                                    Config.data.background.panorama = name;
                                    Config.data.background.mode = Config.BackgroundMode.PANORAMA;
                                    game.rebuildReplacements();
                                }))));
                actions.add(new OptionList.Action("Apply panorama change", game::rebuildReplacements));
            }
            case "HUD pictures" -> actions.add(new OptionList.Action("Add and edit pictures...",
                    () -> game.open(new ImagesView(game))));
            case "Sound muffler" -> actions.add(new OptionList.Action("Choose sounds...",
                    () -> game.open(new SoundView(game))));
            case "Player sync" -> {
                actions.add(new OptionList.Action("Publish my cosmetics", () -> Sync.publish(game, false)));
                actions.add(new OptionList.Action("Remove my published data", () -> Sync.publish(game, true)));
                actions.add(new OptionList.Action("Hide or show players...", () -> game.open(new PlayersView(game))));
                if (!Sync.status().isEmpty()) actions.add(new OptionList.Action(Sync.status(), () -> {
                }));
            }
            case "Chat macros" -> actions.add(new OptionList.Action("Edit macros: " + Config.data.macros.size() + "...",
                    () -> game.open(new MacrosView(game))));
            case "Presets" -> actions.add(new OptionList.Action("Save or load presets...",
                    () -> game.open(new PresetView(game))));
            case "Replacements" -> {
                actions.add(new OptionList.Action("Open replace folder", () -> game.openFolder(Config.dir.resolve("replace"))));
                actions.add(new OptionList.Action("Rebuild pack now", game::rebuildReplacements));
            }
            default -> {
            }
        }
        list.bind(pages.get(page).section.apply(Config.data), name -> false, actions);
    }

    private static String named(String file) {
        return file.isEmpty() ? "choose..." : file;
    }

    private int shownPages() {
        return Math.max(1, (int) ((height - TOP - 18) / LINE));
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        bind();
        float width = Math.min(c.width() - 12, 440);
        left = (c.width() - width) / 2;
        height = c.height() - 12;
        c.fill(left - 4, 4, left + width + 4, 4 + height + 4, 0xD0101218);
        c.text("Pioneers Utility", left + 2, 11, 0xFFFFD45A);

        pageScroll = Math.max(0, Math.min(pageScroll, pages.size() - shownPages()));
        for (int i = 0; i < shownPages() && i + pageScroll < pages.size(); i++) {
            int at = i + pageScroll;
            float y = TOP + i * LINE;
            if (at == page) c.fill(left, y, left + SIDE, y + LINE - 1, 0xFF46506A);
            else if (inside(mx, my, left, y, SIDE, LINE)) c.fill(left, y, left + SIDE, y + LINE - 1, 0x60FFFFFF);
            c.text(pages.get(at).name, left + 4, y + 3, 0xFFFFFFFF);
        }
        // arrows show that the list of pages goes on
        if (pageScroll > 0) c.text("^", left + SIDE - 8, TOP + 3, 0xFFFFD45A);
        if (pageScroll + shownPages() < pages.size()) {
            c.text("v", left + SIDE - 8, TOP + (shownPages() - 1) * LINE + 3, 0xFFFFD45A);
        }
        button(c, left, height - 14, SIDE, 16, "Edit HUD layout", mx, my);
        list.render(c, left + SIDE + 6, TOP, width - SIDE - 6, height + 4, mx, my);
    }

    @Override
    public boolean click(double mx, double my, int button) {
        if (inside(mx, my, left, TOP, SIDE, LINE * Math.min(shownPages(), pages.size() - pageScroll))) {
            show((int) ((my - TOP) / LINE) + pageScroll);
            return true;
        }
        if (inside(mx, my, left, height - 14, SIDE, 16)) {
            list.commit();
            game.open(new HudEditorView());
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
        if (x < left + SIDE) pageScroll -= (int) Math.signum(amount);
        else list.scroll(amount);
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
    public boolean capturing() {
        return waiting != null;
    }

    @Override
    public void captured(String key) {
        if (waiting == null) return;
        Keys.bind.accept(waiting, key);
        waiting = null;
    }

    @Override
    public boolean typing() {
        return list.typing();
    }

    @Override
    public void closed() {
        list.commit();
        rendererSave.run();
        super.closed();
    }
}
