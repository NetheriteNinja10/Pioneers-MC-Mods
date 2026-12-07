package org.pioneers.utility.mc;

import net.minecraft.world.entity.LivingEntity;

/** Added to every item render state: how big to draw it and who holds it. */
public interface ItemInfo {
    void pioneers$set(float scale, LivingEntity holder);
}
