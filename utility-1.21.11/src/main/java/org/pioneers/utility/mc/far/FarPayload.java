package org.pioneers.utility.mc.far;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** A message of the FarView server plugin, as bytes. {@link FarTerrain} knows what is in them. */
record FarPayload(CustomPacketPayload.Type<FarPayload> type, byte[] data) implements CustomPacketPayload {
    static final Type<FarPayload> HELLO = channel("hello"), WANT = channel("want"), FAR = channel("far");

    static void register() {
        PayloadTypeRegistry.playC2S().register(HELLO, codec(HELLO));
        PayloadTypeRegistry.playC2S().register(WANT, codec(WANT));
        PayloadTypeRegistry.playS2C().register(FAR, codec(FAR));
    }

    private static Type<FarPayload> channel(String path) {
        return new Type<>(Identifier.fromNamespaceAndPath("farview", path));
    }

    private static StreamCodec<RegistryFriendlyByteBuf, FarPayload> codec(Type<FarPayload> type) {
        return StreamCodec.of((buf, payload) -> buf.writeBytes(payload.data), buf -> {
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            return new FarPayload(type, data);
        });
    }
}
