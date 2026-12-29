package com.cruvex.cubecraftplus.chat;

import com.cruvex.cubecraftplus.CubeCraftPlusClient;
import com.cruvex.cubecraftplus.api.ApiCache;
import com.cruvex.cubecraftplus.api.CubeCraftPlusAPI;
import com.google.gson.reflect.TypeToken;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** The known messages CubeCraft sends on its own, such as announcements. */
public class ServerMessages {

    private static final Logger LOGGER = CubeCraftPlusClient.LOGGER;

    private static final String CACHE = "server_messages";
    private static final String BUNDLED = "server_messages.json";
    private static final TypeToken<List<ServerMessage>> MESSAGES = new TypeToken<>() {};

    private static ServerMessages instance;

    private record Matcher(ServerMessage.Type type, Pattern pattern) {
    }

    // Volatile and never mutated: the client thread reads it while an HTTP thread replaces it
    private volatile List<Matcher> matchers = List.of();
    private volatile ApiCache.Source source = ApiCache.Source.BUNDLED;

    public static ServerMessages getInstance() {
        if (instance == null) {
            instance = new ServerMessages();
        }
        return instance;
    }

    /** The type of a message, or null for any other; takes the text with its whitespace collapsed. */
    public ServerMessage.@Nullable Type typeOf(String text) {
        for (Matcher matcher : matchers) {
            if (matcher.pattern().matcher(text).matches()) return matcher.type();
        }
        return null;
    }

    public int size() {
        return matchers.size();
    }

    public ApiCache.Source source() {
        return source;
    }

    public void seed() {
        List<ServerMessage> cached = ApiCache.getInstance().read(CACHE, MESSAGES, false);
        index(cached.isEmpty() ? ApiCache.getInstance().readBundled(BUNDLED, MESSAGES) : cached);
        source = cached.isEmpty() ? ApiCache.Source.BUNDLED : ApiCache.Source.CACHE;
        LOGGER.info("Seeded {} server messages from {}", size(), source);
    }

    public void load() {
        CubeCraftPlusAPI.getInstance().fetchServerMessages()
                .thenAcceptAsync(messages -> {
                    if (messages == null || messages.isEmpty()) return;

                    index(messages);
                    source = ApiCache.Source.API;
                    ApiCache.getInstance().write(CACHE, messages);
                    LOGGER.info("Loaded {} server messages", size());
                })
                .exceptionally(ex -> {
                    LOGGER.error("Failed to load server messages, keeping the ones already loaded", ex);
                    return null;
                });
    }

    private void index(List<ServerMessage> messages) {
        List<Matcher> compiled = new ArrayList<>();
        for (ServerMessage message : messages) {
            if (message.type() == null || message.pattern() == null) continue;

            try {
                compiled.add(new Matcher(message.type(), Pattern.compile(message.pattern())));
            } catch (PatternSyntaxException e) {
                LOGGER.warn("Skipping broken server message pattern {}", message.pattern(), e);
            }
        }
        matchers = List.copyOf(compiled);
    }
}
