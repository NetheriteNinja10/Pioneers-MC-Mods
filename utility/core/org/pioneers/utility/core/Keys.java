package org.pioneers.utility.core;

/** What the mod's key bindings do. Each version registers one game key binding per action, unbound to start with. */
public final class Keys {
    public enum Action {
        HUD("Toggle Pioneers Utility HUD"),
        PARTICLES("Toggle particle cosmetics"),
        VELOCITY("Toggle velocity FX"),
        HITS("Toggle hit FX"),
        HIT_RANGE("Toggle hit range circle"),
        MIRROR("Rear view mirror"),
        VOICE("Toggle voice visualizer"),
        VOICE_SETTINGS("Voice visualizer settings"),
        COMPONENTS("Edit held item's components");

        public final String label;

        Action(String label) {
            this.label = label;
        }
    }

    private static boolean mirrorHeld;

    private Keys() {
    }

    public static boolean mirrorHeld() {
        return mirrorHeld;
    }

    /** whether the mirror key is down, read every tick */
    public static void holding(boolean mirror) {
        mirrorHeld = mirror;
    }

    public static void pressed(Game game, Action action) {
        Config.Data d = Config.data;
        switch (action) {
            case HUD -> said("Utility HUD", !(d.hudOff = !d.hudOff));
            case PARTICLES -> said("Particle cosmetics", d.view.particles = !d.view.particles);
            case VELOCITY -> said("Velocity FX", d.velocity.enabled = !d.velocity.enabled);
            case HITS -> said("Hit FX", d.hits.enabled = !d.hits.enabled);
            case HIT_RANGE -> said("Hit range circle", d.hitRange.enabled = !d.hitRange.enabled);
            case MIRROR -> {
                if (d.mirror.key == Config.MirrorKey.HOLD) return;
                said("Rear view mirror", d.mirror.enabled = !d.mirror.enabled);
            }
            case VOICE -> said("Voice visualizer", d.voice.enabled = !d.voice.enabled);
            case VOICE_SETTINGS -> {
                game.open(MenuView.at(game, "Voice visualizer"));
                return;
            }
            case COMPONENTS -> {
                game.open(new ComponentsView(game));
                return;
            }
        }
        Config.save();
    }

    private static void said(String what, boolean on) {
        Hud.toast(what + (on ? ": on" : ": off"));
    }
}
