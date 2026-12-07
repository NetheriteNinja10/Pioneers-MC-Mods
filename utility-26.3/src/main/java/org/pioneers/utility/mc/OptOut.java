package org.pioneers.utility.mc;

import net.fabricmc.fabric.api.client.networking.v1.ClientLoginConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.pioneers.utility.core.ServerPolicy;

/**
 * Lets a server switch the crystal optimizer off, with the channels of Marlow's Crystal Optimizer (see PROTOCOL.md in
 * github.com/Bram1903/MarlowsCrystalOptimizer): an empty marlowcrystal:opt_out from the server, answered by an empty
 * marlowcrystal:opt_out_ack. Their version and challenge messages are not implemented. This is an independent
 * implementation of the protocol.
 */
public final class OptOut {
    public enum Disable implements CustomPacketPayload {
        INSTANCE;

        public static final Type<Disable> TYPE = channel("opt_out");
        public static final StreamCodec<RegistryFriendlyByteBuf, Disable> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<Disable> type() {
            return TYPE;
        }
    }

    public enum Ack implements CustomPacketPayload {
        INSTANCE;

        public static final Type<Ack> TYPE = channel("opt_out_ack");
        public static final StreamCodec<RegistryFriendlyByteBuf, Ack> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<Ack> type() {
            return TYPE;
        }
    }

    private OptOut() {
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> channel(String path) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("marlowcrystal", path));
    }

    static void register() {
        ServerPolicy.marlowInstalled = FabricLoader.getInstance().isModLoaded("marlowcrystal");
        if (ServerPolicy.marlowInstalled) return;
        PayloadTypeRegistry.clientboundPlay().register(Disable.TYPE, Disable.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Ack.TYPE, Ack.CODEC);
        // a new connection starts clean; a proxy moving us to another backend keeps the opt-out
        ClientLoginConnectionEvents.INIT.register((handler, client) -> ServerPolicy.crystalOptOut = false);
        ClientPlayNetworking.registerGlobalReceiver(Disable.TYPE, (payload, context) -> {
            ServerPolicy.crystalOptOut = true;
            Utility.LOGGER.info("the server disabled the crystal optimizer");
            context.responseSender().sendPacket(Ack.INSTANCE);
        });
    }
}
