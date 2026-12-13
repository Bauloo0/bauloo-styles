package de.bauloo.styles;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lyrics under the Spotify card, line by line. The synced lines come from lrclib.net (free, no account):
 * only artist and song title are sent, and only while lyrics are switched on. lrclib knows when a line
 * starts, not every word, so the card shows whole lines (the sky lyrics still spread a line over its words).
 */
public final class SpotifyLyrics {

    public static final String[] STYLES = {"Off", "On"};
    /** height the lyrics add under the card, in card pixels */
    public static final int H = 42;

    /**
     * One lyrics line. singMs = how long the words take (the rest until the next line is a pause),
     * wordMs = when each word starts, only when lrclib has word times (else null).
     */
    private record Line(long atMs, String text, long singMs, long[] wordMs) {
        Line(long atMs, String text) {
            this(atMs, text, 0, null);
        }
    }

    /** how long a word takes to sing, in syllables (vowel groups); at least 1 */
    static int weight(String word) {
        int groups = 0;
        boolean inVowel = false;
        boolean latin = false;
        for (int i = 0; i < word.length(); i++) {
            char ch = Character.toLowerCase(word.charAt(i));
            if (ch >= 'a' && ch <= 'z') {
                latin = true;
            }
            boolean vowel = "aeiouy\u00e4\u00f6\u00fc\u00e9\u00e8\u00e1\u00ed\u00f3\u00fa".indexOf(ch) >= 0;
            if (vowel && !inVowel) {
                groups++;
            }
            inVowel = vowel;
        }
        // "love", "make": a silent e at the end is no syllable of its own
        if (groups > 1 && word.toLowerCase().endsWith("e") && !word.toLowerCase().endsWith("le")) {
            groups--;
        }
        if (!latin) {
            groups = Math.max(groups, word.length() / 2); // other scripts: roughly one per two characters
        }
        return Math.max(1, groups);
    }

    private static int weight(String[] words) {
        int sum = 0;
        for (String word : words) {
            sum += weight(word);
        }
        return sum;
    }

    /**
     * How long each line is really sung. lrclib only says when a line starts, so the song's own singing speed
     * (ms per syllable) is measured over all lines: lines with a pause after them would make it too slow,
     * so a fast share of them counts. Fast songs get fast words, slow songs slow ones.
     */
    private static List<Line> timed(List<Line> in) {
        List<Float> rates = new ArrayList<>();
        for (int i = 0; i + 1 < in.size(); i++) {
            long gap = Math.min(12_000, in.get(i + 1).atMs() - in.get(i).atMs());
            if (gap > 0 && !in.get(i).text().isEmpty()) {
                rates.add(gap / (float) weight(in.get(i).text().split("\\s+")));
            }
        }
        float rate = 260;
        if (rates.size() >= 3) {
            rates.sort(null);
            rate = rates.get(Math.round((rates.size() - 1) * 0.35F));
        }
        rate = Math.max(110, Math.min(650, rate));
        List<Line> out = new ArrayList<>(in.size());
        for (int i = 0; i < in.size(); i++) {
            Line line = in.get(i);
            long sing = Math.round(weight(line.text().split("\\s+")) * rate * 1.05F);
            if (i + 1 < in.size()) {
                sing = Math.min(sing, Math.round((in.get(i + 1).atMs() - line.atMs()) * 0.97));
            }
            out.add(new Line(line.atMs(), line.text(), Math.max(250, sing), line.wordMs()));
        }
        BaulooStylesClient.LOGGER.info("[Lyrics] singing speed {} ms per syllable", Math.round(rate));
        return out;
    }

    /** How far into the line we are (0..1), counted in syllables like the words are drawn. */
    private static float sungOf(Line line, long pos) {
        long[] at = line.wordMs();
        String[] words = line.text().split("\\s+");
        if (at != null && at.length == words.length) {
            // exact word times: the word now, and how far into it
            int total = weight(words);
            int before = 0;
            for (int i = 0; i < words.length; i++) {
                long end = i + 1 < words.length ? at[i + 1] : at[i] + Math.max(200, weight(words[i]) * 250L);
                if (pos < end) {
                    float into = pos < at[i] ? 0 : (pos - at[i]) / (float) Math.max(1, end - at[i]);
                    return (before + into * weight(words[i])) / total;
                }
                before += weight(words[i]);
            }
            return 1;
        }
        long sing = line.singMs() > 0 ? line.singMs() : 2000;
        return Math.max(0, Math.min(1, (pos - line.atMs()) / (float) sing));
    }

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static final Pattern LRC = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)]\\s*(.*)");
    private static final Identifier GLOW = Identifier.of(BaulooStylesClient.MOD_ID, "textures/gui/hud_glow.png");

    private static volatile String loadedKey;
    private static volatile List<Line> lines = List.of();
    private static volatile String requestedKey;

    /** dev test: own lines, timed from when the test started */
    private static volatile List<Line> testLines;
    private static long testStart;

    private static boolean noPositionLogged;
    /** the lyrics found are for a version of the song with another length (their timing may be off) */
    private static volatile boolean lengthOff;
    /** "artist\ntitle" -> how many ms later the lyrics come (set in the menu, kept in lyrics-timing.txt) */
    private static java.util.Map<String, Long> offsets;
    private static long nudgedAt;
    private static int shownLine = -1;
    private static long lineSince;

    private SpotifyLyrics() {
    }

    public static boolean on() {
        return StylesUiConfig.spotifyLyrics > 0 && StylesUiConfig.spotifyHud;
    }

    /** the lyrics sit under the card (not in the sky or in front of you) */
    public static boolean onCard() {
        return on() && StylesUiConfig.spotifyLyricsWhere == 0;
    }

    /** The line being sung now: index, text, how far into it (0..1), ms since it ended (negative while it runs). */
    record Now(int index, String text, float sung, long overMs) {
    }

    /**
     * What is sung right now, or null (no lyrics, song unknown, or before the first line). Also starts lookups.
     * leadMs = how much earlier than the song the words should show up.
     */
    static Now now(long leadMs) {
        if (!on()) {
            return null;
        }
        update();
        List<Line> l = testLines != null ? testLines : lines;
        if (l.isEmpty() || (testLines == null && !(SpotifyNowPlaying.artist + "\n" + SpotifyNowPlaying.title).equals(loadedKey))) {
            return null;
        }
        long pos = position(l);
        if (pos >= 0) {
            pos += leadMs;
        }
        int index = -1;
        for (int i = 0; pos >= 0 && i < l.size(); i++) {
            if (l.get(i).atMs() <= pos) {
                index = i;
            } else {
                break;
            }
        }
        if (index < 0 || l.get(index).text().isEmpty()) {
            return null; // the sky shows nothing in instrumental parts
        }
        Line line = l.get(index);
        long end = index + 1 < l.size() ? l.get(index + 1).atMs() : line.atMs() + 4000;
        long length = Math.max(400, Math.min(6000, end - line.atMs()));
        return new Now(index, line.text(), sungOf(line, pos), pos - (line.atMs() + Math.max(length, line.singMs())));
    }

    /**
     * The lines around now for the lyrics in the world: index (-1 = before the first line), the line before,
     * the one sung now ("" = instrumental part or intro), the next, when the line now started and the next starts.
     */
    record View(int index, String prev, String cur, String next, long from, long to, long pos) {
    }

    static View view(long leadMs) {
        if (!on()) {
            return null;
        }
        update();
        List<Line> l = testLines != null ? testLines : lines;
        if (l.isEmpty() || (testLines == null && !(SpotifyNowPlaying.artist + "\n" + SpotifyNowPlaying.title).equals(loadedKey))) {
            return null;
        }
        long pos = position(l);
        if (pos < 0) {
            return null;
        }
        pos += leadMs;
        int index = -1;
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).atMs() <= pos) {
                index = i;
            } else {
                break;
            }
        }
        String prev = index - 1 >= 0 ? l.get(index - 1).text() : "";
        String cur = index >= 0 ? l.get(index).text() : "";
        String next = index + 1 < l.size() ? l.get(index + 1).text() : "";
        long from = index >= 0 ? l.get(index).atMs() : 0;
        long to = index + 1 < l.size() ? l.get(index + 1).atMs() : from + 4000;
        return new View(index, prev, cur, next, from, to, pos);
    }

    /** Called while drawing: starts a lookup when the song changed. */
    private static void update() {
        String artist = SpotifyNowPlaying.artist;
        String title = SpotifyNowPlaying.title;
        if (title == null || testLines != null) {
            return;
        }
        String key = artist + "\n" + title;
        if (key.equals(requestedKey)) {
            return;
        }
        requestedKey = key;
        lines = List.of();
        Thread t = new Thread(() -> fetch(key, artist, title), "Bauloo Styles lyrics");
        t.setDaemon(true);
        t.start();
    }

    private static void fetch(String key, String artist, String title) {
        try {
            String a = artist == null ? "" : artist;
            // 1) the exact song - with Spotify's length first, so a radio edit or another version with other
            //    timings is not taken when the right one is there (lrclib matches the length +-2 s)
            List<Line> parsed = List.of();
            String how = "none";
            double want = SpotifyNowPlaying.timeline ? SpotifyNowPlaying.timelineLengthMs / 1000.0 : -1;
            double gotLength = -1;
            String base = "https://lrclib.net/api/get?artist_name=" + enc(a) + "&track_name=" + enc(title);
            HttpResponse<String> res = want > 0 ? get(base + "&duration=" + Math.round(want)) : null;
            if (res == null || res.statusCode() != 200) {
                res = get(base);
            }
            if (res.statusCode() >= 500) {
                retryLater(key, "lrclib answered " + res.statusCode());
                return;
            }
            if (res.statusCode() == 200) {
                JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
                parsed = parse(o);
                gotLength = o.has("duration") && !o.get("duration").isJsonNull() ? o.get("duration").getAsDouble() : -1;
                how = "exact";
            }
            // 2) Spotify titles often carry "(feat. ...)", "- Remastered" ... : search without them and take the
            //    result with synced lyrics whose length fits the song best
            if (parsed.isEmpty()) {
                String plain = title.replaceAll("\\s*[(\\[].*?[)\\]]", "").replaceAll("\\s+-\\s+.*$", "").trim();
                String firstArtist = a.split(",|&| feat\\.| x ")[0].trim();
                res = get("https://lrclib.net/api/search?track_name=" + enc(plain.isEmpty() ? title : plain)
                        + "&artist_name=" + enc(firstArtist));
                if (res.statusCode() == 200 && res.body().trim().startsWith("[")) {
                    JsonObject best = null;
                    double bestOff = Double.MAX_VALUE;
                    for (var el : JsonParser.parseString(res.body()).getAsJsonArray()) {
                        JsonObject o = el.getAsJsonObject();
                        if (!o.has("syncedLyrics") || o.get("syncedLyrics").isJsonNull()) {
                            continue;
                        }
                        double off = want > 0 && o.has("duration") && !o.get("duration").isJsonNull()
                                ? Math.abs(o.get("duration").getAsDouble() - want) : 0;
                        if (off < bestOff) {
                            bestOff = off;
                            best = o;
                        }
                    }
                    // a song more than 8 s longer or shorter is another version - its timing would be off
                    if (best != null && bestOff <= 8) {
                        parsed = parse(best);
                        gotLength = best.has("duration") && !best.get("duration").isJsonNull() ? best.get("duration").getAsDouble() : -1;
                        how = "search";
                    }
                }
            }
            boolean off = want > 0 && gotLength > 0 && Math.abs(gotLength - want) > 2;
            BaulooStylesClient.LOGGER.info("[Lyrics] {} - {}: {} lines ({}), lyrics {} s, Spotify {} s{}", a, title, parsed.size(), how,
                    Math.round(gotLength), Math.round(want), off ? " - another version, timing may be off" : "");
            if (key.equals(requestedKey)) {
                lines = parsed;
                loadedKey = key;
                lengthOff = off;
            }
        } catch (Exception e) {
            retryLater(key, e.toString());
        }
    }

    /** lrclib is down or not reachable: ask again for this song in 30 s */
    private static void retryLater(String key, String why) {
        BaulooStylesClient.LOGGER.info("[Lyrics] lookup failed ({}), trying again in 30 s", why);
        try {
            Thread.sleep(30_000);
        } catch (InterruptedException ignored) {
            return;
        }
        synchronized (SpotifyLyrics.class) {
            if (key.equals(requestedKey)) {
                requestedKey = null;
            }
        }
    }

    private static HttpResponse<String> get(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10))
                .header("User-Agent", "BaulooStyles (Minecraft mod; https://baulooprac.xyz)").GET().build();
        return HTTP.send(req, HttpResponse.BodyHandlers.ofString());
    }

    /** the synced lines of one lrclib result ("[mm:ss.xx] text"), empty when it has none */
    private static List<Line> parse(JsonObject o) {
        List<Line> parsed = new ArrayList<>();
        if (o.has("syncedLyrics") && !o.get("syncedLyrics").isJsonNull()) {
            for (String raw : o.get("syncedLyrics").getAsString().split("\n")) {
                Matcher m = LRC.matcher(raw.trim());
                if (m.matches()) {
                    long ms = Long.parseLong(m.group(1)) * 60_000L + Math.round(Double.parseDouble(m.group(2)) * 1000);
                    if (!m.group(3).isBlank()) {
                        parsed.add(words(ms, m.group(3).trim()));
                    } else if (!parsed.isEmpty() && !parsed.get(parsed.size() - 1).text().isEmpty()) {
                        parsed.add(new Line(ms, "")); // an empty line = instrumental part
                    }
                }
            }
        }
        return timed(parsed);
    }

    private static final Pattern WORD_TIME = Pattern.compile("<(\\d+):(\\d+(?:\\.\\d+)?)>\\s*([^<]*)");

    /** A line, with word times when it has them ("<00:12.50> word <00:12.90> word ..."). */
    private static Line words(long ms, String text) {
        if (text.indexOf('<') < 0) {
            return new Line(ms, text);
        }
        List<Long> times = new ArrayList<>();
        StringBuilder plain = new StringBuilder();
        Matcher m = WORD_TIME.matcher(text);
        while (m.find()) {
            long at = Long.parseLong(m.group(1)) * 60_000L + Math.round(Double.parseDouble(m.group(2)) * 1000);
            for (String word : m.group(3).trim().split("\\s+")) {
                if (!word.isEmpty()) {
                    times.add(at);
                    plain.append(plain.length() > 0 ? " " : "").append(word);
                }
            }
        }
        if (times.isEmpty()) {
            return new Line(ms, text.replaceAll("<[^>]*>", "").trim());
        }
        long[] at = new long[times.size()];
        for (int i = 0; i < at.length; i++) {
            at[i] = times.get(i);
        }
        return new Line(ms, plain.toString(), 0, at);
    }

    /** Dev test: these lines (own text), one every 2.4 s, looping. */
    public static void test(String... text) {
        List<Line> l = new ArrayList<>();
        for (int i = 0; i < text.length; i++) {
            l.add(new Line(i * 2400L, text[i]));
        }
        testLines = timed(l);
        testStart = System.currentTimeMillis();
    }

    /** the dev test runs (the card then shows a made-up song) */
    public static boolean testing() {
        return testLines != null;
    }

    /** where in the song we are, or -1 when we don't know (minus the timing set for this song) */
    private static long position(List<Line> l) {
        if (testLines != null) {
            return (System.currentTimeMillis() - testStart) % (l.size() * 2400L);
        }
        long pos = SpotifyNowPlaying.timeline ? SpotifyNowPlaying.timelineMs()
                : SpotifyNowPlaying.knownStart ? SpotifyNowPlaying.elapsedMs() : -1;
        return pos < 0 ? -1 : Math.max(0, pos - offsetMs());
    }

    // ---------------------------------------------------------------- timing per song

    private static String songKey() {
        return SpotifyNowPlaying.title == null ? null : SpotifyNowPlaying.artist + "\n" + SpotifyNowPlaying.title;
    }

    private static java.nio.file.Path timingFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("bauloo-styles/lyrics-timing.txt");
    }

    private static synchronized java.util.Map<String, Long> offsets() {
        if (offsets == null) {
            offsets = new java.util.LinkedHashMap<>();
            try {
                java.nio.file.Path f = timingFile();
                if (java.nio.file.Files.exists(f)) {
                    for (String row : java.nio.file.Files.readAllLines(f, StandardCharsets.UTF_8)) {
                        String[] p = row.split("\t", 3);
                        if (p.length == 3) {
                            offsets.put(p[1] + "\n" + p[2], Long.parseLong(p[0]));
                        }
                    }
                }
            } catch (Exception e) {
                BaulooStylesClient.LOGGER.info("[Lyrics] could not read the timings: {}", e.toString());
            }
        }
        return offsets;
    }

    /** how many ms later the lyrics of the song now come (negative = earlier) */
    public static long offsetMs() {
        String key = songKey();
        return key == null ? 0 : offsets().getOrDefault(key, 0L);
    }

    /** the lyrics of the song now are for another version of it */
    public static boolean lengthOff() {
        return lengthOff && (SpotifyNowPlaying.artist + "\n" + SpotifyNowPlaying.title).equals(loadedKey);
    }

    /** Moves the lyrics of the song now later (ms > 0) or earlier, and keeps it for next time. */
    public static synchronized void nudge(long ms) {
        String key = songKey();
        if (key == null) {
            return;
        }
        long value = Math.max(-30_000, Math.min(30_000, offsets().getOrDefault(key, 0L) + ms));
        if (value == 0) {
            offsets().remove(key);
        } else {
            offsets().put(key, value);
        }
        nudgedAt = System.currentTimeMillis();
        StringBuilder out = new StringBuilder();
        for (var e : offsets().entrySet()) {
            String[] p = e.getKey().split("\n", 2);
            out.append(e.getValue()).append('\t').append(p[0]).append('\t').append(p.length > 1 ? p[1] : "").append('\n');
        }
        try {
            java.nio.file.Files.createDirectories(timingFile().getParent());
            java.nio.file.Files.writeString(timingFile(), out.toString(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            BaulooStylesClient.LOGGER.info("[Lyrics] could not save the timing: {}", e.toString());
        }
    }

    /** "+0.50 s" */
    public static String offsetText() {
        long off = offsetMs();
        return (off > 0 ? "+" : off < 0 ? "-" : "") + String.format(java.util.Locale.ROOT, "%.2f s", Math.abs(off) / 1000.0);
    }

    /** words show up a bit before they are sung, so they never feel late */
    private static final long CARD_LEAD_MS = 150;
    /** rows of the lyrics box (card pixels from its top) */
    private static final int ROW_PREV = 4, ROW_NOW = 14, ROW_NEXT = 27;

    /**
     * The lyrics under the card, line by line like Spotify: the line being sung is big and glows in the cover
     * colour, the one before and the next one are small and pale. lrclib only knows when a line starts, so whole
     * lines are shown (no guessed word timing - that is what made the old styles drift). Instrumental parts
     * show three dots that fill up until the next line. (card pixels, x/y = top left, w = card width)
     */
    public static void draw(DrawContext ctx, TextRenderer font, int x, int y, int w, int accent, float alpha) {
        if (!on()) {
            return;
        }
        update();
        if (!onCard()) {
            return; // SkyLyrics draws them in the world
        }
        List<Line> l = testLines != null ? testLines : lines;
        if (l.isEmpty() || (testLines == null && !(SpotifyNowPlaying.artist + "\n" + SpotifyNowPlaying.title).equals(loadedKey))) {
            return;
        }
        long pos = position(l);
        if (pos < 0) {
            if (!noPositionLogged) {
                noPositionLogged = true;
                BaulooStylesClient.LOGGER.info("[Lyrics] lines are there, but Windows does not say where in the song we are");
            }
            return;
        }
        pos += CARD_LEAD_MS;
        int index = -1;
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).atMs() <= pos) {
                index = i;
            } else {
                break;
            }
        }
        long now = System.currentTimeMillis();
        if (index != shownLine) {
            shownLine = index;
            lineSince = now;
        }
        float in = ease(Math.min(1, (now - lineSince) / 320F));
        float slide = (1 - in) * 9;

        // the glass box
        SpotifyHud.roundRect(ctx, x, y, w, H - 3, 6, argb(alpha * 0.45F, 0x140E18));

        String prev = index - 1 >= 0 ? l.get(index - 1).text() : "";
        String cur = index >= 0 ? l.get(index).text() : "";
        String next = index + 1 < l.size() ? l.get(index + 1).text() : "";

        if (!prev.isEmpty()) {
            small(ctx, font, prev, x + 8, y + ROW_PREV + slide, w - 16, argb(alpha * 0.24F * in, 0xFFFFFF));
        }
        if (cur.isEmpty()) {
            // intro or instrumental: dots that fill up until the next line starts
            long from = index >= 0 ? l.get(index).atMs() : 0;
            long to = index + 1 < l.size() ? l.get(index + 1).atMs() : from + 4000;
            float p = Math.max(0, Math.min(1, (pos - from) / (float) Math.max(1, to - from)));
            for (int i = 0; i < 3; i++) {
                float lit = Math.max(0, Math.min(1, p * 3 - i));
                float beat = (float) (Math.sin(now / 220.0 - i * 0.9) * 0.5 + 0.5);
                float a = 0.25F + 0.75F * lit;
                SpotifyHud.roundRect(ctx, x + 9 + i * 7, Math.round(y + ROW_NOW + 2 + slide - beat * lit * 1.5F), 4, 4, 2,
                        argb(alpha * a * in, lit > 0 ? accent : 0xFFFFFF));
            }
        } else {
            Text t = styled(cur);
            int tw = font.getWidth(t);
            int max = w - 22;
            float scale = Math.min(1.1F, max / (float) Math.max(1, tw));
            Text shown = t;
            if (scale < 0.7F) { // very long line: smallest size, cut at the end
                scale = 0.7F;
                shown = cut(font, cur, Math.round(max / scale));
                tw = font.getWidth(shown);
            }
            int ty = Math.round(y + ROW_NOW + slide);
            // soft glow in the cover colour behind the line, and the accent bar in front of it
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, GLOW, x + 6, ty - 7, 0, 0, Math.round(tw * scale) + 22, 24,
                    64, 64, 64, 64, argb(alpha * 0.55F * in, accent));
            ctx.fill(x + 7, ty, x + 9, ty + Math.round(9 * scale), argb(alpha * in, accent));
            var m = ctx.getMatrices();
            m.pushMatrix();
            m.translate(x + 13, ty);
            m.scale(scale, scale);
            ctx.drawText(font, shown, 0, 0, argb(alpha * (0.5F + 0.5F * in), 0xFFFFFF), true);
            m.popMatrix();
        }
        if (!next.isEmpty()) {
            small(ctx, font, next, x + 8, y + ROW_NEXT + slide, w - 16, argb(alpha * 0.42F * in, 0xFFFFFF));
        }
        String hint = now - nudgedAt < 2000 ? "Lyrics " + offsetText()
                : lengthOff() && offsetMs() == 0 && testLines == null ? "Timing off? Fix it in Spotify settings" : null;
        if (hint != null) {
            Text h = styled(hint);
            var m = ctx.getMatrices();
            m.pushMatrix();
            m.translate(x + w - 6 - font.getWidth(h) * 0.5F, y + 2);
            m.scale(0.5F, 0.5F);
            ctx.drawText(font, h, 0, 0, argb(alpha * 0.7F, 0xFFFFFF), false);
            m.popMatrix();
        }
    }

    /** a pale line at 70 % size, cut to fit */
    private static void small(DrawContext ctx, TextRenderer font, String text, int x, float y, int max, int color) {
        if ((color >>> 24) < 6) {
            return;
        }
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(0.7F, 0.7F);
        ctx.drawText(font, cut(font, text, Math.round(max / 0.7F)), 0, 0, color, false);
        m.popMatrix();
    }

    private static Text cut(TextRenderer font, String value, int max) {
        Text full = styled(value);
        if (font.getWidth(full) <= max) {
            return full;
        }
        String c = value;
        while (c.length() > 1 && font.getWidth(styled(c + "...")) > max) {
            c = c.substring(0, c.length() - 1);
        }
        return styled(c.trim() + "...");
    }

    private static float ease(float t) {
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    private static int argb(float alpha, int rgb) {
        return (Math.max(0, Math.min(255, Math.round(alpha * 255))) << 24) | (rgb & 0xFFFFFF);
    }

    static Text styled(String value) {
        return Text.literal(value).styled(style -> style.withFont(new StyleSpriteSource.Font(SpotifyHud.font())));
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
