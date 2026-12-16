package org.pioneers.utility.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import org.pioneers.utility.core.Trims;

/** The custom trim colour of the armor piece being drawn: set when the piece starts, cleared when it is done. */
public final class TrimTint {
    /** ARGB, or 0 when the piece keeps its own trim colour */
    public static int colour;
    /** what the piece's item group asks for, or null */
    public static Trims.Entry look;

    private TrimTint() {
    }

    public static void begin(HumanoidRenderState state, ItemStack stack) {
        colour = 0;
        look = null;
        Minecraft mc = Minecraft.getInstance();
        if (!(state instanceof AvatarRenderState avatar) || mc.level == null || stack.isEmpty()) return;
        if (!(mc.level.getEntity(avatar.id) instanceof Player player)) return;
        String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        look = Trims.look(player == mc.player ? null : player.getUUID().toString(), item);
        colour = Trims.tint(look, System.currentTimeMillis());
    }

    /** the 8 shades the piece's trim is drawn in, or null */
    public static int[] shades() {
        return look == null || look.shades().isEmpty() ? null : look.shades().stream().mapToInt(Integer::intValue).toArray();
    }

    /** Trim pictures are made in each trim material's colours; the palest one takes a new colour best. */
    public static ArmorTrim palest(ArmorTrim trim) {
        if (colour == 0) return trim;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return trim;
        var quartz = mc.level.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL).get(TrimMaterials.QUARTZ);
        return quartz.isPresent() ? new ArmorTrim(quartz.get(), trim.pattern()) : trim;
    }
}
