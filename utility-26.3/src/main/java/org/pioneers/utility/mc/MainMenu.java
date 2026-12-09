package org.pioneers.utility.mc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Game;
import org.pioneers.utility.core.MenuLayout;

/** Puts the main menu's buttons where the player wants them and adds one for each of their servers. */
public final class MainMenu {
    private static final int LOGO_WIDTH = 256, LOGO_HEIGHT = 52, LOGO_TOP = 30;

    private static final List<Game.MenuItem> ITEMS = new ArrayList<>();
    private static final List<AbstractWidget> FLAT = new ArrayList<>();
    private static final Map<Button, ServerData> SERVERS = new HashMap<>();
    private static final ServerStatusPinger PINGER = new ServerStatusPinger();
    private static Screen fresh;
    private static boolean pushed;

    private MainMenu() {
    }

    static List<Game.MenuItem> items() {
        return List.copyOf(ITEMS);
    }

    /** Called for every new title screen. Other mods' buttons are in place by the first frame, so arrange then. */
    static void setup(Screen screen) {
        fresh = screen;
        FLAT.clear();
        SERVERS.clear();
        ScreenEvents.beforeExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> {
            if (fresh == s) {
                fresh = null;
                arrange(s);
            }
            for (AbstractWidget w : FLAT) w.setAlpha(0);
        });
        ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> {
            McCanvas c = new McCanvas(graphics);
            for (AbstractWidget w : FLAT) {
                if (w.visible) {
                    MenuLayout.flat(c, w.getMessage().getString(), w.getX(), w.getY(), w.getWidth(), w.getHeight(),
                            w.isHoveredOrFocused(), w.active);
                }
            }
        });
        ScreenEvents.afterTick(screen).register(s -> {
            if (SERVERS.isEmpty()) return;
            PINGER.tick();
            SERVERS.forEach((button, data) -> {
                if (data.players != null) {
                    button.setMessage(Component.literal(data.name + "  " + data.players.online() + "/" + data.players.max()));
                }
            });
        });
        ScreenEvents.remove(screen).register(s -> PINGER.removeAll());
    }

    private static String key(AbstractWidget widget) {
        if (widget.getMessage().getContents() instanceof TranslatableContents text) return text.getKey();
        String text = widget.getMessage().getString();
        if (text.equals("Pioneers Utility")) return MenuLayout.OURS;
        return text.isEmpty() ? widget.getClass().getSimpleName() : "text:" + text;
    }

    private static void arrange(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        Config.MainMenu cfg = Config.data.menu;
        ITEMS.clear();
        ITEMS.add(new Game.MenuItem(MenuLayout.LOGO, "Logo", screen.width / 2f - LOGO_WIDTH / 2f, LOGO_TOP, LOGO_WIDTH, LOGO_HEIGHT));
        List<AbstractWidget> widgets = new ArrayList<>(Screens.getWidgets(screen));
        List<String> taken = new ArrayList<>();
        for (AbstractWidget w : widgets) {
            String key = key(w);
            while (taken.contains(key)) key += "+";
            taken.add(key);
            String label = w.getMessage().getString();
            Game.MenuItem item = new Game.MenuItem(key, label.isEmpty() ? "Button" : label, w.getX(), w.getY(),
                    w.getWidth(), w.getHeight());
            if (!w.visible) continue;
            ITEMS.add(item);
            if (!cfg.enabled) continue;
            float[] r = MenuLayout.rect(item, screen.width, screen.height);
            w.setX((int) r[0]);
            w.setY((int) r[1]);
            w.setWidth((int) r[2]);
            if (MenuLayout.hidden(key)) w.visible = false;
        }
        if (!cfg.enabled) return;
        List<Config.Server> servers = MenuLayout.servers();
        for (int n = 0; n < servers.size(); n++) {
            Config.Server server = servers.get(n);
            Game.MenuItem item = MenuLayout.serverItem(n, server, screen.width, screen.height);
            ITEMS.add(item);
            if (MenuLayout.hidden(item.key())) continue;
            float[] r = MenuLayout.rect(item, screen.width, screen.height);
            Button button = Button.builder(Component.literal(item.label()), b -> join(screen, item.label(), server.address))
                    .bounds((int) r[0], (int) r[1], (int) r[2], (int) r[3]).build();
            Screens.getWidgets(screen).add(button);
            if (cfg.ping && ServerAddress.isValidAddress(server.address)) {
                ServerData data = new ServerData(item.label(), server.address, ServerData.Type.OTHER);
                SERVERS.put(button, data);
                // looking the name up can take a while, so not on the game's thread; and not on the common pool, whose
                // threads do not see the game's classes: the first lookup there broke the game's own server
                // name resolver for good (a ServiceLoader error), so no server could be pinged or joined
                CompletableFuture.runAsync(() -> {
                    try {
                        PINGER.pingServer(data, () -> {
                    }, () -> {
                    }, net.minecraft.server.network.EventLoopGroupHolder.remote(mc.options.useNativeTransport()));
                    } catch (Exception e) {
                        // unknown or unreachable: the button keeps just the name
                    }
                }, PING);
            }
        }
        if (cfg.style == Config.ButtonStyle.FLAT) {
            for (AbstractWidget w : Screens.getWidgets(screen)) {
                if (w instanceof Button && !(w instanceof PlainTextButton) && !(w instanceof SpriteIconButton)
                        && w.getWidth() > w.getHeight()) {
                    FLAT.add(w);
                }
            }
        }
    }

    /** a thread of the game's class loader (the common pool's is the system one, which cannot load services the game's way) */
    private static final java.util.concurrent.Executor PING = task -> {
        Thread thread = new Thread(task, "pioneers-menu-ping");
        thread.setDaemon(true);
        thread.setContextClassLoader(MainMenu.class.getClassLoader());
        thread.start();
    };

    private static void join(Screen from, String name, String address) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.allowsMultiplayer() || !ServerAddress.isValidAddress(address)) return;
        ConnectScreen.startConnecting(from, mc, ServerAddress.parseString(address),
                new ServerData(name, address, ServerData.Type.OTHER), false, null);
    }

    private static boolean customising() {
        return Config.data.menu.enabled && Minecraft.getInstance().gui.screen() instanceof TitleScreen;
    }

    private static float[] logoRect(int width) {
        Minecraft mc = Minecraft.getInstance();
        return MenuLayout.rect(new Game.MenuItem(MenuLayout.LOGO, "Logo", width / 2f - LOGO_WIDTH / 2f, LOGO_TOP,
                LOGO_WIDTH, LOGO_HEIGHT), width, mc.getWindow().getGuiScaledHeight());
    }

    /** Moves and sizes what the game draws next so that its logo lands in the chosen place. */
    private static void place(McCanvas c, float[] r) {
        float scale = r[2] / LOGO_WIDTH;
        c.push(r[0] - scale * (c.width() / 2f - LOGO_WIDTH / 2f), r[1] - scale * LOGO_TOP, scale);
        pushed = true;
    }

    /** Before the game draws its logo; true when it should not. */
    public static boolean logoStart(GuiGraphicsExtractor graphics) {
        if (!customising()) return false;
        McCanvas c = new McCanvas(graphics);
        float[] r = logoRect(c.width());
        if (MenuLayout.hidden(MenuLayout.LOGO) || MenuLayout.logo(c, r)) return true;
        place(c, r);
        return false;
    }

    /** Before the game draws the splash text beside its logo; true when it should not. */
    public static boolean splashStart(GuiGraphicsExtractor graphics) {
        if (!customising()) return false;
        if (!Config.data.menu.splash || Config.data.menu.logo == Config.Logo.HIDDEN || MenuLayout.hidden(MenuLayout.LOGO)) {
            return true;
        }
        McCanvas c = new McCanvas(graphics);
        place(c, logoRect(c.width()));
        return false;
    }

    public static void drawn(GuiGraphicsExtractor graphics) {
        if (pushed) {
            pushed = false;
            new McCanvas(graphics).pop();
        }
    }
}
