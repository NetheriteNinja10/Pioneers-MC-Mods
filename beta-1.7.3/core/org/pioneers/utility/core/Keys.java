package org.pioneers.utility.core;

/** What the mod's key bindings do. Each version registers one game key binding per action, unbound to start with. */
public final class Keys {
    public enum Action {
        HUD("Toggle Pioneers Utility HUD"),
        PARTICLES("Toggle particle cosmetics"),
        HIT_RANGE("Toggle hit range circle"),
        SCENE("Open the scene editor"),
        MENU("Open the Pioneers menu");

        public final String label;

        Action(String label) {
            this.label = label;
        }
    }

    private Keys() {
    }

    public static void pressed(Game game, Action action) {
        Config.Data d = Config.data;
        switch (action) {
            case HUD -> said("Utility HUD", !(d.hudOff = !d.hudOff));
            case PARTICLES -> said("Particle cosmetics", d.view.particles = !d.view.particles);
            case HIT_RANGE -> said("Hit range circle", d.hitRange.enabled = !d.hitRange.enabled);
            case SCENE -> {
                game.open(MenuView.at(game, "Scene editor"));
                return;
            }
            case MENU -> {
                game.open(new MenuView(game));
                return;
            }
        }
        Config.save();
    }

    /** beta keeps the mod's keys itself; these read and change them */
    public static java.util.function.Function<Action, String> bound = action -> "";
    public static java.util.function.BiConsumer<Action, String> bind = (action, key) -> {
    };
    public static java.util.function.Function<String, String> label = key -> key;

    public static boolean mirrorHeld() {
        return false;
    }

    private static void said(String what, boolean on) {
        Hud.toast(what + (on ? ": on" : ": off"));
    }
}
