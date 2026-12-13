package de.bauloo.styles;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;

/**
 * The animated heads: demon horns, blood crown, thunder crown, shadow flame, rune circle.
 * Same numbers as the mockup (mockups/cosmetics/heads.js, pose()): the top of the head is y 32, the face looks to +z.
 * Nothing hangs in front of the face.
 */
final class Heads extends Posed {

    private static final float PI = (float) Math.PI;
    /** where the flames stand on the head: x, z, size */
    private static final float[][] FLAMES = {{0, -0.6F, 1.15F}, {2.3F, 1.6F, 0.72F}, {-2.4F, 1.5F, 0.8F}, {2.5F, -2.3F, 0.92F},
            {-2.5F, -2.4F, 0.86F}, {0.2F, 3.1F, 0.5F}, {0, -3.7F, 0.82F}, {3.8F, -0.3F, 0.58F}, {-3.8F, -0.4F, 0.62F},
            {3.6F, 3.4F, 0.42F}, {-3.6F, 3.4F, 0.45F}, {1.3F, 0.6F, 0.95F}, {-1.4F, 0.2F, 0.9F}};

    private Heads(MatrixStack m, OrderedRenderCommandQueue queue, int light, String name, float age) {
        super(m, queue, light, name, age, 0);
    }

    /** Draws it, the matrix stands at the neck (y 24); false when the key is none of these. */
    static boolean draw(MatrixStack m, OrderedRenderCommandQueue queue, int light, String key, float age) {
        Heads h = new Heads(m, queue, light, key, age);
        h.at(0, -24, 0, 0, 0, 0);
        boolean known = true;
        switch (key) {
            case "demon_horns" -> h.horns();
            case "blood_crown" -> h.blood();
            case "thunder_crown" -> h.thunder();
            case "shadow_flame" -> h.flame();
            case "rune_circle" -> h.runes();
            default -> known = false;
        }
        m.pop();
        return known;
    }

    private static float cos(float x) {
        return (float) Math.cos(x);
    }

    /** a part with its own brightness (0 to 1) */
    private void lit(String part, float scale, float bright) {
        m.push();
        m.scale(scale, scale, scale);
        part(part, grey(bright));
        m.pop();
    }

    /** a small loose piece (ember, drop, ash) */
    private void bit(String part, float x, float y, float z, float turn, float turn2, float scale) {
        if (scale > 0.02F) {
            part(part, x, y, z, turn, turn2, 0, scale);
        }
    }

    // ------------------------------------------------------------------ the heads

    /** Black stone; the lava in the cracks breathes, embers rise. */
    private void horns() {
        float p = 0.55F + 0.45F * sin(t * TAU / 2);
        for (int side = 1; side >= -1; side -= 2) {
            m.push();
            m.scale(side, 1, 1);
            at(2.1F, 30.9F, 0.6F, 0, 0, -0.12F);
            part("horn");
            lit("lava", 1.01F, 0.4F + 0.6F * p);
            m.pop();
            m.pop();
            spot(side * 5, 35, 0, 12, 0xFF5A1A, 0.12F + 0.2F * p);
        }
        for (int i = 0; i < 12; i++) {
            float q = frac(t / 3 + i * 0.618F);
            bit("ember", (i % 2 == 0 ? -1 : 1) * (3 + rnd(i, 1) * 3 + sin(q * 5 + i) * 0.5F), 33 + q * 9, (rnd(i, 2) - 0.5F) * 3,
                    q * 5, q * 3, 1.4F * sin(q * PI));
        }
    }

    /** Black iron; the red light in it beats like a heart. */
    private void blood() {
        float p = (float) Math.pow(0.5F + 0.5F * sin(t * TAU / 2), 2);
        at(0, 32, -0.2F, -0.1F, 0, 0);
        part("iron");
        lit("vein", 1.012F, 0.3F + 0.7F * p);
        spot(0, 2, 0, 22, 0xFF1A35, 0.14F + 0.3F * p);
        for (int i = 0; i < 14; i++) {
            float q = frac(t / 3 + i * 0.618F), a = rnd(i, 3) * TAU, r = 5.4F - q * 2;
            bit("drop", cos(a + q) * r, 3 + q * 9, sin(a + q) * r, q * 4, q * 2, 1.6F * sin(q * PI));
        }
        m.pop();
    }

    /** Metal shards float around the head, lightning jumps between their tips and now and then into the sky. */
    private void thunder() {
        int n = 6;
        int k = (int) (t * 12);
        for (int i = 0; i < n; i++) {
            float[] p = shard(i, n), q = shard(i + 1, n);
            at(p[0], p[1], p[2], 0, -p[3] + PI / 2, 0);
            at(0, 0, 0, 0.12F, 0, 0);
            part("shard");
            lit("gem", 1, rnd(k, i) > 0.3F ? 1 : 0.4F);
            m.pop();
            m.pop();
            if (rnd(k, i + 20) > 0.35F) {
                zap(p[0] * 1.02F, p[1] + 4.4F, p[2] * 1.02F, q[0] * 1.02F, q[1] + 4.4F, q[2] * 1.02F, k * 7 + i, 1.3F, 34, 0.13F,
                        rnd(k, i + 40) > 0.5F ? 0xE6F6FF : 0x7CC0FF);
            }
        }
        if (frac(t / 2) < 0.22F) {
            float[] p = shard((int) (t / 2) * 2 + 1, n);
            zap(p[0], p[1] + 4.6F, p[2], p[0] * 0.3F, 46.2F, p[2] * 0.3F, k * 5, 2.2F, 46, 0.17F, 0xE6F6FF);
            zap(p[0], p[1] + 4.6F, p[2], p[0] * 0.3F + 2.5F, 43.2F, p[2] * 0.3F, k * 9, 2, 38, 0.12F, 0x7CC0FF);
            spot(0, 40.2F, 0, 30, 0x4D9DFF, 0.5F);
        }
        spot(0, 36.2F, 0, 22, 0x4D9DFF, 0.2F + 0.1F * rnd(k, 1));
    }

    /** where shard i is right now: x, y, z and its angle */
    private float[] shard(int i, int n) {
        float a = i / (float) n * TAU + PI / 6 + t * TAU / 6;
        return new float[]{cos(a) * 5.5F, 33.2F + sin(t * TAU / 3 + i % n * 1.05F) * 0.35F, sin(a) * 5.5F, a};
    }

    /** a jagged line of small glowing cubes from a to b, drawn in one go; the same seed gives the same line */
    private void zap(float ax, float ay, float az, float bx, float by, float bz, int seed, float wild, int n, float half, int rgb) {
        queue.submitCustom(m, RenderLayers.entityCutoutNoCull(Cosmetics.WHITE), (e, vc) -> {
            for (int i = 0; i <= n; i++) {
                float u = i / (float) n, out = sin(u * PI) * wild * 2, f = u * 4.99F;
                int j = (int) f;
                f -= j;
                float[] off = new float[3];
                for (int d = 0; d < 3; d++) {
                    off[d] = ((rnd(seed + j, d + 5) - 0.5F) * (1 - f) + (rnd(seed + j + 1, d + 5) - 0.5F) * f) * out;
                }
                cube(e, vc, ax + (bx - ax) * u + off[0], ay + (by - ay) * u + off[1], az + (bz - az) * u + off[2], half, 0xFF000000 | rgb);
            }
        });
    }

    private static void cube(MatrixStack.Entry e, VertexConsumer vc, float x, float y, float z, float h, int c) {
        for (int axis = 0; axis < 3; axis++) {
            for (int side = -1; side <= 1; side += 2) {
                for (int k = 0; k < 4; k++) {
                    // the corners go round so that the face looks outwards
                    float u = (k == 0 || k == 3 ? -h : h) * side, v = k < 2 ? -h : h, w = h * side;
                    float px = axis == 0 ? w : axis == 1 ? v : u, py = axis == 0 ? u : axis == 1 ? w : v, pz = axis == 0 ? v : axis == 1 ? u : w;
                    vc.vertex(e, (x + px) * PX, (y + py) * PX, (z + pz) * PX).color(c).texture(0.5F, 0.5F)
                            .overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(0, 1, 0);
                }
            }
        }
    }

    /** The hair burns black and purple. */
    private void flame() {
        int k = (int) (t * 8);
        spot(0, 35, 0, 26, 0x8A2BFF, 0.38F + 0.06F * sin(t * TAU));
        for (int i = 0; i < FLAMES.length; i++) {
            float[] f = FLAMES[i];
            part("f" + (k + i * 3) % 4, f[0], 31.7F, f[1], -0.14F, i * 1.3F, 0, f[2] * (1 + 0.13F * sin(t * TAU * 1.5F + i * 2)));
        }
        for (int i = 0; i < 16; i++) {
            float q = frac(t / 3 * (i % 2 == 1 ? 1 : 2) + i * 0.618F), a = i * 2.4F, r = 3.5F - q * 1.5F;
            bit(i % 3 == 0 ? "dark" : "ash", cos(a) * r + sin(q * 6 + i) * 0.6F, 34 + q * 10, sin(a) * r - q * 2, q * 4, q * 6,
                    1.7F * sin(q * PI));
        }
    }

    /** Two rings turn against each other, the runes light up one after the other. */
    private void runes() {
        float lead = t % 3 / 3 * 12;
        at(0, 36.2F + sin(t * TAU / 3) * 0.35F, -0.4F, 0.5F, 0, 0.08F);
        at(0, 0, 0, 0, t * TAU / 6, 0);
        part("outer", grey(0.85F));
        for (int i = 0; i < 12; i++) {
            float a = i / 12F * TAU, b = Math.max(0.25F, 1 - (lead - i + 24) % 12 / 5);
            at(cos(a) * 5.6F, 0.05F, sin(a) * 5.6F, 0, -a - PI / 2, 0);
            lit("r" + i % 6, 1 + Math.max(0, b - 0.7F) * 0.7F, b);
            m.pop();
        }
        m.pop();
        at(0, 0.7F, 0, 0, -t * TAU / 3, 0);
        part("star", grey(0.95F));
        m.pop();
        spot(0, 0.3F, 0, 24, 0x1FE89A, 0.3F);
        for (int i = 0; i < 12; i++) {
            float p = frac(t / 2 + i * 0.618F), a = i * 2.4F, r = 2 + rnd(i, 5) * 4.4F;
            bit("up", cos(a) * r, p * 7, sin(a) * r, 0, 0, sin(p * PI) * 1.2F);
        }
        m.pop();
    }
}
