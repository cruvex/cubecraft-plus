package com.cruvex.cubecraftplus.game;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A game as the CubeCraft+ API defines it.
 *
 * @param aliases other ways of writing the game, e.g. tew, li
 * @param scoreType what the leaderboard counts: wins, medals, kills
 * @param mode {@code solo} or {@code team}, or null for a game that has neither, like Parkour
 * @param flags {@link GameFlag} keys, read through {@link #hasFlag}
 */
public record Game(int id, String name, String displayName, List<String> aliases, boolean active,
                   String scoreType, @Nullable String mode, List<String> flags) {

    /** Gson leaves fields the API doesn't send null. */
    public Game {
        aliases = aliases == null ? List.of() : aliases;
        flags = flags == null ? List.of() : flags;
    }

    public boolean hasFlag(GameFlag flag) {
        return flags.contains(flag.key());
    }

    public boolean isTeamGame() {
        return "team".equals(mode);
    }

    public boolean isLobby() {
        return "main_lobby".equals(name);
    }
}
