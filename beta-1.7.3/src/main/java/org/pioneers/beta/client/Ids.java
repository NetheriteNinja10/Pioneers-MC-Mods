package org.pioneers.beta.client;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.client.resource.language.TranslationStorage;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Beta numbers its items; the shared code names them as later versions do. The names used by features and worth typing
 * are listed; the rest are "beta:item_<number>".
 */
public final class Ids {
    private static final Map<String, Integer> BY_NAME = new LinkedHashMap<>();
    private static final Map<Integer, String> BY_ID = new LinkedHashMap<>();

    static {
        String[] blocks = {"1:stone", "2:grass_block", "3:dirt", "4:cobblestone", "5:oak_planks", "12:sand", "13:gravel",
                "17:oak_log", "20:glass", "46:tnt", "49:obsidian", "50:torch", "54:chest", "58:crafting_table", "89:glowstone",
                "91:jack_o_lantern"};
        String[] items = {"256:iron_shovel", "257:iron_pickaxe", "258:iron_axe", "259:flint_and_steel", "260:apple", "261:bow",
                "262:arrow", "263:coal", "264:diamond", "265:iron_ingot", "266:gold_ingot", "267:iron_sword", "268:wooden_sword",
                "269:wooden_shovel", "270:wooden_pickaxe", "271:wooden_axe", "272:stone_sword", "273:stone_shovel",
                "274:stone_pickaxe", "275:stone_axe", "276:diamond_sword", "277:diamond_shovel", "278:diamond_pickaxe",
                "279:diamond_axe", "280:stick", "281:bowl", "282:mushroom_stew", "283:golden_sword", "284:golden_shovel",
                "285:golden_pickaxe", "286:golden_axe", "287:string", "289:gunpowder", "290:wooden_hoe", "291:stone_hoe",
                "292:iron_hoe", "293:diamond_hoe", "294:golden_hoe", "297:bread", "298:leather_helmet", "299:leather_chestplate",
                "300:leather_leggings", "301:leather_boots", "302:chainmail_helmet", "303:chainmail_chestplate",
                "304:chainmail_leggings", "305:chainmail_boots", "306:iron_helmet", "307:iron_chestplate", "308:iron_leggings",
                "309:iron_boots", "310:diamond_helmet", "311:diamond_chestplate", "312:diamond_leggings", "313:diamond_boots",
                "314:golden_helmet", "315:golden_chestplate", "316:golden_leggings", "317:golden_boots", "319:porkchop",
                "320:cooked_porkchop", "322:golden_apple", "325:bucket", "326:water_bucket", "327:lava_bucket", "332:snowball",
                "346:fishing_rod", "349:cod", "350:cooked_cod", "354:cake", "355:red_bed", "357:cookie", "358:filled_map",
                "359:shears"};
        for (String[] list : new String[][]{blocks, items}) {
            for (String entry : list) {
                String[] p = entry.split(":");
                BY_NAME.put("minecraft:" + p[1], Integer.parseInt(p[0]));
                BY_ID.put(Integer.parseInt(p[0]), "minecraft:" + p[1]);
            }
        }
    }

    private Ids() {
    }

    public static String of(int id) {
        String known = BY_ID.get(id);
        return known != null ? known : "beta:item_" + id;
    }

    /** the number for a name, or -1 */
    public static int number(String name) {
        Integer known = BY_NAME.get(name);
        if (known != null) return known;
        if (name.startsWith("beta:item_")) {
            try {
                int id = Integer.parseInt(name.substring(10));
                return exists(id) ? id : -1;
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    private static boolean exists(int id) {
        if (id <= 0 || id >= Item.ITEMS.length || Item.ITEMS[id] == null) return false;
        return id >= 256 || Block.BLOCKS[id] != null;
    }

    public static java.util.Set<String> all() {
        java.util.Set<String> out = new java.util.LinkedHashSet<>(BY_NAME.keySet());
        for (int id = 1; id < Item.ITEMS.length; id++) if (exists(id)) out.add(of(id));
        return out;
    }

    public static String name(ItemStack stack) {
        try {
            String name = TranslationStorage.getInstance().get(stack.getTranslationKey() + ".name");
            return name == null || name.isEmpty() ? of(stack.itemId) : name;
        } catch (RuntimeException e) {
            return of(stack.itemId);
        }
    }
}
