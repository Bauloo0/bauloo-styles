package de.bauloo.styles;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/**
 * Draws the crosshair in the chosen colour, or as a left-to-right gradient between two colours.
 * The shape is vanilla's, one of the premade ones, or one you drew (15 x 15 pixels, or 31 x 31 at half the
 * pixel size). CrosshairFx draws it with its effects.
 */
public final class StylesCrosshair {

    public static final int SIZE = 15;
    public static final String[] MODES = {"Premade", "Draw", "Vanilla"};
    public static final String[] PREMADE = {"Dot", "Plus", "Gap", "Circle", "T", "X", "Brackets", "Chevron"};

    private StylesCrosshair() {
    }

    /** One premade shape as 15 x 15 pixels (row by row). */
    public static boolean[] premade(String name) {
        boolean[] g = new boolean[SIZE * SIZE];
        int c = 7;
        switch (name) {
            case "Dot" -> {
                for (int x = 6; x <= 8; x++) {
                    for (int y = 6; y <= 8; y++) {
                        set(g, x, y);
                    }
                }
            }
            case "Plus" -> {
                for (int i = 2; i <= 12; i++) {
                    set(g, i, c);
                    set(g, c, i);
                }
            }
            case "Circle" -> {
                for (int a = 0; a < 360; a += 4) {
                    set(g, Math.round(c + 5 * (float) Math.cos(Math.toRadians(a))), Math.round(c + 5 * (float) Math.sin(Math.toRadians(a))));
                }
                set(g, c, c);
            }
            case "T" -> {
                for (int i = 1; i <= 13; i++) {
                    if (i < 5 || i > 9) {
                        set(g, i, c);
                    }
                }
                for (int i = 10; i <= 13; i++) {
                    set(g, c, i);
                }
                set(g, c, c);
            }
            case "X" -> {
                for (int i = 2; i <= 12; i++) {
                    if (i < 6 || i > 8) {
                        set(g, i, i);
                        set(g, SIZE - 1 - i, i);
                    }
                }
            }
            case "Brackets" -> {
                for (int i = 4; i <= 10; i++) {
                    set(g, 3, i);
                    set(g, 11, i);
                }
                set(g, 4, 4);
                set(g, 4, 10);
                set(g, 10, 4);
                set(g, 10, 10);
                set(g, c, c);
            }
            case "Chevron" -> {
                for (int i = 0; i < 5; i++) {
                    set(g, c - i, c + i);
                    set(g, c + i, c + i);
                }
            }
            default -> { // Gap
                for (int i = 1; i <= 13; i++) {
                    if (i < 5 || i > 9) {
                        set(g, i, c);
                        set(g, c, i);
                    }
                }
                set(g, c, c);
            }
        }
        return g;
    }

    private static void set(boolean[] g, int x, int y) {
        if (x >= 0 && x < SIZE && y >= 0 && y < SIZE) {
            g[y * SIZE + x] = true;
        }
    }

    /** pixels per side of the crosshair in use: the drawn one can be 31, premade ones are 15 */
    public static int res() {
        return StylesUiConfig.crosshairMode == 1 ? StylesUiConfig.crosshairRes : SIZE;
    }

    /** pixels per side of a shape (15 or 31) */
    public static int sizeOf(boolean[] g) {
        return g.length == 31 * 31 ? 31 : SIZE;
    }

    /** The drawn crosshair from the settings ("0"/"1" per pixel), or an empty one. */
    public static boolean[] drawn() {
        int n = StylesUiConfig.crosshairRes;
        boolean[] g = new boolean[n * n];
        String s = StylesUiConfig.crosshairPixels;
        for (int i = 0; i < g.length && i < s.length(); i++) {
            g[i] = s.charAt(i) == '1';
        }
        return g;
    }

    public static void saveDrawn(boolean[] g) {
        StylesUiConfig.crosshairRes = sizeOf(g);
        StringBuilder b = new StringBuilder(g.length);
        for (boolean on : g) {
            b.append(on ? '1' : '0');
        }
        StylesUiConfig.crosshairPixels = b.toString();
    }

    /** The colour a drawn pixel got in Draw your own, or fallback when it has none. */
    public static int pixelColor(int i, int fallback) {
        String c = StylesUiConfig.crosshairPixelColors;
        if (c.length() < (i + 1) * 6) {
            return fallback;
        }
        String hex = c.substring(i * 6, i * 6 + 6);
        if (hex.indexOf('-') >= 0) {
            return fallback;
        }
        try {
            return 0xFF000000 | Integer.parseInt(hex, 16);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /**
     * Saves a drawing from Draw your own (stride wide, the top left n x n is the crosshair) with its colours,
     * and makes it the crosshair in use.
     */
    public static void saveColored(int[] argb, int stride, int n) {
        boolean[] g = new boolean[n * n];
        StringBuilder colors = new StringBuilder(n * n * 6);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int p = argb[y * stride + x];
                boolean on = (p >>> 24) >= 128;
                g[y * n + x] = on;
                colors.append(on ? String.format("%06X", p & 0xFFFFFF) : "------");
            }
        }
        saveDrawn(g);
        StylesUiConfig.crosshairPixelColors = colors.toString();
        StylesUiConfig.crosshairMode = 1;
        StylesUiConfig.crosshairCustom = true;
    }

    /**
     * The crosshair you have now as stride-wide pixels with colours in an n x n grid, to start a drawing from
     * (vanilla: a plus). A 15 crosshair on a 31 grid gets every pixel doubled, a 31 one on 15 is shrunk.
     */
    public static int[] current(int stride, int n) {
        boolean[] g = shape();
        if (g == null) {
            g = premade("Plus");
        }
        int base = 0xFF000000 | (StylesUiConfig.crosshairCustom ? StylesUiConfig.crosshairColor : 0xFFFFFF);
        boolean colored = StylesUiConfig.crosshairMode == 1;
        int r = sizeOf(g);
        int[] src = new int[r * r];
        for (int i = 0; i < g.length; i++) {
            if (g[i]) {
                src[i] = colored ? pixelColor(i, base) : base;
            }
        }
        return resample(src, r, r, n, stride);
    }

    /** pixels (row stride sw, size r) to a size n grid with row stride dw; on = alpha >= 128 */
    public static int[] resample(int[] src, int sw, int r, int n, int dw) {
        int[] out = new int[dw * dw];
        if (r == n) {
            for (int y = 0; y < n; y++) {
                System.arraycopy(src, y * sw, out, y * dw, n);
            }
        } else if (n > r) {
            // 15 -> 31: each pixel becomes 2 x 2 (the last row and column stay empty)
            for (int y = 0; y < r; y++) {
                for (int x = 0; x < r; x++) {
                    int p = src[y * sw + x];
                    if ((p >>> 24) >= 128) {
                        for (int k = 0; k < 4; k++) {
                            int ox = 2 * x + (k & 1);
                            int oy = 2 * y + (k >> 1);
                            if (ox < n && oy < n) {
                                out[oy * dw + ox] = p;
                            }
                        }
                    }
                }
            }
        } else {
            // 31 -> 15: a pixel is on when any of its 2 x 2 is
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    for (int k = 0; k < 4; k++) {
                        int p = src[(2 * y + (k >> 1)) * sw + 2 * x + (k & 1)];
                        if ((p >>> 24) >= 128) {
                            out[y * dw + x] = p;
                            break;
                        }
                    }
                }
            }
        }
        return out;
    }

    /** a shape as n x n colours: the crosshair colour (or gradient), drawn pixels with their own colour */
    public static int[] pixels(boolean[] g, boolean colored) {
        int n = sizeOf(g);
        int from = 0xFF000000 | StylesUiConfig.crosshairColor;
        int to = 0xFF000000 | StylesUiConfig.crosshairColor2;
        int[] out = new int[n * n];
        for (int i = 0; i < g.length; i++) {
            if (g[i]) {
                int color = StylesUiConfig.crosshairGradient ? mix(from, to, shaped((i % n) / (float) (n - 1))) : from;
                out[i] = colored ? pixelColor(i, color) : color;
            }
        }
        return out;
    }

    /** The shape in use now, or null for vanilla's. */
    public static boolean[] shape() {
        return switch (StylesUiConfig.crosshairMode) {
            case 0 -> premade(StylesUiConfig.crosshairPremade);
            // a shared preset can say "drawn" without its pixels: vanilla then, not an invisible crosshair
            case 1 -> StylesUiConfig.crosshairPixels.isEmpty() ? null : drawn();
            default -> null;
        };
    }

    /**
     * A shape as pixels of size px with its top left at x, y: the outline first (dark, one pixel around),
     * then the pixels in the crosshair colour or the gradient.
     */
    public static void drawShape(DrawContext ctx, boolean[] g, int x, int y, int px, boolean outline) {
        drawShape(ctx, g, x, y, px, outline, false);
    }

    /** colored: the drawn crosshair with the colours it got in Draw your own */
    public static void drawShape(DrawContext ctx, boolean[] g, int x, int y, int px, boolean outline, boolean colored) {
        int sz = sizeOf(g);
        int from = 0xFF000000 | StylesUiConfig.crosshairColor;
        int to = 0xFF000000 | StylesUiConfig.crosshairColor2;
        if (outline) {
            for (int i = 0; i < g.length; i++) {
                if (g[i]) {
                    int gx = x + (i % sz) * px;
                    int gy = y + (i / sz) * px;
                    ctx.fill(gx - 1, gy - 1, gx + px + 1, gy + px + 1, 0xC0000000);
                }
            }
        }
        for (int i = 0; i < g.length; i++) {
            if (g[i]) {
                int col = i % sz;
                int color = StylesUiConfig.crosshairGradient ? mix(from, to, shaped(col / (float) (sz - 1))) : from;
                if (colored) {
                    color = pixelColor(i, color);
                }
                int gx = x + col * px;
                int gy = y + (i / sz) * px;
                ctx.fill(gx, gy, gx + px, gy + px, color);
            }
        }
    }

    public static void draw(DrawContext ctx, Identifier texture, int x, int y, int w, int h) {
        boolean[] shape = shape();
        if (shape != null) {
            // centred where vanilla's 15 x 15 crosshair sits
            int n = sizeOf(shape);
            CrosshairFx.render(ctx, pixels(shape, StylesUiConfig.crosshairMode == 1), n, x + w / 2F, y + h / 2F,
                    CrosshairFx.unitFor(n), StylesUiConfig.crosshairOutline, false);
            return;
        }
        drawVanilla(ctx, texture, x, y, w, h);
        CrosshairFx.overlays(ctx, x + w / 2F, y + h / 2F, w / 2F, 0xFF000000 | StylesUiConfig.crosshairColor, false, false);
    }

    private static void drawVanilla(DrawContext ctx, Identifier texture, int x, int y, int w, int h) {
        int from = 0xFF000000 | StylesUiConfig.crosshairColor;
        if (!StylesUiConfig.crosshairGradient) {
            ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, texture, x, y, w, h, from);
            return;
        }
        int to = 0xFF000000 | StylesUiConfig.crosshairColor2;
        // one column at a time, each with its own mixed colour
        for (int i = 0; i < w; i++) {
            float t = w <= 1 ? 0 : i / (float) (w - 1);
            ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, texture, w, h, i, 0, x + i, y, 1, h, mix(from, to, shaped(t)));
        }
    }

    /** Gradient strength: pushes the fade towards the middle so each colour shows more. */
    public static float shaped(float t) {
        float strength = StylesUiConfig.gradientStrength / 100.0F;
        return Math.max(0, Math.min(1, 0.5F + (t - 0.5F) * strength));
    }

    public static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
