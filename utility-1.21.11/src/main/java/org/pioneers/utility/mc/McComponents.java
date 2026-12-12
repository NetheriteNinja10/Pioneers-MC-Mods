package org.pioneers.utility.mc;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.pioneers.utility.core.ComponentsApi;

/** Data components of the held item, read and written through their codecs, so modded ones work the same. */
final class McComponents implements ComponentsApi {
    private Map<String, List<String>> samples;

    private static ItemStack stack() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
    }

    private static HolderLookup.Provider access() {
        return Minecraft.getInstance().level.registryAccess();
    }

    private static DynamicOps<Tag> ops() {
        return access().createSerializationContext(NbtOps.INSTANCE);
    }

    private static String id(DataComponentType<?> type) {
        return String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type));
    }

    private static DataComponentType<?> type(String id) {
        Identifier at = Identifier.tryParse(id);
        return at == null ? null : BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(at);
    }

    private static String encode(TypedDataComponent<?> component) {
        if (component.type().codec() == null) return null;
        try {
            return component.encodeValue(ops()).result().map(Tag::toString).orElse(null);
        } catch (RuntimeException e) {
            return null; // a mod's codec that needs more than a registry to write
        }
    }

    private static Tag read(String value) throws CommandSyntaxException {
        return TagParser.create(NbtOps.INSTANCE).parseFully(value);
    }

    @Override
    public String item() {
        ItemStack held = stack();
        return held.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
    }

    @Override
    public List<Held> held() {
        ItemStack held = stack();
        if (held.isEmpty()) return List.of();
        DataComponentPatch patch = held.getComponentsPatch();
        List<Held> out = new ArrayList<>();
        for (TypedDataComponent<?> component : held.getComponents()) {
            String value = encode(component);
            if (value != null) out.add(new Held(id(component.type()), value, patch.get(component.type()) == null));
        }
        out.sort(Comparator.comparing(Held::fromItem).thenComparing(Held::id));
        return out;
    }

    @Override
    public List<String> types() {
        List<String> out = new ArrayList<>();
        for (DataComponentType<?> type : BuiltInRegistries.DATA_COMPONENT_TYPE) {
            if (type.codec() != null) out.add(id(type));
        }
        out.sort(null);
        return out;
    }

    @Override
    public String check(String id, String value) {
        DataComponentType<?> type = type(id);
        if (type == null || type.codec() == null) return "there is no component " + id;
        try {
            return type.codec().parse(ops(), read(value)).error().map(e -> e.message()).orElse(null);
        } catch (CommandSyntaxException | RuntimeException e) {
            return e.getMessage();
        }
    }

    @Override
    public List<String> fields(String id) {
        DataComponentType<?> type = type(id);
        Codec<?> codec = type == null ? null : type.codec();
        if (!(codec instanceof MapCodec.MapCodecCodec<?> map)) return List.of();
        return map.codec().keys(NbtOps.INSTANCE).map(key -> key.asString().orElse("")).toList();
    }

    @Override
    public List<String> samples(String id) {
        if (samples == null) {
            Map<String, Set<String>> found = new LinkedHashMap<>();
            for (Item item : BuiltInRegistries.ITEM) {
                for (TypedDataComponent<?> component : item.components()) {
                    Set<String> of = found.computeIfAbsent(id(component.type()), k -> new LinkedHashSet<>());
                    if (of.size() >= 120) continue;
                    String value = encode(component);
                    if (value != null) of.add(value);
                }
            }
            samples = new LinkedHashMap<>();
            found.forEach((key, values) -> samples.put(key, List.copyOf(values)));
        }
        return samples.getOrDefault(id, List.of());
    }

    @Override
    public Map<String, String> templates() {
        String name = "{text:\"My item\",italic:false}";
        Map<String, String> out = new LinkedHashMap<>();
        String[][] all = {
            {"custom_name", name}, {"item_name", name}, {"lore", "[{text:\"A line\",italic:false}]"},
            {"damage", "0"}, {"max_damage", "100"}, {"max_stack_size", "64"}, {"unbreakable", "{}"},
            {"enchantments", "{\"minecraft:sharpness\":5}"}, {"stored_enchantments", "{\"minecraft:mending\":1}"},
            {"enchantment_glint_override", "true"}, {"rarity", "\"epic\""}, {"repair_cost", "0"},
            {"custom_model_data", "{floats:[1.0f]}"}, {"item_model", "\"minecraft:diamond\""}, {"dyed_color", "16711680"},
            {"attribute_modifiers", "[{type:\"minecraft:attack_damage\",id:\"pioneers:bonus\",amount:4.0d,operation:\"add_value\",slot:\"mainhand\"}]"},
            {"food", "{nutrition:4,saturation:2.4f,can_always_eat:false}"}, {"consumable", "{}"}, {"glider", "{}"},
            {"equippable", "{slot:\"head\"}"}, {"attack_range", "{min_reach:0.0f,max_reach:4.5f}"},
            {"tool", "{rules:[{blocks:\"#minecraft:mineable/pickaxe\",speed:8.0f,correct_for_drops:true}],default_mining_speed:1.0f,damage_per_block:1}"},
            {"potion_contents", "{potion:\"minecraft:strength\",custom_effects:[{id:\"minecraft:speed\",amplifier:1,duration:600}]}"},
            {"trim", "{material:\"minecraft:gold\",pattern:\"minecraft:coast\"}"},
            {"tooltip_display", "{hide_tooltip:false,hidden_components:[\"minecraft:enchantments\"]}"},
            {"custom_data", "{key:\"value\"}"},
            {"can_break", "{blocks:\"minecraft:stone\"}"}, {"can_place_on", "{blocks:\"minecraft:stone\"}"},
            {"map_color", "4603950"}, {"charged_projectiles", "[{id:\"minecraft:arrow\",count:1}]"},
            {"bundle_contents", "[{id:\"minecraft:apple\",count:4}]"}, {"container", "[{slot:0,item:{id:\"minecraft:apple\",count:1}}]"},
            {"banner_patterns", "[{pattern:\"minecraft:cross\",color:\"red\"}]"}, {"base_color", "\"red\""},
            {"firework_explosion", "{shape:\"star\",colors:[I;16711680],has_twinkle:true}"},
            {"fireworks", "{flight_duration:2b,explosions:[{shape:\"large_ball\",colors:[I;65280]}]}"},
            {"profile", "{name:\"Notch\"}"}, {"note_block_sound", "\"minecraft:block.note_block.harp\""},
            {"writable_book_content", "{pages:[\"A page\"]}"},
            {"written_book_content", "{title:\"Title\",author:\"Author\",pages:[\"A page\"]}"},
            {"jukebox_playable", "\"minecraft:cat\""},
        };
        for (String[] entry : all) if (type("minecraft:" + entry[0]) != null) out.put("minecraft:" + entry[0], entry[1]);
        return out;
    }

    @Override
    public Map<String, List<String>> registries() {
        Map<String, List<String>> out = new LinkedHashMap<>();
        Minecraft.getInstance().level.registryAccess().registries().forEach(entry -> out.put(
                entry.key().identifier().toString(),
                entry.value().keySet().stream().map(Identifier::toString).sorted().toList()));
        return out;
    }

    @Override
    @SuppressWarnings("unchecked")
    public String text(String id, String json) {
        DataComponentType<?> type = type(id);
        try {
            if (type == DataComponents.LORE) {
                List<Component> lines = new ArrayList<>();
                for (com.google.gson.JsonElement line : com.google.gson.JsonParser.parseString(json).getAsJsonArray()) {
                    lines.add(component(line.toString()));
                }
                return DataComponents.LORE.codec().encodeStart(ops(), new ItemLore(lines)).getOrThrow().toString();
            }
            Component component = component(json);
            return ((DataComponentType<Component>) type).codec().encodeStart(ops(), component).getOrThrow().toString();
        } catch (RuntimeException e) {
            Utility.LOGGER.warn("cannot write text for {}", id, e);
            return "";
        }
    }

    private static Component component(String json) {
        return ComponentSerialization.CODEC.parse(access().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE),
                com.google.gson.JsonParser.parseString(json)).getOrThrow();
    }

    private static <T> void set(ItemStack stack, DataComponentType<T> type, Tag value) {
        stack.set(type, type.codec().parse(ops(), value).getOrThrow());
    }

    @Override
    public String apply(Map<String, String> set, List<String> removed) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || stack().isEmpty()) return "Hold the item first.";
        if (!mc.player.getAbilities().instabuild) return "Only creative mode can change items. Copy /give instead.";
        ItemStack changed = stack().copy();
        try {
            for (Map.Entry<String, String> e : set.entrySet()) set(changed, type(e.getKey()), read(e.getValue()));
        } catch (CommandSyntaxException | RuntimeException e) {
            return e.getMessage();
        }
        for (String id : removed) changed.remove(type(id));
        var invalid = ItemStack.validateComponents(changed.getComponents()).error();
        if (invalid.isPresent()) return invalid.get().message();
        int slot = mc.player.getInventory().getSelectedSlot();
        mc.player.getInventory().setItem(slot, changed);
        mc.gameMode.handleCreativeModeItemAdd(changed, 36 + slot);
        return null;
    }

    @Override
    public String command(Map<String, String> set, List<String> removed) {
        ItemStack held = stack();
        if (held.isEmpty()) return "";
        Map<String, String> parts = new LinkedHashMap<>();
        for (Held component : held()) if (!component.fromItem()) parts.put(component.id(), component.value());
        for (var entry : held.getComponentsPatch().entrySet()) {
            if (entry.getValue().isEmpty()) parts.put("!" + id(entry.getKey()), null);
        }
        set.forEach((id, value) -> {
            parts.remove("!" + id);
            parts.put(id, value);
        });
        for (String id : removed) {
            parts.remove(id);
            parts.put("!" + id, null);
        }
        List<String> written = new ArrayList<>();
        parts.forEach((id, value) -> written.add(value == null ? id : id + "=" + value));
        return "/give @s " + item() + (written.isEmpty() ? "" : "[" + String.join(",", written) + "]")
                + (held.getCount() > 1 ? " " + held.getCount() : "");
    }
}
