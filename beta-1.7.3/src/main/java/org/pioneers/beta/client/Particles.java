package org.pioneers.beta.client;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.pioneers.beta.Beta;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Game;
import org.pioneers.utility.core.ParticleFx;

/** The particles beta has, under the names later versions give them. */
final class Particles {
    static final Map<String, String> IDS = new LinkedHashMap<>();

    static {
        String[][] names = {{"flame", "flame"}, {"smoke", "smoke"}, {"large_smoke", "largesmoke"}, {"heart", "heart"},
                {"note", "note"}, {"portal", "portal"}, {"poof", "explode"}, {"explosion", "explode"}, {"lava", "lava"},
                {"splash", "splash"}, {"bubble", "bubble"}, {"item_snowball", "snowballpoof"}, {"item_slime", "slime"},
                {"dust", "reddust"}};
        for (String[] n : names) IDS.put("minecraft:" + n[0], n[1]);
    }

    private Particles() {
    }

    static void spawn(String id, double x, double y, double z, double vx, double vy, double vz, int argb) {
        Minecraft mc = Beta.minecraft();
        String name = IDS.get(id);
        if (mc.world == null || name == null) return;
        if (name.equals("reddust")) {
            // beta reads this particle's "velocity" as its colour; a red of exactly 0 means "red"
            vx = Math.max(0.001, (argb >> 16 & 255) / 255.0);
            vy = (argb >> 8 & 255) / 255.0;
            vz = (argb & 255) / 255.0;
        }
        mc.world.addParticle(name, x, y, z, vx, vy, vz);
    }

    static void preview(Game game, Config.Emitter emitter) {
        Minecraft mc = Beta.minecraft();
        if (mc.player == null) return;
        Config.save();
        mc.setScreen(null);
        double yaw = Math.toRadians(mc.player.yaw);
        ParticleFx.hit(game, null, mc.player.x - Math.sin(yaw) * 3, mc.player.y - 1.6, mc.player.z + Math.cos(yaw) * 3, 0, 0, 0, 1,
                true);
    }
}
