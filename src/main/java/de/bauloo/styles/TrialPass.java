package de.bauloo.styles;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * VIP trial (bauloo, 2026-12-11): everyone who plays this version gets My Packs, Export and Bauloo's Packs for 14 days,
 * counted from the first start with it, on the Minecraft account that was logged in then. The gold tab icon, early
 * access and dev builds stay for real VIP keys.
 *
 * The server (/trial) starts the PC's 14 days by its own clock and answers when they end; Bauloo's Packs are only
 * handed out while that runs. Until the server answered, the local start time counts (My Packs + Export work offline).
 */
public final class TrialPass {

    public static final long LENGTH_MS = 14L * 24 * 60 * 60 * 1000;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static volatile boolean asked;
    /** no internet: not again before this (active() runs every frame) */
    private static volatile long retryAt;

    private TrialPass() {
    }

    private static String account() {
        try {
            java.util.UUID id = net.minecraft.client.MinecraftClient.getInstance().getSession().getUuidOrNull();
            return id == null ? "" : id.toString();
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** Starts the trial on the first call with a logged in account (once per PC). */
    private static void startIfNew() {
        if (StylesUiConfig.trialStart > 0) {
            return;
        }
        String me = account();
        if (me.isEmpty()) {
            return;
        }
        StylesUiConfig.trialStart = System.currentTimeMillis();
        StylesUiConfig.trialAccount = me;
        StylesUiConfig.save();
    }

    /** Once per game start: the server's end time for this PC (it starts the trial there the first time). */
    private static void askServer() {
        if (asked || System.currentTimeMillis() < retryAt) {
            return;
        }
        String base = StylesCloud.publishUrl();
        if (base == null) {
            return; // cloud list not loaded yet - next call
        }
        asked = true;
        Thread t = new Thread(() -> {
            try {
                JsonObject body = new JsonObject();
                body.addProperty("device", StylesStats.deviceHash());
                HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/trial"))
                        .header("Content-Type", "application/json")
                        .timeout(Duration.ofSeconds(15))
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
                HttpResponse<String> r = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() >= 500 || r.statusCode() == 429) { // down or over its limit
                    throw new java.io.IOException("status " + r.statusCode());
                }
                if (r.statusCode() != 200) {
                    return;
                }
                JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
                if (o.has("until") && o.has("now")) {
                    // the server's time left, put on this PC's clock
                    long left = o.get("until").getAsLong() - o.get("now").getAsLong();
                    long until = System.currentTimeMillis() + Math.max(0, left);
                    net.minecraft.client.MinecraftClient.getInstance().execute(() -> {
                        StylesUiConfig.trialUntil = until;
                        StylesUiConfig.save();
                    });
                }
            } catch (Exception e) {
                retryAt = System.currentTimeMillis() + 5 * 60_000; // offline: try again later
                asked = false;
            }
        }, "Bauloo Styles trial");
        t.setDaemon(true);
        t.start();
    }

    public static boolean active() {
        StylesUiConfig.load();
        startIfNew();
        askServer();
        return leftMs() > 0 && account().equals(StylesUiConfig.trialAccount);
    }

    /** The trial started on this PC at some point (for the "trial ended" note). */
    public static boolean started() {
        StylesUiConfig.load();
        return StylesUiConfig.trialStart > 0;
    }

    /** time left; 0 when over (a clock set back before the start counts as over too) */
    public static long leftMs() {
        long now = System.currentTimeMillis();
        if (StylesUiConfig.trialStart <= 0 || now < StylesUiConfig.trialStart) {
            return 0;
        }
        long end = StylesUiConfig.trialUntil > 0 ? StylesUiConfig.trialUntil : StylesUiConfig.trialStart + LENGTH_MS;
        return Math.max(0, end - now);
    }

    /** "13 DAYS LEFT", "5 HOURS LEFT" */
    public static String leftText() {
        return leftText(leftMs());
    }

    static String leftText(long ms) {
        long days = ms / (24L * 60 * 60 * 1000);
        if (days >= 1) {
            return days + (days == 1 ? " DAY LEFT" : " DAYS LEFT");
        }
        long hours = Math.max(1, ms / (60L * 60 * 1000));
        return hours + (hours == 1 ? " HOUR LEFT" : " HOURS LEFT");
    }

    /** "13d", "5h" for the menu rows */
    public static String shortLeft() {
        long ms = leftMs();
        long days = ms / (24L * 60 * 60 * 1000);
        return days >= 1 ? days + "d" : Math.max(1, ms / (60L * 60 * 1000)) + "h";
    }
}
