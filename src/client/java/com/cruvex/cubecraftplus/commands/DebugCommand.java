package com.cruvex.cubecraftplus.commands;

import com.cruvex.cubecraftplus.CubeCraftPlusClient;
import com.cruvex.cubecraftplus.api.ApiCache;
import com.cruvex.cubecraftplus.autovote.AutoVoteConfigs;
import com.cruvex.cubecraftplus.chat.ServerMessages;
import com.cruvex.cubecraftplus.chestfinder.ChestFinderManager;
import com.cruvex.cubecraftplus.chestfinder.DecorativeChests;
import com.cruvex.cubecraftplus.config.ConfigManager;
import com.cruvex.cubecraftplus.config.ModConfig;
import com.cruvex.cubecraftplus.debug.Debug;
import com.cruvex.cubecraftplus.game.CubeCraftManager;
import com.cruvex.cubecraftplus.game.Game;
import com.cruvex.cubecraftplus.game.GameManager;
import com.cruvex.cubecraftplus.game.GameRegistry;
import com.cruvex.cubecraftplus.game.MapRegistry;
import com.cruvex.cubecraftplus.party.PartyManager;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** {@code /ccp debug}, toggling {@link Debug}; its state, data and config subcommands print a report players can send. */
public final class DebugCommand {

    private static final int CAGE_SCAN_RADIUS = 64;
    private static final int CAGE_WALL_HEIGHT = 3;

    public static LiteralArgumentBuilder<FabricClientCommandSource> node() {
        return ClientCommands.literal("debug")
                .executes(ctx -> setEnabled(ctx.getSource(), !Debug.isEnabled()))
                .then(ClientCommands.literal("on")
                        .executes(ctx -> setEnabled(ctx.getSource(), true)))
                .then(ClientCommands.literal("off")
                        .executes(ctx -> setEnabled(ctx.getSource(), false)))
                .then(ClientCommands.literal("state")
                        .executes(ctx -> printState(ctx.getSource())))
                .then(ClientCommands.literal("data")
                        .executes(ctx -> printData(ctx.getSource())))
                .then(ClientCommands.literal("config")
                        .executes(ctx -> printConfig(ctx.getSource())))
                .then(ClientCommands.literal("cages")
                        .executes(ctx -> printCages(ctx.getSource())))
                .then(ClientCommands.literal("teams")
                        .executes(ctx -> printTeams(ctx.getSource())));
    }

    /** Prints what the client knows about each loaded player's team, to see whether it says who's a teammate. */
    private static int printTeams(FabricClientCommandSource source) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer self = minecraft.player;
        ClientPacketListener connection = minecraft.getConnection();
        if (level == null || self == null || connection == null) return 0;

        source.sendFeedback(Component.literal(level.players().size() + " players loaded").withStyle(ChatFormatting.GOLD));
        for (AbstractClientPlayer player : level.players()) {
            PlayerTeam team = player.getTeam();
            PlayerInfo info = connection.getPlayerInfo(player.getUUID());
            Component tab = info == null ? null : info.getTabListDisplayName();
            String value = String.format(Locale.ROOT, "%.1f away, team %s, name %s, tab %s",
                    player.distanceTo(self),
                    team == null ? "none" : team.getName() + " (" + team.getColor().map(String::valueOf).orElse("no colour")
                            + ", prefix " + describe(team.getPlayerPrefix()) + ")",
                    describe(player.getDisplayName()),
                    tab == null ? "none" : describe(tab));
            line(source, player.getScoreboardName(), value);
            CubeCraftPlusClient.LOGGER.info("Team probe {}: {}", player.getScoreboardName(), value);
        }
        return 1;
    }

    /** The text in quotes, followed by the colours it's drawn in. */
    private static String describe(Component component) {
        Set<String> colours = new LinkedHashSet<>();
        collectColours(component, colours);
        return "'" + component.getString() + "'" + (colours.isEmpty() ? "" : " " + colours);
    }

    private static void collectColours(Component component, Set<String> colours) {
        if (component.getStyle().getColor() != null) colours.add(String.valueOf(component.getStyle().getColor()));
        component.getSiblings().forEach(sibling -> collectColours(sibling, colours));
    }

    /** Finds the one-player glass cages at the client's height and prints where each stands, nearest first. */
    private static int printCages(FabricClientCommandSource source) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer self = minecraft.player;
        if (level == null || self == null) return 0;

        List<Vec3> cages = new ArrayList<>();
        BlockPos origin = self.blockPosition();
        for (int x = -CAGE_SCAN_RADIUS; x <= CAGE_SCAN_RADIUS; x++) {
            for (int z = -CAGE_SCAN_RADIUS; z <= CAGE_SCAN_RADIUS; z++) {
                BlockPos inside = origin.offset(x, 0, z);
                if (isCage(level, inside)) {
                    cages.add(Vec3.atBottomCenterOf(inside));
                }
            }
        }

        Vec3 here = self.position();
        cages.sort(Comparator.comparingDouble(here::distanceTo));
        source.sendFeedback(Component.literal(cages.size() + " cages within " + CAGE_SCAN_RADIUS + " blocks")
                .withStyle(ChatFormatting.GOLD));
        for (int i = 0; i < cages.size(); i++) {
            Vec3 cage = cages.get(i);
            double nearest = cages.stream().filter(other -> other != cage)
                    .mapToDouble(cage::distanceTo).min().orElse(0);
            String value = String.format(Locale.ROOT, "%.1f, %.0f, %.1f  you %.1f  nearest cage %.1f",
                    cage.x, cage.y, cage.z, here.distanceTo(cage), nearest);
            line(source, "#" + (i + 1), value);
            CubeCraftPlusClient.LOGGER.info("Cage #{} {}", i + 1, value);
        }
        return 1;
    }

    /** Glass under {@code inside} and walls of it {@value CAGE_WALL_HEIGHT} high on all four sides. */
    private static boolean isCage(ClientLevel level, BlockPos inside) {
        if (isGlass(level, inside) || !isGlass(level, inside.below())) return false;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            for (int y = 0; y < CAGE_WALL_HEIGHT; y++) {
                if (!isGlass(level, inside.relative(side).above(y))) return false;
            }
        }
        return true;
    }

    private static boolean isGlass(ClientLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.GLASS);
    }

    private static int printState(FabricClientCommandSource source) {
        CubeCraftManager cubeCraft = CubeCraftManager.getInstance();
        GameManager games = GameManager.getInstance();
        Game game = games.getCurrentGame();

        DebugReport report = new DebugReport("state")
                .row("Server", cubeCraft.isOnCubeCraft() ? cubeCraft.getServerId() : "not on CubeCraft")
                .row("Game", game == null ? "none" : game.displayName() + " (" + game.name() + ", id " + game.id() + ")")
                .row("Phase", lower(games.getPhase()))
                .row("Map", games.getCurrentMap() == null ? "unknown" : games.getCurrentMap())
                .row("Private", games.isPrivateGame() ? "yes" : "no")
                .row("Flags", game == null || game.flags().isEmpty() ? "none" : String.join(", ", game.flags()));

        PartyManager party = PartyManager.getInstance();
        if (party.isInParty()) {
            String role = party.isOwner() ? "owner, " : "member, ";
            // The copied text can end up in public, so it leaves out the names
            report.row("Party", role + String.join(", ", party.getMembers()), role + party.getMembers().size() + " others");
        } else {
            report.row("Party", "none");
        }

        return report.row("Lobby chest", ChestFinderManager.getInstance().describeState())
                .send(source);
    }

    private static int printData(FabricClientCommandSource source) {
        GameRegistry games = GameRegistry.getInstance();
        MapRegistry maps = MapRegistry.getInstance();
        AutoVoteConfigs autoVote = AutoVoteConfigs.getInstance();
        DecorativeChests chests = DecorativeChests.getInstance();
        ServerMessages messages = ServerMessages.getInstance();

        return new DebugReport("data")
                .row("Games", describeData(games.all().size(), games.source()))
                .row("Maps", describeData(maps.size(), maps.source()))
                .row("Auto vote", describeData(autoVote.all().size(), autoVote.source()))
                .row("Decorative chests", describeData(chests.size(), chests.source()))
                .row("Server messages", describeData(messages.size(), messages.source()))
                .send(source);
    }

    private static int printConfig(FabricClientCommandSource source) {
        ModConfig config = ConfigManager.getInstance().getConfig();

        return new DebugReport("config")
                .row("Chest finder", onOff(config.chestFinder.enabled) + ", highlight " + onOff(config.chestFinder.highlight))
                .row("Auto vote", onOff(config.autoVote.enabled) + ", silent " + onOff(config.autoVote.silent))
                .row("Split party", lower(config.partySplit.action) + ", new map " + lower(config.partySplit.map))
                .row("Hide in chat", "announcements " + onOff(config.chat.hideAnnouncements)
                        + ", welcome " + onOff(config.chat.hideWelcome))
                .row("Item cooldowns",onOff(config.itemCooldowns.enabled))
                .row("Leaderboard submit", onOff(config.leaderboardSubmit.enabled))
                .row("Update check", onOff(config.updateCheck.enabled))
                .send(source);
    }

    private static String describeData(int count, ApiCache.Source source) {
        return count + " from " + lower(source);
    }

    private static String onOff(boolean enabled) {
        return enabled ? "on" : "off";
    }

    private static String lower(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static void line(FabricClientCommandSource source, String label, String value) {
        source.sendFeedback(DebugReport.formatRow(label, value));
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
