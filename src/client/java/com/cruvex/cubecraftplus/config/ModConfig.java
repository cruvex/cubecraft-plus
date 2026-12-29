package com.cruvex.cubecraftplus.config;

import java.util.HashMap;
import java.util.Map;

public class ModConfig {

    public AutoVoteConfig autoVote = new AutoVoteConfig();

    public LeaderboardSubmitConfig leaderboardSubmit = new LeaderboardSubmitConfig();

    public ChestFinderConfig chestFinder = new ChestFinderConfig();

    public UpdateCheckConfig updateCheck = new UpdateCheckConfig();

    public CubeSocketConfig cubeSocket = new CubeSocketConfig();

    public ItemCooldownsConfig itemCooldowns = new ItemCooldownsConfig();

    public PartySplitConfig partySplit = new PartySplitConfig();

    public ChatConfig chat = new ChatConfig();

    public static class ChatConfig {
        public boolean hideAnnouncements = false;

        /** The "Welcome to CubeCraft!" block sent on join. */
        public boolean hideWelcome = false;
    }

    /** What happens when the party lands on more than one team. */
    public static class PartySplitConfig {
        public Action action = Action.WARN;

        public MapChoice map = MapChoice.RANDOM;

        public enum Action {
            NOTHING,
            WARN,
            /** Party owner only; members get the warning. */
            REQUEUE
        }

        public enum MapChoice {
            RANDOM,
            FIRST,
            /** Opens /playagain maps and leaves the pick to the player. */
            MENU
        }
    }

    public static class ItemCooldownsConfig {
        public boolean enabled = true;
    }

    public static class UpdateCheckConfig {
        public boolean enabled = true;
    }

    public static class CubeSocketConfig {
        public boolean enabled = true;
    }

    public static class LeaderboardSubmitConfig {
        public boolean enabled = true;
    }

    public static class ChestFinderConfig {
        public boolean enabled = true;

        /** Draws a box and beam on the found chest. */
        public boolean highlight = true;
    }

    public static class AutoVoteConfig {
        public boolean enabled = true;

        /** Votes through the container packets, so the menus never open on screen. */
        public boolean silent = true;

        public Map<String, Integer> slots = new HashMap<>();
    }

    /** Fills in any field Gson left null, so nothing downstream has to null-check. */
    public void validate() {
        if (leaderboardSubmit == null) leaderboardSubmit = new LeaderboardSubmitConfig();
        if (chestFinder == null) chestFinder = new ChestFinderConfig();
        if (updateCheck == null) updateCheck = new UpdateCheckConfig();
        if (cubeSocket == null) cubeSocket = new CubeSocketConfig();
        if (itemCooldowns == null) itemCooldowns = new ItemCooldownsConfig();
        if (chat == null) chat = new ChatConfig();
        if (partySplit == null) partySplit = new PartySplitConfig();
        if (partySplit.action == null) partySplit.action = PartySplitConfig.Action.WARN;
        if (partySplit.map == null) partySplit.map = PartySplitConfig.MapChoice.RANDOM;

        if (autoVote == null) autoVote = new AutoVoteConfig();
        if (autoVote.slots == null) autoVote.slots = new HashMap<>();
    }
}
