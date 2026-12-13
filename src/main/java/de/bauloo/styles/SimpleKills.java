package de.bauloo.styles;

import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The simple kill effects in the spirit of Lightning: one clear hit, over in about a second.
 * Black Lightning, Thunder Storm, Frost Bolt, Sword Drop. Same numbers as mockups/cosmetics/simplefx.js.
 * Units are skin pixels (16 = 1 block). Light goes to dragonRays(): it adds up and hides nothing behind it.
 * Never hold two buffers at once here: fetch the buffer again after every switch.
 */
final class SimpleKills {

    private static final float TAU = (float) (Math.PI * 2);
    /** shell width (times the core) and strength of the glow around a bolt */
    private static final float[][] BLACK_GLOW = {{1.9F, 0.6F}, {3.2F, 0.25F}};
    private static final float[][] STORM_GLOW = {{2.1F, 0.4F}, {3.8F, 0.22F}};
    private static final float[][] FROST_GLOW = {{2.1F, 0.4F}, {3.8F, 0.2F}};
    private static final String[] SPIKES = {"a", "b", "c"};

    private SimpleKills() {
    }

    static void draw(String type, MatrixStack m, VertexConsumerProvider c, float s, Quaternionf look, float yaw) {
        m.push();
        m.scale(1 / 16F, 1 / 16F, 1 / 16F);
        switch (type) {
            case "blacklightning" -> black(m, c, s, look);
            case "thunderstorm" -> storm(m, c, s, look);
            case "frostbolt" -> frost(m, c, s, look);
            default -> sword(m, c, s, look, yaw);
        }
        m.pop();
    }

    // ------------------------------------------------------------------ the effects

    private static void black(MatrixStack m, VertexConsumerProvider c, float s, Quaternionf look) {
        float a = flick(s);
        int seed = s < 0.13F ? 3 : 8;
        spot(m, c, look, 0, 10, 0, 65 * a, argb(a * 0.7F, 0x9A2BFF));
        VertexConsumer light = c.getBuffer(RenderLayers.dragonRays());
        Matrix4f p = m.peek().getPositionMatrix();
        bolt(light, p, 0, 0, seed, a, 3.6F, 15, 6, 0, BLACK_GLOW, 0xB01CFF, 0x6A10C8);
        cracks(light, p, 9, 46, argb(clamp(1.35F - s) * 0.9F, 0xB53BFF), 4, outCubic(s / 0.18F));
        float r = outCubic(s / 0.45F) * 44;
        ring(light, p, 0.6F, r - 5, r, argb(clamp(1 - s / 0.5F) * 0.8F, 0x8A24FF));
        // the bolt itself is black: drawn solid, after its glow
        if (a > 0) {
            bolt(null, p, 0, 0, seed, s < 0.3F ? 1 : a, 3.6F, 15, 6, 0x050108, BLACK_GLOW, 0, 0, m.peek(), solid(c));
        }
        debris(m, solid(c), s, 22, new int[]{0x12061C, 0x2A0D44, 0xB53BFF}, 60, 7);
    }

    private static void storm(MatrixStack m, VertexConsumerProvider c, float s, Quaternionf look) {
        for (int i = 0; i < 7; i++) {
            float t = s - i * 0.085F;
            if (t < 0 || t > 0.7F) {
                continue;
            }
            boolean big = i == 6;
            float an = i / 6F * TAU, far = big ? 0 : 26;
            float x = (float) Math.cos(an) * far, z = (float) Math.sin(an) * far;
            float a = t < 0.16F ? 1 : clamp(1 - (t - 0.16F) / 0.16F);
            spot(m, c, look, x, 4, z, big ? 60 : 22, argb(a * 0.8F, 0x5A9CFF));
            VertexConsumer light = c.getBuffer(RenderLayers.dragonRays());
            Matrix4f p = m.peek().getPositionMatrix();
            bolt(light, p, x, z, i + 20, a, big ? 2.8F : 1.5F, big ? 16 : 10, big ? 5 : 1, 0xFFFFFF, STORM_GLOW, 0x6FB4FF, 0x2D6BFF);
            m.push();
            m.translate(x, 0, z);
            ring(light, m.peek().getPositionMatrix(), 0.6F, 0, 5 + t * 10, argb(clamp(0.7F - t) * 0.6F, 0x5A9CFF));
            m.pop();
        }
        float b = s - 0.51F;
        if (b > 0) {
            float r = outCubic(b / 0.4F) * 50;
            ring(c.getBuffer(RenderLayers.dragonRays()), m.peek().getPositionMatrix(), 0.7F, r - 6, r, argb(clamp(1 - b / 0.45F), 0xBFE0FF));
            debris(m, solid(c), b, 16, new int[]{0xFFFFFF, 0x7FBCFF}, 70, 3);
        }
    }

    private static void frost(MatrixStack m, VertexConsumerProvider c, float s, Quaternionf look) {
        // the ice first: light has to lie over it
        float size = outCubic(s / 0.22F) * clamp((1.45F - s) / 0.3F);
        for (int i = 0; i < 9 && size > 0.01F; i++) {
            float an = i / 9F * TAU + 0.3F, r = 11 + i % 3 * 4;
            float cos = (float) Math.cos(an), sin = (float) Math.sin(an);
            m.push();
            m.translate(cos * r, -2, sin * r);
            m.multiply(RotationAxis.POSITIVE_X.rotation(sin * 0.5F));
            m.multiply(RotationAxis.POSITIVE_Z.rotation(-cos * 0.5F));
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(i * 77));
            KillEffect.model(m, c, "ice_spike", SPIKES[i * 2 % 3], size, 0xFFFFFFFF);
            m.pop();
        }
        float a = flick(s);
        spot(m, c, look, 0, 12, 0, 60 * a, argb(a * 0.7F, 0x8FE6FF));
        bolt(c.getBuffer(RenderLayers.dragonRays()), m.peek().getPositionMatrix(), 0, 0, s < 0.13F ? 12 : 15, a, 2.5F, 15, 4,
                0xFFFFFF, FROST_GLOW, 0x8FE6FF, 0x39A8FF);
        // snow floating away
        VertexConsumer snow = solid(c);
        float fade = clamp(1.5F - s);
        for (int i = 0; i < 26; i++) {
            float an = i * 2.4F, d = outCubic(s / 0.9F) * (18 + rnd(i, 1) * 38);
            cube(m, snow, (float) Math.cos(an) * d, 14 + outCubic(s / 0.5F) * rnd(i, 2) * 44 - s * s * 14, (float) Math.sin(an) * d,
                    1.4F + rnd(i, 3) * 1.4F, argb(fade, 0xFFFFFF), s * 2 + i);
        }
    }

    private static void sword(MatrixStack m, VertexConsumerProvider c, float s, Quaternionf look, float yaw) {
        float high = s < 0.2F ? (1 - s / 0.2F) * 200 : 0;
        float fade = clamp((1.35F - s) / 0.25F);
        float k = s - 0.2F;
        float shake = k > 0 ? (float) (Math.sin(k * 45) * Math.exp(-k * 9) * 0.07) : 0;
        if (fade > 0) {
            m.push();
            m.translate(0, high - 7, 0);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw + 20));
            m.multiply(RotationAxis.POSITIVE_Z.rotation(shake));
            KillEffect.model(m, c, "giant_sword", "all", 1, argb(fade, 0xFFFFFF));
            m.pop();
        }
        spot(m, c, look, 0, 26, 0, 47, argb(0.35F * fade, 0x5AA8FF));
        VertexConsumer light = c.getBuffer(RenderLayers.dragonRays());
        Matrix4f p = m.peek().getPositionMatrix();
        if (high > 0) {
            bar(light, p, 0, high + 60, 0, 0, high + 180, 0, 3.5F, argb(0.35F, 0x7CC4FF));
        }
        if (k > 0) {
            float r = outCubic(k / 0.4F) * 52;
            ring(light, p, 0.6F, r - 7, r, argb(clamp(1 - k / 0.45F), 0xA8DCFF));
            cracks(light, p, 8, 40, argb(clamp(1.1F - k) * 0.9F, 0x7CC4FF), 9, outCubic(k / 0.12F));
            spot(m, c, look, 0, 4, 0, 65, argb(clamp(1 - k / 0.18F), 0xBFE4FF));
            debris(m, solid(c), k, 22, new int[]{0x5D6470, 0x858D9B, 0xA8DCFF}, 64, 2);
        }
    }

    // ------------------------------------------------------------------ pieces

    private static void bolt(VertexConsumer light, Matrix4f m, float x, float z, int seed, float a, float w, float wild, int branches,
                             int core, float[][] glow, int near, int far) {
        bolt(light, m, x, z, seed, a, w, wild, branches, core, glow, near, far, null, null);
    }

    /**
     * a jagged bolt from the sky to (x, 0, z) with side branches. light = glow shells (and the core, unless it is 0);
     * with solid set only the core is drawn, as a solid bar.
     */
    private static void bolt(VertexConsumer light, Matrix4f m, float x, float z, int seed, float a, float w, float wild, int branches,
                             int core, float[][] glow, int near, int far, MatrixStack.Entry entry, VertexConsumer solid) {
        if (a <= 0) {
            return;
        }
        int n = 13;
        float[][] line = new float[n + 1][];
        line[0] = new float[]{x, 0, z};
        for (int i = 1; i <= n; i++) {
            float k = Math.min(1, i / 4F) * wild * (1 + i * 0.13F);
            line[i] = new float[]{x + (rnd(seed, i) - 0.5F) * k, 230F * i / n, z + (rnd(seed, i + 50) - 0.5F) * k};
        }
        strip(light, m, line, w, a, core, glow, near, far, entry, solid);
        for (int b = 0; b < branches; b++) {
            float[] from = line[2 + (int) (rnd(seed, b + 90) * (n - 4))];
            float an = rnd(seed, b + 70) * TAU;
            float[][] side = new float[4][];
            side[0] = from;
            for (int k = 1; k < 4; k++) {
                side[k] = new float[]{from[0] + (float) Math.cos(an) * k * 9 + (rnd(seed, b * 9 + k) - 0.5F) * 6,
                        from[1] - k * 9 - rnd(seed, b * 7 + k) * 5, from[2] + (float) Math.sin(an) * k * 9};
            }
            strip(light, m, side, w * 0.5F, a, core, glow, near, far, entry, solid);
        }
    }

    private static void strip(VertexConsumer light, Matrix4f m, float[][] line, float w, float a, int core, float[][] glow,
                              int near, int far, MatrixStack.Entry entry, VertexConsumer solid) {
        for (int i = 1; i < line.length; i++) {
            float[] p = line[i - 1], q = line[i];
            if (solid != null) {
                solidBar(entry, solid, p, q, w / 2, argb(a * 0.97F, core));
                continue;
            }
            for (int g = 0; g < glow.length; g++) {
                bar(light, m, p[0], p[1], p[2], q[0], q[1], q[2], w * glow[g][0] / 2, argb(glow[g][1] * a, g == 0 ? near : far));
            }
            if (core != 0) {
                bar(light, m, p[0], p[1], p[2], q[0], q[1], q[2], w / 2, argb(a, core));
            }
        }
    }

    /** glowing cracks running over the ground; grow = how far they got (0-1) */
    private static void cracks(VertexConsumer light, Matrix4f m, int n, float length, int color, int seed, float grow) {
        for (int i = 0; i < n; i++) {
            float an = i / (float) n * TAU + rnd(seed, i) * 0.5F;
            float step = length * (0.6F + rnd(seed, i + 20) * 0.5F) / 4, x = 0, z = 0;
            for (int k = 0; k < 4 && grow * 4 >= k; k++) {
                an += (rnd(seed, i * 5 + k) - 0.5F) * 1.1F;
                float nx = x + (float) Math.cos(an) * step, nz = z + (float) Math.sin(an) * step;
                bar(light, m, x, 0.8F, z, nx, 0.8F, nz, (2.2F - k * 0.45F) / 2, color);
                x = nx;
                z = nz;
            }
        }
    }

    /** pieces thrown up from the hit */
    private static void debris(MatrixStack m, VertexConsumer vc, float s, int n, int[] colors, float speed, int seed) {
        for (int i = 0; i < n; i++) {
            float an = rnd(seed, i) * TAU, v = speed * (0.4F + rnd(seed, i + 40) * 0.8F);
            float y = (70 + rnd(seed, i + 80) * 70) * s - 170 * s * s;
            if (y > -1) {
                cube(m, vc, (float) Math.cos(an) * v * s, y + 2, (float) Math.sin(an) * v * s,
                        (2 + rnd(seed, i + 9) * 2) * clamp(1.5F - s * 1.3F), 0xFF000000 | colors[i % colors.length], s * 6 + i);
            }
        }
    }

    private static void cube(MatrixStack m, VertexConsumer vc, float x, float y, float z, float size, int color, float turn) {
        if (size < 0.05F || color >>> 24 < 4) {
            return;
        }
        float h = size / 2;
        m.push();
        m.translate(x, y, z);
        m.multiply(RotationAxis.POSITIVE_X.rotation(turn));
        m.multiply(RotationAxis.POSITIVE_Y.rotation(turn * 1.3F));
        MatrixStack.Entry e = m.peek();
        // our own soft shading: the game's light made white pieces grey
        int side = shade(color, 0.9F), dark = shade(color, 0.78F);
        face(e, vc, -h, h, -h, h, h, -h, h, h, h, -h, h, h, color);
        face(e, vc, -h, -h, h, h, -h, h, h, -h, -h, -h, -h, -h, dark);
        face(e, vc, -h, -h, -h, h, -h, -h, h, h, -h, -h, h, -h, side);
        face(e, vc, h, -h, h, -h, -h, h, -h, h, h, h, h, h, side);
        face(e, vc, -h, -h, h, -h, -h, -h, -h, h, -h, -h, h, h, dark);
        face(e, vc, h, -h, -h, h, -h, h, h, h, h, h, h, -h, dark);
        m.pop();
    }

    private static int shade(int color, float k) {
        return color & 0xFF000000 | Math.round((color >> 16 & 255) * k) << 16 | Math.round((color >> 8 & 255) * k) << 8
                | Math.round((color & 255) * k);
    }

    private static void face(MatrixStack.Entry e, VertexConsumer vc, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, int c) {
        // this way round the face looks outwards; the back of a face is lit much darker
        corner(e, vc, dx, dy, dz, c);
        corner(e, vc, cx, cy, cz, c);
        corner(e, vc, bx, by, bz, c);
        corner(e, vc, ax, ay, az, c);
    }

    /** full bright: the normal always points up, whatever way the piece is turned */
    private static void corner(MatrixStack.Entry e, VertexConsumer vc, float x, float y, float z, int c) {
        vc.vertex(e, x, y, z).color(c).texture(0.5F, 0.5F)
                .overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(0, 1, 0);
    }

    private static VertexConsumer solid(VertexConsumerProvider c) {
        return c.getBuffer(RenderLayers.entityTranslucentEmissive(Cosmetics.WHITE));
    }

    private static void spot(MatrixStack m, VertexConsumerProvider c, Quaternionf look, float x, float y, float z, float half, int color) {
        if (half > 0.5F && color >>> 24 > 2) {
            KillEffect.lightSpot(m, c, look, x, y, z, half, color);
        }
    }

    // ------------------------------------------------------------------ shapes

    /** the four corners around p and then around q, for a square bar from p to q */
    private static Vector3f[] corners(float ax, float ay, float az, float bx, float by, float bz, float h) {
        Vector3f d = new Vector3f(bx - ax, by - ay, bz - az).normalize();
        Vector3f u = (Math.abs(d.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0)).cross(d).normalize();
        Vector3f v = new Vector3f(d).cross(u);
        Vector3f[] out = new Vector3f[8];
        for (int i = 0; i < 4; i++) {
            float su = i == 0 || i == 3 ? -h : h, sv = i < 2 ? -h : h;
            float ox = u.x * su + v.x * sv, oy = u.y * su + v.y * sv, oz = u.z * su + v.z * sv;
            out[i] = new Vector3f(ax + ox, ay + oy, az + oz);
            out[i + 4] = new Vector3f(bx + ox, by + oy, bz + oz);
        }
        return out;
    }

    /** a bar of light without end caps, so the pieces of a bolt do not glow double where they meet */
    private static void bar(VertexConsumer b, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz, float h, int c) {
        if (c >>> 24 < 3) {
            return;
        }
        Vector3f[] p = corners(ax, ay, az, bx, by, bz, h);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            tri(b, m, p[i], p[j], p[j + 4], c);
            tri(b, m, p[i], p[j + 4], p[i + 4], c);
        }
    }

    private static void tri(VertexConsumer b, Matrix4f m, Vector3f p, Vector3f q, Vector3f r, int c) {
        b.vertex(m, p.x, p.y, p.z).color(c);
        b.vertex(m, q.x, q.y, q.z).color(c);
        b.vertex(m, r.x, r.y, r.z).color(c);
    }

    private static void solidBar(MatrixStack.Entry e, VertexConsumer vc, float[] from, float[] to, float h, int c) {
        Vector3f[] p = corners(from[0], from[1], from[2], to[0], to[1], to[2], h);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            for (Vector3f q : new Vector3f[]{p[i], p[j], p[j + 4], p[i + 4]}) {
                corner(e, vc, q.x, q.y, q.z, c);
            }
        }
    }

    /** a flat ring of light over the ground, seen from above and below */
    private static void ring(VertexConsumer b, Matrix4f m, float y, float r0, float r1, int c) {
        if (c >>> 24 < 3 || r1 <= 0) {
            return;
        }
        r0 = Math.max(0, r0);
        int seg = 40;
        for (int i = 0; i < seg; i++) {
            float a0 = TAU * i / seg, a1 = TAU * (i + 1) / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            Vector3f p = new Vector3f(c0 * r0, y, s0 * r0), q = new Vector3f(c1 * r0, y, s1 * r0);
            Vector3f r = new Vector3f(c1 * r1, y, s1 * r1), s = new Vector3f(c0 * r1, y, s0 * r1);
            tri(b, m, p, q, r, c);
            tri(b, m, p, r, s, c);
            tri(b, m, r, q, p, c);
            tri(b, m, s, r, p, c);
        }
    }

    // ------------------------------------------------------------------ numbers

    /** how bright a bolt is: on, a short flicker, on again, gone */
    private static float flick(float s) {
        return s < 0.09F ? 1 : s < 0.13F ? 0.35F : s < 0.3F ? 1 : clamp(1 - (s - 0.3F) / 0.22F);
    }

    /** always the same "random" number (0-1) for the same pair, so a bolt keeps its shape between frames */
    private static float rnd(int a, int b) {
        double v = Math.sin(a * 127.1 + b * 311.7) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    private static float clamp(float x) {
        return Math.max(0, Math.min(1, x));
    }

    private static float outCubic(float x) {
        float k = 1 - clamp(x);
        return 1 - k * k * k;
    }

    private static int argb(float alpha, int rgb) {
        return Math.round(clamp(alpha) * 255) << 24 | rgb & 0xFFFFFF;
    }
}
