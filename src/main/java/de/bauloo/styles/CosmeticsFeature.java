package de.bauloo.styles;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/**
 * Draws the head cosmetic and the aura on your own player. Sizes below are in skin
 * pixels (1/16 block); in this model space y points down, the head sits at y -8..0 and the
 * feet at y 24.
 */
public class CosmeticsFeature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {

    private static final float PX = 1 / 16.0F;
    private static final int FULL_BRIGHT = 0xF000F0;

    public CosmeticsFeature(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || state.id != mc.player.getId() || state.invisible) {
            return;
        }
        // how fast you walk (0..1); the last two render arguments are the head turn, not the walk: using them
        // made the Santa hat fly apart when you turned your head (bauloo, 2026-12-03)
        limbNow = Math.max(0F, Math.min(1F, state.limbSwingAmplitude));
        bodyYawNow = state.bodyYaw;
        try {
            String head = Cosmetics.current(Cosmetics.Slot.HEAD);
            if (!"none".equals(head)) {
                head(matrices, queue, light, state, head);
            }
            String back = Cosmetics.current(Cosmetics.Slot.BACK);
            if (!"none".equals(back)) {
                back(matrices, queue, light, state, back);
            }
            String aura = Cosmetics.current(Cosmetics.Slot.AURA);
            if (!"none".equals(aura)) {
                matrices.push();
                standUp(matrices, 24);
                if (!OutlinePreview.hideName) {
                    // in the world it keeps its own direction when you turn around
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(state.bodyYaw));
                }
                Auras.draw(matrices, queue, light, state.age, aura);
                matrices.pop();
            }
        } catch (RuntimeException e) {
            // a cosmetic must never break the player rendering
        }
    }

    private static void vertex(MatrixStack.Entry entry, VertexConsumer vc, float x, float y, float z, float u, float v,
                               int color, int light, float nx, float ny, float nz) {
        vc.vertex(entry, x, y, z).color(color).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(entry, nx, ny, nz);
    }

    // ------------------------------------------------------------------ head

    private void head(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                      PlayerEntityRenderState state, String key) {
        matrices.push();
        getContextModel().head.applyTransform(matrices);
        switch (key) {
            case "halo" -> {
                float bob = (float) Math.sin(state.age * 0.08F) * 0.5F;
                matrices.translate(0, (-11.5F + bob) * PX, 0);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(state.age * 2));
                int c = 0xFF000000 | Cosmetics.color();
                queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Cosmetics.WHITE), (entry, vc) -> {
                    ring(entry, vc, 3.4F * PX, 4.6F * PX, 0, c, FULL_BRIGHT);
                    ring(entry, vc, 4.6F * PX, 5.6F * PX, 0, (0x50 << 24) | (c & 0xFFFFFF), FULL_BRIGHT);
                });
            }
            case "crown" -> queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(Cosmetics.WHITE), (entry, vc) -> {
                int gold = 0xFFFFC83C;
                int dark = 0xFFC88C1E;
                float r = 4.35F;
                // band around the head
                box(entry, vc, -r, -9.6F, -r, r, -8.0F, -r + 0.6F, gold, light);
                box(entry, vc, -r, -9.6F, r - 0.6F, r, -8.0F, r, gold, light);
                box(entry, vc, -r, -9.6F, -r, -r + 0.6F, -8.0F, r, gold, light);
                box(entry, vc, r - 0.6F, -9.6F, -r, r, -8.0F, r, gold, light);
                // points: corners and the middle of each side
                float[][] points = {{-r, -r}, {r - 0.9F, -r}, {-r, r - 0.9F}, {r - 0.9F, r - 0.9F},
                        {-0.45F, -r}, {-0.45F, r - 0.9F}, {-r, -0.45F}, {r - 0.9F, -0.45F}};
                for (float[] p : points) {
                    box(entry, vc, p[0], -11.4F, p[1], p[0] + 0.9F, -9.6F, p[1] + 0.9F, dark, light);
                }
                // gems on the front and back
                box(entry, vc, -0.6F, -9.2F, -r - 0.2F, 0.6F, -8.4F, -r + 0.2F, 0xFFE0305A, light);
                box(entry, vc, -0.6F, -9.2F, r - 0.2F, 0.6F, -8.4F, r + 0.2F, 0xFF4AA0FF, light);
            });
            case "horns" -> queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(Cosmetics.WHITE), (entry, vc) -> {
                for (int side = -1; side <= 1; side += 2) {
                    float[][] parts = {{3.0F, -8.4F, 1.8F}, {3.7F, -9.9F, 1.4F}, {4.5F, -11.2F, 1.1F}, {5.4F, -12.2F, 0.8F}, {6.2F, -12.8F, 0.5F}};
                    for (int i = 0; i < parts.length; i++) {
                        float[] p = parts[i];
                        float h = p[2] / 2;
                        int col = 0xFF000000 | StylesTheme.mix(0xFF8A1424, 0xFF1E0408, i / (float) (parts.length - 1));
                        box(entry, vc, side * p[0] - h, p[1] - h, -1.5F - h, side * p[0] + h, p[1] + h, -1.5F + h, col, light);
                    }
                }
            });
            case "ears" -> queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(Cosmetics.WHITE), (entry, vc) -> {
                int fur = 0xFF000000 | Cosmetics.color();
                int dark = 0xFF000000 | StylesTheme.mix(fur, 0xFF000000, 0.35F);
                for (int side = -1; side <= 1; side += 2) {
                    float x = side * 2.6F;
                    box(entry, vc, x - 1.5F, -9.4F, -0.5F, x + 1.5F, -8.0F, 0.5F, dark, light);
                    box(entry, vc, x - 1.0F, -10.6F, -0.45F, x + 1.0F, -9.4F, 0.45F, fur, light);
                    box(entry, vc, x - 0.5F, -11.5F, -0.4F, x + 0.5F, -10.6F, 0.4F, fur, light);
                    box(entry, vc, x - 0.7F, -10.3F, -0.55F, x + 0.7F, -8.8F, -0.45F, 0xFFFF9EC4, light);
                }
            });
            case "tophat" -> queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(Cosmetics.WHITE), (entry, vc) -> {
                int black = 0xFF18161E;
                int band = 0xFF000000 | Cosmetics.color();
                box(entry, vc, -5.5F, -8.7F, -5.5F, 5.5F, -8.0F, 5.5F, black, light);
                box(entry, vc, -3.6F, -15.2F, -3.6F, 3.6F, -8.7F, 3.6F, black, light);
                box(entry, vc, -3.75F, -10.2F, -3.75F, 3.75F, -8.9F, 3.75F, band, light);
            });
            case "void_crown" -> {
                standUp(matrices, 0);
                matrices.translate(0, (float) Math.sin(state.age * 0.08F) * 0.35F * PX, 0);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotation(state.age * 0.025F));
                model(matrices, queue, light, key, "main", 0xFFFFFFFF, 0.85F + 0.15F * (float) Math.sin(state.age * 0.1F));
            }
            case "demon_horns", "blood_crown", "thunder_crown", "shadow_flame", "rune_circle" -> {
                standUp(matrices, 0);
                Heads.draw(matrices, queue, light, key, state.age);
            }
            case "storm_cloud", "kitsune_mask", "moon_kabuto" -> {
                standUp(matrices, 24);
                Scenes.draw(matrices, queue, light, key, state.age);
            }
            // hats made in Blockbench (assets/bauloo_styles/cosmetics/heads/<key>.bbmodel)
            default -> BbModels.draw(matrices, queue, light, key);
        }
        matrices.pop();
    }

    /** how fast the player walks right now (0 = standing), for hats that react to moving */
    private float limbNow;
    /** the body turn of the player being drawn, for flat things that must face a menu preview */
    private static float bodyYawNow;

    /**
     * Turns the matrix so that its x-y plane faces whoever looks: in the world the camera (like particles do),
     * in a menu preview the screen. Takes out every rotation the player model added first.
     */
    private static void faceViewer(MatrixStack matrices) {
        if (OutlinePreview.hideName) {
            // menu preview: only the body turn is taken back, then the x-y plane faces the screen
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F - bodyYawNow));
            return;
        }
        org.joml.Quaternionf current = matrices.peek().getPositionMatrix().getNormalizedRotation(new org.joml.Quaternionf());
        matrices.multiply(current.invert());
        matrices.multiply(MinecraftClient.getInstance().gameRenderer.getCamera().getRotation());
    }

    /** A box between two corners given in skin pixels, white texture tinted by color. */
    private static void box(MatrixStack.Entry e, VertexConsumer vc, float x0, float y0, float z0,
                            float x1, float y1, float z1, int color, int light) {
        x0 *= PX; y0 *= PX; z0 *= PX; x1 *= PX; y1 *= PX; z1 *= PX;
        int shade = (color & 0xFF000000) | StylesTheme.mix(color, 0xFF000000, 0.18F);
        // -z / +z
        face(e, vc, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, color, light, 0, 0, -1);
        face(e, vc, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, color, light, 0, 0, 1);
        // -x / +x
        face(e, vc, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, shade, light, -1, 0, 0);
        face(e, vc, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, shade, light, 1, 0, 0);
        // top (-y) / bottom (+y)
        face(e, vc, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, color, light, 0, -1, 0);
        face(e, vc, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, shade, light, 0, 1, 0);
    }

    private static void face(MatrixStack.Entry e, VertexConsumer vc,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             int color, int light, float nx, float ny, float nz) {
        vertex(e, vc, ax, ay, az, 0, 0, color, light, nx, ny, nz);
        vertex(e, vc, bx, by, bz, 1, 0, color, light, nx, ny, nz);
        vertex(e, vc, cx, cy, cz, 1, 1, color, light, nx, ny, nz);
        vertex(e, vc, dx, dy, dz, 0, 1, color, light, nx, ny, nz);
    }

    /** A flat ring in the x-z plane at height y. */
    private static void ring(MatrixStack.Entry e, VertexConsumer vc, float r0, float r1, float y, int color, int light) {
        int seg = 32;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg;
            double a1 = Math.PI * 2 * (i + 1) / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            face(e, vc, c0 * r0, y, s0 * r0, c1 * r0, y, s1 * r0, c1 * r1, y, s1 * r1, c0 * r1, y, s0 * r1,
                    color, light, 0, -1, 0);
        }
    }

    // ------------------------------------------------------------------ 3D models (VoxModels)

    /** from the player model's space (y down, looking at -z) to the model's (y up, looking at +z); y = where its 0 is */
    private static void standUp(MatrixStack matrices, float y) {
        matrices.translate(0, y * PX, 0);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180));
    }

    /** One part of a voxel model: the lit quads, the glowing ones and its light spots. */
    static void model(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, String name, String part,
                              int color, float shine) {
        VoxModels.Model m = VoxModels.get(name);
        VoxModels.Part p = m == null ? null : m.part(part);
        if (p == null) {
            return;
        }
        if (p.solid().length > 0) {
            queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(m.texture()), (e, vc) ->
                    VoxModels.quads(e, vc, p.solid(), PX, color, light));
        }
        if (p.glow().length > 0) {
            // not the emissive layer: that one writes no depth, so the solid part could paint over it
            queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(m.texture()), (e, vc) ->
                    VoxModels.glow(e, vc, p.glow(), PX, color));
        }
        for (float[] s : p.spots()) {
            spot(matrices, queue, s[0], s[1], s[2], s[3] / 2, VoxModels.spotColor(s, shine));
        }
    }

    /** a soft light spot that always faces the viewer */
    static void spot(MatrixStack matrices, OrderedRenderCommandQueue queue, float x, float y, float z, float half, int color) {
        matrices.push();
        matrices.translate(x * PX, y * PX, z * PX);
        faceViewer(matrices);
        // after everything solid, or that would paint over the light
        queue.getBatchingQueue(1).submitCustom(matrices, RenderLayers.dragonRays(), (e, vc) ->
                VoxModels.spot(e, vc, half * PX, color));
        matrices.pop();
    }

    private static final int BLADES = 10;

    /** Something on your back; it sits a little further out over a cape or a chestplate. */
    private void back(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state, String key) {
        boolean elytra = state.equippedChestStack.isOf(net.minecraft.item.Items.ELYTRA);
        boolean cape = state.capeVisible && state.skinTextures != null && state.skinTextures.cape() != null;
        if (elytra && "dragon_wings".equals(key)) {
            return; // the elytra are your wings then
        }
        float out = elytra ? 2.2F : state.equippedChestStack.isEmpty() ? (cape ? 1.2F : 0) : cape ? 2.2F : 1.1F;
        float age = state.age;
        matrices.push();
        getContextModel().body.applyTransform(matrices);
        standUp(matrices, 24);
        switch (key) {
            case "dragon_wings" -> {
                // a calm, steady beat; a little wider while you run
                float flap = (float) Math.sin(age * 0.11F) * 0.2F - 0.12F * limbNow;
                for (int side = 1; side >= -1; side -= 2) {
                    matrices.push();
                    matrices.translate(side * 1.1F * PX, 20 * PX, (-2.5F - out) * PX);
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotation(side * (0.42F + flap)));
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotation(side * (0.06F + flap * 0.25F)));
                    matrices.scale(side * 0.74F, 0.74F, 0.74F);
                    model(matrices, queue, light, key, "wing", 0xFFFFFFFF, 1);
                    matrices.pop();
                }
            }
            case "blade_halo" -> {
                int rgb = Cosmetics.color();
                int tint = 0xFF000000 | StylesTheme.mix(0xFF000000 | rgb, 0xFFFFFFFF, 0.15F);
                matrices.translate(0, 22 * PX, (-5 - out) * PX);
                matrices.scale(0.8F, 0.8F, 0.8F);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotation(age * 0.022F));
                model(matrices, queue, light, key, "ring", tint, 1);
                for (int i = 0; i < BLADES; i++) {
                    matrices.push();
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotation((i + 0.5F) / BLADES * (float) Math.PI * 2));
                    matrices.translate(0, (8.2F + (float) Math.sin(age * 0.07F + i * 2) * 0.6F) * PX, 0);
                    model(matrices, queue, light, key, "edge", tint, 1);
                    model(matrices, queue, light, key, "core", 0xFFFFFFFF, 1);
                    spot(matrices, queue, 0, 8, 0, 7, 0x48000000 | rgb);
                    matrices.pop();
                }
            }
            default -> {
                matrices.translate(0, 0, -out * PX);
                Backs.draw(matrices, queue, light, key, age, limbNow);
            }
        }
        matrices.pop();
    }
}
