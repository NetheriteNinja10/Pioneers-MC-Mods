package org.pioneers.beta.client;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.pioneers.beta.Beta;
import org.pioneers.beta.avatar.Avatars;
import org.pioneers.beta.render.RenderConfig;
import org.pioneers.beta.render.Scene;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Fx;
import org.pioneers.utility.core.HitRange;
import org.pioneers.utility.core.Hud;
import org.pioneers.utility.core.InputTimeline;
import org.pioneers.utility.core.Keys;
import org.pioneers.utility.core.Macros;
import org.pioneers.utility.core.MenuView;
import org.pioneers.utility.core.ParticleFx;

/** The shared client code, wired into beta's loop, input, HUD and world. */
public final class Client {
    public static final BetaGame GAME = new BetaGame();
    private static final Map<Entity, Double> SPEED = new HashMap<>();
    private static boolean screenWasOpen;

    private Client() {
    }

    public static void start() {
        Config.load(Beta.configDir());
        Keybinds.load();
        RenderConfig.load();
        MenuView.renderer = () -> RenderConfig.settings;
        MenuView.rendererPreset = RenderConfig::preset;
        MenuView.rendererSave = RenderConfig::save;
        MenuView.scene = () -> Scene.settings;
        MenuView.sceneActions = () -> {
            Map<String, Runnable> actions = new LinkedHashMap<>();
            actions.put("Place a light where I stand", Scene::place);
            actions.put("Remove the nearest light", Scene::removeNearest);
            actions.put("Remove all lights: " + Scene.lights().size(), Scene::removeAll);
            return actions;
        };
        Keys.bound = action -> Keybinds.of(action.name());
        Keys.bind = (action, key) -> Keybinds.set(action.name(), key);
        Keys.label = Keybinds::label;
        Hud.init(GAME);
        Avatars.start();
    }

    public static void openMenu() {
        GAME.open(new MenuView(GAME));
    }

    public static void tick(Minecraft mc) {
        GAME.runTasks();
        boolean open = mc.currentScreen != null;
        if (open && !screenWasOpen) Macros.releaseAll();
        screenWasOpen = open;
        Avatars.tick(mc);
        if (mc.world == null || mc.player == null) {
            SPEED.clear();
            Fx.clear();
            ParticleFx.clear();
            return;
        }
        InputTimeline.tick();
        Hud.tick();
        ParticleFx.tick(GAME);
        movement(mc);
    }

    private static void movement(Minecraft mc) {
        SPEED.keySet().removeIf(e -> e.dead);
        for (Object o : mc.world.players) {
            PlayerEntity player = (PlayerEntity) o;
            double vx = player.x - player.prevX;
            double vy = player.y - player.prevY;
            double vz = player.z - player.prevZ;
            double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
            // keeps the fastest recent speed so a hit that stops the fall still counts
            SPEED.merge(player, speed, (old, now) -> Math.max(now, old * 0.7));
            boolean self = player == mc.player;
            double feet = player.y - (self ? player.standingEyeHeight : 0);
            ParticleFx.velocity(GAME, self ? null : player.name, player.x, feet, player.z, vx, vy, vz, false);
        }
    }

    /** the local player attacked something */
    public static void attacked(PlayerEntity player, Entity victim) {
        Minecraft mc = Beta.minecraft();
        if (player != mc.player) return;
        // from the eye to the nearest point of what was hit
        double eyeY = player.y - player.standingEyeHeight + player.getEyeHeight();
        double dx = Math.max(Math.max(victim.boundingBox.minX - player.x, 0), player.x - victim.boundingBox.maxX);
        double dy = Math.max(Math.max(victim.boundingBox.minY - eyeY, 0), eyeY - victim.boundingBox.maxY);
        double dz = Math.max(Math.max(victim.boundingBox.minZ - player.z, 0), player.z - victim.boundingBox.maxZ);
        Hud.hit(Math.sqrt(dx * dx + dy * dy + dz * dz));
        double vx = player.x - player.prevX;
        double vy = player.y - player.prevY;
        double vz = player.z - player.prevZ;
        ParticleFx.hit(GAME, null, victim.x, victim.boundingBox.minY, victim.z, vx, vy, vz,
                SPEED.getOrDefault(player, 0.0), false);
    }

    /** a key or mouse button changed; in the world or in a screen */
    public static void input(String key, boolean mouse, boolean down) {
        Minecraft mc = Beta.minecraft();
        if (mc.currentScreen != null || mc.player == null) return;
        if (down) {
            for (Keys.Action action : Keys.Action.values()) {
                if (Keybinds.of(action.name()).equals(key)) Keys.pressed(GAME, action);
            }
        }
        Macros.key(GAME, key, down);
        Avatars.key(key, down);
        InputTimeline.input(Keybinds.label(key), mouse, down);
    }

    public static void keyEvent() {
        int code = Keyboard.getEventKey();
        if (code != 0 && !Keyboard.isRepeatEvent()) input(Keybinds.keyboard(code), false, Keyboard.getEventKeyState());
    }

    public static void hud(boolean screenOpen) {
        Minecraft mc = Beta.minecraft();
        if (mc.player == null) return;
        BetaCanvas canvas = new BetaCanvas();
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_LIGHTING);
        if (mc.options.hideHud) Hud.renderHidden(canvas);
        else Hud.render(canvas, screenOpen);
        String message = Avatars.actionbar();
        if (!message.isEmpty() && !mc.options.hideHud) {
            canvas.text(message, (canvas.width() - canvas.textWidth(message)) / 2, canvas.height() - 62, 0xFFFFFFFF);
        }
        GL11.glColor4f(1, 1, 1, 1);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    /** true when the custom crosshair took the game's place */
    public static boolean crosshair() {
        if (!Config.data.crosshair.enabled || Config.data.hudOff) return false;
        Hud.crosshair(new BetaCanvas());
        return true;
    }

    /** lines drawn into the world, after it and before the hand */
    public static void world(float tickDelta) {
        Minecraft mc = Beta.minecraft();
        if (mc.player == null || mc.camera == null || !HitRange.active() || Config.data.hudOff) return;
        double cx = mc.camera.lastTickX + (mc.camera.x - mc.camera.lastTickX) * tickDelta;
        double cy = mc.camera.lastTickY + (mc.camera.y - mc.camera.lastTickY) * tickDelta;
        double cz = mc.camera.lastTickZ + (mc.camera.z - mc.camera.lastTickZ) * tickDelta;
        PlayerEntity p = mc.player;
        double x = p.lastTickX + (p.x - p.lastTickX) * tickDelta;
        double y = p.lastTickY + (p.y - p.lastTickY) * tickDelta - p.standingEyeHeight;
        double z = p.lastTickZ + (p.z - p.lastTickZ) * tickDelta;
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_CULL_FACE);
        HitRange.render((x1, y1, z1, x2, y2, z2, width, argb) -> {
            // a ribbon of the given width in blocks, turned to face the camera
            double ax = x1 - cx, ay = y1 - cy, az = z1 - cz, bx = x2 - cx, by = y2 - cy, bz = z2 - cz;
            double dx = bx - ax, dy = by - ay, dz = bz - az;
            double sx = dy * az - dz * ay, sy = dz * ax - dx * az, sz = dx * ay - dy * ax;
            double length = Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (length < 1e-9) return;
            double half = width / 2 / length;
            sx *= half;
            sy *= half;
            sz *= half;
            GL11.glColor4f((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex3d(ax + sx, ay + sy, az + sz);
            GL11.glVertex3d(ax - sx, ay - sy, az - sz);
            GL11.glVertex3d(bx - sx, by - sy, bz - sz);
            GL11.glVertex3d(bx + sx, by + sy, bz + sz);
            GL11.glEnd();
        }, x, y, z, 3, 0, GAME.entityInReach());
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1, 1, 1, 1);
        GL11.glPopMatrix();
    }
}
