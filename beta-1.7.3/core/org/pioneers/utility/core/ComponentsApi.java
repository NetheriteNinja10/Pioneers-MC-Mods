package org.pioneers.utility.core;

import java.util.List;
import java.util.Map;

/**
 * What the component editor needs from the game. Everything comes from the game's registries and codecs, so other
 * mods' components are edited like the game's own. Values are SNBT text.
 */
public interface ComponentsApi {
    /** fromItem: the value the item has by itself, not one set on this stack */
    record Held(String id, String value, boolean fromItem) {
    }

    /** the id of the item in the main hand, or "" */
    String item();

    /** the held stack's components that can be written, its own changes first */
    List<Held> held();

    /** every registered component that can be written */
    List<String> types();

    /** why the value is not valid for the component, or null when it is */
    String check(String type, String value);

    /** the field names the component's codec declares, if it declares any */
    List<String> fields(String type);

    /** the component's values on the items that have it by default */
    List<String> samples(String type);

    /** hand-written example values of this game version, by component id */
    Map<String, String> templates();

    /** every registry, by id, with the ids of what is in it */
    Map<String, List<String>> registries();

    /** the SNBT of this component holding the text described as JSON (names, lore lines) */
    String text(String type, String json);

    /**
     * Sets and removes components on the held stack. Only creative mode can do that; returns why not, or null when
     * it was done.
     */
    String apply(Map<String, String> set, List<String> removed);

    /** the /give command for the held item with these changes */
    String command(Map<String, String> set, List<String> removed);
}
