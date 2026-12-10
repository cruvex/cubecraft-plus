package com.cruvex.cubecraftplus.party;

import com.cruvex.cubecraftplus.chat.ChatQueryManager;
import com.cruvex.cubecraftplus.debug.Debug;
import com.cruvex.cubecraftplus.game.CubeCraftManager;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The party the client is in, kept from CubeCraft's party messages and read in full with /party status. */
public class PartyManager {

    /** A name with any rank symbols around it. */
    private static final String NAME = "\\W*([a-zA-Z0-9_]{2,16})\\W*";
    private static final Pattern MEMBER_JOINED = Pattern.compile("^\\[Party] \\[\\+] " + NAME + " joined the party\\.$");
    private static final Pattern MEMBER_LEFT = Pattern.compile("^\\[Party] \\[-] " + NAME + " left the party\\.$");
    private static final Pattern MEMBER_KICKED = Pattern.compile("^" + NAME + " was kicked from the party!$");
    private static final Pattern YOU_JOINED = Pattern.compile("^You have joined " + NAME + "'s party!$");
    private static final Pattern OWNER_CHANGED = Pattern.compile("^The owner of the party has been changed to " + NAME + "!$");
    private static final Pattern PARTY_GONE = Pattern.compile(
            "^(?:You have left your party|You were kicked from your party|The party has been disbanded)[.!]$");

    private static final Pattern STATUS_HEADER = Pattern.compile("^-+ Party Status \\(\\d+/\\d+\\) -+$");
    /** The owner, the members label, or a member: {@code - cruvex KICK}, the owner seeing a kick button. */
    private static final Pattern STATUS_LINE = Pattern.compile("^(?:Owner: " + NAME + "|Members:|" + NAME + "(?:KICK)?)$");

    private static PartyManager instance;

    /** Everyone in the party but the client, by lowercase name. */
    private final Map<String, String> members = new LinkedHashMap<>();
    private boolean inParty;
    private boolean owner;
    private boolean readingStatus;

    private record Event(Pattern pattern, Consumer<String> apply) {
    }

    private final List<Event> events = List.of(
            new Event(MEMBER_JOINED, this::onMemberJoined),
            new Event(MEMBER_LEFT, this::removeMember),
            new Event(MEMBER_KICKED, this::removeMember),
            new Event(YOU_JOINED, this::onJoinedParty),
            new Event(OWNER_CHANGED, name -> owner = isSelf(name)));

    public static PartyManager getInstance() {
        if (instance == null) {
            instance = new PartyManager();
        }
        return instance;
    }

    public void init() {
        ClientReceiveMessageEvents.GAME.register(this::onGameMessage);
        // Can fire off the client thread
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(this::clear));
    }

    public boolean isInParty() {
        return inParty && !members.isEmpty();
    }

    public boolean isOwner() {
        return owner;
    }

    public boolean isMember(String name) {
        return members.containsKey(name.toLowerCase(Locale.ROOT));
    }

    /** The other members' names, as CubeCraft wrote them. */
    public List<String> getMembers() {
        return List.copyOf(members.values());
    }

    private void onGameMessage(Component message, boolean overlay) {
        if (overlay || !CubeCraftManager.getInstance().isOnCubeCraft()) return;

        String text = message.getString().trim();
        if (PARTY_GONE.matcher(text).matches()) {
            Debug.log("Party: left");
            clear();
            return;
        }
        for (Event event : events) {
            Matcher matcher = event.pattern().matcher(text);
            if (matcher.matches()) {
                event.apply().accept(matcher.group(1));
                return;
            }
        }
    }

    /** The first member joining a party the client wasn't in means the client created it; the status read corrects a stale guess. */
    private void onMemberJoined(String name) {
        if (!inParty) {
            inParty = true;
            owner = true;
        }
        addMember(name);
        Debug.log("Party: {} joined, members {}", name, members.values());
        readStatus();
    }

    private void onJoinedParty(String leader) {
        clear();
        inParty = true;
        owner = false;
        addMember(leader);
        Debug.log("Party: joined {}'s party", leader);
        readStatus();
    }

    private void readStatus() {
        if (readingStatus) return;

        readingStatus = true;
        ChatQueryManager.getInstance()
                .send("party status", STATUS_HEADER, STATUS_LINE, true)
                .whenCompleteAsync((reply, error) -> {
                    readingStatus = false;
                    if (error != null) {
                        Debug.log("Party: /party status failed: {}", error.getMessage());
                        return;
                    }
                    applyStatus(reply);
                }, Minecraft.getInstance());
    }

    private void applyStatus(ChatQueryManager.Reply reply) {
        if (!inParty) return;

        members.clear();
        for (Component line : reply.lines()) {
            Matcher matcher = STATUS_LINE.matcher(line.getString().trim());
            if (!matcher.matches()) continue;

            if (matcher.group(1) != null) {
                owner = isSelf(matcher.group(1));
                addMember(matcher.group(1));
            } else if (matcher.group(2) != null) {
                addMember(matcher.group(2));
            }
        }
        Debug.log("Party: status read, {}owner, members {}", owner ? "" : "not ", members.values());
    }

    private void addMember(String name) {
        if (!isSelf(name)) {
            members.put(name.toLowerCase(Locale.ROOT), name);
        }
    }

    private void removeMember(String name) {
        if (members.remove(name.toLowerCase(Locale.ROOT)) != null) {
            Debug.log("Party: {} left, members {}", name, members.values());
        }
    }

    private void clear() {
        members.clear();
        inParty = false;
        owner = false;
    }

    private static boolean isSelf(String name) {
        return name.equalsIgnoreCase(Minecraft.getInstance().getUser().getName());
    }
}
