package de.bauloo.styles;

import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;

/**
 * Auras and heads that go with the scene capes: crow flock, red storm, autumn wind, storm cloud, kitsune mask, moon kabuto.
 * Same numbers as the mockup (mockups/cosmetics/set3.js, pose()): skin pixels, y up, feet at 0, the face looks to +z.
 * The pose runs once per pass and every pass is a single draw call, however many pieces fly around.
 */
final class Scenes extends Posed {

    private enum Pass { LIGHTS, SOLID, SOFT }

    private static final float PI = (float) Math.PI;
    private static final float[] STRIKES = {2.5F, 0.3F, 4.3F, 1.5F, 5.4F};

    private final Pass pass;
    private final VoxModels.Model model;
    private final VertexConsumer out;

    private Scenes(MatrixStack m, OrderedRenderCommandQueue queue, int light, String name, float age, Pass pass,
                   VoxModels.Model model, VertexConsumer out) {
        super(m, queue, light, name, age, 0);
        this.pass = pass;
        this.model = model;
        this.out = out;
    }

    static boolean has(String key) {
        return switch (key) {
            case "crow_flock", "red_storm", "autumn_wind", "storm_cloud", "kitsune_mask", "moon_kabuto" -> true;
            default -> false;
        };
    }

    /** the matrices: y up, the feet at 0 */
    static void draw(MatrixStack m, OrderedRenderCommandQueue queue, int light, String key, float age) {
        VoxModels.Model model = VoxModels.get(key);
        if (model == null) {
            return;
        }
        new Scenes(m, queue, light, key, age, Pass.LIGHTS, model, null).pose();
        queue.submitCustom(m, RenderLayers.entityCutoutNoCull(model.texture()), (e, vc) ->
                new Scenes(Auras.from(e), null, light, key, age, Pass.SOLID, model, vc).pose());
        if ("red_storm".equals(key) || "autumn_wind".equals(key)) {
            queue.submitCustom(m, RenderLayers.entityTranslucentEmissive(model.texture()), (e, vc) ->
                    new Scenes(Auras.from(e), null, light, key, age, Pass.SOFT, model, vc).pose());
        }
    }

    private void pose() {
        switch (name) {
            case "crow_flock" -> crows();
            case "red_storm" -> storm();
            case "autumn_wind" -> autumn();
            case "storm_cloud" -> cloud();
            case "kitsune_mask" -> kitsune();
            case "moon_kabuto" -> kabuto();
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private static float cos(float x) {
        return (float) Math.cos(x);
    }

    private void put(String part) {
        VoxModels.Part p = pass == Pass.SOLID ? model.part(part) : null;
        if (p != null) {
            VoxModels.quads(m.peek(), out, p.solid(), PX, WHITE, light);
            VoxModels.glow(m.peek(), out, p.glow(), PX, WHITE);
        }
    }

    private void put(String part, float x, float y, float z, float rx, float ry, float rz, float scale) {
        if (pass == Pass.SOLID && scale > 0.02F) {
            at(x, y, z, rx, ry, rz);
            m.scale(scale, scale, scale);
            put(part);
            m.pop();
        }
    }

    /** a see-through glowing part */
    private void soft(String part, float x, float y, float z, float rx, float ry, float rz, float scale, float alpha) {
        VoxModels.Part p = pass == Pass.SOFT && alpha > 0.02F ? model.part(part) : null;
        if (p != null) {
            at(x, y, z, rx, ry, rz);
            m.scale(scale, scale, scale);
            VoxModels.glow(m.peek(), out, p.glow(), PX, Math.round(Math.min(1, alpha) * 255) << 24 | 0xFFFFFF);
            m.pop();
        }
    }

    private void shine(float x, float y, float z, float size, int rgb, float alpha) {
        if (pass == Pass.LIGHTS) {
            spot(x, y, z, size, rgb, alpha);
        }
    }

    // ------------------------------------------------------------------ auras

    /** Six crows circle around you, now and then one glides; feathers come down. */
    private void crows() {
        for (int i = 0; i < 6; i++) {
            float a = i * 1.047F + (i % 2 == 1 ? 0.4F : 0) + t * TAU / 6;
            float r = 13.5F + i % 3 * 1.8F + sin(t * TAU / 3 + i) * 0.8F;
            float beat = sin(t * TAU / 3 + i * 2.1F) > 0.45F ? 0.12F : sin(t * TAU * 2 + i * 1.3F) * 0.75F;
            at(cos(a) * r, 9 + i * 5.2F + sin(t * TAU / 3 + i * 1.7F) * 1.8F, sin(a) * r, 0, -a, 0.38F);
            put("body");
            for (int side = 1; side >= -1; side -= 2) {
                m.push();
                m.scale(side, 1, 1);
                put("wing", 0.5F, 0.5F, 0.4F, 0, 0, beat, 1);
                m.pop();
            }
            m.pop();
        }
        for (int i = 0; i < 9; i++) {
            float q = frac(t / 6 + i * 0.618F), a = i * 2.4F + q * 2, r = 9 + i % 4;
            put("feather", cos(a) * r, 36 - q * 35, sin(a) * r, sin(q * 14 + i) * 0.8F, q * 7 + i, 0.3F, Math.min(1, sin(q * PI) * 3));
        }
    }

    /** Small lightning jumps around the body; every 1.2 seconds a red bolt strikes next to you. */
    private void storm() {
        int f = (int) (t * 12 + 0.001F);
        shine(0, 1, 0, 34, 0xFF2036, 0.12F);
        for (int i = 0; i < 5; i++) {
            int g = f + i * 7;
            if (rnd(g, i + 11) < 0.35F) {
                continue;
            }
            float a = rnd(g >> 1, i + 22) * TAU;
            at(cos(a) * 8.4F, 4 + rnd(g >> 1, i + 33) * 28, sin(a) * 8.4F, 0, -a - PI / 2, (rnd(g, i + 44) - 0.5F) * 1.2F);
            put("a" + g % 6, -3.6F, 0, 0, 0, 0, 0, 1);
            m.pop();
        }
        for (int i = 0; i < 16; i++) {
            float p = frac(t / 2 + i * 0.618F), a = rnd(i, 5) * TAU + p, r = 8 + rnd(i, 6) * 4;
            put(i % 3 != 0 ? "spark" : "spark2", cos(a) * r, p * 34, sin(a) * r, p * 6, p * 4, 0, 1.2F * sin(p * PI));
        }
        for (int i = 0; i < STRIKES.length; i++) {
            float q = t - i * 1.2F, x = cos(STRIKES[i]) * 12, z = sin(STRIKES[i]) * 10;
            if (q < 0 || q > 1.1F) {
                continue;
            }
            float fade = q < 0.34F ? 1 : 1 - (q - 0.34F) / 0.76F;
            if (q < 0.09F || q > 0.15F && q < 0.34F) {
                put("b" + i % 4, x, 0, z, 0, i, 0, 1);
                shine(x, 20, z, 34, 0xFF2036, 0.35F);
            }
            soft("crack", x, 0.2F, z, 0, i, 0, 1.1F, fade);
            shine(x, 1, z, 14, 0xFF2036, 0.75F * fade);
            for (int k = 0; k < 9; k++) {
                float b = k * 2.4F, p = q / 1.1F;
                put(k % 2 == 1 ? "spark" : "spark2", x + cos(b) * p * 5, 0.5F + sin(p * PI) * (2.5F + rnd(k, i + 3) * 4),
                        z + sin(b) * p * 5, p * 5, b, 0, 1 - p);
            }
        }
    }

    /** Maple leaves spiral up in the wind, thin gusts curve around you. */
    private void autumn() {
        for (int i = 0; i < 4; i++) {
            soft("arc", 0, 3 + i * 7 + sin(t * TAU / 6 + i) * 1.5F, 0, i % 2 == 1 ? 0.12F : -0.1F, -t * TAU / 3 + i * 1.9F, 0,
                    0.86F + 0.1F * (i % 2), 0.55F * (0.5F + 0.5F * sin(t * TAU / 3 + i * 1.6F)));
        }
        for (int i = 0; i < 40; i++) {
            float q = frac(t / 6 + i / 40F), a = i * 2.714F - q * TAU * 2;
            float r = 8.6F + 5.4F * sin(q * PI) + (rnd(i, 1) - 0.5F) * 3;
            put("l" + i % 3, cos(a) * r, 1 + q * 36 + sin(q * 20 + i), sin(a) * r, q * 13 + i, a, q * 9 + i,
                    (0.85F + rnd(i, 4) * 0.45F) * Math.min(1, sin(q * PI) * 4));
        }
    }

    // ------------------------------------------------------------------ heads

    /** It rains on you (not in front of the face); every three seconds a red bolt. */
    private void cloud() {
        float y = 37.6F + sin(t * TAU / 3) * 0.5F;
        put("cloud", sin(t * TAU / 6) * 0.4F, y, 0, 0, sin(t * TAU / 6) * 0.1F, 0, 1);
        float q0 = t % 3 - 0.7F;
        if (q0 >= 0 && q0 < 0.1F || q0 > 0.18F && q0 < 0.42F) {
            int side = t < 3 ? 1 : -1;
            put("bolt", side * 5.2F, y - 0.6F, side, 0, side * 0.3F, 0, 1.15F);
            shine(side * 5, y, 1, 15, 0xFF2A3D, 0.6F);
            shine(0, y + 2, 0, 20, 0xFF5A64, 0.3F);
        }
        for (int i = 0; i < 38; i++) {
            float q = frac(t / 1.5F + i * 0.618F), a = rnd(i, 7) * TAU, r = 5.2F + rnd(i, 1) * 2;
            float x = cos(a) * r * 1.05F, z = sin(a) * r * 0.9F;
            if (z <= 4 || Math.abs(x) >= 4) {
                put("rain", x, y - 1.2F - q * 13, z, 0, 0, 0, Math.min(1, (1 - q) * 5));
            }
        }
    }

    /** The mask sits at the side of the head, the face stays free; three blue spirit flames circle above. */
    private void kitsune() {
        put("cord", 0, 28.4F, 0, 0, 0, 0, 1);
        at(4.4F, 30.2F, 1.6F, 0, 0.86F, 0);
        put("mask", 0, 0, 0.2F, -0.14F, 0, -0.2F, 0.84F);
        m.pop();
        for (int s = 0; s < 2; s++) {
            put("tas", 4.9F, 27.8F, -3.4F - s * 1.1F, sin(t * TAU / 3 - s) * 0.14F, 0, 0.1F + sin(t * TAU / 2 - s * 0.8F) * 0.1F,
                    s == 1 ? 0.85F : 1);
        }
        for (int k = 0; k < 3; k++) {
            float a = k / 3F * TAU + t * TAU / 6, x = cos(a) * 8.6F, z = sin(a) * 8.6F, y = 35 + sin(t * TAU / 3 + k * 2) * 0.8F;
            shine(x, y, z, 5, 0x4FB0FF, 0.55F);
            for (int i = 0; i < 7; i++) {
                float q = frac(t * 1.5F + i / 7F + k * 0.2F);
                put(i % 2 == 1 ? "flame" : "flame2", x + sin(q * 8 + i) * 0.4F, y - 0.6F + q * 2.6F, z, q * 3, q * 4, 0, 1.9F * (1 - q));
            }
        }
    }

    /** A glint runs along the golden moon every three seconds. */
    private void kabuto() {
        put("bowl", 0, 29.2F, 0, 0, 0, 0, 1);
        put("neck", 0, 29.4F, -0.2F, 0, 0, 0, 1);
        at(0, 38.3F, 6.2F, -0.1F, 0, 0);
        put("moon");
        shine(0, -2, 0.6F, 15, 0xFFD25E, 0.13F + 0.06F * sin(t * TAU / 3));
        float q = t % 3 / 0.9F;
        if (q < 1) {
            float a = PI + 0.15F + q * (PI - 0.3F), x = cos(a) * 6.6F, y = sin(a) * 6.6F;
            put("glint", x, y, 1, 0, 0, q * 2, 1.5F * sin(q * PI));
            shine(x, y, 1, 6, 0xFFF3C4, 0.7F * sin(q * PI));
        }
        m.pop();
    }
}
