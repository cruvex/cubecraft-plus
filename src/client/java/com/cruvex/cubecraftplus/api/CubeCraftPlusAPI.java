package com.cruvex.cubecraftplus.api;

import com.cruvex.cubecraftplus.chat.ServerMessage;
import com.cruvex.cubecraftplus.chestfinder.DecorativeChest;
import com.cruvex.cubecraftplus.debug.Debug;
import com.cruvex.cubecraftplus.game.Game;
import com.cruvex.cubecraftplus.game.GameMap;
import com.cruvex.cubecraftplus.leaderboard.Leaderboard;
import com.cruvex.cubecraftplus.leaderboard.LeaderboardRow;
import com.cruvex.cubecraftplus.leaderboard.PlayerLeaderboard;
import com.google.gson.Gson;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Reads games and leaderboards from the CubeCraft+ API, as the mod's own records. */
public class CubeCraftPlusAPI {

    private static final String API_PROPERTY = "cubecraftplus.api";
    private static final String DEFAULT_BASE = "https://cubecraftplus.net";

    private static final HttpClient client = HttpClient.newHttpClient();
    private static final Gson gson = new Gson();

    private static CubeCraftPlusAPI instance;

    private CubeCraftPlusAPI() {
    }

    public static CubeCraftPlusAPI getInstance() {
        if (instance == null) {
            instance = new CubeCraftPlusAPI();
        }
        return instance;
    }

    /** Every game the API tracks, or null when it answers 404. */
    public CompletableFuture<@Nullable List<Game>> fetchGames() {
        return get("/api/games", Game[].class).thenApply(games -> games == null ? null : List.of(games));
    }

    /** Every map of every game, or null when it answers 404. */
    public CompletableFuture<@Nullable List<GameMap>> fetchMaps() {
        return get("/api/maps", GameMap[].class).thenApply(maps -> maps == null ? null : List.of(maps));
    }

    /** The main lobby's decorative chests, or null when the API answers 404. */
    public CompletableFuture<@Nullable List<DecorativeChest>> fetchDecorativeChests() {
        return get("/api/lobby/decorative-chests", DecorativeChest[].class)
                .thenApply(chests -> chests == null ? null : List.of(chests));
    }

    /** The messages CubeCraft sends on its own, or null when the API answers 404. */
    public CompletableFuture<@Nullable List<ServerMessage>> fetchServerMessages() {
        return get("/api/chat/server-messages", ServerMessage[].class)
                .thenApply(messages -> messages == null ? null : List.of(messages));
    }

    /** Places {@code lower} to {@code upper} of a game's current board. */
    public CompletableFuture<Leaderboard> getLeaderboard(Game game, int lower, int upper) {
        return get("/api/games/" + game.id() + "/leaderboard", Board.class).thenApply(board -> {
            if (board == null) return new Leaderboard(game.id(), null, List.of());

            List<LeaderboardRow> rows = board.rows().stream()
                    .filter(row -> row.rank() >= lower && row.rank() <= upper)
                    .map(row -> new LeaderboardRow(game.id(), name(row.ign(), row.player()), row.rank(), row.score(), null))
                    .toList();
            Date updated = board.timestamp() == null ? null : Date.from(Instant.parse(board.timestamp()));
            return new Leaderboard(game.id(), updated, rows);
        });
    }

    /** Every board a player is on now; a player the API does not know is on none. */
    public CompletableFuture<PlayerLeaderboard> getPlayerLeaderboard(String name) {
        return get("/api/player/" + encode(name), Player.class).thenApply(player -> {
            if (player == null) return new PlayerLeaderboard(0, 0, List.of());

            List<LeaderboardRow> rows = player.games().stream()
                    .map(game -> new LeaderboardRow(game.gameId(), player.ign(), game.position(), game.score(), null))
                    .toList();
            return new PlayerLeaderboard(0, 0, rows);
        });
    }

    /** The places the given players hold on a game's current board, best first. */
    public CompletableFuture<List<LeaderboardRow>> batch(Game game, List<String> players) {
        String igns = encode(String.join(",", players));
        return get("/api/games/" + game.id() + "/leaderboard/players?igns=" + igns, Place[].class).thenApply(places ->
                places == null ? List.of() : Arrays.stream(places)
                        .map(place -> new LeaderboardRow(game.id(), place.ign(), place.position(), place.score(), null))
                        .toList());
    }

    private static <T> CompletableFuture<@Nullable T> get(String path, Class<T> type) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(base() + path))
                .header("User-Agent", "CubeCraftPlus-fabric-mod")
                .GET()
                .build();

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenCompose(response -> {
            // The API answers 404 for a player it has never seen
            if (response.statusCode() == 404) return CompletableFuture.completedFuture(null);
            if (response.statusCode() != 200) {
                Debug.log("CubeCraftPlusAPI {} returned {}: {}", request.uri(), response.statusCode(), response.body());
                return CompletableFuture.failedFuture(new IOException("CubeCraftPlusAPI " + request.uri()
                        + " returned " + response.statusCode() + ", body: " + response.body()));
            }
            return CompletableFuture.completedFuture(gson.fromJson(response.body(), type));
        });
    }

    private static String base() {
        return System.getProperty(API_PROPERTY, DEFAULT_BASE).replaceAll("/+$", "");
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String name(@Nullable String ign, String uuid) {
        return ign == null ? uuid : ign;
    }

    private record Board(List<BoardRow> rows, @Nullable String timestamp) {}

    private record BoardRow(String player, @Nullable String ign, int score, int rank) {}

    private record Player(String ign, List<PlayerGame> games) {}

    private record PlayerGame(int gameId, int score, int position) {}

    private record Place(String player, String ign, int score, int position) {}
}
