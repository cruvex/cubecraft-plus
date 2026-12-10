package com.cruvex.cubecraftplus.game;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Reads the sidebar as it stands right now. */
public final class Sidebar {

    public static @Nullable String title() {
        Objective objective = objective();
        return objective == null ? null : objective.getDisplayName().getString();
    }

    /** Top to bottom, without formatting codes. */
    public static List<String> rows() {
        Objective objective = objective();
        if (objective == null) return List.of();

        Scoreboard scoreboard = objective.getScoreboard();
        return scoreboard.listPlayerScores(objective).stream()
                .filter(entry -> !entry.isHidden())
                .sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed())
                .map(entry -> PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(entry.owner()), entry.ownerName()).getString())
                .map(row -> Objects.requireNonNullElse(ChatFormatting.stripFormatting(row), "").trim())
                .toList();
    }

    private static @Nullable Objective objective() {
        Minecraft client = Minecraft.getInstance();
        return client.level == null ? null : client.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
    }

    private Sidebar() {
    }
}
