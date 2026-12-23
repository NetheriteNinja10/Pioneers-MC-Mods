package org.pioneers.beta.dev;

import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import org.pioneers.beta.Beta;
import org.pioneers.beta.client.Client;
import org.pioneers.beta.render.RenderConfig;
import org.pioneers.beta.render.Scene;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.HudEditorView;
import org.pioneers.utility.core.MenuView;

/** The autotest steps that drive the mod's own parts. */
final class Steps {
    private Steps() {
    }

    static void run(Minecraft mc, String[] p) {
        switch (p[0]) {
            // set <section>.<field> <value>, as the menu would
            case "set" -> set(Config.data, p[1], String.join(" ", java.util.Arrays.copyOfRange(p, 2, p.length)));
            // render <field> <value>: a renderer setting
            case "render" -> set(RenderConfig.settings, p[1], p[2]);
            case "scene" -> set(Scene.settings, p[1], p[2]);
            case "light" -> Scene.place();
            // avatar [name]: wear a folder of figura/avatars, or none
            case "avatar" -> org.pioneers.beta.avatar.Avatars.select(p.length > 1 ? p[1] : "");
            case "menu" -> {
                AutoTest.keepScreen = true;
                Client.GAME.open(p.length > 1 ? MenuView.at(Client.GAME, String.join(" ", java.util.Arrays.copyOfRange(p, 1, p.length)))
                        : new MenuView(Client.GAME));
            }
            case "hudeditor" -> {
                AutoTest.keepScreen = true;
                Client.GAME.open(new HudEditorView());
            }
            default -> Beta.LOGGER.error("autotest: unknown step {}", p[0]);
        }
    }

    private static void set(Object at, String path, String value) {
        try {
            String[] parts = path.split("\\.");
            for (int i = 0; i < parts.length - 1; i++) at = at.getClass().getField(parts[i]).get(at);
            Field field = at.getClass().getField(parts[parts.length - 1]);
            Class<?> type = field.getType();
            if (type == boolean.class) field.setBoolean(at, Boolean.parseBoolean(value));
            else if (type == int.class) field.setInt(at, (int) (long) Long.decode(value));
            else if (type == float.class) field.setFloat(at, Float.parseFloat(value));
            else if (type.isEnum()) field.set(at, java.util.Arrays.stream(type.getEnumConstants())
                    .filter(c -> c.toString().equalsIgnoreCase(value)).findFirst().orElseThrow());
            else field.set(at, value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Beta.LOGGER.error("autotest: bad set {} {}", path, value, e);
        }
    }
}
