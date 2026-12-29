package com.cruvex.cubecraftplus.chat;

import com.cruvex.cubecraftplus.CubeCraftPlusClient;
import com.cruvex.cubecraftplus.config.ConfigManager;
import com.cruvex.cubecraftplus.config.ModConfig;
import com.cruvex.cubecraftplus.game.CubeCraftManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.regex.Pattern;

/** Hides the server messages the player turned off, with the blank lines sent around them. Client thread only. */
public class ServerMessageHider {

    /** How far apart a message and the blank lines around it may arrive. */
    private static final long BLANK_LINE_MS = 100;
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private static ServerMessageHider instance;

    /** A blank line kept back until the next message shows whether it belongs to a hidden one. */
    private @Nullable Component heldBlank;
    private long heldAt;
    /** Until when a blank line counts as the one closing a hidden message. */
    private long closingUntil;

    public static ServerMessageHider getInstance() {
        if (instance == null) {
            instance = new ServerMessageHider();
        }
        return instance;
    }

    public void init() {
        ClientTickEvents.END_CLIENT_TICK.register(_ -> {
            if (System.currentTimeMillis() - heldAt > BLANK_LINE_MS) releaseBlank();
        });
        // Can fire off the client thread
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(() -> heldBlank = null));
    }

    /** Whether to hide a server chat message; a blank line it kept back for nothing is shown first. */
    public boolean onServerMessage(Component message) {
        ModConfig.ChatConfig config = ConfigManager.getInstance().getConfig().chat;
        if (!config.hideAnnouncements && !config.hideWelcome || !CubeCraftManager.getInstance().isOnCubeCraft()) {
            releaseBlank();
            return false;
        }

        long now = System.currentTimeMillis();
        String text = WHITESPACE.matcher(message.getString()).replaceAll(" ").trim();
        if (text.isEmpty()) {
            boolean closing = now <= closingUntil;
            closingUntil = 0;
            if (closing) return true;

            releaseBlank();
            heldBlank = message;
            heldAt = now;
            return true;
        }

        closingUntil = 0;
        if (!isHidden(ServerMessages.getInstance().typeOf(text), config)) {
            releaseBlank();
            return false;
        }

        // Not Debug.log, which would put the message back in chat
        CubeCraftPlusClient.LOGGER.debug("Hid server message: {}", text);
        // The welcome block only has a blank line after it, so the closing one doesn't need an opening one
        heldBlank = null;
        closingUntil = now + BLANK_LINE_MS;
        return true;
    }

    private static boolean isHidden(ServerMessage.@Nullable Type type, ModConfig.ChatConfig config) {
        return switch (type) {
            case ANNOUNCEMENT -> config.hideAnnouncements;
            case WELCOME -> config.hideWelcome;
            case null -> false;
        };
    }

    private void releaseBlank() {
        if (heldBlank == null) return;

        Component blank = heldBlank;
        heldBlank = null;
        Minecraft.getInstance().gui.chatListener().handleSystemMessage(blank, true);
    }
}
