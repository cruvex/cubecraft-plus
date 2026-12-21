package com.cruvex.cubecraftplus.game;

import com.cruvex.cubecraftplus.CubeCraftPlusClient;
import com.cruvex.cubecraftplus.api.ApiCache;
import com.cruvex.cubecraftplus.api.CubeCraftPlusAPI;
import com.google.gson.reflect.TypeToken;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Every game the CubeCraft+ API knows, by id and by any way of writing its name, plus the main lobby. */
public class GameRegistry {

    private static final Logger LOGGER = CubeCraftPlusClient.LOGGER;

    /** Not "games", which holds Cubepanion's format. */
    private static final String CACHE = "games-v2";
    private static final String BUNDLED = "games.json";
    private static final TypeToken<List<Game>> GAMES = new TypeToken<>() {};
    /** Not a game to the API, but the sidebar names it: "CubeCraft". */
    private static final Game MAIN_LOBBY = new Game(13, "main_lobby", "Main Lobby", List.of("cubecraft"), false, "",
            null, List.of(GameFlag.NO_PRE_GAME_STATE.key()));

    private static GameRegistry instance;

    // Replaced on reload, never mutated: the client thread reads these while an HTTP thread writes
    private volatile Map<String, Game> gamesByName = Map.of();
    private volatile Map<Integer, Game> gamesById = Map.of();
    private volatile ApiCache.Source source = ApiCache.Source.BUNDLED;

    public static GameRegistry getInstance() {
        if (instance == null) {
            instance = new GameRegistry();
        }
        return instance;
    }

    public @Nullable Game find(String name) {
        return gamesByName.get(normalize(name));
    }

    public @Nullable Game byId(int id) {
        return gamesById.get(id);
    }

    public Collection<Game> all() {
        return gamesById.values();
    }

    public ApiCache.Source source() {
        return source;
    }

    /** Fills in from the last good fetch, falling back to the copy bundled in the jar. */
    public void seed() {
        List<Game> cached = ApiCache.getInstance().read(CACHE, GAMES, false);
        List<Game> games = cached.isEmpty() ? ApiCache.getInstance().readBundled(BUNDLED, GAMES) : cached;
        source = cached.isEmpty() ? ApiCache.Source.BUNDLED : ApiCache.Source.CACHE;
        if (!games.isEmpty()) {
            index(games);
            LOGGER.info("Seeded {} games from {}", games.size(), cached.isEmpty() ? "the bundled copy" : "cache");
        }
    }

    public void load() {
        CubeCraftPlusAPI.getInstance().fetchGames()
                .thenAcceptAsync(games -> {
                    if (games == null) {
                        return;
                    }

                    index(games);
                    source = ApiCache.Source.API;
                    ApiCache.getInstance().write(CACHE, games);
                    LOGGER.info("Loaded {} games", games.size());
                })
                .exceptionally(ex -> {
                    LOGGER.error("Failed to load games, some features may not work correctly", ex);
                    return null;
                });
    }

    private void index(List<Game> games) {
        Map<String, Game> byName = new HashMap<>();
        Map<Integer, Game> byId = new HashMap<>();
        for (Game game : games) {
            byId.put(game.id(), game);
            putNames(byName, game);
        }
        // By name only, so it stays out of all() and the /lb suggestions
        putNames(byName, MAIN_LOBBY);
        this.gamesByName = byName;
        this.gamesById = byId;
    }

    private static void putNames(Map<String, Game> byName, Game game) {
        put(byName, game.name(), game);
        put(byName, game.displayName(), game);
        game.aliases().forEach(alias -> put(byName, alias, game));
    }

    private static void put(Map<String, Game> byName, @Nullable String key, Game game) {
        if (key != null && !key.isBlank()) {
            byName.put(normalize(key), game);
        }
    }

    /** Lowercases and turns spaces into underscores; both sides of the lookup go through it. */
    private static String normalize(String name) {
        return name.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
    }
}
