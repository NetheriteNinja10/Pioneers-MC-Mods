package org.pioneers.utility.core;

import java.util.HashSet;
import java.util.Set;

/** Chat messages and commands bound to keys. The host reports the keys and mouse buttons pressed and let go in play. */
public final class Macros {
    /** the longest message a server takes */
    static final int LONGEST = 256;

    private static final Set<String> HELD = new HashSet<>();

    private Macros() {
    }

    /** key: the game's name for it, such as "key.keyboard.g". Down is reported again for key repeats, which send nothing. */
    public static void key(Game game, String key, boolean down) {
        if (!down) {
            HELD.remove(key);
            return;
        }
        if (!HELD.add(key)) return;
        for (Config.Macro macro : Config.data.macros) {
            // the game throws out anyone who sends the colour-code character
            String text = macro.text.replace("§", "").strip();
            if (!macro.enabled || !macro.key.equals(key) || text.isEmpty()) continue;
            game.sendChat(text.length() > LONGEST ? text.substring(0, LONGEST) : text);
        }
    }

    /** the game has let go of every key, as it does when a screen opens */
    public static void releaseAll() {
        HELD.clear();
    }
}
