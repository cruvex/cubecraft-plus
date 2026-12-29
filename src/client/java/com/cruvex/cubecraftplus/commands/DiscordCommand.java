package com.cruvex.cubecraftplus.commands;

import com.cruvex.cubecraftplus.CubeCraftPlusClient;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/** {@code /ccp discord}: prints a link to the mod's Discord. */
public final class DiscordCommand {

    public static LiteralArgumentBuilder<FabricClientCommandSource> node() {
        return ClientCommands.literal("discord")
                .executes(ctx -> show(ctx.getSource()));
    }

    private static int show(FabricClientCommandSource source) {
        Component link = Component.translatable("cubecraftplus.discord.join")
                .withStyle(style -> style.withColor(ChatFormatting.AQUA)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent.OpenUrl(CubeCraftPlusClient.DISCORD))
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("cubecraftplus.discord.join.tooltip"))));
        source.sendFeedback(Component.translatable("cubecraftplus.discord.message", link).withStyle(ChatFormatting.GREEN));
        return 1;
    }

    private DiscordCommand() {
    }
}
