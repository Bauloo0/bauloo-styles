package de.bauloo.styles;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/**
 * Base of the animated cosmetics made of voxel parts (Backs, Heads): draws parts and light spots at a pose.
 * Same numbers as the mockups (mockups/cosmetics): skin pixels, y up, feet at 0. Everything repeats every 6 seconds.
 */
abstract class Posed {

    static final float TAU = (float) Math.PI * 2;
    static final float PX = 1 / 16F;
    static final int WHITE = 0xFFFFFFFF;

    final MatrixStack m;
    final OrderedRenderCommandQueue queue;
    final int light;
    final String name;
    final float t;
    /** how fast the player walks, 0 to 1 */
    final float walk;

    Posed(MatrixStack m, OrderedRenderCommandQueue queue, int light, String name, float age, float walk) {
        this.m = m;
        this.queue = queue;
        this.light = light;
        this.name = name;
        this.t = age % 120 / 20;
        this.walk = Math.max(0, Math.min(1, walk));
    }

    // ------------------------------------------------------------------ helpers

    static float sin(float x) {
        return (float) Math.sin(x);
    }

    static float ease(float x) {
        return x <= 0 ? 0 : x >= 1 ? 1 : x * x * (3 - 2 * x);
    }

    static float frac(float x) {
        return x - (float) Math.floor(x);
    }

    /** a fixed random number from 0 to 1 */
    static float rnd(int i, int k) {
        return frac(sin(i * 12.9898F + k * 78.233F) * 437.5453F);
    }

    /** Opens a child space; close it with {@link MatrixStack#pop()}. */
    final void at(float x, float y, float z, float rx, float ry, float rz) {
        m.push();
        m.translate(x * PX, y * PX, z * PX);
        if (rx != 0) {
            m.multiply(RotationAxis.POSITIVE_X.rotation(rx));
        }
        if (ry != 0) {
            m.multiply(RotationAxis.POSITIVE_Y.rotation(ry));
        }
        if (rz != 0) {
            m.multiply(RotationAxis.POSITIVE_Z.rotation(rz));
        }
    }

    final void part(String part, int color) {
        CosmeticsFeature.model(m, queue, light, name, part, color, 1);
    }

    final void part(String part) {
        part(part, WHITE);
    }

    final void part(String part, float x, float y, float z, float rx, float ry, float rz, float scale) {
        at(x, y, z, rx, ry, rz);
        if (scale != 1) {
            m.scale(scale, scale, scale);
        }
        part(part);
        m.pop();
    }

    static int grey(float b) {
        int v = Math.max(0, Math.min(255, Math.round(b * 255)));
        return 0xFF000000 | v << 16 | v << 8 | v;
    }

    final void spot(float x, float y, float z, float size, int rgb, float alpha) {
        CosmeticsFeature.spot(m, queue, x, y, z, size / 2, Math.max(0, Math.min(255, Math.round(alpha * 255))) << 24 | rgb);
    }
}
