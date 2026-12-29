package com.cruvex.cubecraftplus;

import com.cruvex.cubecraftplus.autovote.AutoVoteConfigs;
import com.cruvex.cubecraftplus.autovote.AutoVoteManager;
import com.cruvex.cubecraftplus.autovote.MenuTracker;
import com.cruvex.cubecraftplus.chat.ChatQueryManager;
import com.cruvex.cubecraftplus.chat.ServerMessageHider;
import com.cruvex.cubecraftplus.chat.ServerMessages;
import com.cruvex.cubecraftplus.chestfinder.ChestFinderManager;
import com.cruvex.cubecraftplus.chestfinder.DecorativeChests;
import com.cruvex.cubecraftplus.commands.CommandManager;
import com.cruvex.cubecraftplus.config.ConfigManager;
import com.cruvex.cubecraftplus.cubesocket.CubeSocket;
import com.cruvex.cubecraftplus.cubesocket.CubeSocketEvents;
import com.cruvex.cubecraftplus.debug.MenuProbe;
import com.cruvex.cubecraftplus.debug.SignalProbe;
import com.cruvex.cubecraftplus.friends.FriendMessages;
import com.cruvex.cubecraftplus.friends.FriendsManager;
import com.cruvex.cubecraftplus.game.CubeCraftManager;
import com.cruvex.cubecraftplus.game.CubeEvents;
import com.cruvex.cubecraftplus.game.GameManager;
import com.cruvex.cubecraftplus.game.GameRegistry;
import com.cruvex.cubecraftplus.game.ItemCooldowns;
import com.cruvex.cubecraftplus.game.MapRegistry;
import com.cruvex.cubecraftplus.keybinds.KeyBindManager;
import com.cruvex.cubecraftplus.leaderboard.LeaderboardSubmitManager;
import com.cruvex.cubecraftplus.party.PartyManager;
import com.cruvex.cubecraftplus.party.PartySplitManager;
import com.cruvex.cubecraftplus.update.UpdateChecker;
import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;

public class CubeCraftPlusClient implements ClientModInitializer {

    public static final String MOD_ID = "cubecraft-plus";

    public static final URI DISCORD = URI.create("https://cubecraftplus.net/discord");

    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        LOGGER.info("{} client init", MOD_ID);

        ConfigManager.getInstance().init();
        GameRegistry.getInstance().seed();
        MapRegistry.getInstance().seed();
        AutoVoteConfigs.getInstance().seed();
        DecorativeChests.getInstance().seed();
        ServerMessages.getInstance().seed();

        CubeEvents.CUBE_JOIN.register(CubeCraftPlusClient::loadRemoteData);
        CubeSocketEvents.SOCKET_RELOAD_REQUEST.register(CubeCraftPlusClient::loadRemoteData);

        CommandManager.register();
        KeyBindManager.getInstance().init();

        ChatQueryManager.getInstance().init();
        ServerMessageHider.getInstance().init();
        FriendsManager.getInstance().init();
        FriendMessages.getInstance().init();
        ChestFinderManager.getInstance().init();
        CubeCraftManager.getInstance().init();
        GameManager.getInstance().init();
        ItemCooldowns.init();
        PartyManager.getInstance().init();
        PartySplitManager.getInstance().init();
        // After the managers, so a signal is logged with the game they just concluded
        SignalProbe.getInstance().init();
        MenuProbe.getInstance().init();
        MenuTracker.getInstance().init();
        AutoVoteManager.getInstance().init();
        LeaderboardSubmitManager.getInstance().init();
        CubeSocket.getInstance().init();
        UpdateChecker.getInstance().init();
    }

    /** Runs on every join, not once at startup, since this data changes server-side. */
    private static void loadRemoteData() {
        LOGGER.info("Loading data from Cubepanion");
        GameRegistry.getInstance().load();
        MapRegistry.getInstance().load();
        AutoVoteConfigs.getInstance().load();
        DecorativeChests.getInstance().load();
        ServerMessages.getInstance().load();
        LeaderboardSubmitManager.getInstance().loadConfiguration();
    }
}
