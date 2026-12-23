package org.pioneers.beta.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.lwjgl.input.Keyboard;
import org.pioneers.beta.Beta;

/**
 * The mod's keys, all unbound to start with. Beta's controls screen has room for the game's ten keys only, so they are
 * set in the mod's own menu and kept in keys.json. Keys are named as the shared code names them: "key.keyboard.g",
 * "key.mouse.4".
 */
public final class Keybinds {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, String> BOUND = new LinkedHashMap<>();

    private Keybinds() {
    }

    private static Path file() {
        return Beta.configDir().resolve("keys.json");
    }

    public static void load() {
        try {
            if (!Files.exists(file())) return;
            Map<?, ?> read = GSON.fromJson(Files.readString(file()), Map.class);
            if (read != null) read.forEach((k, v) -> BOUND.put(String.valueOf(k), String.valueOf(v)));
        } catch (IOException | RuntimeException e) {
            Beta.LOGGER.warn("cannot read the keys: {}", e.toString());
        }
    }

    public static String of(String action) {
        return BOUND.getOrDefault(action, "");
    }

    public static void set(String action, String key) {
        if (key == null) BOUND.remove(action);
        else BOUND.put(action, key);
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(BOUND));
        } catch (IOException e) {
            Beta.LOGGER.warn("cannot save the keys: {}", e.toString());
        }
    }

    public static String keyboard(int code) {
        String name = Keyboard.getKeyName(code);
        return "key.keyboard." + (name == null ? Integer.toString(code) : name.toLowerCase(Locale.ROOT));
    }

    public static String mouse(int button) {
        return "key.mouse." + button;
    }

    /** what to show for one of the names above */
    public static String label(String key) {
        if (key == null || key.isEmpty()) return "not set";
        if (key.startsWith("key.keyboard.")) return key.substring(13).toUpperCase(Locale.ROOT);
        if (key.startsWith("key.mouse.")) return "Mouse " + (Integer.parseInt(key.substring(10)) + 1);
        return key;
    }
}
