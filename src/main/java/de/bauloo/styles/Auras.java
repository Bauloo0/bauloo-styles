package de.bauloo.styles;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The auras around your own player: one clear motif each, no big glow (bauloo, 2026-12-12).
 * Units are skin pixels: y up, the feet at 0, the front at +z. Everything moves in loops of LOOP ticks.
 * Same motion as mockups/cosmetics/auras_mid.js.
 */
final class Auras {

    private static final float PX = 1 / 16.0F;
    private static final float TURN = (float) (Math.PI * 2);
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float LOOP = 110;

    private Auras() {
    }

    /** the matrices: y up, feet at 0, blocks */
    static void draw(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, float age, String key) {
        if (Scenes.has(key)) {
            Scenes.draw(matrices, queue, light, key, age);
            return;
        }
        float t = age % LOOP / LOOP;
        switch (key) {
            case "spirit_dragon" -> dragon(matrices, queue, light, t);
            case "lost_souls" -> souls(matrices, queue, t);
            case "cherry_petals" -> petals(matrices, queue, light, t);
            case "planets" -> planets(matrices, queue, light, t);
            case "snow" -> snow(matrices, queue, t);
            default -> {
            }
        }
    }

    /** a fixed random number 0..1 for item i */
    private static float rnd(int i, int n) {
        int h = i * 374761393 + n * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) >>> 1) / (float) Integer.MAX_VALUE;
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }

    private static float frac(float x) {
        return x - (float) Math.floor(x);
    }

    /** moves to a point (pixels) and turns the +z axis towards another one */
    private static void at(MatrixStack matrices, Vector3f p, Vector3f target) {
        Vector3f z = new Vector3f(target).sub(p).normalize();
        Vector3f x = new Vector3f(0, 1, 0).cross(z).normalize();
        Vector3f y = new Vector3f(z).cross(x);
        matrices.translate(p.x * PX, p.y * PX, p.z * PX);
        matrices.multiply(new Quaternionf().setFromNormalized(new Matrix3f(x, y, z)));
    }

    /** a fresh stack that starts at an entry, to draw many pieces in one go */
    static MatrixStack from(MatrixStack.Entry e) {
        MatrixStack m = new MatrixStack();
        m.peek().getPositionMatrix().set(e.getPositionMatrix());
        m.peek().getNormalMatrix().set(e.getNormalMatrix());
        return m;
    }

    // ------------------------------------------------------------------ Spirit Dragon

    private static final int SEGMENTS = 60;

    private static Vector3f dragonPath(float u, float t) {
        float a = -u * TURN * 1.55F - t * TURN + 1.9F;
        float r = 11.2F + sin(u * 9 - t * TURN * 2) * 0.5F;
        return new Vector3f(cos(a) * r, 5 + u * 20 + sin(u * 8 + t * TURN * 2) * 1.2F, sin(a) * r);
    }

    private static void dragon(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, float t) {
        VoxModels.Model model = VoxModels.get("spirit_dragon");
        if (model == null) {
            return;
        }
        queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(model.texture()), (e, vc) -> dragonParts(from(e), vc, model, light, t, false));
        queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(model.texture()), (e, vc) -> dragonParts(from(e), vc, model, light, t, true));
    }

    private static void dragonParts(MatrixStack m, VertexConsumer vc, VoxModels.Model model, int light, float t, boolean glow) {
        for (int i = 0; i <= SEGMENTS; i++) {
            boolean head = i == SEGMENTS;
            float u = head ? 0.972F : i / (float) SEGMENTS * 0.955F;
            // the body gets thicker from the tail on; every third piece has a fin
            String name = head ? "head" : (i % 3 == 0 && i > 6 ? "f" : "s") + Math.min(5, i / 4);
            VoxModels.Part part = model.part(name);
            if (part == null || (glow ? part.glow() : part.solid()).length == 0) {
                continue;
            }
            m.push();
            at(m, dragonPath(u, t), dragonPath(u + 0.004F, t));
            float size = (head ? 1.05F : 0.72F) * PX;
            if (glow) {
                VoxModels.glow(m.peek(), vc, part.glow(), size, 0xFFFFFFFF);
            } else {
                VoxModels.quads(m.peek(), vc, part.solid(), size, 0xFFFFFFFF, light);
            }
            m.pop();
        }
    }

    // ------------------------------------------------------------------ Lost Souls

    private static final int TRAIL = 22;

    private static Vector3f soulPath(int i, float t) {
        float a = t * TURN + i * TURN / 3;
        return new Vector3f(cos(a) * 12, 15 + (i == 0 ? 7 : i == 1 ? -6 : 1) + sin(a * 2 + i) * 2.5F, sin(a) * 12);
    }

    private static void souls(MatrixStack matrices, OrderedRenderCommandQueue queue, float t) {
        VoxModels.Model model = VoxModels.get("soul");
        VoxModels.Part skull = model == null ? null : model.part("main");
        if (skull == null) {
            return;
        }
        queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(model.texture()), (e, vc) -> {
            MatrixStack m = from(e);
            for (int i = 0; i < 3; i++) {
                m.push();
                at(m, soulPath(i, t), soulPath(i, t + 0.01F));
                VoxModels.glow(m.peek(), vc, skull.solid(), PX, 0xFFFFFFFF);
                m.pop();
            }
        });
        queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(model.texture()), (e, vc) -> {
            MatrixStack m = from(e);
            for (int i = 0; i < 3; i++) {
                m.push();
                at(m, soulPath(i, t), soulPath(i, t + 0.01F));
                VoxModels.glow(m.peek(), vc, skull.glow(), PX, 0xFFFFFFFF);
                m.pop();
            }
        });
        queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Cosmetics.WHITE), (e, vc) -> {
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < TRAIL; j++) {
                    Vector3f p = soulPath(i, t - 0.012F - j * 0.0062F);
                    float w = 1 - j / (float) TRAIL;
                    float n = frac(rnd(i * 50 + j, 3) + t * 6);
                    float s = (0.4F + 1.5F * w) * (1 - n * 0.4F) / 2;
                    int rgb = StylesTheme.mix(0xFFC9FBFF, 0xFF0B63D8, 1 - w) & 0xFFFFFF;
                    cube(e, vc, p.x + (rnd(i * 50 + j, 1) - 0.5F) * 1.8F, p.y + (rnd(i * 50 + j, 2) - 0.5F) * 1.8F + n * 1.2F,
                            p.z + (rnd(i * 50 + j, 4) - 0.5F) * 1.8F, s, 0xBF000000 | rgb);
                }
            }
        });
    }

    // ------------------------------------------------------------------ Cherry Petals

    private static final int[] PINKS = {0xFFFFC4D8, 0xFFFF9DC0, 0xFFFFE3EC};
    /** half a petal (the other half is mirrored): x, y, z */
    private static final float[][] PETAL = {{0, -1, 0}, {0.95F, 0.1F, 0.28F}, {0.45F, 1.1F, 0.1F}, {0, 0.75F, 0}};

    private static void petals(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, float t) {
        queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(Cosmetics.WHITE), (e, vc) -> {
            MatrixStack m = from(e);
            for (int i = 0; i < 90; i++) {
                float u = frac(i / 90F + t);
                float a = u * TURN * 2 + (rnd(i, 1) - 0.5F) * 0.5F;
                float r = 10.5F + (rnd(i, 2) - 0.5F) * 2.4F + u * 1.5F;
                float s = (0.72F + 0.35F * rnd(i, 7)) * Math.min(1, Math.min(u, 1 - u) * 9) * PX;
                m.push();
                m.translate(cos(a) * r * PX, (u * 35 + (rnd(i, 3) - 0.5F) * 2.6F) * PX, sin(a) * r * PX);
                m.multiply(new Quaternionf().rotationXYZ(rnd(i, 4) * 6 + t * TURN, rnd(i, 5) * 6 + t * TURN * (i % 2 == 0 ? 1 : -1), rnd(i, 6) * 6));
                MatrixStack.Entry p = m.peek();
                for (int side = 1; side >= -1; side -= 2) {
                    float[] q = new float[12];
                    for (int k = 0; k < 4; k++) {
                        q[k * 3] = PETAL[k][0] * side * s;
                        q[k * 3 + 1] = PETAL[k][1] * s;
                        q[k * 3 + 2] = PETAL[k][2] * s;
                    }
                    thin(p, vc, q, PINKS[i % 3], light);
                }
                m.pop();
            }
        });
    }

    // ------------------------------------------------------------------ Planets

    /** name, distance, turns per loop, start */
    private static final Object[][] PLANETS = {{"mars", 10.5F, 2, 0F}, {"earth", 14F, 1, 2.3F}, {"saturn", 18F, 1, 4.6F}};

    private static void planets(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, float t) {
        VoxModels.Model model = VoxModels.get("planets");
        if (model == null) {
            return;
        }
        matrices.push();
        matrices.translate(0, 16 * PX, 0);
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(0.26F));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(-0.16F));
        queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(model.texture()), (e, vc) -> {
            MatrixStack m = from(e);
            for (Object[] planet : PLANETS) {
                VoxModels.Part part = model.part((String) planet[0]);
                if (part == null) {
                    continue;
                }
                float a = (Float) planet[3] + t * TURN * (Integer) planet[2];
                float r = (Float) planet[1];
                m.push();
                m.translate(cos(a) * r * PX, 0, sin(a) * r * PX);
                m.multiply(RotationAxis.POSITIVE_Y.rotation(t * TURN * 2));
                VoxModels.quads(m.peek(), vc, part.solid(), PX, 0xFFFFFFFF, light);
                m.pop();
            }
        });
        // the thin lines they travel on
        queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Cosmetics.WHITE), (e, vc) -> {
            for (Object[] planet : PLANETS) {
                float r0 = ((Float) planet[1] - 0.12F) * PX, r1 = ((Float) planet[1] + 0.12F) * PX;
                for (int i = 0; i < 72; i++) {
                    float a0 = i / 72F * TURN, a1 = (i + 1) / 72F * TURN;
                    int c = 0x80AEBCFF;
                    vertex(e, vc, cos(a0) * r0, 0, sin(a0) * r0, c, FULL_BRIGHT, 0, 1, 0);
                    vertex(e, vc, cos(a0) * r1, 0, sin(a0) * r1, c, FULL_BRIGHT, 0, 1, 0);
                    vertex(e, vc, cos(a1) * r1, 0, sin(a1) * r1, c, FULL_BRIGHT, 0, 1, 0);
                    vertex(e, vc, cos(a1) * r0, 0, sin(a1) * r0, c, FULL_BRIGHT, 0, 1, 0);
                }
            }
        });
        matrices.pop();
    }

    // ------------------------------------------------------------------ Snow

    private static void snow(MatrixStack matrices, OrderedRenderCommandQueue queue, float t) {
        queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(Cosmetics.WHITE), (e, vc) -> {
            MatrixStack m = from(e);
            for (int i = 0; i < 68; i++) {
                boolean flake = i < 24;
                float u = frac(rnd(i, 1) - t);
                float a = i * 2.4F + sin(t * TURN + i) * 0.18F;
                float r = 9.5F + rnd(i, 3) * 6.5F;
                float fade = Math.min(1, Math.min(u, 1 - u) * 8);
                float x = cos(a) * r, y = u * 37 - 1, z = sin(a) * r;
                if (!flake) {
                    cube(e, vc, x, y, z, 0.18F * fade, 0xFFFFFFFF);
                    continue;
                }
                m.push();
                m.translate(x * PX, y * PX, z * PX);
                m.multiply(new Quaternionf().rotationYXZ(0.28F + sin(t * TURN + i) * 0.5F + i, 0, t * TURN * (i % 2 == 0 ? 1 : -1) + i));
                flake(m.peek(), vc, (1 + 0.8F * rnd(i, 2)) * fade, i % 2 == 0);
                m.pop();
            }
        });
    }

    /** a six-armed snow crystal in the x-y plane */
    private static void flake(MatrixStack.Entry e, VertexConsumer vc, float r, boolean rich) {
        for (int i = 0; i < 6; i++) {
            float a = i * TURN / 6;
            float dx = cos(a), dy = sin(a);
            bar(e, vc, 0, 0, dx * r, dy * r, 0.13F);
            for (int k = 0; k < (rich ? 2 : 1); k++) {
                float from = r * (rich ? k == 0 ? 0.45F : 0.72F : 0.58F);
                float len = r * (rich ? k == 0 ? 0.42F : 0.28F : 0.38F);
                for (int side = -1; side <= 1; side += 2) {
                    float b = a + side * TURN / 6;
                    bar(e, vc, dx * from, dy * from, dx * from + cos(b) * len, dy * from + sin(b) * len, 0.10F);
                }
            }
        }
    }

    private static void bar(MatrixStack.Entry e, VertexConsumer vc, float x0, float y0, float x1, float y1, float half) {
        float l = (float) Math.hypot(x1 - x0, y1 - y0);
        if (l < 0.001F) {
            return;
        }
        float nx = -(y1 - y0) / l * half, ny = (x1 - x0) / l * half;
        int c = 0xFFEEFAFF;
        thin(e, vc, new float[]{(x0 + nx) * PX, (y0 + ny) * PX, 0, (x0 - nx) * PX, (y0 - ny) * PX, 0,
                (x1 - nx) * PX, (y1 - ny) * PX, 0, (x1 + nx) * PX, (y1 + ny) * PX, 0}, c, FULL_BRIGHT);
    }

    // ------------------------------------------------------------------ small parts

    private static final float[][] CUBE = {
            {-1, -1, 1, 1, -1, 1, 1, 1, 1, -1, 1, 1}, {1, -1, -1, -1, -1, -1, -1, 1, -1, 1, 1, -1},
            {1, -1, 1, 1, -1, -1, 1, 1, -1, 1, 1, 1}, {-1, -1, -1, -1, -1, 1, -1, 1, 1, -1, 1, -1},
            {-1, 1, 1, 1, 1, 1, 1, 1, -1, -1, 1, -1}, {-1, -1, -1, 1, -1, -1, 1, -1, 1, -1, -1, 1}};

    /**
     * A thin piece seen from both sides. The game darkens the back of a face, so in the world the corners go in the
     * order that shows its front to the camera (which is at 0, 0, 0 there).
     */
    private static void thin(MatrixStack.Entry e, VertexConsumer vc, float[] q, int color, int light) {
        boolean turn = false;
        if (!OutlinePreview.hideName) {
            Vector3f a = e.getPositionMatrix().transformPosition(new Vector3f(q[0], q[1], q[2]));
            Vector3f b = e.getPositionMatrix().transformPosition(new Vector3f(q[3], q[4], q[5])).sub(a);
            Vector3f c = e.getPositionMatrix().transformPosition(new Vector3f(q[6], q[7], q[8])).sub(a);
            turn = b.cross(c).dot(a) > 0;
        }
        for (int i = 0; i < 4; i++) {
            int k = (turn ? 3 - i : i) * 3;
            vertex(e, vc, q[k], q[k + 1], q[k + 2], color, light, 0, 1, 0);
        }
    }

    /** a glowing cube around a point (pixels) */
    private static void cube(MatrixStack.Entry e, VertexConsumer vc, float x, float y, float z, float half, int color) {
        for (float[] f : CUBE) {
            for (int i = 0; i < 12; i += 3) {
                vertex(e, vc, (x + f[i] * half) * PX, (y + f[i + 1] * half) * PX, (z + f[i + 2] * half) * PX, color, FULL_BRIGHT, 0, 1, 0);
            }
        }
    }

    /** the normal always points up, so both sides of thin things look the same */
    private static void vertex(MatrixStack.Entry e, VertexConsumer vc, float x, float y, float z, int color, int light, float nx, float ny, float nz) {
        vc.vertex(e, x, y, z).color(color).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(nx, ny, nz);
    }
}
