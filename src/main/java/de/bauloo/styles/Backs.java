package de.bauloo.styles;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;

/**
 * The small animated things for the back: twin katanas, spell book, soul lantern, penguin pack.
 * Same numbers as the mockup (mockups/cosmetics/minis.js, pose()): skin pixels, y up, feet at 0, the outside is -z.
 * Everything repeats every 6 seconds.
 */
final class Backs extends Posed {

    private Backs(MatrixStack m, OrderedRenderCommandQueue queue, int light, String name, float age, float walk) {
        super(m, queue, light, name, age, walk);
    }

    /** Draws it; false when the key is none of these. */
    static boolean draw(MatrixStack m, OrderedRenderCommandQueue queue, int light, String key, float age, float walk) {
        Backs b = new Backs(m, queue, light, key, age, walk);
        switch (key) {
            case "twin_katanas" -> b.katanas();
            case "spell_book" -> b.book();
            case "soul_lantern" -> b.lantern();
            case "penguin_pack" -> b.penguin();
            default -> {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ the things

    /** One after the other slides out a hand wide, its blade glows, then it snaps back with a flash. */
    private void katanas() {
        for (int n = 0; n < 2; n++) {
            int side = n == 0 ? 1 : -1;
            int glow = n == 0 ? 0xFF8A5C : 0x58D0FF;
            float q = frac(t / 6 + n * 0.5F) * 6;
            float pull = q < 0.5F ? ease(q / 0.5F) : q < 1.5F ? 1 : q < 1.62F ? 1 - (q - 1.5F) / 0.12F : 0;
            float flash = q > 1.58F && q < 2.1F ? 1 - (q - 1.58F) / 0.52F : 0;
            float jolt = sin(flash * 14) * flash * 0.25F;
            at(side * 2.4F, 20.6F, -3.3F - n * 1.1F, 0, 0, side * -0.72F);
            at(0, jolt, 0, 0, 0, 0);
            part("sheath" + n);
            // a light runs down the sheath, and a fast one after the snap
            for (int k = 0; k < 6; k++) {
                float wave = (float) Math.pow(0.5F + 0.5F * sin(t * TAU / 3 - k * 0.9F + n * 2), 3);
                float burst = flash > 0 ? Math.max(0, 1 - Math.abs((1 - flash) * 6 - k) * 0.5F) : 0;
                part("rune" + n + k, grey(0.25F + 0.75F * Math.max(wave, burst)));
            }
            // the ribbon: four loose pieces, each hangs on the one before
            for (int k = 0; k < 4; k++) {
                at(k == 0 ? -1.2F : 0, k == 0 ? 2 : -1.5F, k == 0 ? 0.5F : 0, sin(t * TAU / 2 - k * 0.9F) * 0.12F, 0,
                        sin(t * TAU / 3 - k * 0.8F + n) * (0.28F + 0.1F * walk) + side * 0.18F);
                part("tie" + n);
            }
            for (int k = 0; k < 5; k++) {
                m.pop();
            }
            at(0, pull * 5.6F + jolt, 0, 0, 0, 0);
            part("grip" + n);
            if (pull > 0.02F) {
                part("blade" + n, 0, 0, -0.1F, 0, 0, 0, 1);
            }
            m.pop();
            if (flash > 0) {
                spot(0, 3.2F, -1.5F, 13 * flash + 3, glow, 0.8F * flash);
            } else if (pull > 0.5F) {
                spot(0, 5.6F, -1, 8, glow, 0.3F);
            }
            m.pop();
        }
    }

    /** Floats, turns a page every two seconds, sparks rise from it. */
    private void book() {
        float open = 0.24F;
        at(0, 18.4F + sin(t * TAU / 3) * 0.45F, -4.1F, 0.12F, sin(t * TAU / 6) * 0.1F, sin(t * TAU / 6 + 1) * 0.05F);
        part("spine", 0, 0, 0.1F, 0, 0, 0, 1);
        for (int side = 1; side >= -1; side -= 2) {
            at(0, 0, 0, 0, side * open, 0);
            m.push();
            m.scale(side, 1, 1);
            part("cover");
            part("page", 0.2F, 0, -0.75F, 0, 0, 0, 1);
            m.pop();
            at(side > 0 ? 0.2F : -4.6F, 0, -0.75F, 0, 0, 0);
            part(side > 0 ? "ink0" : "ink1", grey(0.75F + 0.25F * sin(t * TAU / 1.5F)));
            m.pop();
            m.pop();
        }
        float turn = frac(t / 2) / 0.55F;
        if (turn < 1) {
            at(0, 0, -0.8F, 0, open + 0.04F + ease(turn) * ((float) Math.PI - 2 * open - 0.08F), 0);
            part("page", 0.1F, 0, 0, 0, 0, 0, 1);
            m.pop();
        }
        for (int i = 0; i < 9; i++) {
            float p = frac(t / 3 + i * 0.618F);
            part("spark", (rnd(i, 1) - 0.5F) * 9 + sin(t * TAU / 3 + i) * 0.6F, -2 + p * 10, -1.6F - rnd(i, 2) * 2,
                    p * 3, p * 5, 0, Math.max(0.01F, 1.3F * sin(p * (float) Math.PI)));
        }
        spot(0, 0, -2, 15, 0x8A4DFF, 0.28F + 0.08F * sin(t * TAU / 1.5F));
        m.pop();
    }

    /** Swings on its hook (more while you walk); the flame flickers and lets small lights go. */
    private void lantern() {
        part("hook", 0, 23.6F, -2.5F, 0, 0, 0, 1);
        at(0, 23, -5.4F, sin(t * TAU / 3 + 1) * 0.07F, 0, sin(t * TAU / 2) * (0.2F + 0.1F * walk));
        part("body");
        part("f" + (int) (t * 8) % 3, 0, -8.2F, 0, 0, 0, 0, 0.92F + 0.1F * sin(t * TAU * 2.5F) * sin(t * TAU));
        spot(0, -5.8F, -1, 15 + sin(t * TAU * 2) * 1.2F, 0x2AD4FF, 0.5F);
        m.pop();
        for (int i = 0; i < 4; i++) {
            float p = frac(t / 3 + i / 4F);
            part("wisp", sin(p * 7 + i * 2) * 1.8F, 18 + p * 9, -5.6F + sin(p * 5 + i), 0, p * 4, 0,
                    Math.max(0.01F, 1.9F * (1 - p) * ease(p * 5)));
        }
    }

    /** Waves, looks left and right, blinks, and hops with every step. */
    private void penguin() {
        float hop = Math.abs(sin(t * TAU / 1.5F)) * (0.35F + 0.35F * walk);
        float look = t < 1.6F ? 0 : t < 2 ? ease((t - 1.6F) / 0.4F) : t < 3 ? 1 : t < 3.5F ? 1 - 2 * ease((t - 3) / 0.5F)
                : t < 4.3F ? -1 : t < 4.7F ? -1 + ease((t - 4.3F) / 0.4F) : 0;
        // the wing goes up before the wave and down after it
        float wave = t > 4.8F ? ease((t - 4.8F) / 0.3F) : t < 1.3F ? 1 : 1 - ease((t - 1.3F) / 0.3F);
        boolean blink = frac(t / 2) > 0.95F;
        at(0, 12.2F, -2.1F, sin(t * TAU / 3) * 0.015F, 0, 0);
        part("pack");
        at(0, 1.8F + hop, -1.8F, 0, 0, sin(t * TAU / 1.5F) * 0.04F);
        part("body");
        at(0, 6.2F, -0.2F, 0, look * 0.75F, sin(t * TAU / 3) * 0.06F);
        part("head");
        part(blink ? "shut" : "eyes", 0, 0, -0.06F, 0, 0, 0, 1);
        m.pop();
        float rest = 0.45F + hop * 0.5F;
        part("wing", 2.3F, 5.2F, -0.3F, 0, 0, rest, 1);
        part("wing", -2.3F, 5.2F, -0.3F, 0, 0, -rest + wave * (-2.35F + sin(t * TAU * 2) * 0.35F + rest), 1);
        m.pop();
        m.pop();
    }
}
