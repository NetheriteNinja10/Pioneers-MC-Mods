package org.pioneers.beta.mixin;

import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.ClientNetworkHandler;
import net.minecraft.network.Connection;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.handshake.HandshakePacket;
import net.minecraft.network.packet.login.LoginHelloPacket;
import org.pioneers.beta.Beta;
import org.pioneers.beta.account.Account;
import org.pioneers.beta.account.Mojang;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An online-mode server is joined through Mojang's session server; the address beta used is gone. */
@Mixin(ClientNetworkHandler.class)
public abstract class ClientNetworkHandlerMixin {
    @Shadow
    private Minecraft minecraft;
    @Shadow
    private Connection connection;

    @Shadow
    public abstract void sendPacket(Packet packet);

    @Inject(method = "onHandshake", at = @At("HEAD"), cancellable = true)
    private void pioneers$join(HandshakePacket packet, CallbackInfo info) {
        if (packet.name.equals("-")) return; // offline server: the game's own way is right
        Account account = Account.current();
        info.cancel();
        if (!account.real()) {
            connection.disconnect("disconnect.loginFailedInfo",
                    "This server needs a signed-in account: start the game from a launcher that signed you in");
            return;
        }
        try {
            Mojang.join(account, packet.name);
            sendPacket(new LoginHelloPacket(minecraft.session.username, 14));
        } catch (IOException e) {
            Beta.LOGGER.warn("cannot join: {}", e.getMessage());
            connection.disconnect("disconnect.loginFailedInfo", e.getMessage());
        }
    }
}
