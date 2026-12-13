package de.bauloo.styles;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tab icon: a tornado left of the name of everyone who plays with Bauloo Styles.
 * White = has the mod, cool blue = has an upload key, red = has an admin key.
 *
 * A few seconds after joining a server (or switching account), and then every few minutes,
 * the mod tells the cloud worker "this Minecraft account plays with Bauloo Styles" (switch
 * "Show me in tab" in Extras; off removes you). The role comes only from a key the worker
 * checked. Every 30 seconds (every 4 while the tab list is open) it asks which of the
 * listed players use the mod.
 */
public final class StylesPresence {

    private static final Identifier TAB_FONT = Identifier.of(BaulooStylesClient.MOD_ID, "tab");
    private static final int RED = 0xFF5555;
    private static final int BLUE = 0x4DB8FF;
    private static final int GOLD = 0xFFC23D;
    private static final int PINK = 0xFF6FD8;
    private static final int WHITE = 0xFFFFFF;

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    /** uuid -> "admin" / "uploader" / "vip" / "media" / "user" for players seen with the mod */
    private static final Map<UUID, String> ROLES = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> ASKED = new ConcurrentHashMap<>();
    // every request costs money on the worker (thousands of players online), so ask rarely:
    // "I'm here" every 10 min, the whole tab list every 5 min, new players in the tab at most every 90 s
    private static final long PING_EVERY = 10 * 60_000;
    private static final long LOOKUP_EVERY = 5 * 60_000;
    private static final long NEW_PLAYER_GAP = 90_000;
    private static volatile long lastPing;
    private static volatile long lastLookup;
    /** the connection and the UUID the server gave us - a new one means joined a server or switched account */
    private static Object lastConnection;
    private static UUID lastId;

    private StylesPresence() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(StylesPresence::tick);
    }

    /** "Show me in tab" was switched: tell the worker right away. */
    public static void settingChanged() {
        lastPing = 0;
    }

    private static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.getNetworkHandler() == null || StylesCloud.publishUrl() == null || mc.isInSingleplayer()) {
            return; // in singleplayer nobody else sees the icons
        }
        long now = System.currentTimeMillis();
        UUID id = mc.player.getUuid();
        if (mc.getNetworkHandler() != lastConnection || !id.equals(lastId)) {
            // joined a server or switched account (IAS): tell the worker in 3 s, ask about the others in 5 s
            lastConnection = mc.getNetworkHandler();
            lastId = id;
            lastPing = now - PING_EVERY + 3_000;
            lastLookup = now - LOOKUP_EVERY + 5_000;
            ASKED.clear();
        }
        if (now - lastPing > PING_EVERY) {
            lastPing = now;
            ping(mc);
        }
        boolean due = now - lastLookup > LOOKUP_EVERY;
        if (due || (now - lastLookup > NEW_PLAYER_GAP && hasNewPlayers(mc))) {
            lastLookup = now;
            lookup(mc, due);
        }
    }

    private static HttpRequest.Builder request(String path, JsonObject body) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(StylesCloud.publishUrl() + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        return b;
    }

    private static void ping(MinecraftClient mc) {
        // the UUID the server gave us - the tab list of other players shows that one, not the login's
        // (they differ for offline accounts and on servers with their own login)
        UUID me = mc.player.getUuid();
        boolean show = StylesUiConfig.showInTab;
        JsonObject body = new JsonObject();
        body.addProperty("uuid", me.toString());
        body.addProperty("show", show);
        body.addProperty("red", StylesUiConfig.redHere);
        // since the Christmas update: "I can show the Santa hat", the worker passes it on as role suffix ":xmas"
        body.addProperty("xmas", true);
        HttpRequest.Builder b = request("/presence", body);
        String key = StylesUploadServer.savedKey();
        if (!key.isEmpty()) {
            b.header("Authorization", "Bearer " + key).header("X-Device", StylesUploadServer.deviceId());
        }
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
            if (r.statusCode() != 200) {
                return; // server busy: keep what we knew
            }
            try {
                JsonElement role = JsonParser.parseString(r.body()).getAsJsonObject().get("role");
                myRole = role != null && !role.isJsonNull() ? role.getAsString() : null;
                JsonElement owner = JsonParser.parseString(r.body()).getAsJsonObject().get("owner");
                ownerKey = owner != null && owner.isJsonPrimitive() && owner.getAsBoolean();
                if (show && role != null && !role.isJsonNull()) {
                    ROLES.put(me, role.getAsString() + XMAS);
                } else {
                    ROLES.remove(me);
                }
            } catch (RuntimeException ignored) {
                // the worker is not reachable - try again at the next ping
            }
        });
    }

    /** someone in the tab list we never asked about */
    private static boolean hasNewPlayers(MinecraftClient mc) {
        for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
            UUID id = entry.getProfile().id();
            if (!ASKED.containsKey(id)) {
                return true;
            }
        }
        return false;
    }

    /** all = the whole tab list (every 5 min), else only players we never asked about */
    private static void lookup(MinecraftClient mc, boolean all) {
        long now = System.currentTimeMillis();
        List<UUID> ask = new ArrayList<>();
        for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
            UUID id = entry.getProfile().id();
            Long when = ASKED.get(id);
            if (when == null || (all && now - when > LOOKUP_EVERY - 5_000)) {
                ask.add(id);
                if (ask.size() == 100) {
                    break;
                }
            }
        }
        if (ask.isEmpty()) {
            return;
        }
        JsonArray list = new JsonArray();
        for (UUID id : ask) {
            list.add(id.toString());
            ASKED.put(id, now);
        }
        JsonObject body = new JsonObject();
        body.add("uuids", list);
        // since 2026-11-25 the worker answers the lookup only for bauloo's own key, so the key goes along
        HttpRequest.Builder lb = request("/presence/lookup", body);
        String key = StylesUploadServer.savedKey();
        if (!key.isEmpty()) {
            lb.header("Authorization", "Bearer " + key).header("X-Device", StylesUploadServer.deviceId());
        }
        HTTP.sendAsync(lb.build(), HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
            try {
                JsonObject players = JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonObject("players");
                for (UUID id : ask) {
                    JsonElement role = players.get(id.toString().replace("-", ""));
                    if (role == null) {
                        ROLES.remove(id);
                    } else {
                        ROLES.put(id, role.getAsString());
                    }
                }
            } catch (RuntimeException ignored) {
                // keep what we knew
            }
        });
    }

    /** your own role as the worker sent it last ("vip", "admin" ...), also when you hide from the tab list */
    private static volatile String myRole;

    /** bauloo's own key is on this PC - also true on his alts, where the role shows "user" */
    private static volatile boolean ownerKey;

    public static boolean ownerKey() {
        return ownerKey;
    }

    /** The "Red on this account" switch changed: tell the worker now instead of at the next ping. */
    public static void redChanged() {
        settingChanged();
    }

    /** bauloo's admin key on this PC (as the worker sent it last) */
    public static boolean isAdmin() {
        return "admin".equals(myRole);
    }

    /** VIP (or more): unlocks extras like My Packs. */
    public static boolean isVip() {
        String r = myRole;
        return "vip".equals(r) || "media".equals(r) || "uploader".equals(r) || "admin".equals(r);
    }

    /** role suffix for players whose mod can show the Santa hat (the Christmas update and newer) */
    private static final String XMAS = ":xmas";

    /** The Santa hat only in December; bauloo's PC always, for testing. */
    private static boolean hatTime() {
        return java.time.LocalDate.now().getMonthValue() == 12 || StylesUploadServer.ownerFeatures();
    }

    /**
     * The tornado for a player's tab entry, or null when they do not use the mod. Players on the newest version
     * get a Santa hat on top in December: glyph  drawn over the tornado ( steps back), in its own colours.
     */
    public static Text icon(UUID id) {
        String role = ROLES.get(id);
        if (role == null) {
            return null;
        }
        boolean hat = role.endsWith(XMAS);
        if (hat) {
            role = role.substring(0, role.length() - XMAS.length());
        }
        String r = role;
        int color = "admin".equals(r) ? RED : "uploader".equals(r) ? BLUE : "vip".equals(r) ? GOLD : "media".equals(r) ? PINK : WHITE;
        MutableText tornado = Text.literal("").styled(style -> style.withFont(new StyleSpriteSource.Font(TAB_FONT)).withColor(color));
        if (!hat || !hatTime()) {
            return tornado;
        }
        return Text.empty().append(tornado)
                .append(Text.literal("").styled(style -> style.withFont(new StyleSpriteSource.Font(TAB_FONT)).withColor(WHITE)));
    }
}
