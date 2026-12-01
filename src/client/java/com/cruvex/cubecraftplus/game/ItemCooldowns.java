package com.cruvex.cubecraftplus.game;

import com.cruvex.cubecraftplus.config.ConfigManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Map;

/** Shows CubeCraft's server-side item cooldowns as the vanilla hotbar cooldown, which the server doesn't send. */
public final class ItemCooldowns {

    private static final Map<Item, Integer> COOLDOWN_SECONDS = Map.of(
            Items.FIRE_CHARGE, 30,
            Items.FEATHER, 10,
            Items.ENDERMITE_SPAWN_EGG, 5);

    public static void onSend(Packet<?> packet) {
        if (packet instanceof ServerboundUseItemPacket use) {
            onUse(use.getHand());
        } else if (packet instanceof ServerboundUseItemOnPacket use) {
            onUse(use.getHand());
        }
    }

    private static void onUse(InteractionHand hand) {
        if (!ConfigManager.getInstance().getConfig().itemCooldowns.enabled) return;

        LocalPlayer player = Minecraft.getInstance().player;
        Game game = GameManager.getInstance().getCurrentGame();
        if (player == null || game == null || !game.hasFlag(GameFlag.COOLDOWNS)) return;

        ItemStack stack = player.getItemInHand(hand);
        Integer seconds = COOLDOWN_SECONDS.get(stack.getItem());
        // A use during the cooldown doesn't restart it on the server either
        if (seconds == null || player.getCooldowns().isOnCooldown(stack)) return;

        player.getCooldowns().addCooldown(stack, seconds * 20);
    }

    private ItemCooldowns() {
    }
}
