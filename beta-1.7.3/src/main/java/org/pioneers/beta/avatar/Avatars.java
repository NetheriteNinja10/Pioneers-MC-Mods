package org.pioneers.beta.avatar;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import org.luaj.vm2.LuaValue;
import org.pioneers.beta.Beta;
import org.pioneers.utility.core.MenuView;

/** The avatar being worn: chosen in the menu, kept from one start to the next, seen by this player only. */
public final class Avatars {
    static Avatar avatar;
    private static Host host;
    private static Script script;
    private static String selected = "";
    private static String problem = "";
    private static long ticks;
    private static double animated = -1;
    private static List<String> found = new ArrayList<>();
    private static long foundAt;

    private Avatars() {
    }

    static Path folder() {
        return Beta.gameDir().resolve("figura").resolve("avatars");
    }

    private static Path settings() {
        return Beta.configDir().resolve("avatar.json");
    }

    public static void start() {
        try {
            Files.createDirectories(folder());
            if (Files.isRegularFile(settings())) {
                JsonObject json = JsonParser.parseString(Files.readString(settings())).getAsJsonObject();
                if (json.has("selected")) selected = json.get("selected").getAsString();
            }
        } catch (IOException | RuntimeException e) {
            Beta.LOGGER.warn("avatar settings could not be read: {}", e.toString());
        }
        MenuView.avatarActions = Avatars::actions;
        load();
    }

    private static List<String> list() {
        // asked for every frame while the menu is open
        if (System.currentTimeMillis() - foundAt < 1000) return found;
        foundAt = System.currentTimeMillis();
        List<String> names = new ArrayList<>();
        try (Stream<Path> folders = Files.list(folder())) {
            folders.filter(Files::isDirectory).forEach(dir -> names.add(dir.getFileName().toString()));
        } catch (IOException e) {
            Beta.LOGGER.warn("avatar folder could not be read: {}", e.toString());
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return found = names;
    }

    private static Map<String, Runnable> actions() {
        Map<String, Runnable> actions = new LinkedHashMap<>();
        actions.put("Wear no avatar" + (selected.isEmpty() ? " (now)" : ""), () -> select(""));
        for (String name : list()) {
            actions.put("Wear " + name + (name.equals(selected) ? " (now)" : ""), () -> select(name));
        }
        actions.put("Reload", Avatars::load);
        actions.put("Open the avatar folder", () -> org.lwjgl.Sys.openURL(folder().toUri().toString()));
        if (!problem.isEmpty()) {
            actions.put("Problem: " + (problem.length() > 70 ? problem.substring(0, 70) + "..." : problem), () -> say(problem));
        }
        return actions;
    }

    public static void select(String name) {
        selected = name;
        JsonObject json = new JsonObject();
        json.addProperty("selected", selected);
        try {
            Files.createDirectories(settings().getParent());
            Files.writeString(settings(), json.toString());
        } catch (IOException e) {
            Beta.LOGGER.warn("avatar settings could not be saved: {}", e.toString());
        }
        load();
    }

    private static void load() {
        Draw.release();
        avatar = null;
        script = null;
        host = null;
        problem = "";
        animated = -1;
        foundAt = 0;
        if (selected.isEmpty()) return;
        Path dir = folder().resolve(selected).normalize();
        if (!dir.startsWith(folder()) || !Files.isDirectory(dir)) return;
        try {
            avatar = Avatar.load(dir);
        } catch (IOException | RuntimeException e) {
            failed("could not be loaded: " + e.getMessage());
        }
    }

    private static void failed(String what) {
        problem = what;
        Beta.LOGGER.warn("avatar {}: {}", selected, what);
        say("Avatar " + selected + ": " + what);
    }

    private static void say(String text) {
        Minecraft mc = Beta.minecraft();
        if (mc != null && mc.inGameHud != null && mc.player != null) mc.inGameHud.addChatMessage(text);
    }

    public static void tick(Minecraft mc) {
        if (mc.world == null || mc.player == null) {
            // left the world: the scripts start afresh in the next one
            if (script != null) load();
            return;
        }
        if (mc.paused || avatar == null) return;
        ticks++;
        if (script == null && !avatar.sources.isEmpty()) {
            host = new Host(avatar);
            script = new Script(avatar.sources, host.table(), line -> {
                Beta.LOGGER.info("[avatar] {}", line);
                say(line);
            }, what -> failed("script error: " + what));
            script.start(avatar.autoScripts);
            script.fire("entity_init", LuaValue.NIL, LuaValue.NIL);
        }
        if (script != null) {
            script.fire("tick", LuaValue.NIL, LuaValue.NIL);
            script.fire("world_tick", LuaValue.NIL, LuaValue.NIL);
        }
    }

    /** tells the script that it is about to be drawn, then moves the animations on to this moment */
    static void beforeDraw(float delta, String context) {
        if (script != null) script.fire("render", LuaValue.valueOf(delta), LuaValue.valueOf(context));
        double now = ticks + delta;
        float seconds = animated < 0 || now < animated ? 0 : (float) ((now - animated) / 20);
        animated = now;
        rest(avatar.root);
        for (Anim anim : avatar.animations) anim.advance(seconds);
    }

    static void afterDraw(float delta, String context) {
        if (script != null) script.fire("post_render", LuaValue.valueOf(delta), LuaValue.valueOf(context));
    }

    private static void rest(Part part) {
        part.rest();
        for (Part child : part.children) rest(child);
    }

    /** a key or mouse button, named as the mod's own binds are */
    public static void key(String name, boolean down) {
        if (script == null) return;
        String figura = switch (name) {
            case "key.keyboard.lshift" -> "key.keyboard.left.shift";
            case "key.keyboard.rshift" -> "key.keyboard.right.shift";
            case "key.keyboard.lcontrol" -> "key.keyboard.left.control";
            case "key.keyboard.rcontrol" -> "key.keyboard.right.control";
            case "key.keyboard.lmenu" -> "key.keyboard.left.alt";
            case "key.keyboard.rmenu" -> "key.keyboard.right.alt";
            case "key.keyboard.return" -> "key.keyboard.enter";
            case "key.keyboard.lbracket" -> "key.keyboard.left.bracket";
            case "key.keyboard.rbracket" -> "key.keyboard.right.bracket";
            default -> name;
        };
        script.key(figura, down);
    }

    /** what a script has put above the hotbar, or "" */
    public static String actionbar() {
        return host != null && System.currentTimeMillis() < host.actionbarUntil ? host.actionbar : "";
    }

    public static boolean hides(String piece) {
        return avatar != null && avatar.hides(piece);
    }

    public static boolean worn() {
        return avatar != null;
    }
}
