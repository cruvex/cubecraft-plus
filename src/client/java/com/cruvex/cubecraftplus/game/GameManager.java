package com.cruvex.cubecraftplus.game;

import com.cruvex.cubecraftplus.debug.Debug;
import com.cruvex.cubecraftplus.events.PlayerEvents;
import com.cruvex.cubecraftplus.events.ScoreboardEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.DisplaySlot;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tracks which game the client is in and where it is in its life; the § references are docs/game-timeline-signals.md. */
public class GameManager {

    private static GameManager instance;

    private static final String GAME_START_MESSAGE = "Let the games begin!";
    /** Sent when the client's own run ends, by elimination or by winning. */
    private static final String CLIENT_DONE_MESSAGE = "Thank you for playing";
    private static final String WIN_MESSAGE = "won the game";
    /** The winner line addressed to the client, which names nobody. */
    private static final String OWN_WIN_SUBJECT = "Congratulations, you";
    /** The winner line of the broadcast. */
    private static final Pattern WINNER_PATTERN =
            Pattern.compile("^(.+) won the game!$", Pattern.MULTILINE);

    /** Packets this close to a connect belong to the handover, not to play (§4.1). */
    private static final int HANDOVER_TICKS = 1;
    /** A death that has not respawned within this is final. */
    private static final int RESPAWN_TIMEOUT_TICKS = 160;
    /** A win can be announced just after the run ends, so wait this long before calling it an elimination. */
    private static final int WIN_TIMEOUT_TICKS = 10;
    private static final long NEVER = Long.MIN_VALUE;
    private static final String SIDEBAR_MAP_LABEL = "Map:";
    /** The join code row only private games have, e.g. "/pg 400 052". */
    private static final Pattern PRIVATE_GAME_ROW = Pattern.compile("^/pg \\d{3} \\d{3}$");

    /** Where the client is in the life of one game instance. */
    public enum Phase {
        NONE,
        LOBBY,      // in the main lobby, which never starts
        PRE_LOBBY,  // waiting in the lobby some games have before the cages
        PRE_GAME,   // waiting in the cages for the game to start
        IN_GAME,    // running, with the client playing
        SPECTATING, // the client is out, but the game is still running
        ENDED
    }

    private Game currentGame;
    private @Nullable String currentMap;
    private Phase phase = Phase.NONE;
    private boolean privateGame;
    // Set while a join waits for a sidebar title it can read, with the last title tried
    private boolean nameUnread;
    private @Nullable String triedTitle;

    // Signals seen since the last decision, client thread only
    private boolean sawConnect;
    private boolean sawRespawn;
    // Ticks until the pending decision, or -1 while none is pending
    private int decisionDelay = -1;

    /** Client ticks since init. */
    private long tick;
    private long connectTick = NEVER;
    /** Last respawn that kept nothing. */
    private long deathRespawnTick = NEVER;
    /** Set while waiting to see whether a death respawns. */
    private long pendingDeathTick = NEVER;
    private @Nullable Instant pendingDeathAt;
    /** Set while waiting to see whether the run ended in a win. */
    private long runEndedTick = NEVER;
    private @Nullable Instant runEndedAt;

    public static GameManager getInstance() {
        if (instance == null) {
            instance = new GameManager();
        }
        return instance;
    }

    public void init() {
        ScoreboardEvents.SET_DISPLAY_OBJECTIVE.register(this::onSetDisplayObjective);
        PlayerEvents.RESPAWN.register(this::onRespawn);
        PlayerEvents.GAME_MODE_CHANGE.register(this::onGameModeChange);
        ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
        ClientReceiveMessageEvents.GAME.register(this::onGameMessage);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> onServerJoin());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset("disconnected"));
    }

    private void onServerJoin() {
        connectTick = tick;

        if (!CubeCraftManager.getInstance().isOnCubeCraft()) {
            reset("left CubeCraft");
            return;
        }

        // The new game is only known once the sidebar arrives, so until then there is none
        leaveGame();
        // Consumed by the sidebar rebuild, which can land a tick or more later
        sawConnect = true;
    }

    private void onRespawn(byte dataToKeep) {
        sawRespawn = true;
        if (dataToKeep == 0) {
            deathRespawnTick = tick;
        }
    }

    private void onSetDisplayObjective(DisplaySlot slot, String objectiveName) {
        if (!CubeCraftManager.getInstance().isOnCubeCraft()) return;

        if (slot == DisplaySlot.SIDEBAR) {
            // Wait a tick for the respawn that classifies this rebuild
            decisionDelay = 1;
        } else if (slot == DisplaySlot.LIST && since(connectTick) > HANDOVER_TICKS) {
            // The tab list kill counter is created when a game starts (§3.1)
            startGame(readSidebarGame(), "kill counter added");
        }
    }

    private void onEndTick(Minecraft client) {
        tick++;
        if (nameUnread) retryUnreadName();
        // The map rows arrive in their own packets, after the rebuild that decided the join
        if (isWaitingToStart() && currentGame != null) {
            String map = readSidebarMap();
            if (map != null && !map.equals(currentMap)) {
                // Another map on the same server arrives as a respawn, not a server switch
                if (currentMap != null) joinGame(currentGame, "moved to another map");
                currentMap = map;
                Debug.log("Map is {}", map);
            }
            if (!privateGame && hasPrivateGameRow()) {
                privateGame = true;
                Debug.log("{} is a private game", currentGame.name());
            }
        }

        if (pendingDeathTick != NEVER && since(pendingDeathTick) > RESPAWN_TIMEOUT_TICKS) {
            eliminate("died without respawning");
        }
        if (runEndedTick != NEVER && since(runEndedTick) > WIN_TIMEOUT_TICKS) {
            eliminate("run ended");
        }

        if (decisionDelay < 0) {
            // A respawn only counts towards a rebuild it arrives with
            sawRespawn = false;
            return;
        }
        if (decisionDelay-- > 0) return;

        decide();
    }

    private void decide() {
        decisionDelay = -1;
        boolean connected = sawConnect;
        boolean respawned = sawRespawn;
        sawConnect = false;
        sawRespawn = false;

        Game game = readSidebarGame();

        // A connect outranks a respawn, which a server switch also produces
        if (connected) {
            joinGame(game, "server switch");
        } else if (respawned && isWaitingToStart()) {
            phase = Phase.PRE_GAME;
            refineGame(game);
            if (currentGame != null) CubeEvents.PRE_GAME_MOVE.invoker().onPreGameMove(currentGame);
        } else if (respawned && phase == Phase.LOBBY && Objects.equals(game, currentGame)) {
            // Still the same lobby, so its listeners shouldn't see a second join
            Debug.log("Respawned in the lobby");
        } else if (respawned) {
            joinGame(game, "handed out in place");
        } else {
            startGame(game, "sidebar rebuilt");
        }
    }

    /** Reads the game's start and end out of chat. */
    private void onGameMessage(Component message, boolean overlay) {
        if (overlay || !CubeCraftManager.getInstance().isOnCubeCraft()) return;

        String text = message.getString().trim();
        if (text.equals(GAME_START_MESSAGE)) {
            startGame(readSidebarGame(), "chat");
        } else if (text.contains(WIN_MESSAGE)) {
            endGame(parseWinner(text));
        } else if (text.startsWith(CLIENT_DONE_MESSAGE) && phase == Phase.IN_GAME) {
            // Backstop for a run that ended without a death or a win
            runEndedTick = tick;
            runEndedAt = Instant.now();
        }
    }

    /** Spectator means the client died; leaving it means the client respawned (§4). */
    private void onGameModeChange(GameType mode) {
        if (!CubeCraftManager.getInstance().isOnCubeCraft()) return;

        if (mode == GameType.CREATIVE) {
            Debug.log("Unexpected creative game mode, game timeline may be wrong");
            return;
        }

        if (mode == GameType.SPECTATOR) {
            onSpectator();
        } else if (pendingDeathTick != NEVER) {
            pendingDeathTick = NEVER;
            pendingDeathAt = null;
            Debug.log("Respawned into {}", currentGame == null ? "none" : currentGame.name());
        }
    }

    private void onSpectator() {
        // A handover passes through spectator without a death (§2.5)
        if (since(connectTick) <= HANDOVER_TICKS) return;
        if (phase != Phase.IN_GAME || currentGame == null) return;

        // A survivable death arrives with a respawn that kept nothing (§4.4)
        if (since(deathRespawnTick) <= HANDOVER_TICKS) {
            pendingDeathTick = tick;
            pendingDeathAt = Instant.now();
            Debug.log("Died in {}", currentGame.name());
            CubeEvents.CLIENT_DEATH.invoker().onClientDeath(currentGame);
        } else {
            eliminate("moved to spectator");
        }
    }

    /** A new instance of a game: another server, or the next round on this one. */
    private void joinGame(@Nullable Game game, String reason) {
        leaveGame();

        if (game == null) {
            // Retried each tick, as the title can arrive after the rebuild
            nameUnread = true;
            triedTitle = Sidebar.title();
            Debug.log("Joined a game ({}), name not readable yet", reason);
            return;
        }

        currentGame = game;
        Debug.log("Joined {} ({})", game.name(), reason);
        boolean noPreGameState = game.hasFlag(GameFlag.NO_PRE_GAME_STATE);
        if (game.isLobby()) {
            phase = Phase.LOBBY;
        } else if (!noPreGameState && isGameRunning()) {
            // Pulled into a game that had already started, as a party does to its members (§2.5)
            phase = Phase.SPECTATING;
            Debug.log("Joined {} already in progress, as a spectator", game.name());
        } else {
            phase = game.hasFlag(GameFlag.PRE_LOBBY) ? Phase.PRE_LOBBY : Phase.PRE_GAME;
        }
        // Fired once the phase is known, so listeners don't take a running game for one that is waiting
        CubeEvents.GAME_JOIN.invoker().onGameJoin(game);

        // No cages and no pre-game lobby: arriving is the start
        if (noPreGameState && phase == Phase.PRE_GAME) startGame(game, "no pre-game state");
    }

    /** Reads the sidebar again whenever its title changes, until it names a game. */
    private void retryUnreadName() {
        String title = Sidebar.title();
        if (Objects.equals(title, triedTitle)) return;

        triedTitle = title;
        Game game = readSidebarGame();
        if (game != null) joinGame(game, "name read late");
    }

    /** Same instance under a more specific name, e.g. " EggWars" becoming " Team EggWars". */
    private void refineGame(@Nullable Game game) {
        if (game == null || Objects.equals(game, currentGame)) return;

        Debug.log("Game name refined from {} to {}",
                currentGame == null ? "none" : currentGame.name(), game.name());
        currentGame = game;
        CubeEvents.GAME_JOIN.invoker().onGameJoin(game);
    }

    private void startGame(@Nullable Game game, String reason) {
        if (!isWaitingToStart()) return;

        // The sidebar can name the game more precisely at the start
        if (game != null && !game.isLobby()) currentGame = game;
        phase = Phase.IN_GAME;
        Debug.log("{} started ({})", currentGame.name(), reason);
        CubeEvents.GAME_START.invoker().onGameStart(currentGame);
    }

    /** The client is out of the game for good, whether or not the game itself is over. */
    private void eliminate(String reason) {
        if (phase != Phase.IN_GAME || currentGame == null) return;

        // A death that never respawned was the end, so that is when the client went out
        Instant at = pendingDeathAt != null ? pendingDeathAt : runEndedAt != null ? runEndedAt : Instant.now();
        phase = Phase.SPECTATING;
        clearPending();
        Debug.log("Eliminated from {} ({}), out since {}",
                currentGame.name(), reason,
                LocalTime.ofInstant(at, ZoneId.systemDefault()).truncatedTo(ChronoUnit.SECONDS));
        CubeEvents.CLIENT_ELIMINATED.invoker().onClientEliminated(currentGame, at);
    }

    /** The game finished, as announced by the winner broadcast (§6). */
    private void endGame(@Nullable String winner) {
        if (currentGame == null) return;
        if (phase != Phase.IN_GAME && phase != Phase.SPECTATING) return;

        phase = Phase.ENDED;
        clearPending();
        Debug.log("{} ended, won by {}", currentGame.name(), winner == null ? "unknown" : winner);
        CubeEvents.GAME_END.invoker().onGameEnd(currentGame, winner);
    }

    /** Drop the current game without ending it. */
    private void leaveGame() {
        if (currentGame != null && phase != Phase.NONE && phase != Phase.LOBBY && phase != Phase.ENDED) {
            Debug.log("Left {} before it finished", currentGame.name());
        }

        currentGame = null;
        currentMap = null;
        phase = Phase.NONE;
        privateGame = false;
        nameUnread = false;
        triedTitle = null;
        clearPending();
    }

    /** Stops waiting for a respawn or a win. */
    private void clearPending() {
        pendingDeathTick = NEVER;
        pendingDeathAt = null;
        runEndedTick = NEVER;
        runEndedAt = null;
    }

    /** Ticks since a moment, or {@link Long#MAX_VALUE} for {@link #NEVER}. */
    private long since(long moment) {
        return moment == NEVER ? Long.MAX_VALUE : tick - moment;
    }

    /** The winner the broadcast names: a player, or a team colour. */
    private static @Nullable String parseWinner(String text) {
        Matcher matcher = WINNER_PATTERN.matcher(text);
        while (matcher.find()) {
            String winner = matcher.group(1).trim();
            if (!winner.equals(OWN_WIN_SUBJECT)) return winner;
        }
        return null;
    }

    /** The kill counter in the tab list exists only while a game is running (§3.1). */
    private static boolean isGameRunning() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return false;

        return client.level.getScoreboard().getDisplayObjective(DisplaySlot.LIST) != null;
    }

    /** The row under the pre-game sidebar's map label, or null while there is none. */
    private static @Nullable String readSidebarMap() {
        List<String> rows = Sidebar.rows();
        int label = rows.indexOf(SIDEBAR_MAP_LABEL);
        if (label < 0 || label + 1 >= rows.size()) return null;

        String map = rows.get(label + 1);
        return map.isEmpty() ? null : map;
    }

    private static boolean hasPrivateGameRow() {
        return Sidebar.rows().stream().anyMatch(row -> PRIVATE_GAME_ROW.matcher(row).matches());
    }

    /** The game the sidebar names right now, or null while it names nothing recognisable. */
    private @Nullable Game readSidebarGame() {
        String title = Sidebar.title();
        if (title == null) return null;

        // Strips the colours and decoration CubeCraft wraps the title in
        String cleaned = title.replaceAll("[^a-zA-Z .]", "").trim();
        if (cleaned.isEmpty() || !cleaned.matches("[a-zA-Z ]+")) {
            Debug.log("Sidebar title is not a game name: {}", title);
            return null;
        }

        Game game = GameRegistry.getInstance().find(cleaned);
        if (game == null) {
            Debug.log("No game matches sidebar title: {}", cleaned);
        }
        return game;
    }

    public @Nullable Game getCurrentGame() {
        return currentGame;
    }

    /** Read in pre-game and kept until the game is left, the in-game sidebar no longer naming it. */
    public @Nullable String getCurrentMap() {
        return currentMap;
    }

    public Phase getPhase() {
        return phase;
    }

    /** Joined and not started yet, in the pre-game lobby or the cages. */
    public boolean isWaitingToStart() {
        return phase == Phase.PRE_LOBBY || phase == Phase.PRE_GAME;
    }

    /** Read in pre-game from the sidebar's /pg join code and kept until the game is left. */
    public boolean isPrivateGame() {
        return privateGame;
    }

    /** Playing right now, not waiting in a lobby or spectating. */
    public boolean isInGame() {
        return phase == Phase.IN_GAME;
    }

    /** Drops the game and every signal tracked alongside it. */
    private void reset(String reason) {
        Debug.log("Reset ({})", reason);

        leaveGame();
        sawConnect = false;
        sawRespawn = false;
        decisionDelay = -1;
        connectTick = NEVER;
        deathRespawnTick = NEVER;
    }

    /** Compact one-line state for logs. */
    public String describeState() {
        return String.format(Locale.ROOT, "game=%s map=%s phase=%s private=%s",
                currentGame == null ? "none" : currentGame.name(),
                currentMap == null ? "none" : currentMap,
                phase.name().toLowerCase(Locale.ROOT),
                privateGame);
    }
}
