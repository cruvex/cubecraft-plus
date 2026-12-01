package com.cruvex.cubecraftplus.mixins;

import com.cruvex.cubecraftplus.autovote.MenuTracker;
import com.cruvex.cubecraftplus.debug.MenuProbe;
import com.cruvex.cubecraftplus.game.ItemCooldowns;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Watches the outbound packets, which all leave through this one method. */
@Mixin(ClientCommonPacketListenerImpl.class)
public class ClientCommonPacketListenerMixin {

    @Inject(method = "send", at = @At("HEAD"))
    private void onSend(Packet<?> packet, CallbackInfo ci) {
        MenuProbe.getInstance().onSend(packet);
        ItemCooldowns.onSend(packet);
        if (packet instanceof ServerboundContainerClosePacket close) {
            MenuTracker.getInstance().closedByClient(close.getContainerId());
        }
    }
}
