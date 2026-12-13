package de.bauloo.styles;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * The Christmas theme's decorations in the Style Archive: snow on the panel, icicles, a light chain under the
 * header, snowy hills with trees at the bottom and falling snow. Everything moving is a pure
 * function of the clock (no state, nothing allocated per frame).
 */
public final class ChristmasFx {

    private static final Identifier GIFT = tex("christmas_gift");
    private static final Identifier FLAKE = tex("christmas_flake");
    private static final Identifier DOT = tex("christmas_dot");
    private static final Identifier ICICLE = tex("christmas_icicle");
    private static final Identifier HILLS = tex("christmas_hills");
    private static final Identifier GLOW = tex("christmas_glow");

    private static final int FLAKES = 46;
    private static final int[] BULBS = {0xE8364F, 0xF2C14E, 0x3CAA64, 0x5AAAFF, 0xFF78C8};
    private static final int SNOW = 0xF5FAFF;

    private ChristmasFx() {
    }

    private static Identifier tex(String name) {
        return Identifier.of(BaulooStylesClient.MOD_ID, "textures/gui/" + name + ".png");
    }

    private static float time() {
        return (System.nanoTime() / 1_000_000L % 3_600_000L) / 1000.0F;
    }

    private static float rand(int i, int k) {
        double v = Math.sin(i * 12.9898 + k * 78.233) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    private static int argb(float alpha, int rgb) {
        return Math.max(0, Math.min(255, Math.round(alpha * 255))) << 24 | (rgb & 0xFFFFFF);
    }

    // ------------------------------------------------------------------ header

    /** Warm glow behind the logo, clipped to the header. */
    public static void glow(DrawContext ctx, int x, int y, int w, int headerH) {
        ctx.enableScissor(x + 1, y + 1, x + w - 1, y + headerH);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, GLOW, x - 26, y - 34, 0, 0, 96, 96, 256, 256, 256, 256, 0x55F2C14E);
        ctx.disableScissor();
    }

    public static void gift(DrawContext ctx, int x, int y, int size) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, GIFT, x, y, 0, 0, size, size, 128, 128, 128, 128);
    }

    /** The light chain along the bottom of the header: the wire sags between hooks, the bulbs twinkle. */
    public static void lights(DrawContext ctx, int left, int right, int y) {
        float t = time();
        int span = 46;
        int hooks = Math.max(1, (right - left) / span);
        float step = (right - left) / (float) hooks;
        // the wire, one pixel column at a time
        for (int x = left; x < right; x++) {
            float p = ((x - left) % step) / step;
            int sag = Math.round((float) Math.sin(p * Math.PI) * 3);
            ctx.fill(x, y + sag, x + 1, y + sag + 1, 0xE0557A66);
        }
        int n = 0;
        for (int h = 0; h < hooks; h++) {
            for (int k = 1; k <= 2; k++) {
                float p = k / 3.0F;
                float bx = left + h * step + p * step;
                float by = y + (float) Math.sin(p * Math.PI) * 3 + 1;
                int color = BULBS[n % BULBS.length];
                // each bulb has its own slow twinkle
                float on = 0.65F + 0.35F * (float) Math.sin(t * (1.3F + rand(n, 1)) + n * 2.3F);
                ctx.drawTexture(RenderPipelines.GUI_TEXTURED, GLOW, Math.round(bx) - 8, Math.round(by) - 5, 0, 0, 16, 16,
                        256, 256, 256, 256, argb(0.55F * on, color));
                ctx.fill(Math.round(bx) - 1, Math.round(by) - 1, Math.round(bx) + 1, Math.round(by) + 1, 0xFF3C463C);
                ctx.drawTexture(RenderPipelines.GUI_TEXTURED, DOT, Math.round(bx) - 2, Math.round(by), 0, 0, 5, 6,
                        32, 32, 32, 32, argb(0.55F + 0.45F * on, color));
                n++;
            }
        }
    }

    // ------------------------------------------------------------- behind content

    /** Cold light from above, snowy hills with trees along the bottom of the list, a warm glow from below. */
    public static void behind(DrawContext ctx, int fx, int fy, int fw, int headerH, int mainX, int mainW, int footerY) {
        ctx.fillGradient(fx + 1, fy + headerH, fx + fw - 1, fy + headerH + 80, 0x1A7FD0FF, 0x007FD0FF);
        ctx.fillGradient(fx + 1, footerY - 120, fx + fw - 1, footerY, 0x00FFB45A, 0x1CFFB45A);
        int gh = Math.max(18, Math.min(34, mainW / 26));
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, HILLS, mainX, footerY - gh, 0, 0, mainW, gh, 1024, 96, 1024, 96, 0xD0FFFFFF);
    }

    // ---------------------------------------------------------------- in front

    /** Golden rim, snow lying on the top edge with icicles, and snow falling over the whole menu. */
    public static void front(DrawContext ctx, int fx, int fy, int fw, int fh, int headerH, int footerY) {
        float t = time();
        int rim = 0x4DF2C14E;
        ctx.fill(fx + 5, fy + fh - 1, fx + fw - 5, fy + fh, rim);
        ctx.fill(fx, fy + 5, fx + 1, fy + fh - 5, rim);
        ctx.fill(fx + fw - 1, fy + 5, fx + fw, fy + fh - 5, rim);

        // snow on the top edge: a band and round lumps on it
        ctx.fill(fx + 4, fy - 1, fx + fw - 4, fy + 2, argb(1, SNOW));
        int lumps = Math.max(8, fw / 14);
        for (int i = 0; i < lumps; i++) {
            float cx = fx + 6 + (fw - 12) * (i + 0.5F) / lumps + (rand(i, 1) - 0.5F) * 6;
            int r = 4 + Math.round(rand(i, 2) * 4);
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, DOT, Math.round(cx - r), fy - r + 2, 0, 0, r * 2, Math.round(r * 1.2F),
                    32, 32, 32, 32, argb(1, SNOW));
        }
        // icicles hanging from it
        int icicles = Math.max(6, fw / 32);
        for (int i = 0; i < icicles; i++) {
            float cx = fx + 16 + (fw - 32) * (i + rand(i, 3) * 0.6F) / icicles;
            int len = 5 + Math.round(rand(i, 4) * 9);
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, ICICLE, Math.round(cx) - 1, fy + 2, 0, 0, 3, len, 16, 64, 16, 64);
        }

        // falling snow: slow, with a sway, smaller flakes fall slower (depth)
        int areaTop = fy + 2;
        int areaH = fy + fh - areaTop;
        Matrix3x2fStack m = ctx.getMatrices();
        for (int i = 0; i < FLAKES; i++) {
            float depth = rand(i, 5);
            float speed = 8 + depth * 16;
            float span = areaH + 10;
            float y = areaTop - 5 + (t * speed + rand(i, 6) * span) % span;
            float x = fx + 6 + rand(i, 7) * (fw - 12) + (float) Math.sin(t * (0.5F + rand(i, 8) * 0.6F) + i) * (6 + depth * 6);
            float s = 1.5F + depth * 2.5F;
            float fade = Math.min(1, Math.min((y - areaTop) / 12, (fy + fh - y) / 12));
            if (fade <= 0) {
                continue;
            }
            m.pushMatrix();
            m.translate(x, y);
            m.scale(s / 8, s / 8);
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, FLAKE, -8, -8, 0, 0, 16, 16, 32, 32, 32, 32,
                    argb((0.45F + 0.45F * depth) * fade, SNOW));
            m.popMatrix();
        }
    }
}
