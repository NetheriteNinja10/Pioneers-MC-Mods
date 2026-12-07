package org.pioneers.utility.mc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.HitResult;
import org.pioneers.utility.core.CropView;
import org.pioneers.utility.core.Game;
import org.pioneers.utility.core.HudEditorView;
import org.pioneers.utility.core.ItemSizeView;
import org.pioneers.utility.core.UiView;

public final class McGame implements Game {
    private static LocalPlayer player() {
        return Minecraft.getInstance().player;
    }

    static Stack stack(ItemStack item) {
        if (item.isEmpty()) return Stack.EMPTY;
        return new Stack(item, BuiltInRegistries.ITEM.getKey(item.getItem()).toString(), item.getHoverName().getString(),
                item.getCount(), item.isDamageableItem() ? item.getDamageValue() : 0,
                item.isDamageableItem() ? item.getMaxDamage() : 0);
    }

    @Override
    public List<Stack> armour() {
        LocalPlayer p = player();
        if (p == null) return List.of(Stack.EMPTY, Stack.EMPTY, Stack.EMPTY, Stack.EMPTY);
        return List.of(stack(p.getItemBySlot(EquipmentSlot.HEAD)), stack(p.getItemBySlot(EquipmentSlot.CHEST)),
                stack(p.getItemBySlot(EquipmentSlot.LEGS)), stack(p.getItemBySlot(EquipmentSlot.FEET)));
    }

    @Override
    public Stack mainHand() {
        return player() == null ? Stack.EMPTY : stack(player().getMainHandItem());
    }

    @Override
    public Stack offHand() {
        return player() == null ? Stack.EMPTY : stack(player().getOffhandItem());
    }

    @Override
    public List<Stack> inventory() {
        List<Stack> out = new ArrayList<>();
        if (player() != null) {
            for (int i = 9; i < 36; i++) out.add(stack(player().getInventory().getItem(i)));
        }
        return out;
    }

    @Override
    public List<Stack> carried() {
        List<Stack> out = new ArrayList<>();
        if (player() != null) {
            for (int i = 0; i < 36; i++) out.add(stack(player().getInventory().getItem(i)));
            out.add(offHand());
        }
        return out;
    }

    @Override
    public List<Effect> effects() {
        List<Effect> out = new ArrayList<>();
        if (player() != null) {
            for (MobEffectInstance e : player().getActiveEffects().stream().sorted().toList()) {
                out.add(new Effect(e.getEffect(), e.getEffect().value().getDisplayName().getString(), e.getAmplifier(),
                        e.getDuration(), e.isInfiniteDuration()));
            }
        }
        return out;
    }

    @Override
    public float attackStrength() {
        return player() == null ? 1 : player().getAttackStrengthScale(0);
    }

    @Override
    public boolean entityInReach() {
        // the game only reports an entity hit when it is within the entity interaction range
        HitResult hit = Minecraft.getInstance().hitResult;
        return hit != null && hit.getType() == HitResult.Type.ENTITY;
    }

    @Override
    public boolean itemExists(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ITEM.containsKey(key);
    }

    @Override
    public Set<String> itemIds() {
        return BuiltInRegistries.ITEM.keySet().stream().map(ResourceLocation::toString).collect(Collectors.toSet());
    }

    @Override
    public Stack stackOf(String id) {
        if (!itemExists(id)) return Stack.EMPTY;
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        return item == Items.AIR ? Stack.EMPTY : stack(new ItemStack(item));
    }

    @Override
    public List<String> bannerFrames() {
        return Banners.frames();
    }

    @Override
    public int[] bannerSize() {
        return Banners.size();
    }

    @Override
    public void reloadBanner() {
        Banners.reload();
    }

    @Override
    public void openFolder(Path folder) {
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            Utility.LOGGER.warn("cannot create {}", folder, e);
        }
        Util.getPlatform().openFile(folder.toFile());
    }

    @Override
    public void rebuildReplacements() {
        Utility.rebuildReplacements();
    }

    private static void open(UiView view) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ViewScreen(view, mc.screen));
    }

    @Override
    public void editHud() {
        open(new HudEditorView());
    }

    @Override
    public void openItemSizes() {
        open(new ItemSizeView(this));
    }

    @Override
    public void openCrop() {
        open(new CropView(this));
    }

    @Override
    public void playWarning() {
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.7f, 0.8f));
    }
}
