package de.bauloo.styles;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws a pixel crosshair (15 x 15 like vanilla, or 31 x 31 at half the pixel size) with its effects
 * (Draw your own > Crosshair): cooldown ring, red on players, hit marker, glow, rainbow, spin on crit,
 * breathe and opening while you move. Only looks: nothing here aims or attacks for you.
 * demo = the menu preview, where the effects play on their own.
 */
public final class CrosshairFx {

    public static final int RED = 0xFFE8364F;
    private static long hitAt;
    private static long spinAt;
    private static long fullAt;
    private static float spread;
    private static long lastFrame;
    private static int ringR = -1;
    private static final List<float[]> RING = new ArrayList<>();

    private CrosshairFx() {
    }

    public static void register() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player == MinecraftClient.getInstance().player) {
                long now = System.currentTimeMillis();
                hitAt = now;
                if (player.fallDistance > 0 && !player.isOnGround() && !player.isClimbing() && !player.isTouchingWater()
                        && !player.hasVehicle() && player.getAttackCooldownProgress(0.5F) > 0.9F) {
                    spinAt = now;
                }
            }
            return ActionResult.PASS;
        });
    }

    /** any effect on, so the crosshair goes through here even in vanilla colours */
    public static boolean anyOn() {
        return StylesUiConfig.xfxRing || StylesUiConfig.xfxRed || StylesUiConfig.xfxHit || StylesUiConfig.xfxGlow
                || StylesUiConfig.xfxRainbow || StylesUiConfig.xfxSpin || StylesUiConfig.xfxBreathe || StylesUiConfig.xfxSpread;
    }

    private static double guiScale() {
        return Math.max(1, MinecraftClient.getInstance().getWindow().getScaleFactor());
    }

    /** one pixel of an n x n crosshair in GUI units: 1 for 15, about half (whole real pixels) for 31 */
    public static float unitFor(int n) {
        if (n <= StylesCrosshair.SIZE) {
            return 1F;
        }
        double gs = guiScale();
        return gs < 2 ? 1F : (float) (Math.floor(gs / 2) / gs);
    }

    private static float snap(float v) {
        double gs = guiScale();
        return (float) (Math.round(v * gs) / gs);
    }

    private static int withAlpha(int argb, float a) {
        int al = Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, a)));
        return (al << 24) | (argb & 0xFFFFFF);
    }

    /** the player stands still (breathe only runs then) */
    private static boolean idle(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null) {
            return true;
        }
        Vec3d v = p.getVelocity();
        return Math.abs(v.x) + Math.abs(v.z) < 0.003 && p.isOnGround();
    }

    private static boolean onPlayer(MinecraftClient mc) {
        // not for invisible players: the crosshair must not give them away
        return mc.player != null && mc.crosshairTarget instanceof EntityHitResult e
                && e.getEntity() instanceof PlayerEntity p && !p.isInvisibleTo(mc.player);
    }

    /**
     * Draws the crosshair. argb: n * n pixels row by row, alpha >= 128 = drawn, in their colours.
     * (cx, cy) is the middle of the crosshair, unit the size of one pixel in GUI units.
     */
    public static void render(DrawContext ctx, int[] argb, int n, float cx, float cy, float unit, boolean outline, boolean demo) {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 0.016F : Math.min(0.1F, (now - lastFrame) / 1000F);
        lastFrame = now;

        float alpha = 1F;
        if (StylesUiConfig.xfxBreathe && (demo || idle(mc))) {
            alpha = 0.55F + 0.45F * (0.5F + 0.5F * (float) Math.sin(now / 2400.0 * Math.PI * 2));
        }
        boolean red = StylesUiConfig.xfxRed && !demo && onPlayer(mc);
        // opening while moving: up to 2 GUI pixels, smoothed
        float want = 0;
        if (StylesUiConfig.xfxSpread) {
            if (demo) {
                want = 0.5F + 0.5F * (float) Math.sin(now / 650.0);
            } else if (mc.player != null) {
                Vec3d v = mc.player.getVelocity();
                want = Math.min(1F, (float) Math.hypot(v.x, v.z) / 0.28F);
            }
        }
        spread += (want - spread) * Math.min(1F, dt * 10F);
        int sp = Math.round(spread * 2F / unit);
        float angle = 0;
        if (StylesUiConfig.xfxSpin) {
            float t = (demo ? now % 3000 : now - spinAt) / 380F;
            if (t >= 0 && t < 1) {
                float e = 1 - (1 - t) * (1 - t) * (1 - t);
                angle = e * (float) Math.PI * 2;
            }
        }

        int half = n / 2;
        int main = 0xFFFFFFFF;
        for (int p : argb) {
            if ((p >>> 24) >= 128) {
                main = 0xFF000000 | p;
                break;
            }
        }
        int[] col = new int[argb.length];
        for (int i = 0; i < argb.length && i < n * n; i++) {
            if ((argb[i] >>> 24) < 128) {
                continue;
            }
            int c = 0xFF000000 | argb[i];
            if (StylesUiConfig.xfxRainbow) {
                float h = (now / 2500F + (i % n) / (float) n * 0.5F + (i / n) / (float) n * 0.25F) % 1F;
                c = 0xFF000000 | StylesTheme.hsv(h, 0.72F, 1F);
            }
            if (red) {
                c = RED;
            }
            col[i] = withAlpha(c, alpha);
        }
        if (StylesUiConfig.xfxRainbow) {
            main = 0xFF000000 | StylesTheme.hsv((now / 2500F) % 1F, 0.72F, 1F);
        }
        if (red) {
            main = RED;
        }

        Matrix3x2fStack m = ctx.getMatrices();
        float size = n * unit;
        m.pushMatrix();
        m.translate(snap(cx - size / 2F), snap(cy - size / 2F));
        m.scale(unit, unit);
        if (angle != 0) {
            m.translate(n / 2F, n / 2F);
            m.rotate(angle);
            m.translate(-n / 2F, -n / 2F);
        }
        if (StylesUiConfig.xfxGlow) {
            int g = Math.max(1, Math.round(1F / unit));
            for (int pass = 2; pass >= 1; pass--) {
                int r = g * pass;
                int a = pass == 2 ? 0x12 : 0x26;
                for (int i = 0; i < n * n; i++) {
                    if (col[i] == 0) {
                        continue;
                    }
                    int x = i % n + Integer.signum(i % n - half) * sp;
                    int y = i / n + Integer.signum(i / n - half) * sp;
                    ctx.fill(x - r, y - r, x + 1 + r, y + 1 + r, withAlpha((a << 24) | (col[i] & 0xFFFFFF), alpha));
                }
            }
        }
        if (outline) {
            for (int i = 0; i < n * n; i++) {
                if (col[i] != 0) {
                    int x = i % n + Integer.signum(i % n - half) * sp;
                    int y = i / n + Integer.signum(i / n - half) * sp;
                    ctx.fill(x - 1, y - 1, x + 2, y + 2, withAlpha(0xC0000000, alpha));
                }
            }
        }
        for (int i = 0; i < n * n; i++) {
            if (col[i] != 0) {
                int x = i % n + Integer.signum(i % n - half) * sp;
                int y = i / n + Integer.signum(i / n - half) * sp;
                // neighbours in the same colour become one bar
                int len = 1;
                while ((i + 1) % n != 0 && col[i + 1] == col[i]
                        && (i + 1) % n + Integer.signum((i + 1) % n - half) * sp == x + len) {
                    i++;
                    len++;
                }
                ctx.fill(x, y, x + len, y + 1, col[i]);
            }
        }
        m.popMatrix();
        overlays(ctx, cx, cy, size / 2F, main, red, demo);
    }

    /** cooldown ring and hit marker around a crosshair of radius r (GUI units); also used for vanilla's crosshair */
    public static void overlays(DrawContext ctx, float cx, float cy, float r, int main, boolean red, boolean demo) {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.currentTimeMillis();
        float fu = unitFor(31);
        Matrix3x2fStack m = ctx.getMatrices();
        if (StylesUiConfig.xfxRing) {
            float prog;
            if (demo) {
                prog = Math.min(1F, (now % 1700) / 1300F);
            } else {
                prog = mc.player == null ? 1F : mc.player.getAttackCooldownProgress(0F);
            }
            if (prog < 1F) {
                fullAt = now;
            }
            float fade = prog < 1F ? 1F : 1F - (now - fullAt) / 220F;
            if (demo && prog >= 1F) {
                fade = 1F - ((now % 1700) - 1300) / 400F;
            }
            if (fade > 0) {
                int rr = Math.round((r + 2.5F) / fu);
                ring(rr);
                m.pushMatrix();
                m.translate(snap(cx), snap(cy));
                m.scale(fu, fu);
                int track = withAlpha(0x55FFFFFF, fade);
                int fill = withAlpha(main, fade);
                for (float[] p : RING) {
                    int x = (int) p[0];
                    int y = (int) p[1];
                    ctx.fill(x, y, x + 1, y + 1, p[2] <= prog ? fill : track);
                }
                m.popMatrix();
            }
        }
        if (StylesUiConfig.xfxHit) {
            float t = (demo ? (now + 1000) % 2000 : now - hitAt) / 260F;
            if (t >= 0 && t < 1) {
                int col = withAlpha(red ? RED : 0xFFFFFFFF, 1 - t);
                int r0 = Math.round(3F / fu);
                int r1 = Math.round(6.5F / fu);
                m.pushMatrix();
                m.translate(snap(cx), snap(cy));
                m.scale(fu, fu);
                for (int k = r0; k <= r1; k++) {
                    ctx.fill(k, k, k + 1, k + 1, col);
                    ctx.fill(-k - 1, k, -k, k + 1, col);
                    ctx.fill(k, -k - 1, k + 1, -k, col);
                    ctx.fill(-k - 1, -k - 1, -k, -k, col);
                }
                m.popMatrix();
            }
        }
    }

    /** the ring's pixels around the middle, each with how far round it sits (0 at the top, clockwise) */
    private static void ring(int r) {
        if (r == ringR) {
            return;
        }
        ringR = r;
        RING.clear();
        for (int y = -r - 1; y <= r; y++) {
            for (int x = -r - 1; x <= r; x++) {
                double fx = x + 0.5;
                double fy = y + 0.5;
                double d = Math.hypot(fx, fy);
                if (Math.abs(d - r) < 0.55) {
                    double a = Math.atan2(fx, -fy) / (Math.PI * 2);
                    RING.add(new float[]{x, y, (float) (a < 0 ? a + 1 : a)});
                }
            }
        }
    }
}
