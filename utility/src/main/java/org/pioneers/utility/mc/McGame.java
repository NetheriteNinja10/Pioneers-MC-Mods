package org.pioneers.utility.mc;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.alchemy.PotionContents;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.ParticleFx;
import org.pioneers.utility.core.ParticleView;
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

    @Override
    public float health() {
        LocalPlayer p = player();
        return p == null || p.isCreative() || p.isSpectator() ? 0 : p.getHealth();
    }

    @Override
    public int healingPotions() {
        LocalPlayer p = player();
        if (p == null) return 0;
        int found = 0;
        for (int slot = 0; slot < p.getInventory().getContainerSize(); slot++) {
            ItemStack stack = p.getInventory().getItem(slot);
            PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
            // tipped arrows carry the same contents but are not for healing yourself
            if (contents == null || stack.is(Items.TIPPED_ARROW)) continue;
            for (MobEffectInstance effect : contents.getAllEffects()) {
                if (effect.getEffect().value() == MobEffects.HEAL.value()) {
                    found += stack.getCount();
                    break;
                }
            }
        }
        return found;
    }

    @Override
    public Set<String> particleIds() {
        Set<String> ids = new java.util.HashSet<>(List.of("minecraft:dust", "minecraft:dust_color_transition",
                "minecraft:entity_effect"));
        for (ParticleType<?> type : BuiltInRegistries.PARTICLE_TYPE) {
            if (type instanceof SimpleParticleType) ids.add(String.valueOf(BuiltInRegistries.PARTICLE_TYPE.getKey(type)));
        }
        return ids;
    }

    private static org.joml.Vector3f rgb(int argb) {
        return new org.joml.Vector3f((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f);
    }

    private static ParticleOptions options(String id, int argb, int argb2, float size) {
        switch (id) {
            case "minecraft:dust" -> {
                return new DustParticleOptions(rgb(argb), size);
            }
            case "minecraft:dust_color_transition" -> {
                return new DustColorTransitionOptions(rgb(argb), rgb(argb2), size);
            }
            case "minecraft:entity_effect" -> {
                return ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, argb);
            }
            default -> {
                ResourceLocation key = ResourceLocation.tryParse(id);
                Object type = key == null ? null : BuiltInRegistries.PARTICLE_TYPE.get(key);
                return type instanceof SimpleParticleType simple ? simple : null;
            }
        }
    }

    @Override
    public void particle(String id, double x, double y, double z, double vx, double vy, double vz, int argb, int argb2,
            float size) {
        ClientLevel level = Minecraft.getInstance().level;
        ParticleOptions options = options(id, argb, argb2, size);
        if (level != null && options != null) level.addParticle(options, x, y, z, vx, vy, vz);
    }

    @Override
    public void openParticles(Config.Trigger trigger) {
        open(new ParticleView(this, trigger));
    }

    @Override
    public void preview(Config.Emitter emitter) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = player();
        if (p == null) return;
        Config.save();
        mc.setScreen(null);
        double yaw = Math.toRadians(p.getYRot());
        double dx = -Math.sin(yaw), dz = Math.cos(yaw);
        ParticleFx.play(this, emitter, p.getX() + dx * 4, p.getY(), p.getZ() + dz * 4, dx, 0, dz, 1);
    }
}
