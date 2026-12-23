package org.pioneers.beta.avatar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;
import org.pioneers.beta.Beta;
import org.pioneers.beta.account.Account;
import org.pioneers.beta.client.Ids;

/** What a script can ask of the game: numbers and names in and out, and nothing that reaches past them. */
final class Host {
    /** modern particle names that beta has under its own */
    private static final Map<String, String> PARTICLES = Map.ofEntries(Map.entry("dust", "reddust"), Map.entry("enchant", "portal"),
            Map.entry("large_smoke", "largesmoke"), Map.entry("item_snowball", "snowballpoof"), Map.entry("item_slime", "slime"),
            Map.entry("poof", "explode"), Map.entry("explosion", "explode"), Map.entry("rain", "splash"), Map.entry("snowflake", "snowshovel"),
            Map.entry("end_rod", "explode"), Map.entry("happy_villager", "note"), Map.entry("crit", "reddust"));
    private static final Map<String, String> SOUNDS = Map.of("entity.experience_orb.pickup", "random.orb",
            "entity.item.pickup", "random.pop", "ui.button.click", "random.click", "entity.generic.explode", "random.explode",
            "entity.arrow.shoot", "random.bow", "entity.chicken.egg", "mob.chicken.plop", "block.note_block.harp", "note.harp",
            "entity.cat.ambient", "mob.cat.meow", "entity.wolf.ambient", "mob.wolf.bark", "entity.pig.ambient", "mob.pig");

    private final Avatar avatar;
    private final Set<String> warned = new HashSet<>();
    String actionbar = "";
    long actionbarUntil;

    Host(Avatar avatar) {
        this.avatar = avatar;
    }

    LuaTable table() {
        LuaTable host = new LuaTable();
        def(host, "warn", a -> {
            String name = a.checkjstring(1);
            if (warned.size() < 200 && warned.add(name)) {
                Beta.LOGGER.warn("avatar {}: {} is not available on beta 1.7.3", avatar.name, name);
            }
            return LuaValue.NONE;
        });
        def(host, "tree", a -> tree(avatar.root.children));
        def(host, "anims", a -> {
            LuaTable out = new LuaTable();
            for (int i = 0; i < avatar.animations.size(); i++) {
                LuaTable one = new LuaTable();
                one.set("id", i);
                one.set("name", avatar.animations.get(i).name);
                one.set("model", avatar.animationModels.get(i));
                out.set(i + 1, one);
            }
            return out;
        });
        def(host, "set", this::set);
        def(host, "get", this::get);
        def(host, "anim", this::anim);
        def(host, "vanilla", a -> {
            avatar.vanilla(a.checkjstring(1), a.toboolean(2));
            return LuaValue.NONE;
        });
        def(host, "vanillaGet", a -> LuaValue.valueOf(avatar.vanillaShown(a.checkjstring(1))));
        def(host, "player", this::player);
        def(host, "world", this::world);
        def(host, "actionbar", a -> {
            actionbar = cut(a.checkjstring(1), 200);
            actionbarUntil = System.currentTimeMillis() + 3000;
            return LuaValue.NONE;
        });
        def(host, "particle", a -> {
            Minecraft mc = Beta.minecraft();
            if (mc.world != null) {
                String name = local(a.checkjstring(1));
                mc.world.addParticle(PARTICLES.getOrDefault(name, name), a.optdouble(2, 0), a.optdouble(3, 0), a.optdouble(4, 0),
                        a.optdouble(5, 0), a.optdouble(6, 0), a.optdouble(7, 0));
            }
            return LuaValue.NONE;
        });
        def(host, "sound", a -> {
            Minecraft mc = Beta.minecraft();
            if (mc.world != null) {
                String name = local(a.checkjstring(1));
                mc.world.playSound(a.optdouble(2, 0), a.optdouble(3, 0), a.optdouble(4, 0), SOUNDS.getOrDefault(name, name),
                        (float) Math.min(1, a.optdouble(5, 1)), (float) a.optdouble(6, 1));
            }
            return LuaValue.NONE;
        });
        return host;
    }

    private static void def(LuaTable table, String name, Function<Varargs, Varargs> body) {
        table.set(name, Script.function(body));
    }

    private static String local(String id) {
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }

    private static String cut(String s, int most) {
        return s.length() > most ? s.substring(0, most) : s;
    }

    private static LuaTable tree(List<Part> parts) {
        LuaTable out = new LuaTable();
        int i = 1;
        for (Part part : parts) {
            LuaTable node = new LuaTable();
            node.set("id", part.id);
            node.set("name", part.name);
            node.set("children", tree(part.children));
            out.set(i++, node);
        }
        return out;
    }

    private static float[] three(Varargs a, int from) {
        float[] out = new float[3];
        for (int i = 0; i < 3; i++) {
            double v = a.optdouble(from + i, 0);
            out[i] = Double.isFinite(v) ? (float) v : 0;
        }
        return out;
    }

    private Varargs set(Varargs a) {
        Part part = a.checkint(1) == 0 ? avatar.root : avatar.parts.get(a.checkint(1));
        if (part == null) return LuaValue.NONE;
        switch (a.checkjstring(2)) {
            case "rot" -> part.scriptRot = three(a, 3);
            case "pos" -> part.scriptPos = three(a, 3);
            case "scale" -> part.scriptScale = three(a, 3);
            case "offsetRot" -> part.offsetRot = three(a, 3);
            case "colour" -> part.colour = three(a, 3);
            case "visible" -> part.visible = a.arg(3).isnil() ? null : a.toboolean(3);
            case "opacity" -> part.opacity = (float) Math.max(0, Math.min(1, a.optdouble(3, 1)));
            case "parent" -> {
                String wanted = a.tojstring(3);
                part.type = Part.Type.NONE;
                for (String name : new String[]{"Head", "Body", "LeftArm", "RightArm", "LeftLeg", "RightLeg", "World", "Hud",
                        "Skull", "Portrait", "Arrow", "Trident", "Item"}) {
                    if (wanted.equalsIgnoreCase(name)) part.type = Part.Type.of(name);
                }
            }
            default -> {
            }
        }
        return LuaValue.NONE;
    }

    private static Varargs numbers(float[] v) {
        return LuaValue.varargsOf(new LuaValue[]{LuaValue.valueOf(v[0]), LuaValue.valueOf(v[1]), LuaValue.valueOf(v[2])});
    }

    private Varargs get(Varargs a) {
        Part part = a.checkint(1) == 0 ? avatar.root : avatar.parts.get(a.checkint(1));
        if (part == null) return LuaValue.NIL;
        return switch (a.checkjstring(2)) {
            case "rot" -> numbers(part.scriptRot != null ? part.scriptRot : part.rotation);
            case "originRot" -> numbers(part.rotation);
            case "pivot" -> numbers(part.origin);
            case "pos" -> numbers(part.scriptPos != null ? part.scriptPos : new float[3]);
            case "scale" -> numbers(part.scriptScale != null ? part.scriptScale : new float[]{1, 1, 1});
            case "offsetRot" -> numbers(part.offsetRot != null ? part.offsetRot : new float[3]);
            case "animRot" -> numbers(part.animRot);
            case "animPos" -> numbers(part.animPos);
            case "colour" -> numbers(part.colour);
            case "visible" -> LuaValue.valueOf(part.shown());
            case "opacity" -> LuaValue.valueOf(part.opacity);
            default -> LuaValue.NIL;
        };
    }

    private Varargs anim(Varargs a) {
        int id = a.checkint(1);
        if (id < 0 || id >= avatar.animations.size()) return LuaValue.NIL;
        Anim anim = avatar.animations.get(id);
        switch (a.checkjstring(2)) {
            case "play" -> anim.play();
            case "stop" -> anim.stop();
            case "pause" -> anim.paused = true;
            case "playing" -> {
                return LuaValue.valueOf(anim.playing && !anim.paused);
            }
            case "paused" -> {
                return LuaValue.valueOf(anim.playing && anim.paused);
            }
            case "speed" -> anim.speed = (float) a.optdouble(3, 1);
            case "getspeed" -> {
                return LuaValue.valueOf(anim.speed);
            }
            case "blend" -> anim.blend = (float) a.optdouble(3, 1);
            case "time" -> anim.time = (float) a.optdouble(3, 0);
            case "gettime" -> {
                return LuaValue.valueOf(anim.time);
            }
            case "loop" -> {
                String loop = a.optjstring(3, "ONCE").toUpperCase(java.util.Locale.ROOT);
                anim.loop = loop.equals("LOOP") ? Anim.Loop.LOOP : loop.equals("HOLD") ? Anim.Loop.HOLD : Anim.Loop.ONCE;
            }
            default -> {
            }
        }
        return LuaValue.NONE;
    }

    private static double mix(double from, double to, double delta) {
        return from + (to - from) * delta;
    }

    private static Varargs doubles(double... v) {
        LuaValue[] out = new LuaValue[v.length];
        for (int i = 0; i < v.length; i++) out[i] = LuaValue.valueOf(v[i]);
        return LuaValue.varargsOf(out);
    }

    private Varargs player(Varargs a) {
        PlayerEntity p = Beta.minecraft().player;
        String what = a.checkjstring(1);
        if (p == null) return LuaValue.NIL;
        double delta = a.arg(2).isnumber() ? a.todouble(2) : 1;
        return switch (what) {
            // the game holds the player's position at the eyes
            case "pos" -> doubles(mix(p.prevX, p.x, delta), mix(p.prevY, p.y, delta) - p.standingEyeHeight, mix(p.prevZ, p.z, delta));
            case "velocity" -> doubles(p.x - p.prevX, p.y - p.prevY, p.z - p.prevZ);
            case "look" -> {
                double yaw = Math.toRadians(mix(p.prevYaw, p.yaw, delta)), pitch = Math.toRadians(mix(p.prevPitch, p.pitch, delta));
                yield doubles(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
            }
            case "rot" -> doubles(mix(p.prevPitch, p.pitch, delta), mix(p.prevYaw, p.yaw, delta));
            case "bodyYaw" -> LuaValue.valueOf(mix(p.lastBodyYaw, p.bodyYaw, delta));
            case "crouching" -> LuaValue.valueOf(p.isSneaking());
            case "sprinting", "no" -> LuaValue.FALSE;
            case "onGround" -> LuaValue.valueOf(p.onGround);
            case "inWater" -> LuaValue.valueOf(p.isSubmergedInWater());
            case "underwater" -> LuaValue.valueOf(p.isInFluid(Material.WATER));
            case "inLava" -> LuaValue.valueOf(p.isTouchingLava());
            case "onFire" -> LuaValue.valueOf(p.isOnFire());
            case "health" -> LuaValue.valueOf(p.health);
            case "maxHealth", "food" -> LuaValue.valueOf(20);
            case "armor" -> LuaValue.valueOf(p.inventory.getTotalArmorDurability());
            case "name" -> LuaValue.valueOf(p.name);
            case "uuid" -> LuaValue.valueOf(dashed(Account.current()));
            case "pose" -> LuaValue.valueOf(p.isSleeping() ? "SLEEPING" : p.isSneaking() ? "CROUCHING" : "STANDING");
            case "alive" -> LuaValue.valueOf(p.isAlive());
            case "loaded" -> LuaValue.TRUE;
            case "eyeHeight" -> LuaValue.valueOf(p.isSneaking() ? 1.54 : 1.62);
            case "swinging" -> LuaValue.valueOf(p.handSwinging);
            case "swingTime" -> LuaValue.valueOf(p.handSwingTicks);
            case "air" -> LuaValue.valueOf(p.air);
            case "climbing" -> LuaValue.valueOf(p.isOnLadder());
            case "sleeping" -> LuaValue.valueOf(p.isSleeping());
            case "dimension" -> LuaValue.valueOf(p.dimensionId == -1 ? "minecraft:the_nether" : "minecraft:overworld");
            case "item" -> {
                int slot = a.optint(2, 1);
                ItemStack stack = slot == 1 ? p.inventory.getSelectedItem() : slot >= 3 && slot <= 6 ? p.inventory.getArmorStack(slot - 3) : null;
                yield LuaValue.varargsOf(LuaValue.valueOf(stack == null ? "minecraft:air" : Ids.of(stack.itemId)),
                        LuaValue.valueOf(stack == null ? 0 : stack.count));
            }
            default -> LuaValue.NIL;
        };
    }

    private static String dashed(Account account) {
        String id = account.uuid().length() == 32 ? account.uuid() : java.util.UUID.nameUUIDFromBytes(
                ("OfflinePlayer:" + account.name()).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString().replace("-", "");
        return id.substring(0, 8) + "-" + id.substring(8, 12) + "-" + id.substring(12, 16) + "-" + id.substring(16, 20) + "-" + id.substring(20);
    }

    private Varargs world(Varargs a) {
        Minecraft mc = Beta.minecraft();
        return switch (a.checkjstring(1)) {
            case "time" -> LuaValue.valueOf(mc.world == null ? 0 : (double) mc.world.getTime());
            case "dayTime" -> LuaValue.valueOf(mc.world == null ? 0 : (double) (mc.world.getTime() % 24000));
            case "rain" -> LuaValue.valueOf(mc.world == null ? 0 : mc.world.getRainGradient(1));
            case "fps" -> {
                String fps = mc.debugText.split(" ")[0];
                yield LuaValue.valueOf(fps.matches("\\d{1,6}") ? Integer.parseInt(fps) : 0);
            }
            case "millis" -> LuaValue.valueOf((double) System.currentTimeMillis());
            case "paused" -> LuaValue.valueOf(mc.paused);
            default -> LuaValue.NIL;
        };
    }
}
