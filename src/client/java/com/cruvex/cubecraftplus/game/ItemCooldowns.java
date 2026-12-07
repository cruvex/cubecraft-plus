package com.cruvex.cubecraftplus.game;

import com.cruvex.cubecraftplus.config.ConfigManager;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionResult;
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

    // A block use predicts its item away before the packet goes out, which empties the hand of a last fire charge
    private static ItemStack heldBeforeUseOn = ItemStack.EMPTY;

    public static void init() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) heldBeforeUseOn = player.getItemInHand(hand).copy();
            return InteractionResult.PASS;
        });
    }

    public static void onSend(Packet<?> packet) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;

        if (packet instanceof ServerboundUseItemPacket use) {
            onUse(player, player.getItemInHand(use.getHand()));
        } else if (packet instanceof ServerboundUseItemOnPacket) {
            onUse(player, heldBeforeUseOn);
            heldBeforeUseOn = ItemStack.EMPTY;
        }
    }

    private static void onUse(LocalPlayer player, ItemStack stack) {
        if (!ConfigManager.getInstance().getConfig().itemCooldowns.enabled) return;

        Game game = GameManager.getInstance().getCurrentGame();
        if (game == null || !game.hasFlag(GameFlag.COOLDOWNS)) return;

        Integer seconds = COOLDOWN_SECONDS.get(stack.getItem());
        // A use during the cooldown doesn't restart it on the server either
        if (seconds == null || player.getCooldowns().isOnCooldown(stack)) return;

        player.getCooldowns().addCooldown(stack, seconds * 20);
    }

    private ItemCooldowns() {
    }
}
