package de.bauloo.styles;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static de.bauloo.styles.SkyEffects.argb;
import static de.bauloo.styles.SkyEffects.billboard;
import static de.bauloo.styles.SkyEffects.dir;
import static de.bauloo.styles.SkyEffects.glowDisc;
import static de.bauloo.styles.SkyEffects.ribbon;
import static de.bauloo.styles.SkyEffects.sparkle;

/**
 * The second set of sky effects: fireworks, Santa's sleigh, snow glitter, a ringed planet, a nebula,
 * sky lanterns and a moon halo. SkyEffects calls in twice a frame: first {@link #solid} for the things
 * that cover the sky (planet, lantern paper, the sleigh), then {@link #glow} for everything that shines.
 * Like the others: only at night, only on your screen.
 */
public final class SkyExtras {

    private static final Random RANDOM = new Random();

    private SkyExtras() {
    }

    // ------------------------------------------------------------------ shared

    private static float hash(int a, int b) {
        int h = a * 73856093 ^ b * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return (h & 0xFFFFFF) / 16777216F;
    }

    private static float smooth(float e0, float e1, float x) {
        float t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    private static int mix(int c0, int c1, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = Math.round(((c0 >> 16) & 255) * (1 - t) + ((c1 >> 16) & 255) * t);
        int g = Math.round(((c0 >> 8) & 255) * (1 - t) + ((c1 >> 8) & 255) * t);
        int b = Math.round((c0 & 255) * (1 - t) + (c1 & 255) * t);
        return (r << 16) | (g << 8) | b;
    }

    private static int shade(int c, float k) {
        int r = Math.min(255, Math.round(((c >> 16) & 255) * k));
        int g = Math.min(255, Math.round(((c >> 8) & 255) * k));
        int b = Math.min(255, Math.round((c & 255) * k));
        return (r << 16) | (g << 8) | b;
    }

    /** where the vanilla moon is (world directions), from the sky angle in degrees */
    private static Vector3f moonDir(float angle) {
        Quaternionf q = new Quaternionf().rotateY((float) Math.toRadians(-90)).rotateX((float) Math.toRadians(angle));
        return q.transform(new Vector3f(0, -1, 0));
    }

    private static float azOf(Vector3f d) {
        return (float) Math.toDegrees(Math.atan2(d.x, -d.z));
    }

    private static float elOf(Vector3f d) {
        return (float) Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, d.y))));
    }

    /** the way the camera looks, as a sky azimuth (0 = north) */
    private static float lookAz(MinecraftClient mc) {
        return mc.gameRenderer.getCamera().getYaw() + 180;
    }

    /** one flat quad for the solid layer (lit full bright); the layer draws both sides */
    private static void solidQuad(MatrixStack.Entry e, VertexConsumer vc, Vector3f p1, int c1, Vector3f p2, int c2,
                                  Vector3f p3, int c3, Vector3f p4, int c4) {
        Vector3f[] p = {p1, p2, p3, p4};
        int[] c = {c1, c2, c3, c4};
        for (int k = 0; k < 4; k++) {
            vc.vertex(e, p[k].x, p[k].y, p[k].z).color(c[k]).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV)
                    .light(0xF000F0).normal(e, 0, 1, 0);
        }
    }

    /** a square "pixel" at centre c, on the plane spanned by right/up, half size h */
    private static void pixel(MatrixStack.Entry e, VertexConsumer vc, Vector3f c, Vector3f right, Vector3f up, float h, int argb) {
        Vector3f rx = new Vector3f(right).mul(h);
        Vector3f uy = new Vector3f(up).mul(h);
        solidQuad(e, vc, new Vector3f(c).sub(rx).sub(uy), argb, new Vector3f(c).add(rx).sub(uy), argb,
                new Vector3f(c).add(rx).add(uy), argb, new Vector3f(c).sub(rx).add(uy), argb);
    }

    /** screen right and up for something at p, keeping it upright */
    private static Vector3f[] upright(Vector3f p) {
        Vector3f view = new Vector3f(p).normalize();
        Vector3f right = new Vector3f(view).cross(0, 1, 0);
        if (right.lengthSquared() < 1.0E-6F) {
            right.set(1, 0, 0);
        }
        right.normalize();
        Vector3f up = new Vector3f(right).cross(view).normalize();
        return new Vector3f[]{right, up};
    }

    // ------------------------------------------------------------------ hooks from SkyEffects

    public static boolean anySolid() {
        return StylesUiConfig.skyPlanet || StylesUiConfig.skyLanterns || (StylesUiConfig.skySleigh && sleighStart != 0);
    }

    /** the PREVIEW button: a salvo, the sleigh and a group of lanterns, all in front of you */
    public static void preview() {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.currentTimeMillis();
        float look = lookAz(mc);
        if (StylesUiConfig.skyFireworks) {
            for (int i = 0; i < 4; i++) {
                launch(look + (i - 1.5F) * 22 + (RANDOM.nextFloat() - 0.5F) * 10, now + i * 450L, RANDOM.nextInt(TYPES));
            }
            nextRocket = now + 2400;
        }
        if (StylesUiConfig.skySleigh) {
            startSleigh(now, look, Float.NaN);
        }
        if (StylesUiConfig.skyLanterns) {
            lanternGroup(now, look, true);
        }
    }

    static void tick(MinecraftClient mc, long now, float angle) {
        BURSTS.removeIf(b -> now > b.launch + RISE_MS + (long) (b.life * 1000) + 300);
        if (!StylesUiConfig.skyFireworks) {
            BURSTS.clear();
        } else if (now > nextRocket) {
            fireworksSchedule(mc, now);
        }
        if (!StylesUiConfig.skySleigh) {
            sleighStart = 0;
        } else if (sleighStart != 0 && now - sleighStart > SLEIGH_MS + 4000) {
            sleighStart = 0;
        }
        if (StylesUiConfig.skySleigh && sleighStart == 0 && now > nextSleigh) {
            if (nextSleigh != 0 && mc.world != null) {
                startSleigh(now, lookAz(mc), angle);
            }
            nextSleigh = now + 70_000 + RANDOM.nextInt(80_000);
        }
        if (!StylesUiConfig.skyLanterns) {
            LANTERNS.clear();
            lanternsSeeded = false;
        } else {
            LANTERNS.removeIf(l -> now - l.born > 150_000);
            if (!lanternsSeeded) {
                seedLanterns(now);
                lanternsSeeded = true;
                nextGroup = now + 20_000;
            }
            if (now > nextGroup && LANTERNS.size() < 70) {
                lanternGroup(now, RANDOM.nextFloat() * 360, false);
                nextGroup = now + 28_000 + RANDOM.nextInt(18_000);
            }
        }
    }

    static void solid(VertexConsumer vc, MatrixStack matrices, float r, float angle, float night, float time) {
        MatrixStack.Entry e = matrices.peek();
        if (StylesUiConfig.skyLanterns) {
            lanternBodies(vc, e, r, night);
        }
        if (StylesUiConfig.skySleigh) {
            sleighBody(vc, e, r, night, time);
        }
        if (StylesUiConfig.skyPlanet && SkyEffects.inView(PLANET, 30)) {
            matrices.push();
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-90));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(angle));
            if (SkyEffects.stale(PLANET_BODY, 70, r, night)) {
                planetBody(PLANET_BODY, r, night, time);
                PLANET_BODY.changed();
            }
            // the same shading the game gives things that face up, so the planet is as bright as ever
            Vector3f up = matrices.peek().getPositionMatrix().transformDirection(new Vector3f(0, 1, 0));
            float sun = Math.max(0, (0.2F * up.x + up.y - 0.7F * up.z) / 1.237F) + Math.max(0, (-0.2F * up.x + up.y + 0.7F * up.z) / 1.237F);
            if (!PLANET_BODY.drawKept(matrices.peek().getPositionMatrix(), false, Math.min(1, 0.44F + 0.6F * sun))) {
                PLANET_BODY.drawSolid(vc, matrices.peek());
            }
            matrices.pop();
        }
    }

    private static final SkyEffects.Mesh NEBULA = new SkyEffects.Mesh(), PLANET_GLOW = new SkyEffects.Mesh(),
            PLANET_BODY = new SkyEffects.Mesh(), HALO = new SkyEffects.Mesh(), MOVING = new SkyEffects.Mesh(),
            SNOW = new SkyEffects.Mesh();
    private static final Vector3f LOOK_ALL = new Vector3f(0, 1, 0);
    private static Vec3d snowAt = Vec3d.ZERO;

    static void glow(VertexConsumer vc, Matrix4f m, Matrix4f stars, float r, float angle, float night, float time, float tick) {
        if (StylesUiConfig.skyNebula) {
            SkyEffects.show(NEBULA, 60, vc, stars, true, r, night, b -> nebula(b, null, r, night, time));
        }
        if (StylesUiConfig.skyPlanet) {
            SkyEffects.show(PLANET_GLOW, 55, vc, stars, true, r, night, b -> planetGlow(b, null, r, night, time));
        }
        if (StylesUiConfig.skyHalo) {
            SkyEffects.show(HALO, 37, vc, m, false, r, night, b -> halo(b, null, r, angle, night, time));
        }
        if (StylesUiConfig.skyLanterns || StylesUiConfig.skySleigh || StylesUiConfig.skyFireworks) {
            // these move with you or fly fast: worked out on every frame
            SkyEffects.show(MOVING, 0, vc, m, false, r, night, b -> {
                if (StylesUiConfig.skyLanterns) {
                    lanternGlow(b, null, r, night);
                }
                if (StylesUiConfig.skySleigh) {
                    sleighGlow(b, null, r, night, time);
                }
                if (StylesUiConfig.skyFireworks) {
                    fireworks(b, null, r, night);
                }
            });
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (StylesUiConfig.skySnow && mc.player != null) {
            // the flakes hang in the world: moving the kept ones against the camera is enough between two updates
            Vec3d cam = mc.player.getCameraPosVec(tick);
            if (SkyEffects.stale(SNOW, 16, r, night)) {
                snow(SNOW, null, night, time, tick);
                SNOW.changed();
                snowAt = cam;
            }
            Matrix4f moved = new Matrix4f(m).translate((float) (snowAt.x - cam.x), (float) (snowAt.y - cam.y), (float) (snowAt.z - cam.z));
            if (!SNOW.drawKept(moved, true, 1)) {
                SNOW.draw(vc, moved, LOOK_ALL, -2);
            }
        }
    }

    // ================================================================== FIREWORKS

    private static final long RISE_MS = 1150;
    private static final int TYPES = 6;
    private static final int PEONY = 0, RING = 1, WILLOW = 2, HEART = 3, GLITTER = 4, PALM = 5;
    private static final int[][] PALETTES = {
            {0xFF3A5A, 0xFFC4D0}, {0x3AB8FF, 0xE4F6FF}, {0xFFC83A, 0xFFF4C8}, {0x6AFF5A, 0xE0FFD4},
            {0xC85AFF, 0xF4D8FF}, {0xFF7A2A, 0xFFE4A8}, {0xFFFFFF, 0x9AD8FF}, {0xFF4AD0, 0xFFE0F6}};

    private static final class Burst {
        long launch;
        Vector3f from, to;
        int type, c1, c2;
        float size, life, gravity;
        float[] v;
        int seed;
    }

    private static final List<Burst> BURSTS = new ArrayList<>();
    private static long nextRocket;

    /** around New Year's Eve the sky gets busy, and right at midnight it goes all out */
    private static int partyLevel() {
        LocalDateTime t = LocalDateTime.now();
        int mins = t.getHour() * 60 + t.getMinute();
        boolean eve = t.getMonthValue() == 12 && t.getDayOfMonth() == 31;
        boolean day1 = t.getMonthValue() == 1 && t.getDayOfMonth() == 1;
        if ((eve && mins >= 23 * 60 + 58) || (day1 && mins < 10)) {
            return 2;
        }
        return (eve && mins >= 20 * 60) || (day1 && mins < 3 * 60) ? 1 : 0;
    }

    private static void fireworksSchedule(MinecraftClient mc, long now) {
        int party = partyLevel();
        float base = RANDOM.nextFloat() * 360;
        int rockets = RANDOM.nextFloat() < (party > 0 ? 0.5F : 0.28F) ? 2 + RANDOM.nextInt(party > 0 ? 3 : 2) : 1;
        int type = RANDOM.nextInt(TYPES);
        for (int i = 0; i < rockets; i++) {
            // a salvo: same kind, spread a little, one after another
            launch(base + (RANDOM.nextFloat() - 0.5F) * 40, now + i * (250L + RANDOM.nextInt(250)), RANDOM.nextFloat() < 0.7F ? type : RANDOM.nextInt(TYPES));
        }
        nextRocket = now + switch (party) {
            case 2 -> 220 + RANDOM.nextInt(300);
            case 1 -> 700 + RANDOM.nextInt(1200);
            default -> 2600 + RANDOM.nextInt(4200);
        };
    }

    private static void launch(float az, long when, int type) {
        if (BURSTS.size() > 14) {
            return;
        }
        Burst b = new Burst();
        b.launch = when;
        b.type = type;
        b.seed = RANDOM.nextInt(1 << 20);
        float el = 24 + RANDOM.nextFloat() * 26;
        b.to = dir(az, el);
        b.from = dir(az + (RANDOM.nextFloat() - 0.5F) * 6, -1);
        int[] pal = PALETTES[RANDOM.nextInt(PALETTES.length)];
        b.c1 = pal[0];
        b.c2 = pal[1];
        b.size = 0.11F + RANDOM.nextFloat() * 0.07F;
        int n;
        switch (type) {
            case RING -> {
                n = 54;
                b.life = 1.8F;
                b.gravity = 0.08F;
            }
            case WILLOW -> {
                n = 64;
                b.life = 3.4F;
                b.gravity = 0.24F;
                b.c1 = 0xFFB040;
                b.c2 = 0xFFF0C4;
            }
            case HEART -> {
                n = 46;
                b.life = 2.3F;
                b.gravity = 0.04F;
                b.c1 = RANDOM.nextBoolean() ? 0xFF4A8A : 0xFF3A5A;
                b.c2 = 0xFFD8E8;
            }
            case GLITTER -> {
                n = 84;
                b.life = 2.6F;
                b.gravity = 0.12F;
            }
            case PALM -> {
                n = 9;
                b.life = 2.8F;
                b.gravity = 0.2F;
                b.size *= 1.25F;
            }
            default -> {
                n = 74;
                b.life = 2.0F;
                b.gravity = 0.1F;
            }
        }
        b.v = new float[n * 3];
        Vector3f view = new Vector3f(b.to);
        Vector3f[] ru = upright(view);
        Vector3f tilt = new Vector3f(view).add((RANDOM.nextFloat() - 0.5F) * 0.9F, (RANDOM.nextFloat() - 0.5F) * 0.9F, (RANDOM.nextFloat() - 0.5F) * 0.9F).normalize();
        Vector3f[] ringBasis = upright(tilt);
        for (int i = 0; i < n; i++) {
            Vector3f v;
            switch (type) {
                case RING -> {
                    double a = Math.PI * 2 * i / n;
                    v = new Vector3f(ringBasis[0]).mul((float) Math.cos(a)).add(new Vector3f(ringBasis[1]).mul((float) Math.sin(a)));
                }
                case HEART -> {
                    double t = Math.PI * 2 * i / n;
                    float x = (float) (16 * Math.pow(Math.sin(t), 3)) / 17F;
                    float y = (float) (13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)) / 17F;
                    v = new Vector3f(ru[0]).mul(x).add(new Vector3f(ru[1]).mul(y + 0.15F));
                }
                case PALM -> {
                    // a few thick golden arms that droop like palm leaves
                    double a = Math.PI * 2 * i / n + RANDOM.nextFloat() * 0.3;
                    v = new Vector3f(ru[0]).mul((float) Math.cos(a)).add(new Vector3f(ru[1]).mul((float) Math.sin(a) * 0.8F + 0.25F))
                            .add(new Vector3f(view).mul(-0.3F + RANDOM.nextFloat() * 0.6F)).normalize();
                }
                default -> {
                    v = new Vector3f((float) RANDOM.nextGaussian(), (float) RANDOM.nextGaussian(), (float) RANDOM.nextGaussian()).normalize();
                    v.mul(type == WILLOW ? 0.65F + RANDOM.nextFloat() * 0.3F : 0.86F + RANDOM.nextFloat() * 0.14F);
                }
            }
            b.v[i * 3] = v.x;
            b.v[i * 3 + 1] = v.y;
            b.v[i * 3 + 2] = v.z;
        }
        if (type == PALM) {
            b.c1 = 0xFFB848;
            b.c2 = 0xFFF2D0;
        }
        BURSTS.add(b);
    }

    /** where spark i is t seconds after the burst */
    private static Vector3f spark(Burst b, int i, float t, Vector3f centre, float s) {
        float drag = b.type == WILLOW || b.type == PALM ? 2.2F : 3.4F;
        float d = 1 - (float) Math.exp(-drag * t);
        return new Vector3f(b.v[i * 3], b.v[i * 3 + 1], b.v[i * 3 + 2]).mul(s * d).add(centre).sub(0, s * b.gravity * t * t, 0);
    }

    private static void fireworks(SkyEffects.Mesh vb, Matrix4f m, float r, float night) {
        long now = System.currentTimeMillis();
        float R = r * 0.86F;
        for (Burst b : BURSTS) {
            float since = (now - b.launch) / 1000F;
            if (since < 0) {
                continue;
            }
            Vector3f centre = new Vector3f(b.to).mul(R);
            if (since < RISE_MS / 1000F) {
                rocket(vb, m, b, since / (RISE_MS / 1000F), R, r, night);
                continue;
            }
            float t = since - RISE_MS / 1000F;
            if (t > b.life) {
                continue;
            }
            float s = b.size * r;
            float life = 1 - t / b.life;
            float a = night * (float) Math.pow(life, 1.3);
            // the flash and the light it throws on the sky around it
            if (t < 0.35F) {
                float f = 1 - t / 0.35F;
                glowDisc(vb, m, new Vector3f(centre).mul(1.004F), s * (0.35F + 0.5F * f), argb(night * 0.75F * f, 0xFFFFFF), argb(0, b.c2));
            }
            glowDisc(vb, m, new Vector3f(centre).mul(1.01F), s * 2.4F, argb(a * 0.11F, b.c1), argb(0, b.c1));
            int n = b.v.length / 3;
            boolean longTrail = b.type == WILLOW || b.type == PALM;
            int segs = longTrail ? 9 : 5;
            float step = longTrail ? 0.12F : 0.045F;
            for (int i = 0; i < n; i++) {
                float flick = 1;
                if (b.type == GLITTER && t > 0.55F) {
                    // crackling: each spark strobes on and off
                    flick = hash(b.seed + i, (int) (t * 22)) > 0.45F ? 1.25F : 0.08F;
                }
                if (b.type == PEONY && t > b.life * 0.7F) {
                    flick = hash(b.seed + i, (int) (t * 14)) > 0.3F ? 1 : 0.2F;
                }
                // the second colour: the inner part of the burst (or its tips) change colour as they burn
                int head = b.type == WILLOW || b.type == PALM ? b.c2 : (i % 3 == 0 ? b.c2 : mix(b.c2, b.c1, Math.min(1, t * 1.4F)));
                Vector3f prev = spark(b, i, t, centre, s);
                for (int k = 1; k <= segs; k++) {
                    float tk = Math.max(0, t - k * step);
                    Vector3f p = spark(b, i, tk, centre, s);
                    float f0 = 1 - (k - 1) / (float) segs;
                    float f1 = 1 - k / (float) segs;
                    float w = r * (longTrail ? 0.0034F : 0.0026F) * (b.type == PALM ? 1.8F : 1);
                    ribbon(vb, m, prev, p, w * f0, w * f1, argb(a * flick * f0 * 0.85F, b.c1), argb(a * flick * f1 * f1 * 0.6F, b.c1));
                    prev = p;
                    if (tk == 0) {
                        break;
                    }
                }
                Vector3f tip = spark(b, i, t, centre, s);
                billboard(vb, m, tip, r * (b.type == PALM ? 0.007F : 0.0042F), argb(a * flick, head), argb(0, b.c1));
                if (b.type == PALM && t < b.life * 0.8F) {
                    // palm arms drop glittering crumbs
                    for (int k = 0; k < 6; k++) {
                        float tk = Math.max(0, t - k * 0.18F);
                        Vector3f c = spark(b, i, tk, centre, s).sub(0, s * 0.05F * k * k * 0.1F, 0);
                        float tw = hash(b.seed + i * 7 + k, (int) (t * 16)) > 0.5F ? 1 : 0.15F;
                        billboard(vb, m, c, r * 0.0025F, argb(a * tw * (1 - k / 6F), 0xFFF0C0), argb(0, 0xFFB040));
                    }
                }
            }
        }
    }

    private static void rocket(SkyEffects.Mesh vb, Matrix4f m, Burst b, float u, float R, float r, float night) {
        // eases off near the top, wobbling a little like a real rocket
        java.util.function.Function<Float, Vector3f> at = (x) -> {
            float e = 1 - (1 - x) * (1 - x);
            Vector3f p = new Vector3f(b.from).lerp(b.to, e).normalize().mul(R);
            Vector3f[] ru = upright(p);
            return p.add(ru[0].mul((float) Math.sin(x * 19 + b.seed) * r * 0.0025F));
        };
        Vector3f head = at.apply(u);
        Vector3f tail = at.apply(Math.max(0, u - 0.12F));
        ribbon(vb, m, head, tail, r * 0.0022F, r * 0.0004F, argb(night * 0.95F, 0xFFF2D0), argb(0, 0xFF8A2A));
        billboard(vb, m, head, r * 0.0055F, argb(night, 0xFFFFFF), argb(0, 0xFFB050));
        for (int k = 1; k <= 12; k++) {
            float uk = u - k * 0.03F;
            if (uk < 0) {
                break;
            }
            float age = k * 0.035F;
            Vector3f p = at.apply(uk).sub(0, r * 0.012F * age * age * 40, 0);
            float tw = hash(b.seed + k, (int) (u * 60)) > 0.4F ? 1 : 0.2F;
            billboard(vb, m, p, r * 0.0022F, argb(night * tw * (1 - k / 12F), 0xFFD890), argb(0, 0xFF7A20));
        }
    }

    // ================================================================== SANTA'S SLEIGH

    private static final long SLEIGH_MS = 11_500;
    private static long sleighStart;
    private static long nextSleigh;
    private static float sAz0, sAz1, sEl0, sEl1;
    private static Vector3f nose;

    private static final String[] SANTA = {
            "......rr........",
            ".....rrrw.......",
            ".....wss........",
            "....rrrrr.....##",
            "#...rrwrrr...###",
            "##..rrrrrr..####",
            "################",
            ".##############.",
            "..############..",
            "#..............#",
            ".##############."};
    private static final String[] DEER_A = {
            "#.#...........",
            ".#.#..........",
            "..##..........",
            "n###..........",
            "..############",
            "...###########",
            "...##########.",
            "...#.#....#.#.",
            "..#...#..#...#"};
    private static final String[] DEER_B = {
            "#.#...........",
            ".#.#..........",
            "..##..........",
            "n###..........",
            "..############",
            "...###########",
            "...##########.",
            "....##....##..",
            "....#......#.."};

    /** start a flight: past the moon when it stands well, else across where you look */
    private static void startSleigh(long now, float look, float angle) {
        float centre = look;
        float el = 30;
        boolean byMoon = false;
        if (!Float.isNaN(angle)) {
            Vector3f mo = moonDir(angle);
            float mel = elOf(mo);
            if (mel > 10 && mel < 68) {
                centre = azOf(mo);
                el = mel;
                byMoon = true;
            }
        }
        int side = RANDOM.nextBoolean() ? 1 : -1;
        sAz0 = centre - side * 62;
        sAz1 = centre + side * 62;
        sEl0 = byMoon ? el - 6 : el - 5;
        sEl1 = byMoon ? el : el + 5;
        sleighStart = now;
    }

    private static Vector3f sleighPath(float u) {
        float az = sAz0 + (sAz1 - sAz0) * u;
        float el = sEl0 + (sEl1 - sEl0) * u + 4 * (float) Math.sin(Math.PI * Math.max(0, Math.min(1, u)));
        return dir(az, el);
    }

    private static float sleighFade(float u) {
        return smooth(0, 0.06F, u) * (1 - smooth(0.94F, 1, u));
    }

    /** draws a sprite row by row; returns where the 'n' pixel (the red nose) is, if any */
    private static Vector3f sprite(MatrixStack.Entry e, VertexConsumer vc, String[] rows, Vector3f centre, Vector3f right, Vector3f up,
                                   float px, boolean mirror, float a, boolean lead) {
        int h = rows.length;
        int w = rows[0].length();
        Vector3f noseAt = null;
        boolean deer = rows[0].length() == 14;
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                char ch = rows[j].charAt(i);
                if (ch == '.') {
                    continue;
                }
                // reindeer: light antlers, brown body, dark legs; sleigh: deep red with a golden runner
                int body = deer ? (j <= 2 ? 0xC8A47A : j >= 7 ? 0x4A2E1C : 0x7A4E2E) : (j >= 9 ? 0xE0A83A : j == 6 ? 0xE0A83A : 0x8A1A1E);
                int col = switch (ch) {
                    case 'r' -> 0xC81E2E;
                    case 'w' -> 0xF4EEE6;
                    case 's' -> 0xE8B898;
                    case 'n' -> lead ? 0xFF2A2A : body;
                    default -> body;
                };
                float x = (i - w / 2F + 0.5F) * px * (mirror ? -1 : 1);
                float y = (h / 2F - j - 0.5F) * px;
                Vector3f c = new Vector3f(centre).add(new Vector3f(right).mul(x)).add(new Vector3f(up).mul(y));
                pixel(e, vc, c, right, up, px * 0.52F, argb(a, col));
                if (ch == 'n' && lead) {
                    noseAt = c;
                }
            }
        }
        return noseAt;
    }

    private static void sleighBody(VertexConsumer vc, MatrixStack.Entry e, float r, float night, float time) {
        if (sleighStart == 0) {
            return;
        }
        float u = (System.currentTimeMillis() - sleighStart) / (float) SLEIGH_MS;
        nose = null;
        if (u < 0 || u > 1) {
            return;
        }
        float a = night * sleighFade(u);
        float R = r * 0.9F;
        boolean mirror = sAz1 > sAz0;
        float span = Math.abs(sAz1 - sAz0);
        float px = R * 0.0105F;
        Vector3f sl = sleighPath(u).mul(R);
        Vector3f[] ru = upright(sl);
        Vector3f bob = new Vector3f(ru[1]).mul((float) Math.sin(time * 6) * px * 0.4F);
        sprite(e, vc, SANTA, new Vector3f(sl).add(bob), ru[0], ru[1], px, mirror, a, false);
        Vector3f last = new Vector3f(sl).add(new Vector3f(ru[0]).mul(px * 7 * (mirror ? 1 : -1))).add(new Vector3f(ru[1]).mul(px * 2));
        for (int k = 0; k < 3; k++) {
            float uk = u + (12.2F + k * 9.6F) / span;
            Vector3f p = sleighPath(uk).mul(R);
            Vector3f[] q = upright(p);
            p.add(new Vector3f(q[1]).mul((float) Math.sin(time * 9 + k * 1.4F) * px * 0.7F));
            // galloping: the legs switch every few frames, each reindeer a bit off the others
            boolean legs = ((int) (time * 7 + k * 0.6F)) % 2 == 0;
            Vector3f n = sprite(e, vc, legs ? DEER_A : DEER_B, p, q[0], q[1], px, mirror, a, k == 2);
            if (n != null) {
                nose = n;
            }
            // reins from this reindeer's chest back to the one behind (or the sleigh)
            Vector3f chest = new Vector3f(p).add(new Vector3f(q[0]).mul(px * 4.5F * (mirror ? 1 : -1))).add(new Vector3f(q[1]).mul(px * 0.5F));
            Vector3f back = new Vector3f(p).add(new Vector3f(q[0]).mul(px * 5 * (mirror ? -1 : 1))).add(new Vector3f(q[1]).mul(px * 0.5F));
            rein(vc, e, last, back, q[1], px * 0.22F, a);
            last = chest;
        }
    }

    private static void rein(VertexConsumer vc, MatrixStack.Entry e, Vector3f from, Vector3f to, Vector3f up, float w, float a) {
        int c = argb(a, 0xB8862E);
        Vector3f d = new Vector3f(up).mul(w);
        solidQuad(e, vc, new Vector3f(from).sub(d), c, new Vector3f(to).sub(d), c, new Vector3f(to).add(d), c, new Vector3f(from).add(d), c);
    }

    private static void sleighGlow(SkyEffects.Mesh b, Matrix4f m, float r, float night, float time) {
        if (sleighStart == 0) {
            return;
        }
        long now = System.currentTimeMillis();
        float elapsed = (now - sleighStart) / 1000F;
        float R = r * 0.9F;
        float span = Math.abs(sAz1 - sAz0);
        float back = -4F / span;
        int every = 40;
        int newest = (int) ((now - sleighStart) / every);
        // golden dust left behind: it sinks, spreads and twinkles out over a few seconds
        for (int j = 0; j < 110; j++) {
            int n = newest - j;
            if (n < 0) {
                break;
            }
            float ue = n * every / (float) SLEIGH_MS;
            if (ue > 1) {
                continue;
            }
            float age = elapsed - n * every / 1000F;
            if (age > 4.2F) {
                continue;
            }
            Vector3f d = sleighPath(ue + back);
            float az = azOf(d) + (hash(n, 1) - 0.5F) * 3.2F * age;
            float el = elOf(d) - 0.4F - age * 0.9F - age * age * 0.35F + (hash(n, 2) - 0.5F) * 1.6F * age;
            Vector3f p = dir(az, el).mul(R * 1.002F);
            float life = 1 - age / 4.2F;
            float tw = hash(n, (int) (now / 85)) > 0.35F ? 1 : 0.25F;
            float fade = night * sleighFade(ue) * life * life * tw;
            int c = hash(n, 3) < 0.3F ? 0xFFFFFF : 0xFFD46A;
            billboard(b, m, p, r * (0.0022F + 0.0022F * life), argb(fade, c), argb(0, 0xFF9A2A));
            if (n % 9 == 0) {
                sparkle(b, m, p, r * 0.009F * life, r * 0.0008F, argb(fade * 0.9F, 0xFFF2C8));
            }
        }
        if (nose != null) {
            float u = (now - sleighStart) / (float) SLEIGH_MS;
            float pulse = 0.75F + 0.25F * (float) Math.sin(time * 7);
            Vector3f p = new Vector3f(nose).mul(0.995F);
            float a = night * sleighFade(u);
            glowDisc(b, m, p, r * 0.011F * pulse, argb(a * 0.9F, 0xFF4A3A), argb(0, 0xFF1A1A));
            glowDisc(b, m, p, r * 0.03F * pulse, argb(a * 0.25F, 0xFF3A2A), argb(0, 0xFF1A1A));
        }
    }

    // ================================================================== SNOW GLITTER

    private static final int SB = 18;
    private static final float SH = 30;
    private static float[] flakes;
    private static int[] tops;
    private static int topsX = Integer.MIN_VALUE, topsZ, topsAge;

    private static void snow(SkyEffects.Mesh b, Matrix4f m, float night, float time, float tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientWorld world = mc.world;
        if (mc.player == null || world == null) {
            return;
        }
        if (flakes == null) {
            Random rnd = new Random(23);
            int n = 1300;
            flakes = new float[n * 8];
            for (int i = 0; i < n; i++) {
                flakes[i * 8] = rnd.nextFloat();
                flakes[i * 8 + 1] = rnd.nextFloat();
                flakes[i * 8 + 2] = rnd.nextFloat();
                flakes[i * 8 + 3] = 0.45F + rnd.nextFloat() * 0.7F;      // fall speed
                flakes[i * 8 + 4] = 0.2F + rnd.nextFloat() * 0.6F;       // sway
                flakes[i * 8 + 5] = 0.4F + rnd.nextFloat() * 1.1F;       // sway speed
                flakes[i * 8 + 6] = 0.04F + (float) Math.pow(rnd.nextFloat(), 2) * 0.08F; // size
                flakes[i * 8 + 7] = rnd.nextFloat() * 6.28F;
            }
        }
        Vec3d cam = mc.player.getCameraPosVec(tick);
        int cx = (int) Math.floor(cam.x);
        int cz = (int) Math.floor(cam.z);
        int side = SB * 2 + 1;
        if (tops == null || cx != topsX || cz != topsZ || ++topsAge > 40) {
            if (tops == null) {
                tops = new int[side * side];
            }
            for (int dx = -SB; dx <= SB; dx++) {
                for (int dz = -SB; dz <= SB; dz++) {
                    tops[(dx + SB) * side + dz + SB] = world.getTopY(Heightmap.Type.MOTION_BLOCKING, cx + dx, cz + dz);
                }
            }
            topsX = cx;
            topsZ = cz;
            topsAge = 0;
        }
        float box = SB * 2;
        for (int i = 0; i < flakes.length; i += 8) {
            float ph = flakes[i + 7];
            double x = flakes[i] * box + SkyEffects.sin(time * flakes[i + 5] + ph) * flakes[i + 4] + time * 0.18;
            double z = flakes[i + 2] * box + SkyEffects.cos(time * flakes[i + 5] * 0.8 + ph) * flakes[i + 4];
            double y = flakes[i + 1] * SH - time * flakes[i + 3];
            double lx = (((x - cam.x) % box) + box) % box - SB;
            double lz = (((z - cam.z) % box) + box) % box - SB;
            double ly = (((y - cam.y) % SH) + SH) % SH - SH * 0.35;
            double hd = Math.sqrt(lx * lx + lz * lz);
            double dist = Math.sqrt(hd * hd + ly * ly);
            if (dist < 0.7) {
                continue;
            }
            int bx = (int) Math.floor(cam.x + lx) - cx + SB;
            int bz = (int) Math.floor(cam.z + lz) - cz + SB;
            if (bx < 0 || bz < 0 || bx >= side || bz >= side || cam.y + ly < tops[bx * side + bz]) {
                continue; // under a roof or a tree: no snow inside
            }
            if (!SkyEffects.ahead((float) lx, (float) ly, (float) lz, (float) dist)) {
                continue; // behind you
            }
            float a = night * Math.min(1, (float) (dist - 0.7)) * (1 - smooth(SB * 0.55F, SB, (float) hd));
            if (a < 0.02F) {
                continue;
            }
            Vector3f p = new Vector3f((float) lx, (float) ly, (float) lz);
            float size = flakes[i + 6];
            int idx = i / 8;
            // a round soft flake with a bright middle
            softDot(b, m, p, size * 1.6F, argb(a, 0xF4FAFF), argb(0, 0xBFE2FF));
            // glitter: now and then a flake catches the moonlight
            float g = hash(idx, (int) (time * 6 + ph));
            if (g > 0.86F) {
                float k = (g - 0.86F) / 0.14F;
                sparkle(b, m, p, size * (3 + 4 * k), size * 0.35F, argb(a * k, idx % 3 == 0 ? 0xCFE8FF : 0xFFFFFF));
            }
        }
    }

    /** a cheap round glow (8 slices) for things there are many of */
    private static void softDot(SkyEffects.Mesh b, Matrix4f m, Vector3f p, float rad, int c, int edge) {
        Vector3f[] ru = upright(p);
        Vector3f prev = null;
        for (int i = 0; i <= 8; i++) {
            double a = Math.PI * 2 * i / 8;
            float cs = SkyEffects.cos(a) * rad, sn = SkyEffects.sin(a) * rad;
            Vector3f q = new Vector3f(p.x + ru[0].x * cs + ru[1].x * sn, p.y + ru[0].y * cs + ru[1].y * sn, p.z + ru[0].z * cs + ru[1].z * sn);
            if (prev != null) {
                SkyEffects.quad(b, m, p, c, prev, edge, q, edge, p, c);
            }
            prev = q;
        }
    }

    // ================================================================== RINGED PLANET

    /** its place among the stars: south-south-east and fairly high at midnight */
    private static final Vector3f PLANET = new Vector3f(0.709F, -0.574F, 0.41F).normalize();
    private static final float TILT = -0.38F;
    private static final int[] BANDS = {0xF2CBA0, 0xE09058, 0xA85A6A, 0xF8E6CC};

    private static Vector3f[] planetBasis() {
        Vector3f right = new Vector3f(PLANET).cross(1, 0, 0).normalize();
        Vector3f up = new Vector3f(right).cross(PLANET).normalize();
        return new Vector3f[]{right, up};
    }

    // The planet is a smooth mesh with a colour on every corner (the GPU blends between them), so the
    // ball, the bands and the ring come out round and soft instead of being built from square pixels.
    private static final int P_RINGS = 34, P_SEGS = 96, R_STEPS = 44, R_SEGS = 120;
    private static final float[] P_COS = new float[P_SEGS + 1], P_SIN = new float[P_SEGS + 1];
    private static final float[] R_COS = new float[R_SEGS + 1], R_SIN = new float[R_SEGS + 1];
    private static final int[] P_COL = new int[(P_RINGS + 1) * P_SEGS];

    static {
        for (int j = 0; j <= P_SEGS; j++) {
            P_COS[j] = (float) Math.cos(Math.PI * 2 * j / P_SEGS);
            P_SIN[j] = (float) Math.sin(Math.PI * 2 * j / P_SEGS);
        }
        for (int j = 0; j <= R_SEGS; j++) {
            R_COS[j] = (float) Math.cos(Math.PI * 2 * j / R_SEGS);
            R_SIN[j] = (float) Math.sin(Math.PI * 2 * j / R_SEGS);
        }
    }

    /** where the planet sits this frame: centre (times r) and its two side vectors (times D) */
    private static float pcx, pcy, pcz, prx, pry, prz, pux, puy, puz;
    private static float pCt, pSt, pSpin, pLx, pLy, pLz;

    /** one corner of the planet picture at (x, y) planet radii, pushed back to depth */
    private static void pv(SkyEffects.Mesh vc, float x, float y, float depth, int argb, int k) {
        vc.solid(pcx * depth + prx * x + pux * y, pcy * depth + pry * x + puy * y, pcz * depth + prz * x + puz * y, argb, k);
    }

    private static void pq(SkyEffects.Mesh vc, float depth, float x0, float y0, int c0, float x1, float y1, int c1,
                           float x2, float y2, int c2, float x3, float y3, int c3) {
        pv(vc, x0, y0, depth, c0, 0);
        pv(vc, x1, y1, depth, c1, 1);
        pv(vc, x2, y2, depth, c2, 2);
        pv(vc, x3, y3, depth, c3, 3);
    }

    /** the colour of the planet's surface at (x, y), inside the unit circle */
    private static int planetColour(float x, float y) {
        float rr = Math.min(1, x * x + y * y);
        float z = (float) Math.sqrt(1 - rr);
        float u = x * pCt + y * pSt;
        float v = -x * pSt + y * pCt;
        float lon = (float) Math.atan2(u, z) + pSpin;
        float band = (float) Math.sin(v * 8.5F + 0.7F * Math.sin(lon * 2 + v * 4));
        // soft bands: plum, sand, cream, orange
        int base = band < -0.2F ? mix(BANDS[2], BANDS[0], smooth(-0.75F, -0.2F, band))
                : band < 0.3F ? mix(BANDS[0], BANDS[3], smooth(-0.2F, 0.3F, band))
                : mix(BANDS[3], BANDS[1], smooth(0.3F, 0.85F, band));
        base = mix(base, 0xC8A8B8, smooth(0.72F, 0.95F, Math.abs(v)));
        // a big storm drifting round with the clouds
        double dl = Math.IEEEremainder(lon - 1.0, Math.PI * 2);
        float storm = (float) (dl * dl / 0.1 + (v + 0.32) * (v + 0.32) / 0.012);
        base = mix(base, 0xD8503A, (1 - smooth(0.55F, 1.15F, storm)) * smooth(0.02F, 0.2F, z));
        float lam = x * pLx + y * pLy + z * pLz;
        float sh = (0.18F + 1.2F * smooth(-0.15F, 1.0F, lam)) * (0.76F + 0.24F * z);
        // the ring's shadow, a soft dark stripe across the planet
        sh *= 1 - 0.45F * (1 - smooth(0.03F, 0.08F, Math.abs(v + 0.12F))) * smooth(-0.75F, -0.45F, u);
        return shade(base, sh);
    }

    /** colour and see-through of the ring at distance rho (in ring units) */
    private static int ringColour(float rho, float u, float v, boolean front, float a) {
        float dens = smooth(1.29F, 1.39F, rho) * (1 - smooth(2.06F, 2.17F, rho));
        dens *= 0.42F + 0.58F * smooth(1.45F, 1.56F, rho);
        // the dark gap in the middle
        dens *= 1 - 0.95F * smooth(1.64F, 1.665F, rho) * (1 - smooth(1.715F, 1.74F, rho));
        dens *= 0.78F + 0.22F * (float) Math.sin(rho * 83 + 1.3F);
        float lit = 0.74F + 0.26F * (float) Math.sin(rho * 31);
        if (!front) {
            // the planet's shadow falls on the far part of the ring
            lit *= 1 - 0.6F * smooth(0.0F, 0.3F, u) * (1 - smooth(0.32F, 0.55F, Math.abs(v)));
        }
        int col = mix(0xB4A0B8, 0xEAD6B8, smooth(1.35F, 1.85F, rho));
        return argb(a * 0.95F * dens, shade(col, lit));
    }

    /** half of the ring: the far half (behind the planet) or the near half (in front of it) */
    private static void ringHalf(SkyEffects.Mesh vc, float a, boolean front, float depth) {
        float r0 = 1.28F, r1 = 2.18F;
        int from = front ? 0 : R_SEGS / 2, to = front ? R_SEGS / 2 : R_SEGS;
        for (int k = 0; k < R_STEPS; k++) {
            float ra = r0 + (r1 - r0) * k / R_STEPS, rb = r0 + (r1 - r0) * (k + 1) / R_STEPS;
            for (int j = from; j < to; j++) {
                float ua = ra * R_COS[j], va = 0.27F * ra * R_SIN[j];
                float ub = rb * R_COS[j], vb = 0.27F * rb * R_SIN[j];
                float uc = rb * R_COS[j + 1], vc2 = 0.27F * rb * R_SIN[j + 1];
                float ud = ra * R_COS[j + 1], vd = 0.27F * ra * R_SIN[j + 1];
                int ca = ringColour(ra, ua, va, front, a), cb = ringColour(rb, ub, vb, front, a);
                int cc = ringColour(rb, uc, vc2, front, a), cd = ringColour(ra, ud, vd, front, a);
                if ((ca | cb | cc | cd) >>> 24 < 20) {
                    continue;
                }
                pq(vc, depth, ua * pCt - va * pSt, ua * pSt + va * pCt, ca, ub * pCt - vb * pSt, ub * pSt + vb * pCt, cb,
                        uc * pCt - vc2 * pSt, uc * pSt + vc2 * pCt, cc, ud * pCt - vd * pSt, ud * pSt + vd * pCt, cd);
            }
        }
    }

    /** the little moon: a shaded ball lit from the same side as the planet */
    private static void moonDisc(SkyEffects.Mesh vc, float mX, float mY, float a, float depth) {
        float rad = 0.17F;
        int segs = 28;
        float[] ss = {0, 0.55F, 0.85F, 1};
        for (int k = 0; k < ss.length - 1; k++) {
            for (int j = 0; j < segs; j++) {
                float c0 = (float) Math.cos(Math.PI * 2 * j / segs), s0 = (float) Math.sin(Math.PI * 2 * j / segs);
                float c1 = (float) Math.cos(Math.PI * 2 * (j + 1) / segs), s1 = (float) Math.sin(Math.PI * 2 * (j + 1) / segs);
                float sa = ss[k], sb = ss[k + 1];
                pq(vc, depth, mX + c0 * sa * rad, mY + s0 * sa * rad, moonColour(c0 * sa, s0 * sa, a),
                        mX + c0 * sb * rad, mY + s0 * sb * rad, moonColour(c0 * sb, s0 * sb, a),
                        mX + c1 * sb * rad, mY + s1 * sb * rad, moonColour(c1 * sb, s1 * sb, a),
                        mX + c1 * sa * rad, mY + s1 * sa * rad, moonColour(c1 * sa, s1 * sa, a));
            }
        }
    }

    private static int moonColour(float x, float y, float a) {
        float z = (float) Math.sqrt(Math.max(0, 1 - x * x - y * y));
        float lam = x * pLx + y * pLy + z * pLz;
        return argb(a, shade(0xC8C4D0, 0.16F + 0.84F * smooth(-0.1F, 1.0F, lam)));
    }

    private static void planetBody(SkyEffects.Mesh vc, float r, float night, float time) {
        float a = Math.min(1, night * night * 1.6F);
        if (a < 0.02F) {
            return;
        }
        Vector3f[] ru = planetBasis();
        float D = r * 0.19F;
        pcx = PLANET.x * r;
        pcy = PLANET.y * r;
        pcz = PLANET.z * r;
        prx = ru[0].x * D;
        pry = ru[0].y * D;
        prz = ru[0].z * D;
        pux = ru[1].x * D;
        puy = ru[1].y * D;
        puz = ru[1].z * D;
        pCt = (float) Math.cos(TILT);
        pSt = (float) Math.sin(TILT);
        pSpin = time * 0.05F;
        float lx = -0.62F, ly = 0.4F, lz = 0.67F;
        float ll = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        pLx = lx / ll;
        pLy = ly / ll;
        pLz = lz / ll;
        // a little moon going round it
        float phi = time * 0.16F;
        float mu = (float) Math.cos(phi) * 2.65F, mv = (float) Math.sin(phi) * 0.6F;
        float mX = mu * pCt - mv * pSt, mY = mu * pSt + mv * pCt;
        boolean moonFront = Math.sin(phi) > 0;
        if (!moonFront) {
            moonDisc(vc, mX, mY, a, 0.996F);
        }
        ringHalf(vc, a, false, 0.995F);
        // the ball: rings of corners from the middle out, closer together near the edge
        for (int k = 0; k <= P_RINGS; k++) {
            float s = (float) Math.sin(Math.PI / 2 * k / P_RINGS);
            for (int j = 0; j < P_SEGS; j++) {
                P_COL[k * P_SEGS + j] = argb(a, planetColour(s * P_COS[j], s * P_SIN[j]));
            }
        }
        for (int k = 0; k < P_RINGS; k++) {
            float sa = (float) Math.sin(Math.PI / 2 * k / P_RINGS), sb = (float) Math.sin(Math.PI / 2 * (k + 1) / P_RINGS);
            for (int j = 0; j < P_SEGS; j++) {
                int j1 = (j + 1) % P_SEGS;
                pq(vc, 0.99F, sa * P_COS[j], sa * P_SIN[j], P_COL[k * P_SEGS + j], sb * P_COS[j], sb * P_SIN[j], P_COL[(k + 1) * P_SEGS + j],
                        sb * P_COS[j + 1], sb * P_SIN[j + 1], P_COL[(k + 1) * P_SEGS + j1], sa * P_COS[j + 1], sa * P_SIN[j + 1], P_COL[k * P_SEGS + j1]);
            }
        }
        // a thin soft rim so the edge is not jagged
        for (int j = 0; j < P_SEGS; j++) {
            int j1 = (j + 1) % P_SEGS;
            int c0 = P_COL[P_RINGS * P_SEGS + j], c1 = P_COL[P_RINGS * P_SEGS + j1];
            float o = 1.018F;
            pq(vc, 0.99F, P_COS[j], P_SIN[j], c0, o * P_COS[j], o * P_SIN[j], c0 & 0xFFFFFF,
                    o * P_COS[j + 1], o * P_SIN[j + 1], c1 & 0xFFFFFF, P_COS[j + 1], P_SIN[j + 1], c1);
        }
        ringHalf(vc, a, true, 0.985F);
        if (moonFront) {
            moonDisc(vc, mX, mY, a, 0.982F);
        }
    }

    private static void planetGlow(SkyEffects.Mesh b, Matrix4f stars, float r, float night, float time) {
        float a = night * night;
        Vector3f[] ru = planetBasis();
        float D = r * 0.19F;
        glowDisc(b, stars, new Vector3f(PLANET).mul(r * 0.998F), D * 1.5F, argb(a * 0.14F, 0xFF9A70), argb(0, 0xC85A8A));
        glowDisc(b, stars, new Vector3f(PLANET).mul(r * 0.998F), D * 3.2F, argb(a * 0.05F, 0xC86A9A), argb(0, 0x6A3AC8));
        float ct = (float) Math.cos(TILT), st = (float) Math.sin(TILT);
        // ice in the ring catching the light, drifting round
        for (int k = 0; k < 28; k++) {
            float phi = k * 6.2832F / 28 + time * 0.05F * (1 + (k % 3) * 0.35F);
            float rho = 1.38F + 0.72F * hash(k, 3);
            float u = (float) Math.cos(phi) * rho;
            float v = (float) Math.sin(phi) * rho * 0.27F;
            float x = u * ct - v * st, y = u * st + v * ct;
            if (v < 0 && x * x + y * y < 1.05F) {
                continue;
            }
            float tw = hash(k, (int) (time * 5 + k));
            if (tw < 0.55F) {
                continue;
            }
            Vector3f p = new Vector3f(PLANET).mul(r * 0.98F).add(new Vector3f(ru[0]).mul(x * D)).add(new Vector3f(ru[1]).mul(y * D));
            float k2 = (tw - 0.55F) / 0.45F;
            sparkle(b, stars, p, r * 0.008F * k2, r * 0.0007F, argb(a * k2, 0xFFF4E0));
        }
    }

    // ================================================================== NEBULA

    private static final Vector3f NEB = new Vector3f(0.22F, -0.766F, -0.604F).normalize();
    private static final int[] NEB_COLS = {0x8A3AE8, 0xE83AA8, 0x3A6AFF, 0x3AD8FF};
    private static float[][] nebStars;

    // The cloud is a fine grid with a colour and a see-through value on every corner, worked out once from
    // smooth noise. It is a wide band along a great circle, right across the sky like the Milky Way, drawn
    // additively so it reads as one soft glowing cloud instead of many overlapping discs.
    private static final int NG_A = 132, NG_C = 40;
    private static final float NEB_A = 110, NEB_C = 34;
    private static int[] nebRgb;
    private static float[] nebAlpha, nebPhase;
    private static Vector3f[] nebDir, nebPos;
    private static float nebR = -1;

    private static float vnoise(float x, float y, int seed) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        int sx = xi + seed * 1013;
        float n00 = hash(sx, yi), n10 = hash(sx + 1, yi), n01 = hash(sx, yi + 1), n11 = hash(sx + 1, yi + 1);
        return (n00 + (n10 - n00) * fx) + ((n01 + (n11 - n01) * fx) - (n00 + (n10 - n00) * fx)) * fy;
    }

    private static float fbm(float x, float y, int seed, int octaves) {
        float sum = 0, amp = 0.5F, norm = 0;
        for (int o = 0; o < octaves; o++) {
            sum += vnoise(x, y, seed + o * 7) * amp;
            norm += amp;
            amp *= 0.5F;
            x *= 2.03F;
            y *= 2.03F;
        }
        return sum / norm;
    }

    /** the middle line of the band wanders a little */
    private static float nebMid(float A) {
        return 6 * (float) Math.sin(A / 22) + 3 * (float) Math.sin(A / 9 + 1);
    }

    /** a point of the band: A degrees along it, C degrees across */
    private static Vector3f nebAt(Vector3f along, Vector3f across, float A, float C, Vector3f out) {
        double a = Math.toRadians(A), c = Math.toRadians(C);
        float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cc = (float) Math.cos(c), sc = (float) Math.sin(c);
        return out.set(NEB.x * ca * cc + along.x * sa * cc + across.x * sc, NEB.y * ca * cc + along.y * sa * cc + across.y * sc,
                NEB.z * ca * cc + along.z * sa * cc + across.z * sc);
    }

    private static void nebulaField(Vector3f along, Vector3f across) {
        int n = (NG_A + 1) * (NG_C + 1);
        nebRgb = new int[n];
        nebAlpha = new float[n];
        nebPhase = new float[n];
        nebDir = new Vector3f[n];
        nebPos = new Vector3f[n];
        for (int jc = 0; jc <= NG_C; jc++) {
            for (int ja = 0; ja <= NG_A; ja++) {
                float A = -NEB_A + 2 * NEB_A * ja / NG_A, C = -NEB_C + 2 * NEB_C * jc / NG_C;
                float off = C - nebMid(A);
                float n1 = fbm(A * 0.045F, C * 0.08F, 1, 4);
                float n2 = fbm(A * 0.1F + 5, C * 0.14F, 2, 3);
                float width = 7.5F + 5 * fbm(A * 0.03F + 9, 0, 6, 2) + 4 * (float) Math.exp(-(A / 40) * (A / 40));
                float core = (float) Math.exp(-(off / width) * (off / width));
                float halo = (float) Math.exp(-(off / (width * 2.0F)) * (off / (width * 2.0F)));
                float ends = (1 - smooth(68, NEB_A - 2, Math.abs(A))) * (1 - smooth(NEB_C - 13, NEB_C - 1, Math.abs(C)));
                float clouds = smooth(0.25F, 0.8F, n1 * 0.7F + n2 * 0.4F);
                // a dark dusty rift running along the bright middle
                float roff = (off - 1.5F * (float) Math.sin(A / 15)) / (1.6F + 1.6F * n2);
                float rift = (float) Math.exp(-roff * roff) * smooth(0.42F, 0.68F, fbm(A * 0.05F + 30, C * 0.05F, 7, 3));
                float dens = ends * (core * (0.3F + 0.9F * clouds) + halo * 0.32F * (0.5F + 0.5F * n1)) * (1 - 0.72F * rift);
                // bright pink knots where new stars are born
                float knots = ends * core * smooth(0.7F, 0.9F, fbm(A * 0.12F + 40, C * 0.2F, 5, 3)) * (1 - rift);
                float heart = (float) Math.exp(-(A * A / 220 + off * off / 40));
                int col = mix(0x5A3ACC, 0x9A48F0, smooth(0.15F, 0.7F, core * clouds));
                col = mix(col, 0xF05AC8, smooth(-2, 8, off) * (0.35F + 0.65F * n2) * core);
                col = mix(col, 0x4A62FF, smooth(2, -9, off) * (0.3F + 0.5F * (1 - n2)));
                col = mix(col, 0xFF8AD8, knots);
                col = mix(col, 0xFFD2F2, heart * 0.7F);
                int i = jc * (NG_A + 1) + ja;
                nebRgb[i] = col;
                nebAlpha[i] = Math.min(1, dens * 1.1F + knots * 0.5F + heart * 0.3F);
                nebPhase[i] = n2 * 9;
                nebDir[i] = nebAt(along, across, A, C, new Vector3f());
                nebPos[i] = new Vector3f();
            }
        }
    }

    private static void nebula(SkyEffects.Mesh b, Matrix4f stars, float r, float night, float time) {
        Vector3f e1 = new Vector3f(NEB).cross(1, 0, 0).normalize();
        Vector3f e2 = new Vector3f(NEB).cross(e1).normalize();
        // the band runs on a slant
        Vector3f along = new Vector3f(e1).mul(0.87F).add(new Vector3f(e2).mul(0.5F)).normalize();
        Vector3f across = new Vector3f(NEB).cross(along).normalize();
        if (nebRgb == null) {
            nebulaField(along, across);
            Random rnd = new Random(77);
            nebStars = new float[420][];
            for (int i = 0; i < nebStars.length; i++) {
                float A = (float) Math.max(-95, Math.min(95, rnd.nextGaussian() * 42));
                float C = (float) rnd.nextGaussian() * 6.5F + nebMid(A);
                nebStars[i] = new float[]{A, C, rnd.nextFloat(), rnd.nextFloat() * 6.28F, 1 + rnd.nextFloat() * 2.5F};
            }
        }
        float a = night * night;
        float R = r * 0.985F;
        if (R != nebR) {
            nebR = R;
            for (int i = 0; i < nebDir.length; i++) {
                nebPos[i].set(nebDir[i]).mul(R);
            }
        }
        int w = NG_A + 1;
        float[] al = new float[nebAlpha.length];
        for (int i = 0; i < al.length; i++) {
            // the cloud stays put with its stars; every part of its glow breathes on its own
            al[i] = a * nebAlpha[i] * (0.82F + 0.18F * (float) Math.sin(time * 0.21F + nebPhase[i]));
        }
        for (int jc = 0; jc < NG_C; jc++) {
            for (int ja = 0; ja < NG_A; ja++) {
                int i0 = jc * w + ja, i1 = i0 + 1, i2 = i0 + w + 1, i3 = i0 + w;
                if (al[i0] + al[i1] + al[i2] + al[i3] < 0.012F) {
                    continue;
                }
                SkyEffects.quad(b, stars, nebPos[i0], argb(al[i0], nebRgb[i0]), nebPos[i1], argb(al[i1], nebRgb[i1]),
                        nebPos[i2], argb(al[i2], nebRgb[i2]), nebPos[i3], argb(al[i3], nebRgb[i3]));
            }
        }
        // the bright heart of it
        float beat = 0.8F + 0.2F * (float) Math.sin(time * 0.5F);
        glowDisc(b, stars, new Vector3f(NEB).mul(R * 0.999F), R * 0.09F, argb(a * 0.2F * beat, 0xFFC8F0), argb(0, 0xC85AE8));
        glowDisc(b, stars, new Vector3f(NEB).mul(R * 0.999F), R * 0.028F, argb(a * 0.38F * beat, 0xFFFFFF), argb(0, 0xFFB8F0));
        Vector3f p = new Vector3f();
        for (int i = 0; i < nebStars.length; i++) {
            float[] s = nebStars[i];
            nebAt(along, across, s[0], s[1], p).mul(R * 0.997F);
            float tw = 0.5F + 0.5F * (float) Math.sin(time * s[4] + s[3]);
            float k = a * (0.35F + 0.65F * tw) * (0.4F + 0.6F * s[2]);
            int c = s[2] < 0.25F ? 0xFFD0F4 : s[2] < 0.5F ? 0xCFE0FF : 0xFFFFFF;
            billboard(b, stars, p, r * (0.0014F + 0.0018F * s[2]), argb(k, c), argb(0, c));
            if (i < 10) {
                // young blue-white giants with long glints
                sparkle(b, stars, p, r * (0.012F + 0.01F * tw), r * 0.0008F, argb(a * (0.6F + 0.4F * tw), 0xDCEBFF));
                glowDisc(b, stars, p, r * 0.012F, argb(a * 0.3F, 0xBFD8FF), argb(0, 0x6A8AFF));
            }
        }
    }

    // ================================================================== SKY LANTERNS

    private static final class Lantern {
        long born;
        float az, el, dist, size, rise, wind, ph;
    }

    private static final List<Lantern> LANTERNS = new ArrayList<>();
    private static long nextGroup;
    private static boolean lanternsSeeded;

    private static Lantern newLantern(long born, float az, float el, float wind) {
        Lantern l = new Lantern();
        l.born = born;
        l.az = az;
        l.el = el;
        l.dist = 0.5F + RANDOM.nextFloat() * 0.45F;
        l.size = (0.5F + RANDOM.nextFloat() * 0.22F) / l.dist;
        l.rise = (0.42F + RANDOM.nextFloat() * 0.3F) * (0.75F / l.dist);
        l.wind = wind * (0.8F + RANDOM.nextFloat() * 0.4F);
        l.ph = RANDOM.nextFloat() * 6.28F;
        return l;
    }

    /** a few already up in the sky, so there is something to see as soon as night falls */
    private static void seedLanterns(long now) {
        float wind = (RANDOM.nextBoolean() ? 1 : -1) * (0.1F + RANDOM.nextFloat() * 0.12F);
        float centre = RANDOM.nextFloat() * 360;
        for (int i = 0; i < 22; i++) {
            float age = 5 + RANDOM.nextFloat() * 50;
            Lantern l = newLantern(0, centre + (float) RANDOM.nextGaussian() * 50, 0, wind);
            l.born = now - (long) (age * 1000);
            l.el = (4 + RANDOM.nextFloat() * 40) - l.rise * age;
            LANTERNS.add(l);
        }
    }

    /** a group let go together from one place, one after another */
    private static void lanternGroup(long now, float centre, boolean preview) {
        float wind = (RANDOM.nextBoolean() ? 1 : -1) * (0.1F + RANDOM.nextFloat() * 0.14F);
        int n = 10 + RANDOM.nextInt(7);
        for (int i = 0; i < n && LANTERNS.size() < 80; i++) {
            long born = now + (long) (RANDOM.nextFloat() * (preview ? 2500 : 8000));
            float el = preview ? 4 + RANDOM.nextFloat() * 18 : -5 + RANDOM.nextFloat() * 5;
            LANTERNS.add(newLantern(born, centre + (float) RANDOM.nextGaussian() * (preview ? 20 : 14), el, wind));
        }
    }

    /** where a lantern is now: { az, el, fade, flicker, sway } or null */
    private static float[] lanternAt(Lantern l, long now) {
        float t = (now - l.born) / 1000F;
        if (t < 0) {
            return null;
        }
        float el = l.el + l.rise * t;
        float az = l.az + l.wind * t + 0.6F * (float) Math.sin(t * 0.33F + l.ph);
        float fade = Math.min(1, t / 2.5F) * (1 - smooth(48, 62, el));
        if (fade <= 0.01F) {
            return null;
        }
        float flick = 0.84F + 0.16F * (float) (Math.sin(t * 11 + l.ph * 3) * Math.sin(t * 5.3 + l.ph));
        float sway = 0.07F * (float) Math.sin(t * 0.9F + l.ph);
        return new float[]{az, el, fade, flick, sway};
    }

    private static void lanternBodies(VertexConsumer vc, MatrixStack.Entry e, float r, float night) {
        long now = System.currentTimeMillis();
        for (Lantern l : LANTERNS) {
            float[] s = lanternAt(l, now);
            if (s == null) {
                continue;
            }
            float R = r * l.dist;
            Vector3f p = dir(s[0], s[1]).mul(R);
            Vector3f[] ru = upright(p);
            // a slow sway
            Vector3f right = new Vector3f(ru[0]).mul((float) Math.cos(s[4])).add(new Vector3f(ru[1]).mul((float) Math.sin(s[4])));
            Vector3f up = new Vector3f(ru[1]).mul((float) Math.cos(s[4])).sub(new Vector3f(ru[0]).mul((float) Math.sin(s[4])));
            float w = R * (float) Math.tan(Math.toRadians(l.size));
            float a = night * s[2];
            float f = s[3];
            int top = argb(a, shade(0xA8401A, 0.9F + 0.1F * f));
            int bot = argb(a, shade(0xFFBE62, f));
            Vector3f bl = new Vector3f(p).sub(new Vector3f(right).mul(w * 0.72F)).sub(new Vector3f(up).mul(w * 1.2F));
            Vector3f br = new Vector3f(p).add(new Vector3f(right).mul(w * 0.72F)).sub(new Vector3f(up).mul(w * 1.2F));
            Vector3f tr = new Vector3f(p).add(new Vector3f(right).mul(w)).add(new Vector3f(up).mul(w * 1.2F));
            Vector3f tl = new Vector3f(p).sub(new Vector3f(right).mul(w)).add(new Vector3f(up).mul(w * 1.2F));
            solidQuad(e, vc, bl, bot, br, bot, tr, top, tl, top);
            // the light inside, brightest low down where the flame is
            Vector3f q = new Vector3f(p).mul(0.997F);
            int core = argb(a * f * 0.9F, 0xFFF2C8);
            int fadeTop = argb(0, 0xFFB060);
            solidQuad(e, vc, new Vector3f(q).sub(new Vector3f(right).mul(w * 0.42F)).sub(new Vector3f(up).mul(w * 1.05F)), core,
                    new Vector3f(q).add(new Vector3f(right).mul(w * 0.42F)).sub(new Vector3f(up).mul(w * 1.05F)), core,
                    new Vector3f(q).add(new Vector3f(right).mul(w * 0.6F)).add(new Vector3f(up).mul(w * 0.4F)), fadeTop,
                    new Vector3f(q).sub(new Vector3f(right).mul(w * 0.6F)).add(new Vector3f(up).mul(w * 0.4F)), fadeTop);
        }
    }

    private static void lanternGlow(SkyEffects.Mesh b, Matrix4f m, float r, float night) {
        long now = System.currentTimeMillis();
        for (Lantern l : LANTERNS) {
            float[] s = lanternAt(l, now);
            if (s == null) {
                continue;
            }
            float R = r * l.dist;
            Vector3f p = dir(s[0], s[1]).mul(R * 0.995F);
            Vector3f[] ru = upright(p);
            float w = R * (float) Math.tan(Math.toRadians(l.size));
            float a = night * s[2];
            glowDisc(b, m, p, w * 3.4F, argb(a * 0.2F * s[3], 0xFF9A3A), argb(0, 0xFF6A1A));
            Vector3f flame = new Vector3f(p).sub(new Vector3f(ru[1]).mul(w * 0.95F));
            billboard(b, m, flame, w * 0.45F, argb(a * s[3], 0xFFF6D8), argb(0, 0xFFA040));
        }
    }

    // ================================================================== MOON HALO

    private static final float[] HALO_R = {20.6F, 21.5F, 22.3F, 23.7F, 26.2F, 30F};
    private static final int[] HALO_C = {0xA0402A, 0xE87A4A, 0xF6F2EA, 0xB8D0FF, 0x6A8AE8, 0x3A5AD8};
    private static final float[] HALO_A = {0, 0.15F, 0.21F, 0.08F, 0.018F, 0};

    private static Vector3f onRing(Vector3f mo, Vector3f e1, Vector3f e2, float theta, double phi) {
        double t = Math.toRadians(theta);
        return new Vector3f(mo).mul((float) Math.cos(t))
                .add(new Vector3f(e1).mul((float) (Math.cos(phi) * Math.sin(t))))
                .add(new Vector3f(e2).mul((float) (Math.sin(phi) * Math.sin(t))));
    }

    private static void halo(SkyEffects.Mesh b, Matrix4f m, float r, float angle, float night, float time) {
        Vector3f mo = moonDir(angle);
        if (mo.y < -0.4F) {
            return;
        }
        Vector3f e1 = new Vector3f(mo).cross(0, 1, 0);
        if (e1.lengthSquared() < 1.0E-4F) {
            e1.set(1, 0, 0);
        }
        e1.normalize();
        Vector3f e2 = new Vector3f(e1).cross(mo).normalize();
        float R = r * 0.97F;
        float a = night * (0.85F + 0.15F * (float) Math.sin(time * 0.45F));
        int seg = 128;
        Vector3f[] last = null;
        float lastK = 0;
        for (int s = 0; s <= seg; s++) {
            double phi = Math.PI * 2 * s / seg;
            // brighter at the top (the tangent arc) and at both sides (the moon dogs), slow waves around it
            double top = Math.IEEEremainder(phi - Math.PI / 2, Math.PI * 2);
            double sides = Math.min(Math.abs(Math.IEEEremainder(phi, Math.PI * 2)), Math.abs(Math.IEEEremainder(phi - Math.PI, Math.PI * 2)));
            float k = 0.75F + 0.15F * (float) Math.sin(phi * 2 + time * 0.12F) + 0.1F * (float) Math.sin(phi * 5 - time * 0.21F)
                    + 0.35F * (float) Math.exp(-top * top * 5) + 0.3F * (float) Math.exp(-sides * sides * 14);
            Vector3f[] pts = new Vector3f[HALO_R.length];
            for (int j = 0; j < HALO_R.length; j++) {
                pts[j] = onRing(mo, e1, e2, HALO_R[j], phi).mul(R);
            }
            if (last != null) {
                for (int j = 0; j < HALO_R.length - 1; j++) {
                    SkyEffects.quad(b, m, last[j], argb(a * HALO_A[j] * lastK, HALO_C[j]), pts[j], argb(a * HALO_A[j] * k, HALO_C[j]),
                            pts[j + 1], argb(a * HALO_A[j + 1] * k, HALO_C[j + 1]), last[j + 1], argb(a * HALO_A[j + 1] * lastK, HALO_C[j + 1]));
                }
            }
            last = pts;
            lastK = k;
        }
        // moon dogs: little rainbows left and right of the moon
        for (int side = 0; side < 2; side++) {
            double phi = side * Math.PI;
            float[] th = {21.9F, 22.7F, 23.6F, 24.8F};
            int[] cols = {0xFF5A3A, 0xFFE08A, 0x9AC8FF, 0x7A8AFF};
            for (int j = 0; j < th.length; j++) {
                glowDisc(b, m, onRing(mo, e1, e2, th[j], phi).mul(R * 0.999F), r * 0.022F, argb(a * 0.16F, cols[j]), argb(0, cols[j]));
            }
            glowDisc(b, m, onRing(mo, e1, e2, 22.6F, phi).mul(R * 0.998F), r * 0.009F, argb(a * 0.45F, 0xFFFFFF), argb(0, 0xFFF0D0));
        }
        // ice crystals glinting on the ring
        for (int k = 0; k < 60; k++) {
            double phi = hash(k, 1) * Math.PI * 2 + time * 0.01F;
            float th = 21.4F + hash(k, 2) * 2.6F;
            float tw = hash(k, (int) (time * 6 + k * 0.37F));
            if (tw < 0.72F) {
                continue;
            }
            float g = (tw - 0.72F) / 0.28F;
            Vector3f p = onRing(mo, e1, e2, th, phi).mul(R * 0.997F);
            sparkle(b, m, p, r * 0.008F * g, r * 0.0007F, argb(a * g, 0xFFFFFF));
        }
        // a soft glow close around the moon
        Vector3f c = new Vector3f(mo).mul(R * 1.0F);
        glowDisc(b, m, c, r * 0.24F, argb(a * 0.1F, 0xC8D8FF), argb(0, 0x5A6AB8));
        glowDisc(b, m, c, r * 0.1F, argb(a * 0.13F, 0xE8F0FF), argb(0, 0x8AA0E8));
        glowDisc(b, m, c, r * 0.05F, argb(a * 0.1F, 0xFFE0CC), argb(0, 0xC8B8FF));
    }
}
