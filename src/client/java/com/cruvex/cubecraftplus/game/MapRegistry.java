package com.cruvex.cubecraftplus.game;

import com.cruvex.cubecraftplus.CubeCraftPlusClient;
import com.cruvex.cubecraftplus.api.ApiCache;
import com.cruvex.cubecraftplus.api.CubeCraftPlusAPI;
import com.google.gson.reflect.TypeToken;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Every map the CubeCraft+ API knows, by game and by the name the sidebar shows. */
public class MapRegistry {

    private static final Logger LOGGER = CubeCraftPlusClient.LOGGER;

    private static final String CACHE = "maps";
    private static final String BUNDLED = "maps.json";
    private static final TypeToken<List<GameMap>> MAPS = new TypeToken<>() {};

    private static MapRegistry instance;

    // Replaced on reload, never mutated: the client thread reads it while an HTTP thread writes
    private volatile Map<String, GameMap> mapsByName = Map.of();
    private volatile ApiCache.Source source = ApiCache.Source.BUNDLED;

    public static MapRegistry getInstance() {
        if (instance == null) {
            instance = new MapRegistry();
        }
        return instance;
    }

    public @Nullable GameMap find(Game game, String name) {
        return mapsByName.get(key(game.id(), name));
    }

    public int size() {
        return mapsByName.size();
    }

    public ApiCache.Source source() {
        return source;
    }

    /** Fills in from the last good fetch, falling back to the copy bundled in the jar. */
    public void seed() {
        List<GameMap> cached = ApiCache.getInstance().read(CACHE, MAPS, false);
        List<GameMap> maps = cached.isEmpty() ? ApiCache.getInstance().readBundled(BUNDLED, MAPS) : cached;
        source = cached.isEmpty() ? ApiCache.Source.BUNDLED : ApiCache.Source.CACHE;
        if (!maps.isEmpty()) {
            index(maps);
            LOGGER.info("Seeded {} maps from {}", maps.size(), cached.isEmpty() ? "the bundled copy" : "cache");
        }
    }

    public void load() {
        CubeCraftPlusAPI.getInstance().fetchMaps()
                .thenAcceptAsync(maps -> {
                    if (maps == null) {
                        return;
                    }

                    index(maps);
                    source = ApiCache.Source.API;
                    ApiCache.getInstance().write(CACHE, maps);
                    LOGGER.info("Loaded {} maps", maps.size());
                })
                .exceptionally(ex -> {
                    LOGGER.error("Failed to load maps, party split checks fall back to the default distance", ex);
                    return null;
                });
    }

    private void index(List<GameMap> maps) {
        Map<String, GameMap> byName = new HashMap<>();
        for (GameMap map : maps) {
            byName.put(key(map.gameId(), map.name()), map);
        }
        this.mapsByName = byName;
    }

    private static String key(int gameId, String name) {
        return gameId + ":" + name.trim().toLowerCase(Locale.ROOT);
    }
}
