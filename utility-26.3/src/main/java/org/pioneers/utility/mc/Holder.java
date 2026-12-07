package org.pioneers.utility.mc;

import net.minecraft.world.entity.LivingEntity;

/** Whose held item is being rendered right now; null for GUI and dropped items. */
public final class Holder {
    public static LivingEntity entity;

    private Holder() {
    }
}
