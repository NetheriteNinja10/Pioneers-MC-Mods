package org.pioneers.utility.mc.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** for the scripted tests, which put the mouse somewhere without moving the real one */
@Mixin(MouseHandler.class)
public interface MouseAccessor {
    @Accessor("xpos")
    void pioneers$x(double x);

    @Accessor("ypos")
    void pioneers$y(double y);
}
