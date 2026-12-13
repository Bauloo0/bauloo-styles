package de.bauloo.styles;

import net.minecraft.util.Identifier;

/**
 * The Spotify lyrics in the world instead of under the card: big in the sky (Sky) or small in front of you
 * (Float), line by line with a glow in the cover colour (see render). LOOKS / colors() are only kept so old
 * settings still load.
 */
public final class SkyLyrics {

    public static final String[] WHERE = {"Card", "Sky", "Float"};
    public static final String[] LOOKS = {"Aurora", "Sunset", "Ghost", "Toxic", "Gold", "Candy", "Blood",
            "Ocean", "Neon", "Lava", "Ice", "Mint", "Styles"};
    /** left and right colour of each look; Styles (the last) uses the crosshair colours from the menu */
    private static final int[][] COLORS = {
            {0x7CF5FF, 0xB78CFF}, {0xFFC46B, 0xFF5FA2}, {0xF2F6FF, 0x9DB2DA}, {0xC8FF5C, 0x3DFFB0},
            {0xFFE58A, 0xFFAE34}, {0xFF8CD2, 0x8CD2FF}, {0xFF4646, 0x8C0014}, {0x5AC8FF, 0x286EFF},
            {0xFF3CDC, 0x3CFFFF}, {0xFFE65A, 0xFF3C14}, {0xFFFFFF, 0x96E1FF}, {0xBEFFE6, 0x78C8FF}, {0, 0}};

    /** fonts for the lyrics in the world (free fonts, licences in assets/bauloo_styles/font/lyrics) */
    public static final String[] FONTS = {"Pacifico", "Dancing", "Satisfy", "Lobster", "Marker", "Fredoka",
            "Baloo", "Comfortaa", "Kanit", "Righteous", "Bungee", "Poppins", "Minecraft"};
    private static final Identifier[] FONT_IDS = {font("pacifico"), font("dancing"), font("satisfy"),
            font("lobster"), font("marker"), font("fredoka"), font("baloo"), font("comfortaa"), font("kanit"),
            font("righteous"), font("bungee"), Identifier.of(BaulooStylesClient.MOD_ID, "hud"), Identifier.ofVanilla("default")};

    private static Identifier font(String name) {
        return Identifier.of(BaulooStylesClient.MOD_ID, "lyrics_" + name);
    }

    /** a font from FONTS (index) */
    public static Identifier fontId(int index) {
        return FONT_IDS[Math.max(0, Math.min(FONT_IDS.length - 1, index))];
    }

    /** the two colours of a look (Styles = the crosshair colours) */
    public static int[] colors(int look) {
        int i = Math.max(0, Math.min(COLORS.length - 1, look));
        if (i == COLORS.length - 1) {
            return new int[]{StylesUiConfig.crosshairColor & 0xFFFFFF,
                    StylesUiConfig.crosshairGradient ? StylesUiConfig.crosshairColor2 & 0xFFFFFF : 0xFFFFFF};
        }
        return COLORS[i];
    }

    private SkyLyrics() {
    }
}
