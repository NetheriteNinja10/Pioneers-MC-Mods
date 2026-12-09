package org.pioneers.utility.mc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.pioneers.utility.core.Canvas;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Game;
import org.pioneers.utility.core.ShulkerPreview;

/** Reads a carried shulker box and hands its slots to the preview. */
public final class Shulkers {
    /** a slot the test script pretends the mouse is on, or -1 */
    public static int forced = -1;

    private Shulkers() {
    }

    public static boolean wanted(ItemStack box) {
        return Config.data.shulker.enabled && box.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock;
    }

    public static void draw(Canvas c, ItemStack box, int mouseX, int mouseY) {
        NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        List<Game.Stack> slots = new ArrayList<>();
        int[] limits = new int[items.size()];
        for (int i = 0; i < items.size(); i++) {
            slots.add(McGame.stack(items.get(i)));
            limits[i] = items.get(i).getMaxStackSize();
        }
        ShulkerPreview.draw(c, slots, limits, box.getHoverName().getString(), mouseX, mouseY);
    }
}
