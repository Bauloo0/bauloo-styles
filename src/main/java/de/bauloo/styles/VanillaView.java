package de.bauloo.styles;

import de.bauloo.styles.BaulooStylesClient.Tab;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourcePackManager;
import net.minecraft.text.Text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Vanilla view: one key turns every style off (the game looks vanilla), the same key brings them back.
 * The styles that were on are kept in config/bauloo-styles-vanilla.txt, so they come back even after a restart.
 * Only the textures change; Extras (crosshair, kill effects ...) stay as they are.
 */
public final class VanillaView {

    private VanillaView() {
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("bauloo-styles-vanilla.txt");
    }

    /** the game is in vanilla view right now (your styles are put aside) */
    public static boolean on() {
        return Files.exists(file());
    }

    public static void toggle() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ResourcePackManager packs = mc.getResourcePackManager();
        packs.scanPacks();
        List<String> enabled = new ArrayList<>(packs.getEnabledIds());
        String key = StylesWheel.label(StylesWheel.VANILLA);
        try {
            if (!on()) {
                List<String> styles = enabled.stream().filter(id -> BaulooStylesConfigScreen.styleTabOf(id) != null).toList();
                if (styles.isEmpty()) {
                    say("§7No styles are on - it already is vanilla");
                    return;
                }
                Files.writeString(file(), String.join("\n", styles), StandardCharsets.UTF_8);
                enabled.removeAll(styles);
                apply(packs, enabled);
                say("§fVanilla view §7- press §f" + key + "§7 again for your styles");
            } else {
                // back: the styles you had, except where you picked a new one in the meantime
                Set<Tab> taken = EnumSet.noneOf(Tab.class);
                for (String id : enabled) {
                    Tab tab = BaulooStylesConfigScreen.styleTabOf(id);
                    if (tab != null) {
                        taken.add(tab);
                    }
                }
                for (String id : Files.readAllLines(file(), StandardCharsets.UTF_8)) {
                    id = id.strip();
                    Tab tab = BaulooStylesConfigScreen.styleTabOf(id);
                    if (tab != null && !taken.contains(tab) && packs.getIds().contains(id) && !enabled.contains(id)) {
                        enabled.add(id);
                    }
                }
                Files.deleteIfExists(file());
                apply(packs, enabled);
                say("§bYour styles are back");
            }
        } catch (IOException e) {
            BaulooStylesClient.LOGGER.info("[Vanilla] could not switch: {}", e.toString());
        }
    }

    private static void apply(ResourcePackManager packs, List<String> enabled) {
        MinecraftClient mc = MinecraftClient.getInstance();
        packs.setEnabledProfiles(enabled);
        mc.options.refreshResourcePacks(packs);
        mc.reloadResources();
    }

    private static void say(String text) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) {
            mc.player.sendMessage(Text.literal(text), true);
        }
    }
}
