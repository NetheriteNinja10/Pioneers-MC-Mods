package org.pioneers.utility.mc;

import net.minecraft.network.chat.TextColor;
import java.util.Optional;
import net.minecraft.network.chat.Style;
import net.minecraft.ChatFormatting;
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
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.HitResult;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import org.pioneers.utility.core.Game;
import org.pioneers.utility.core.UiView;

public final class McGame implements Game {
    private static LocalPlayer player() {
        return Minecraft.getInstance().player;
    }

    static Stack stack(ItemStack item) {
        if (item.isEmpty()) return Stack.EMPTY;
        return new Stack(item, BuiltInRegistries.ITEM.getKey(item.getItem()).toString(), item.getHoverName().getString(),
                item.getCount(), item.isDamageableItem() ? item.getDamageValue() : 0,
                item.isDamageableItem() ? item.getMaxDamage() : 0, nameColour(item));
    }

    /** the colour the item's name is shown in: its own, or the one its rarity gives it */
    private static int nameColour(ItemStack item) {
        ChatFormatting rarity = item.getRarity().color();
        TextColor own = TextColor.fromLegacyFormat(rarity);
        int fallback = own == null ? 0xFFFFFF : own.getValue();
        return item.getHoverName().visitUnbounded((style, text) -> {
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == '§' && i + 1 < text.length()) {
                    ChatFormatting code = ChatFormatting.getByCode(text.charAt(++i));
                    TextColor named = code == null ? null : TextColor.fromLegacyFormat(code);
                    if (named != null) return Optional.of(named.getValue());
                } else if (!Character.isWhitespace(c)) {
                    return Optional.of(style.getColor() == null ? fallback : style.getColor().getValue());
                }
            }
            return Optional.<Integer>empty();
        }, Style.EMPTY).orElse(fallback);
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
        Identifier key = Identifier.tryParse(id);
        return key != null && BuiltInRegistries.ITEM.containsKey(key);
    }

    @Override
    public Set<String> itemIds() {
        return BuiltInRegistries.ITEM.keySet().stream().map(Identifier::toString).collect(Collectors.toSet());
    }

    @Override
    public Stack stackOf(String id) {
        if (!itemExists(id)) return Stack.EMPTY;
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        // since 26.x items cannot be made before a world has been loaded, such as on the main menu
        return item == Items.AIR || !item.builtInRegistryHolder().areComponentsBound() ? Stack.EMPTY
                : stack(new ItemStack(item));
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
        com.mojang.blaze3d.Blaze3D.openPath(folder);
    }

    @Override
    public void rebuildReplacements() {
        Utility.rebuildReplacements();
    }

    @Override
    public void open(UiView view) {
        Minecraft mc = Minecraft.getInstance();
        mc.gui.setScreen(new ViewScreen(view, mc.gui.screen()));
    }

    @Override
    public void back() {
        if (Minecraft.getInstance().gui.screen() instanceof ViewScreen screen) screen.onClose();
    }

    /** Uploads a picture as a texture under this name, replacing any before it. Closes the image. */
    static void register(Identifier id, NativeImage image) {
        try (image) {
            Minecraft.getInstance().getTextureManager()
                    .registerProvider(id, new ExternalTextureProvider(TextureResources.from2dImage(id::toString, image)));
        }
    }

    @Override
    public String texture(String name, int width, int height, int[] argb) {
        NativeImage image = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) image.setPixel(x, y, argb[y * width + x]);
        }
        Identifier id = Identifier.fromNamespaceAndPath(Utility.ID, name);
        register(id, image);
        return id.toString();
    }

    @Override
    public void dropTexture(String texture) {
        Minecraft.getInstance().getTextureManager().release(Identifier.parse(texture));
    }

    @Override
    public String resourceText(String id) {
        Identifier key = Identifier.tryParse(id);
        if (key == null) return null;
        var found = Minecraft.getInstance().getResourceManager().getResource(key);
        if (found.isEmpty()) return null;
        try (java.io.BufferedReader in = found.get().openAsReader()) {
            return in.lines().collect(Collectors.joining("\n"));
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    public Set<String> soundIds() {
        return Minecraft.getInstance().getSoundManager().getAvailableSounds().stream().map(Identifier::toString)
                .collect(Collectors.toSet());
    }

    @Override
    public void playSound(String id) {
        Identifier key = Identifier.tryParse(id);
        if (key == null) return;
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(Holder.direct(SoundEvent.createVariableRangeEvent(key)), 1, 1));
    }

    @Override
    public Where where() {
        LocalPlayer p = player();
        return p == null ? null : new Where(p.getX(), p.getY(), p.getZ(), p.level().dimension().identifier().toString());
    }

    private final McComponents components = new McComponents();

    @Override
    public org.pioneers.utility.core.ComponentsApi components() {
        return components;
    }

    @Override
    public String lore(Object handle) {
        var lore = ((ItemStack) handle).get(net.minecraft.core.component.DataComponents.LORE);
        if (lore == null) return "";
        StringBuilder out = new StringBuilder();
        for (var line : lore.lines()) out.append(line.getString()).append('\n');
        return out.toString();
    }

    @Override
    public String nameOf(String uuid) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return null;
        var info = mc.getConnection().getPlayerInfo(java.util.UUID.fromString(uuid));
        if (info == null) return null;
        var shown = info.getTabListDisplayName();
        return shown != null ? shown.getString() : info.getProfile().name();
    }

    @Override
    public void sendChat(String text) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        if (text.startsWith("/")) player.connection.sendCommand(text.substring(1));
        else player.connection.sendChat(text);
    }

    @Override
    public String keyName(String key) {
        try {
            return com.mojang.blaze3d.platform.InputConstants.getKey(key).getDisplayName().getString();
        } catch (RuntimeException unknown) {
            return key;
        }
    }

    @Override
    public String keyUse(String key) {
        for (var mapping : Minecraft.getInstance().options.keyMappings) {
            if (mapping.saveString().equals(key)) return net.minecraft.network.chat.Component.translatable(mapping.getName()).getString();
        }
        return null;
    }

    @Override
    public boolean chatOpen() {
        return Minecraft.getInstance().gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen;
    }

    @Override
    public float reach() {
        return player() == null ? 3 : (float) player().entityInteractionRange();
    }

    @Override
    public float spearReach() {
        ItemStack held = player() == null ? ItemStack.EMPTY : player().getMainHandItem();
        var range = held.get(net.minecraft.core.component.DataComponents.ATTACK_RANGE);
        return range == null ? 0 : range.effectiveMaxRange(player());
    }

    @Override
    @SuppressWarnings("unchecked")
    public boolean ambient(Object effect) {
        if (player() == null || effect == null) return false;
        var on = player().getEffect((net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>) effect);
        return on != null && on.isAmbient();
    }

    @Override
    public int modifiers() {
        Minecraft mc = Minecraft.getInstance();
        return (mc.hasShiftDown() ? 1 : 0) | (mc.hasControlDown() ? 2 : 0);
    }

    @Override
    public String clipboard() {
        return Minecraft.getInstance().keyboardHandler.getClipboard();
    }

    @Override
    public void clipboard(String text) {
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
    }

    @Override
    public String playerName() {
        return Minecraft.getInstance().getUser().getName();
    }

    @Override
    public String playerId() {
        return Minecraft.getInstance().getUser().getProfileId().toString().replace("-", "");
    }

    @Override
    public Signed sign(byte[] message) throws java.io.IOException {
        Minecraft mc = Minecraft.getInstance();
        try {
            // the manager is made again for the account when one is switched to, so this is the current account's pair
            var pair = mc.getProfileKeyPairManager().prepareKeyPair().get(20, java.util.concurrent.TimeUnit.SECONDS).orElse(null);
            if (pair == null) {
                throw new java.io.IOException("this account has no chat key (an offline account, or chat is restricted): "
                        + "sign in with a Microsoft account that may use chat");
            }
            var data = pair.publicKey().data();
            java.security.Signature signature = java.security.Signature.getInstance("SHA256withRSA");
            signature.initSign(pair.privateKey());
            signature.update(message);
            return new Signed(data.expiresAt().toEpochMilli(), data.key().getEncoded(), data.keySignature(), signature.sign());
        } catch (InterruptedException | java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException
                | java.security.GeneralSecurityException e) {
            throw new java.io.IOException("could not get the account's chat key: " + e, e);
        }
    }

    @Override
    public List<Other> players() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return List.of();
        return mc.level.players().stream().filter(p -> p != mc.player)
                .map(p -> new Other(p.getUUID().toString(), p.getGameProfile().name())).toList();
    }

    @Override
    public void runOnMain(Runnable task) {
        Minecraft.getInstance().execute(task);
    }

    @Override
    public java.util.List<MenuItem> menuItems() {
        return MainMenu.items();
    }

    @Override
    public float yaw() {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        return player == null ? 0 : player.getYRot();
    }

    @Override
    public void capturePanorama(java.nio.file.Path directory, float yaw, int size) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null) throw new IllegalStateException("not in a world");
        float before = mc.player.getYRot();
        mc.player.setYRot(yaw);
        try {
            java.nio.file.Files.createDirectories(directory.resolve("screenshots"));
            mc.grabPanoramixScreenshot(directory.toFile());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } finally {
            mc.player.setYRot(before);
        }
    }

    @Override
    public boolean drawsTrimColours() {
        return true;
    }

    @Override
    public void playWarning() {
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 0.7f, 0.8f));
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
                if (effect.getEffect().value() == MobEffects.INSTANT_HEALTH.value()) {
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

    private static ParticleOptions options(String id, int argb, int argb2, float size) {
        switch (id) {
            case "minecraft:dust" -> {
                return new DustParticleOptions(argb & 0xFFFFFF, size);
            }
            case "minecraft:dust_color_transition" -> {
                return new DustColorTransitionOptions(argb & 0xFFFFFF, argb2 & 0xFFFFFF, size);
            }
            case "minecraft:entity_effect" -> {
                return ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, argb);
            }
            default -> {
                Identifier key = Identifier.tryParse(id);
                Object type = key == null ? null : BuiltInRegistries.PARTICLE_TYPE.getValue(key);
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
    public void preview(Config.Emitter emitter) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = player();
        if (p == null) return;
        Config.save();
        mc.gui.setScreen(null);
        double yaw = Math.toRadians(p.getYRot());
        double dx = -Math.sin(yaw), dz = Math.cos(yaw);
        ParticleFx.play(this, emitter, p.getX() + dx * 4, p.getY(), p.getZ() + dz * 4, dx, 0, dz, 1);
    }
}
