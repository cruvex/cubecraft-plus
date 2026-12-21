package com.cruvex.cubecraftplus.chestfinder;

import com.cruvex.cubecraftplus.CubeCraftPlusClient;
import com.cruvex.cubecraftplus.api.ApiCache;
import com.cruvex.cubecraftplus.api.CubeCraftPlusAPI;
import com.google.gson.reflect.TypeToken;
import net.minecraft.core.BlockPos;
import org.slf4j.Logger;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class DecorativeChests {

    private static final Logger LOGGER = CubeCraftPlusClient.LOGGER;

    private static final String CACHE = "decorative_chests";
    private static final String BUNDLED = "decorative_chests.json";
    private static final TypeToken<List<DecorativeChest>> CHESTS = new TypeToken<>() {};

    private static DecorativeChests instance;

    // Volatile and never mutated: the client thread reads it while an HTTP thread replaces it
    private volatile Set<BlockPos> positions = Set.of();
    private volatile ApiCache.Source source = ApiCache.Source.BUNDLED;

    public static DecorativeChests getInstance() {
        if (instance == null) {
            instance = new DecorativeChests();
        }
        return instance;
    }

    public boolean isDecorative(BlockPos pos) {
        return positions.contains(pos);
    }

    public int size() {
        return positions.size();
    }

    public ApiCache.Source source() {
        return source;
    }

    public void seed() {
        List<DecorativeChest> cached = ApiCache.getInstance().read(CACHE, CHESTS, false);
        List<DecorativeChest> chests = cached.isEmpty() ? ApiCache.getInstance().readBundled(BUNDLED, CHESTS) : cached;
        index(chests);
        source = cached.isEmpty() ? ApiCache.Source.BUNDLED : ApiCache.Source.CACHE;
        LOGGER.info("Seeded {} decorative chests from {}", chests.size(), cached.isEmpty() ? "the bundled copy" : "cache");
    }

    public void load() {
        CubeCraftPlusAPI.getInstance().fetchDecorativeChests()
                .thenAcceptAsync(chests -> {
                    // An empty list would make every decorative chest count as hidden
                    if (chests == null || chests.isEmpty()) return;

                    index(chests);
                    source = ApiCache.Source.API;
                    ApiCache.getInstance().write(CACHE, chests);
                    LOGGER.info("Loaded {} decorative chests", chests.size());
                })
                .exceptionally(ex -> {
                    LOGGER.error("Failed to load decorative chests, keeping the ones already loaded", ex);
                    return null;
                });
    }

    private void index(List<DecorativeChest> chests) {
        positions = chests.stream().map(DecorativeChest::pos).collect(Collectors.toUnmodifiableSet());
    }
}
