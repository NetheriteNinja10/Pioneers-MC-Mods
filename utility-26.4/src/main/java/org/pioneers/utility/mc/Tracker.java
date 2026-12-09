package org.pioneers.utility.mc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Fx;
import org.pioneers.utility.core.ParticleFx;
import org.pioneers.utility.mc.mixin.LivingEntityAccessor;

/** Per-tick observation of the other entities: speeds for the effects, pearls, and other players' shields. */
public final class Tracker {
    private record Seen(Vec3 pos, long tick) {
    }

    private static final Map<Integer, Double> SPEED = new HashMap<>();
    private static final Map<Integer, Long> SNAPPED = new HashMap<>();
    private static final Map<Integer, Seen> PEARLS = new HashMap<>();
    private static long tick;

    private Tracker() {
    }

    static void reset() {
        SPEED.clear();
        SNAPPED.clear();
        PEARLS.clear();
        Ghosts.clear();
        Fx.clear();
        ParticleFx.clear();
    }

    static boolean isMace(ItemStack stack) {
        return stack.is(Items.MACE);
    }

    static boolean isSpear(ItemStack stack) {
        return stack.has(DataComponents.KINETIC_WEAPON);
    }

    private static Vec3 moved(Entity e) {
        return new Vec3(e.getX() - e.xOld, e.getY() - e.yOld, e.getZ() - e.zOld);
    }

    static void tick(Minecraft mc) {
        tick++;
        ParticleFx.tick(Utility.GAME);
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof ThrownEnderpearl) {
                PEARLS.put(e.getId(), new Seen(e.position(), tick));
            }
        }
        PEARLS.values().removeIf(s -> tick - s.tick > 20);
        SNAPPED.values().removeIf(until -> tick > until);

        for (AbstractClientPlayer p : mc.level.players()) {
            Vec3 v = moved(p);
            // keeps the fastest recent speed so a hit that stops the fall still counts
            SPEED.merge(p.getId(), v.length(), (old, now) -> Math.max(now, old * 0.7));
            boolean self = p == mc.player;
            ParticleFx.velocity(Utility.GAME, self ? null : p.getUUID().toString(), p.getX(), p.getY(), p.getZ(),
                    v.x, v.y, v.z, isMace(p.getMainHandItem()) || isSpear(p.getMainHandItem()));
            if (isMace(p.getMainHandItem()) && Config.data.velocity.mace
                    || isSpear(p.getMainHandItem()) && Config.data.velocity.spear) {
                Fx.velocity(p.getX(), p.getY(), p.getZ(), v.x, v.y, v.z, self, (int) tick);
            }
        }
        if (Config.data.fixes.shield) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof LivingEntity living && e != mc.player) repairUse(living);
            }
        }
    }

    /**
     * MC-238293: when the "using item" flag arrives before the item that is being used, the client drops the use and
     * the entity never shows it (a shield stays lowered). Pick the item up again from the hand.
     */
    private static void repairUse(LivingEntity e) {
        if (!e.isUsingItem()) return;
        ItemStack inHand = e.getItemInHand(e.getUsedItemHand());
        if (e.getUseItem().isEmpty() && !inHand.isEmpty()) {
            LivingEntityAccessor access = (LivingEntityAccessor) e;
            access.pioneers$setUseItem(inHand);
            access.pioneers$setUseItemRemaining(inHand.getUseDuration(e));
        }
    }

    /** the speed to credit an attacker with */
    public static double speed(Player p) {
        return Math.max(moved(p).length(), SPEED.getOrDefault(p.getId(), 0.0));
    }

    public static void hit(Player attacker, Entity victim) {
        boolean weapon = isMace(attacker.getMainHandItem()) || isSpear(attacker.getMainHandItem());
        Vec3 motion = moved(attacker);
        ParticleFx.hit(Utility.GAME, attacker == Minecraft.getInstance().player ? null : attacker.getUUID().toString(),
                victim.getX(), victim.getY(), victim.getZ(), motion.x, motion.y, motion.z, speed(attacker), weapon);
        if (!weapon) return;
        Fx.hit(victim.getX(), victim.getY(), victim.getZ(), victim.getBbHeight(), speed(attacker),
                attacker == Minecraft.getInstance().player);
    }

    /** a teleport of another player that ends next to an ender pearl is a pearl landing */
    public static void teleported(Entity entity, double x, double y, double z) {
        if (!Config.data.fixes.noPearl || !(entity instanceof AbstractClientPlayer)
                || entity == Minecraft.getInstance().player || entity.position().distanceToSqr(x, y, z) < 4) return;
        for (Seen pearl : PEARLS.values()) {
            if (pearl.pos.distanceToSqr(x, y, z) < 36) {
                SNAPPED.put(entity.getId(), tick + 4);
                return;
            }
        }
    }

    /** how far ahead of its interpolated position a freshly pearled player should be drawn */
    public static Vec3 renderOffset(Entity entity, float partial) {
        if (!SNAPPED.containsKey(entity.getId())) return null;
        InterpolationHandler interpolation = entity.getInterpolation();
        if (interpolation == null || !interpolation.hasActiveInterpolation()) return null;
        return interpolation.target().position().subtract(entity.getPosition(partial));
    }

    /** spear jabs do not pass through MultiPlayerGameMode.attack, so our own are taken from the damage event */
    public static boolean hitOnDamage(Player attacker) {
        return attacker != Minecraft.getInstance().player || isSpear(attacker.getMainHandItem());
    }

    static List<AbstractClientPlayer> snapped(Minecraft mc) {
        List<AbstractClientPlayer> out = new ArrayList<>();
        for (int id : SNAPPED.keySet()) {
            if (mc.level.getEntity(id) instanceof AbstractClientPlayer p) out.add(p);
        }
        return out;
    }
}
