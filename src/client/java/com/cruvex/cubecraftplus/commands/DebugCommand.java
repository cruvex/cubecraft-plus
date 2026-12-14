package com.cruvex.cubecraftplus.commands;

import com.cruvex.cubecraftplus.debug.Debug;
import com.cruvex.cubecraftplus.game.CubeCraftManager;
import com.cruvex.cubecraftplus.game.Game;
import com.cruvex.cubecraftplus.game.GameManager;
import com.cruvex.cubecraftplus.party.PartyManager;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** {@code /ccp debug}, toggling {@link Debug}, and {@code /ccp debug game}, printing what {@link GameManager} tracks. */
public final class DebugCommand {

    public static LiteralArgumentBuilder<FabricClientCommandSource> node() {
        return ClientCommands.literal("debug")
                .executes(ctx -> setEnabled(ctx.getSource(), !Debug.isEnabled()))
                .then(ClientCommands.literal("on")
                        .executes(ctx -> setEnabled(ctx.getSource(), true)))
                .then(ClientCommands.literal("off")
                        .executes(ctx -> setEnabled(ctx.getSource(), false)))
                .then(ClientCommands.literal("game")
                        .executes(ctx -> printGame(ctx.getSource())));
    }

    private static int printGame(FabricClientCommandSource source) {
        CubeCraftManager cubeCraft = CubeCraftManager.getInstance();
        GameManager games = GameManager.getInstance();
        Game game = games.getCurrentGame();

        source.sendFeedback(Component.literal("Game state").withStyle(ChatFormatting.GOLD));
        line(source, "Server", cubeCraft.isOnCubeCraft() ? cubeCraft.getServerId() : "not on CubeCraft");
        line(source, "Game", game == null ? "none" : game.displayName() + " (" + game.name() + ", id " + game.id() + ")");
        line(source, "Phase", games.getPhase().name().toLowerCase(Locale.ROOT) + (games.isInPreLobby() ? " (pre-lobby)" : ""));
        line(source, "Map", games.getCurrentMap() == null ? "unknown" : games.getCurrentMap());
        line(source, "Private", games.isPrivateGame() ? "yes" : "no");
        if (game != null) {
            line(source, "Flags", game.flags().isEmpty() ? "none" : String.join(", ", game.flags()));
        }
        PartyManager party = PartyManager.getInstance();
        line(source, "Party", !party.isInParty() ? "none"
                : (party.isOwner() ? "owner, " : "member, ") + String.join(", ", party.getMembers()));
        return 1;
    }

    private static void line(FabricClientCommandSource source, String label, String value) {
        source.sendFeedback(Component.literal(" " + label + ": ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(value).withStyle(ChatFormatting.WHITE)));
    }

    private static int setEnabled(FabricClientCommandSource source, boolean enabled) {
        Debug.setEnabled(enabled);
        source.sendFeedback(Component.literal("Debug mode ")
                .append(Component.literal(enabled ? "enabled" : "disabled")
                        .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED)));
        return 1;
    }

    private DebugCommand() {
    }
}
