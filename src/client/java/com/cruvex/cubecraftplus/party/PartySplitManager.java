package com.cruvex.cubecraftplus.party;

import com.cruvex.cubecraftplus.chat.Chat;
import com.cruvex.cubecraftplus.config.ConfigManager;
import com.cruvex.cubecraftplus.config.ModConfig.PartySplitConfig;
import com.cruvex.cubecraftplus.debug.Debug;
import com.cruvex.cubecraftplus.game.CubeCraftManager;
import com.cruvex.cubecraftplus.game.CubeEvents;
import com.cruvex.cubecraftplus.game.Game;
import com.cruvex.cubecraftplus.game.GameManager;
import com.cruvex.cubecraftplus.game.GameMap;
import com.cruvex.cubecraftplus.game.MapRegistry;
import com.cruvex.cubecraftplus.gui.toast.ModToast;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Checks that the whole party landed on the client's team, and warns or re-queues when it did not. */
public class PartySplitManager {

    private static final String COLOUR = "(?:Dark |Light )?(?:Red|Blue|Green|Yellow|Aqua|Cyan|Pink|Magenta|Orange|Purple"
            + "|White|Black|Gray|Grey|Lime|Brown|Gold)";
    /** Team assignment, naming the teammates already there: {@code You have joined Green with  5tqn.} */
    private static final Pattern TEAM_JOINED = Pattern.compile("^You have joined " + COLOUR + "(?: with (.+))?\\.$");
    private static final Pattern NAME = Pattern.compile("[a-zA-Z0-9_]{2,16}");

    /** For a map the API doesn't know: a team of 4 in a line of 3-wide cages a block apart, plus room to move in them. */
    private static final double DEFAULT_TEAMMATE_DISTANCE = 15;
    /** Lets members still arriving land in their cage before positions are compared. */
    private static final int SETTLE_TICKS = 20;
    /** Longest wait for members still arriving; whoever is missing by then is left out. */
    private static final int MAX_WAIT_TICKS = 100;
    /** Re-queues in a row before giving up, so an unlucky streak can't loop forever. */
    private static final int MAX_REQUEUES = 3;

    private static PartySplitManager instance;

    private boolean checking;
    private int waitedTicks;
    /** Lowercase names the team line said are on the client's team. */
    private final Set<String> namedTeammates = new HashSet<>();
    private int requeues;
    private @Nullable MapRequeue requeue;

    public static PartySplitManager getInstance() {
        if (instance == null) {
            instance = new PartySplitManager();
        }
        return instance;
    }

    public void init() {
        ClientReceiveMessageEvents.GAME.register(this::onGameMessage);
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
        // A server switch brings a new team line, so a check from the last server is stale
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(this::cancel));
        // The team line isn't always sent, so a team game's join and its move to the cages start the check too
        CubeEvents.GAME_JOIN.register(game -> {
            if (game.isTeamGame() && GameManager.getInstance().isWaitingToStart()) {
                startCheck("joined " + game.name());
            }
        });
        CubeEvents.PRE_GAME_MOVE.register(game -> {
            // Teams can change on the way to the cages, so the pre lobby's team line may be outdated
            namedTeammates.clear();
            if (game.isTeamGame()) startCheck("moved in " + game.name());
        });
        CubeEvents.GAME_START.register(game -> {
            cancel();
            requeues = 0;
        });
    }

    private static boolean isInPreLobby() {
        return GameManager.getInstance().getPhase() == GameManager.Phase.PRE_LOBBY;
    }

    public boolean hidesMenus() {
        return requeue != null && requeue.hidesMenus();
    }

    private void onGameMessage(Component message, boolean overlay) {
        if (overlay || !CubeCraftManager.getInstance().isOnCubeCraft()) return;

        Matcher matcher = TEAM_JOINED.matcher(message.getString().trim());
        if (!matcher.matches()) return;

        namedTeammates.clear();
        if (matcher.group(1) != null && !isInPreLobby()) {
            Matcher names = NAME.matcher(matcher.group(1));
            while (names.find()) {
                namedTeammates.add(names.group().toLowerCase(Locale.ROOT));
            }
        }
        startCheck("team assigned, named teammates " + namedTeammates);
    }

    /** Restarts the wait, so the check runs after the latest of join, cage move and team line. */
    private void startCheck(String reason) {
        if (config().action == PartySplitConfig.Action.NOTHING || !PartyManager.getInstance().isInParty()) return;
        // Everyone spawns together there, so positions say nothing until the move to the cages
        if (isInPreLobby()) {
            Debug.log("Party split: waiting for the cages, {}", reason);
            return;
        }

        checking = true;
        waitedTicks = 0;
        Debug.log("Party split: checking, {}", reason);
    }

    private void tick() {
        if (requeue != null && !requeue.tick()) {
            requeue = null;
        }
        if (!checking) return;

        waitedTicks++;
        Map<String, Player> present = presentMembers();
        boolean everyoneHere = present.size() == PartyManager.getInstance().getMembers().size();
        if (waitedTicks < SETTLE_TICKS || (!everyoneHere && waitedTicks < MAX_WAIT_TICKS)) return;

        checking = false;
        decide(present);
    }

    private void decide(Map<String, Player> present) {
        GameManager games = GameManager.getInstance();
        Game game = games.getCurrentGame();
        LocalPlayer self = Minecraft.getInstance().player;
        // Read at the verdict, as the team line can start a check before the join is decided
        if (self == null || game == null || games.getPhase() != GameManager.Phase.PRE_GAME) return;

        // Read at the verdict too, as the sidebar's /pg row arrives after the join
        if (games.isPrivateGame()) {
            Debug.log("Party split: ignored, {} is a private game", game.name());
            return;
        }

        String map = games.getCurrentMap();
        GameMap known = map == null ? null : MapRegistry.getInstance().find(game, map);
        // Members leave the client out
        int partySize = PartyManager.getInstance().getMembers().size() + 1;
        if (known != null && partySize > known.teamSize()) {
            Debug.log("Party split: ignored, party of {} can't fit a team of {} on {}", partySize, known.teamSize(), map);
            warn(Component.translatable("cubecraftplus.partysplit.toobig", partySize, known.teamSize(), map));
            return;
        }

        double limit = known == null ? DEFAULT_TEAMMATE_DISTANCE : known.maxTeammateDistance();
        List<String> apart = new ArrayList<>();
        List<String> distances = new ArrayList<>();
        present.forEach((key, member) -> {
            float distance = member.distanceTo(self);
            boolean named = namedTeammates.contains(key);
            distances.add(String.format(Locale.ROOT, "%s %.1f%s", member.getScoreboardName(), distance, named ? " (named)" : ""));
            if (!named && distance > limit) {
                apart.add(member.getScoreboardName());
            }
        });
        Debug.log("Party split: distances {} on {}, limit {}{}", distances, map, limit, known == null ? " (unknown map)" : "");
        List<String> missing = PartyManager.getInstance().getMembers().stream()
                .filter(name -> !present.containsKey(name.toLowerCase(Locale.ROOT)))
                .toList();

        if (apart.isEmpty()) {
            Debug.log("Party split: party together in {}{}", game.name(),
                    missing.isEmpty() ? "" : ", not here: " + missing);
            requeues = 0;
            return;
        }

        Debug.log("Party split: {} on another team in {}", apart, game.name());
        act(apart);
    }

    private void act(List<String> apart) {
        PartySplitConfig config = config();
        String names = String.join(", ", apart);
        PartyManager party = PartyManager.getInstance();

        if (config.action == PartySplitConfig.Action.REQUEUE && party.isOwner() && requeues < MAX_REQUEUES) {
            requeues++;
            Chat.send(Component.translatable("cubecraftplus.partysplit.requeue", names).withStyle(ChatFormatting.YELLOW));
            requeue = new MapRequeue(config.map, party.getMembers().size() + 1);
            return;
        }

        warn(Component.translatable("cubecraftplus.partysplit.warning", names));
        if (config.action == PartySplitConfig.Action.REQUEUE) {
            String reason = party.isOwner() ? "cubecraftplus.partysplit.toomany" : "cubecraftplus.partysplit.notowner";
            Chat.send(Component.translatable(reason).withStyle(ChatFormatting.GRAY));
        }
    }

    private static void warn(Component warning) {
        Chat.send(warning.copy().withStyle(ChatFormatting.RED));
        ModToast.show(null, Component.translatable("cubecraftplus.partysplit.title"), warning);
    }

    /** Party members in this world, by lowercase name. */
    private static Map<String, Player> presentMembers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return Map.of();

        PartyManager party = PartyManager.getInstance();
        return client.level.players().stream()
                .filter(player -> party.isMember(player.getScoreboardName()))
                .collect(Collectors.toMap(player -> player.getScoreboardName().toLowerCase(Locale.ROOT),
                        Function.identity(), (first, second) -> first));
    }

    private void cancel() {
        checking = false;
        namedTeammates.clear();
        requeue = null;
    }

    private static PartySplitConfig config() {
        return ConfigManager.getInstance().getConfig().partySplit;
    }
}
