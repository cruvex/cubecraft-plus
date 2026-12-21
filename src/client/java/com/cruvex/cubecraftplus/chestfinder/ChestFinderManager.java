package com.cruvex.cubecraftplus.chestfinder;

import com.cruvex.cubecraftplus.CubeCraftPlusClient;
import com.cruvex.cubecraftplus.chat.Chat;
import com.cruvex.cubecraftplus.config.ConfigManager;
import com.cruvex.cubecraftplus.config.ModConfig;
import com.cruvex.cubecraftplus.debug.Debug;
import com.cruvex.cubecraftplus.game.GameManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Reports and highlights every main lobby chest that isn't decorative: normally just the hidden one. */
public class ChestFinderManager {

    private static final Logger LOGGER = CubeCraftPlusClient.LOGGER;

    private static final String ANNOUNCEMENT = "A chest has been hidden somewhere in the lobby with some goodies inside!";
    /** The announcement can arrive just after the join, which already reported the chest. */
    private static final long REPEAT_GAP_MILLIS = 10_000;

    private static final int HIGHLIGHT_STROKE = 0xFF55FF55;
    private static final int HIGHLIGHT_FILL = 0x4055FF55;

    private static ChestFinderManager instance;

    private long lastReportAt;
    private boolean warnedOutdated;
    /** Loaded, but not yet checked for being a gadget's. */
    private final Set<BlockPos> newChests = new HashSet<>();
    private final Set<BlockPos> hiddenChests = new HashSet<>();

    public static ChestFinderManager getInstance() {
        if (instance == null) {
            instance = new ChestFinderManager();
        }
        return instance;
    }

    public void init() {
        ClientPlayConnectionEvents.JOIN.register((_, _, _) -> onServerJoin());
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, _) -> onBlockEntityLoad(blockEntity));
        ClientReceiveMessageEvents.GAME.register((message, _) -> onMessage(message));
        ClientTickEvents.END_CLIENT_TICK.register(_ -> onEndTick());
    }

    private static ModConfig.ChestFinderConfig config() {
        return ConfigManager.getInstance().getConfig().chestFinder;
    }

    /** One-line state for {@code /ccp debug state}. */
    public String describeState() {
        if (!inLobby()) return "not in the lobby";
        if (hiddenChests.isEmpty()) return "none loaded";
        return hiddenChests.stream().map(BlockPos::toShortString).collect(Collectors.joining(" | "));
    }

    private static boolean inLobby() {
        return GameManager.getInstance().getPhase() == GameManager.Phase.LOBBY;
    }

    private void onServerJoin() {
        warnedOutdated = false;
        newChests.clear();
        hiddenChests.clear();
    }

    /** Saves the chest even before the lobby is recognised, as it can arrive first. */
    private void onBlockEntityLoad(BlockEntity blockEntity) {
        if (!blockEntity.getBlockState().is(Blocks.CHEST)) return;

        BlockPos pos = blockEntity.getBlockPos();
        if (DecorativeChests.getInstance().isDecorative(pos)) return;

        // A chest loads again along with its chunk
        if (!hiddenChests.contains(pos)) newChests.add(pos);
    }

    private void onMessage(Component message) {
        if (!inLobby() || !message.getString().equals(ANNOUNCEMENT)) return;

        boolean justReported = System.currentTimeMillis() - lastReportAt < REPEAT_GAP_MILLIS;
        if (!justReported) hiddenChests.forEach(this::reportChest);
    }

    private void onEndTick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !inLobby()) return;

        // An unloaded chunk reads as air, which doesn't mean the chest is gone
        hiddenChests.removeIf(pos -> level.isLoaded(pos) && !level.getBlockState(pos).is(Blocks.CHEST));
        newChests.removeIf(pos -> checkNewChest(level, pos));
        if (!config().enabled) return;

        if (hiddenChests.size() > 1 && !warnedOutdated) warnOutdated();
        if (config().highlight) hiddenChests.forEach(this::highlightChest);
    }

    /** Reports the chest unless it is a gadget's; false while its surroundings are still loading. */
    private boolean checkNewChest(ClientLevel level, BlockPos pos) {
        if (!EasterEggGadget.isReadable(level, pos)) return false;
        if (!level.getBlockState(pos).is(Blocks.CHEST)) return true;

        if (EasterEggGadget.surrounds(level, pos)) {
            Debug.log("New chest at {}, ignored as a gadget", pos.toShortString());
            return true;
        }

        Debug.log("New chest at {}", pos.toShortString());
        hiddenChests.add(pos);
        reportChest(pos);
        return true;
    }

    private void warnOutdated() {
        warnedOutdated = true;
        LOGGER.warn("Found more than one possible hidden chest, the decorative list may be outdated: {}", hiddenChests);
        Chat.send(Component.translatable("cubecraftplus.chestfinder.outdated").withStyle(ChatFormatting.YELLOW));
    }

    private void reportChest(BlockPos pos) {
        if (!config().enabled) return;

        lastReportAt = System.currentTimeMillis();
        Chat.send(Component.translatable("cubecraftplus.chestfinder.found",
                        Component.literal(pos.toShortString()).withStyle(ChatFormatting.AQUA))
                .withStyle(ChatFormatting.GREEN));
    }

    /** Called every tick, a gizmo only living for the tick it was made on. */
    private void highlightChest(BlockPos pos) {
        Gizmos.cuboid(pos, 0.02F, GizmoStyle.strokeAndFill(HIGHLIGHT_STROKE, 2.5F, HIGHLIGHT_FILL))
                .setAlwaysOnTop();

        // The beam's width is in screen pixels, not blocks
        Vec3 beamStart = Vec3.atBottomCenterOf(pos.above());
        Gizmos.line(beamStart, beamStart.add(0, 255, 0), HIGHLIGHT_STROKE, 4F)
                .setAlwaysOnTop();
    }
}
