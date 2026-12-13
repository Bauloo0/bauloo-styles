package de.bauloo.styles;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The built-in animated capes: 36 frames each (320x512 JPGs) at 12 fps. The frames are not in the jar:
 * the first time a cape (or its menu card) is shown, capes/<key>.zip comes from the Styles cloud, is checked
 * against the SHA-256 below and unpacked to config/bauloo-styles/capes/<key>/. Only the cape being worn
 * keeps its frames in memory.
 */
public final class BuiltInCapes {

    /** { key, label, recolorable } in menu order */
    public static final String[][] LIST = {
            {"tornado_night", "Tornado Night", "yes"},
            {"crimson", "Crimson", "yes"},
            {"vortex", "Vortex", "yes"},
            {"daydream", "Daydream", "yes"},
            {"snake_blade", "Snake Blade", "no"},
            {"black_sun", "Black Sun", "no"},
            {"blood_torii", "Blood Torii", "no"},
            {"great_wave", "Great Wave", "no"},
            {"contour", "Contour", "no"},
            {"dragon_eye", "Dragon Eye", "no"},
            {"silent_night", "Silent Night", "no"},
            {"aurora", "Aurora", "no"},
            {"last_ronin", "Last Ronin", "no"},
            {"final_cut", "Final Cut", "no"},
            {"summer_sky", "Summer Sky", "no"},
            {"moon_wolf", "Moon Wolf", "no"},
            {"red_thunder", "Red Thunder", "no"},
            {"the_duel", "The Duel", "no"},
            {"last_crossing", "Last Crossing", "no"},
            {"cherry_hill", "Cherry Hill", "no"},
            {"three_cranes", "Three Cranes", "no"},
            {"lighthouse", "Lighthouse", "no"},
    };

    /** key -> { SHA-256, size } of capes/<key>.zip in the cloud repo; a download that differs is thrown away */
    private static final Map<String, String[]> ZIPS = new HashMap<>(Map.of(
            "tornado_night", new String[]{"2a23961df066728029462013ec2682372156df59fae746f79d2f95de1663eacd", "379398"},
            "crimson", new String[]{"2d5c3e59880f24fee28f6a3f3311aa602a4f89e9f06bee5e3bd0843a715c4b72", "210876"},
            "vortex", new String[]{"0d37752971c627d5da7378767c7925ef434c83adbb160cec96c64a1399f929c5", "648954"},
            "daydream", new String[]{"d7c8f1211b9fe3736ca3bbbc558b3ed99556568bf1c8ba04f3f1ed777ac075c5", "275923"},
            "snake_blade", new String[]{"035478dd453d19489b029375a7a194523d569939d90b0255789e24aa2de73790", "662290"}));

    static {
        ZIPS.putAll(NewCapes.ZIPS);
    }

    private static final long RETRY_MS = 30_000L;
    private static final Map<String, Long> FAILED = new ConcurrentHashMap<>();
    private static final Map<String, Object> LOCKS = new ConcurrentHashMap<>();
    private static final int FRAMES = 36;
    private static final int FPS = 12;
    private static final Map<String, AnimatedIcon> ICONS = new HashMap<>();

    private BuiltInCapes() {
    }

    public static boolean has(String key) {
        for (String[] e : LIST) {
            if (e[0].equals(key)) {
                return true;
            }
        }
        return false;
    }

    private static AnimatedCape.FrameSource frames(String key) {
        return new AnimatedCape.FrameSource() {
            @Override
            public int count() {
                return FRAMES;
            }

            @Override
            public BufferedImage read(int index) throws IOException {
                if (!downloaded(key)) {
                    return null;
                }
                Path file = folder(key).resolve(String.format("f%02d.jpg", index));
                return Files.exists(file) ? ImageIO.read(file.toFile()) : null;
            }
        };
    }

    private static Path folder(String key) {
        return FabricLoader.getInstance().getConfigDir().resolve("bauloo-styles/capes").resolve(key);
    }

    /** The cape's frames are on disk (downloads them the first time). Loader threads only, never the render thread. */
    private static boolean downloaded(String key) {
        String[] zip = ZIPS.get(key);
        if (zip == null) {
            return false;
        }
        // one lock per cape: a slow or missing one must not hold up the others
        synchronized (LOCKS.computeIfAbsent(key, k -> new Object())) {
            return downloaded(key, zip);
        }
    }

    private static boolean downloaded(String key, String[] zip) {
        Path folder = folder(key);
        try {
            Path marker = folder.resolve("sha256");
            if (Files.exists(marker) && Files.readString(marker).trim().equals(zip[0])) {
                return true;
            }
        } catch (IOException ignored) {
        }
        Long failed = FAILED.get(key);
        if (failed != null && System.currentTimeMillis() - failed < RETRY_MS) {
            return false;
        }
        BaulooStylesClient.LOGGER.info("[Capes] downloading {}", key);
        if (StylesCloud.fetchCape(key, zip[0], Long.parseLong(zip[1]), folder)) {
            FAILED.remove(key);
            BaulooStylesClient.LOGGER.info("[Capes] {} ready", key);
            return true;
        }
        FAILED.put(key, System.currentTimeMillis());
        return false;
    }

    /** The texture for this moment, or null while it loads. Render thread only. */
    public static Identifier current(String key, boolean trying) {
        java.util.function.Supplier<AnimatedCape> make = () -> {
            boolean tint = true;
            for (String[] e : LIST) {
                if (e[0].equals(key)) {
                    tint = "yes".equals(e[2]);
                }
            }
            return new AnimatedCape(Identifier.of(BaulooStylesClient.MOD_ID, "cosmetics/builtin/" + key), frames(key), FPS, tint);
        };
        return trying ? CapeSlots.tried(key, make) : CapeSlots.worn(key, make);
    }

    /** The moving picture for the menu card, or null while it loads. */
    public static Identifier icon(String key) {
        return ICONS.computeIfAbsent(key, k -> new AnimatedIcon(
                Identifier.of(BaulooStylesClient.MOD_ID, "cosmetics/builtin_icon/" + k), frames(k), FPS)).current();
    }
}
