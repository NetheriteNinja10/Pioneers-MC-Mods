package org.pioneers.utility.mc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.ChargedProjectiles;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.ServerPolicy;

/**
 * Client-side prediction only. None of this sends, drops or changes a packet; it only stops the client from waiting
 * for the server before showing what the server is going to say.
 */
public final class Optimizers {
    private record Crystal(Entity entity, long deadline) {
    }

    private static final List<Crystal> CRYSTALS = new ArrayList<>();
    private static long tick;
    /** how often each predictor acted, for the test script */
    public static int crystals, shots;
    private static long lastStop = -1000;
    private static ItemStack firedStack;
    private static ChargedProjectiles firedLoad;
    private static long firedDeadline;

    private Optimizers() {
    }

    /** ticks a round trip to the server takes, with some slack */
    private static int roundTrip() {
        Minecraft mc = Minecraft.getInstance();
        PlayerInfo info = mc.getConnection() == null || mc.player == null ? null
                : mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return (info == null ? 0 : Math.min(info.getLatency(), 2000) / 50) + 6;
    }

    static void tick(Minecraft mc) {
        tick++;
        CRYSTALS.removeIf(c -> {
            if (tick < c.deadline) return false;
            // the server never confirmed the removal: put the crystal back
            if (mc.level.getEntity(c.entity.getId()) == null && c.entity.level() == mc.level) {
                restore(mc, c.entity);
            }
            return true;
        });
        if (firedStack != null && tick >= firedDeadline) {
            // an accepted shot always brings a slot update, which replaces the stack; still ours means refused
            boolean stillHeld = mc.player.getMainHandItem() == firedStack || mc.player.getOffhandItem() == firedStack;
            ChargedProjectiles now = firedStack.get(DataComponents.CHARGED_PROJECTILES);
            if (stillHeld && !mc.player.isUsingItem() && (now == null || now.isEmpty())) {
                firedStack.set(DataComponents.CHARGED_PROJECTILES, firedLoad);
            }
            firedStack = null;
        }
    }

    private static void restore(Minecraft mc, Entity gone) {
        EndCrystal copy = new EndCrystal(mc.level, gone.getX(), gone.getY(), gone.getZ());
        copy.setShowBottom(((EndCrystal) gone).showsBottom());
        copy.setId(gone.getId());
        copy.setUUID(gone.getUUID());
        mc.level.addEntity(copy);
    }

    /** the server removed an entity itself, so nothing needs restoring */
    public static void removedByServer(int id) {
        CRYSTALS.removeIf(c -> c.entity.getId() == id);
    }

    /** after the vanilla attack (packet sent, sprint reset done): hide a crystal that is about to break */
    public static void attacked(LocalPlayer player, Entity target) {
        if (!Config.data.optimizers.crystal || ServerPolicy.crystalBlocked() || !(target instanceof EndCrystal) || player.isSpectator()) return;
        // weakness can reduce the hit to nothing, in which case the crystal survives
        if (player.hasEffect(MobEffects.WEAKNESS) && player.getAttributeValue(Attributes.ATTACK_DAMAGE) <= 0) return;
        CRYSTALS.add(new Crystal(target, tick + roundTrip() + 20));
        target.discard();
        crystals++;
    }

    /** food and drink whose time is up, but which the server has not yet confirmed */
    public static boolean finishedEating(LivingEntity entity) {
        if (!Config.data.optimizers.consumable || entity != Minecraft.getInstance().player || !entity.isUsingItem()) {
            return false;
        }
        ItemUseAnimation anim = entity.getUseItem().getUseAnimation();
        return (anim == ItemUseAnimation.EAT || anim == ItemUseAnimation.DRINK) && entity.getUseItemRemainingTicks() <= 0;
    }

    private static boolean useGuard() {
        return Config.data.optimizers.consumable || Config.data.optimizers.crossbow;
    }

    public static void stoppedUsing() {
        lastStop = tick;
    }

    /** a late "you are using an item" from the server after the use already ended here */
    public static boolean staleStart() {
        return useGuard() && !Minecraft.getInstance().options.keyUse.isDown() && tick - lastStop <= roundTrip();
    }

    /** a late "you stopped" meant for the previous use, arriving after a new one began */
    public static boolean staleStop(int ticksUsed) {
        return useGuard() && Minecraft.getInstance().options.keyUse.isDown() && tick - lastStop <= roundTrip()
                && ticksUsed < tick - lastStop;
    }

    /** a charged crossbow was just fired: show it empty now so reloading can start without waiting for the server */
    public static void firedCrossbow(ItemStack stack, ChargedProjectiles load) {
        if (!Config.data.optimizers.crossbow) return;
        stack.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
        shots++;
        firedStack = stack;
        firedLoad = load;
        firedDeadline = tick + roundTrip() + 20;
    }
}
