package com.cruvex.cubecraftplus.party;

import com.cruvex.cubecraftplus.autovote.AutoVoteManager;
import com.cruvex.cubecraftplus.autovote.MenuTracker;
import com.cruvex.cubecraftplus.autovote.VoteMenuView;
import com.cruvex.cubecraftplus.chat.Chat;
import com.cruvex.cubecraftplus.config.ModConfig.PartySplitConfig.MapChoice;
import com.cruvex.cubecraftplus.debug.Debug;
import com.cruvex.cubecraftplus.game.GameManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Opens /playagain maps and clicks a map whose teams fit the party. */
final class MapRequeue {

    private static final String COMMAND = "playagain maps";
    /** Maps end in their team size: {@code Festive [4]}; the menu is told apart by these, its title differing per entry point. */
    private static final Pattern MAP_NAME = Pattern.compile("^(.+) \\[(\\d+)]$");
    private static final int PLAYER_INVENTORY_SLOTS = 36;
    private static final int TIMEOUT_TICKS = 100;

    private final MapChoice choice;
    private final int partySize;
    /** Taken up front, as leaving the game for the new map clears it. */
    private final @Nullable String currentMap;
    private boolean sent;
    private int opensBefore;
    private int waitedTicks;

    MapRequeue(MapChoice choice, int partySize) {
        this.choice = choice;
        this.partySize = partySize;
        this.currentMap = GameManager.getInstance().getCurrentMap();
    }

    /** Returns whether the run is still going. */
    boolean tick() {
        Minecraft client = Minecraft.getInstance();
        ClientPacketListener connection = client.getConnection();
        if (connection == null) return false;

        if (!sent) {
            // Autovote hides the menus it opens, which would swallow the map list
            if (AutoVoteManager.getInstance().hidesMenus()) return true;

            sent = true;
            opensBefore = MenuTracker.getInstance().opens();
            connection.sendCommand(COMMAND);
            Debug.log("Party split: sent /{}", COMMAND);
            return choice != MapChoice.MENU;
        }

        if (++waitedTicks > TIMEOUT_TICKS) {
            Debug.log("Party split: no map list after /{}", COMMAND);
            return false;
        }
        VoteMenuView menu = MenuTracker.getInstance().view();
        if (menu == null || menu.openCount() <= opensBefore) return true;

        List<Integer> maps = maps(menu, 1, null);
        // The loading placeholder comes first
        if (maps.isEmpty()) return true;

        maps = maps(menu, partySize, currentMap);
        if (maps.isEmpty()) {
            // Left open for the player
            Chat.send(Component.translatable("cubecraftplus.partysplit.nomap", partySize).withStyle(ChatFormatting.GRAY));
            return false;
        }

        int slot = choice == MapChoice.FIRST ? maps.getFirst() : maps.get(ThreadLocalRandom.current().nextInt(maps.size()));
        click(client, menu, slot);
        return false;
    }

    /** Container slots holding a map whose teams have room for this many players, leaving out {@code except}. */
    private static List<Integer> maps(VoteMenuView menu, int teamSize, @Nullable String except) {
        List<Integer> slots = new ArrayList<>();
        List<ItemStack> items = menu.items();
        for (int slot = 0; slot < items.size() - PLAYER_INVENTORY_SLOTS; slot++) {
            Matcher matcher = MAP_NAME.matcher(items.get(slot).getHoverName().getString().trim());
            if (matcher.matches() && Integer.parseInt(matcher.group(2)) >= teamSize
                    && !matcher.group(1).equalsIgnoreCase(except)) {
                slots.add(slot);
            }
        }
        return slots;
    }

    private static void click(Minecraft client, VoteMenuView menu, int slot) {
        LocalPlayer player = client.player;
        if (player == null || client.gameMode == null || player.containerMenu.containerId != menu.containerId()) {
            Debug.log("Party split: map list not on screen, leaving it to the player");
            return;
        }
        Debug.log("Party split: picking {}", menu.items().get(slot).getHoverName().getString());
        client.gameMode.handleContainerInput(menu.containerId(), slot, 0, ContainerInput.PICKUP, player);
    }
}
