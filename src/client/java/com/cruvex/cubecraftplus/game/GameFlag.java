package com.cruvex.cubecraftplus.game;

import java.util.Locale;

/** Per-game behaviour flags, served by the CubeCraft+ API as their lowercase names. */
public enum GameFlag {
    /** The game drops the client straight in, with no cages or pre-game lobby. */
    NO_PRE_GAME_STATE,
    /** Everyone waits together in a lobby before being moved to their cages. */
    PRE_LOBBY,
    /** Items with a server-side cooldown the server doesn't show, see {@link ItemCooldowns}. */
    COOLDOWNS;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
