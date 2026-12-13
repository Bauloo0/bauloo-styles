package de.bauloo.styles;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import java.io.DataInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Our own 3D voxel models (wings, masks, kill effects): cosmetics/models/name.bvm, written by
 * mockups/cosmetics/export_mod.py. One texture with the soft shadows baked in, and as few quads as possible.
 * Units are skin pixels, y up, the front looks to +z.
 */
public final class VoxModels {

    /** quads: 12 corner values, 3 for the normal, then u0 v0 u1 v1; spots: x y z size r g b alpha */
    public record Part(float[][] solid, float[][] glow, float[][] spots) {
    }

    public record Model(Identifier texture, Map<String, Part> parts) {
        public Part part(String name) {
            return parts.get(name);
        }
    }

    private static final Map<String, Model> LOADED = new HashMap<>();

    private VoxModels() {
    }

    /** The model, loaded the first time it is asked for (render thread); null when it is broken. */
    public static Model get(String name) {
        if (LOADED.containsKey(name)) {
            return LOADED.get(name);
        }
        Model model = null;
        try (InputStream raw = VoxModels.class.getResourceAsStream("/assets/bauloo_styles/cosmetics/models/" + name + ".bvm")) {
            if (raw != null) {
                model = read(name, new DataInputStream(new java.io.BufferedInputStream(new GZIPInputStream(raw))));
            }
        } catch (Exception e) {
            BaulooStylesClient.LOGGER.warn("[Cosmetics] model {} could not be loaded: {}", name, e.toString());
        }
        LOADED.put(name, model);
        return model;
    }

    private static Model read(String name, DataInputStream in) throws java.io.IOException {
        float size = in.readInt();
        byte[] png = new byte[in.readInt()];
        in.readFully(png);
        Map<String, Part> parts = new HashMap<>();
        int partCount = in.readInt();
        for (int p = 0; p < partCount; p++) {
            String part = in.readUTF();
            java.util.List<float[]> solid = new java.util.ArrayList<>();
            java.util.List<float[]> glow = new java.util.ArrayList<>();
            int quads = in.readInt();
            for (int i = 0; i < quads; i++) {
                boolean glows = in.readByte() != 0;
                float[] q = new float[19];
                for (int k = 0; k < 15; k++) {
                    q[k] = in.readFloat();
                }
                // a hair inside the rectangle, so no neighbour colour shows at the edge
                q[15] = (in.readShort() + 0.02F) / size;
                q[16] = (in.readShort() + 0.02F) / size;
                q[17] = (in.readShort() - 0.02F) / size;
                q[18] = (in.readShort() - 0.02F) / size;
                (glows ? glow : solid).add(q);
            }
            float[][] spots = new float[in.readInt()][];
            for (int i = 0; i < spots.length; i++) {
                float x = in.readFloat(), y = in.readFloat(), z = in.readFloat(), s = in.readFloat();
                int rgb = in.readInt();
                spots[i] = new float[]{x, y, z, s, (rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, in.readFloat()};
            }
            parts.put(part, new Part(solid.toArray(new float[0][]), glow.toArray(new float[0][]), spots));
        }
        NativeImage image = NativeImage.read(png);
        Identifier id = Identifier.of(BaulooStylesClient.MOD_ID, "cosmetics/model_" + name);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(id::toString, image));
        return new Model(id, parts);
    }

    /** Writes the quads; scale turns skin pixels into blocks, color tints them (0xFFFFFFFF = as painted). */
    public static void quads(MatrixStack.Entry e, VertexConsumer vc, float[][] quads, float scale, int color, int light) {
        for (float[] q : quads) {
            for (int i = 0; i < 4; i++) {
                vc.vertex(e, q[i * 3] * scale, q[i * 3 + 1] * scale, q[i * 3 + 2] * scale).color(color)
                        .texture(i == 0 || i == 3 ? q[15] : q[17], i < 2 ? q[16] : q[18])
                        .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, q[12], q[13], q[14]);
            }
        }
    }

    /** The glowing quads: full bright and the same from every side, so the normal always points up. */
    public static void glow(MatrixStack.Entry e, VertexConsumer vc, float[][] quads, float scale, int color) {
        for (float[] q : quads) {
            for (int i = 0; i < 4; i++) {
                vc.vertex(e, q[i * 3] * scale, q[i * 3 + 1] * scale, q[i * 3 + 2] * scale).color(color)
                        .texture(i == 0 || i == 3 ? q[15] : q[17], i < 2 ? q[16] : q[18])
                        .overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(0, 1, 0);
            }
        }
    }

    private static final int RAYS = 14;
    /** how strong a spot is from its middle to its edge */
    private static final float[] RING = {0, 0.3F, 0.62F, 1};
    private static final float[] POWER = {1, 0.5F, 0.15F, 0};

    /** A soft light spot in the x-y plane around the origin, as triangles for RenderLayers.dragonRays()
     * (like lightning, but it hides nothing behind it). half = half its width. */
    public static void spot(MatrixStack.Entry e, VertexConsumer vc, float half, int color) {
        int rgb = color & 0xFFFFFF;
        int alpha = color >>> 24;
        for (int r = 0; r < 3; r++) {
            float in = RING[r] * half, out = RING[r + 1] * half;
            int inner = (int) (alpha * POWER[r]) << 24 | rgb, outer = (int) (alpha * POWER[r + 1]) << 24 | rgb;
            for (int i = 0; i < RAYS; i++) {
                double a0 = Math.PI * 2 * i / RAYS, a1 = Math.PI * 2 * (i + 1) / RAYS;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                vc.vertex(e, c0 * in, s0 * in, 0).color(inner);
                vc.vertex(e, c0 * out, s0 * out, 0).color(outer);
                vc.vertex(e, c1 * out, s1 * out, 0).color(outer);
                vc.vertex(e, c0 * in, s0 * in, 0).color(inner);
                vc.vertex(e, c1 * out, s1 * out, 0).color(outer);
                vc.vertex(e, c1 * in, s1 * in, 0).color(inner);
            }
        }
    }

    /** the colour of a stored light spot */
    public static int spotColor(float[] spot, float strength) {
        return Math.round(Math.min(1, spot[7] * strength) * 255) << 24 | (int) spot[4] << 16 | (int) spot[5] << 8 | (int) spot[6];
    }
}
