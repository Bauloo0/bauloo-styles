package de.bauloo.styles;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Head cosmetics made in Blockbench: a .bbmodel ("Java Block" format, textures embedded) in
 * assets/bauloo_styles/cosmetics/heads/&lt;key&gt;.bbmodel becomes a hat, no code per hat.
 * Model units are block pixels (0..16): x/z 8 is the middle of the head, y 0 is the top of the head.
 */
public final class BbModels {

    private static final float PX = 1 / 16.0F;

    /** one textured quad, corners already in head space (pixels, y down) */
    private record Quad(int texture, float[] pos, float[] uv, float nx, float ny, float nz) {
    }

    private record Model(List<Identifier> textures, List<Quad> quads) {
    }

    private static final Map<String, Model> LOADED = new HashMap<>();

    private BbModels() {
    }

    /** true when a .bbmodel for this head key is in the jar */
    public static boolean has(String key) {
        return model(key) != null;
    }

    /** Draws the hat; the matrices are in the head's space (after head.applyTransform). */
    public static void draw(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, String key) {
        Model m = model(key);
        if (m == null) {
            return;
        }
        for (int t = 0; t < m.textures().size(); t++) {
            final int tex = t;
            queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(m.textures().get(t)), (entry, vc) -> {
                for (Quad q : m.quads()) {
                    if (q.texture() == tex) {
                        for (int i = 0; i < 4; i++) {
                            vc.vertex(entry, q.pos()[i * 3] * PX, q.pos()[i * 3 + 1] * PX, q.pos()[i * 3 + 2] * PX)
                                    .color(0xFFFFFFFF).texture(q.uv()[i * 2], q.uv()[i * 2 + 1])
                                    .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, q.nx(), q.ny(), q.nz());
                        }
                    }
                }
            });
        }
    }

    private static Model model(String key) {
        if (LOADED.containsKey(key)) {
            return LOADED.get(key);
        }
        Model m = null;
        try (InputStream in = BbModels.class.getResourceAsStream("/assets/bauloo_styles/cosmetics/heads/" + key + ".bbmodel")) {
            if (in != null) {
                m = load(key, JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
            }
        } catch (Exception e) {
            BaulooStylesClient.LOGGER.warn("[Cosmetics] hat {} could not be loaded: {}", key, e.toString());
        }
        LOADED.put(key, m);
        return m;
    }

    private static Model load(String key, JsonObject o) throws Exception {
        // textures: embedded PNGs (data URIs); faces point at them by their place in the list
        JsonArray texArr = o.getAsJsonArray("textures");
        List<Identifier> textures = new ArrayList<>();
        List<float[]> uvSize = new ArrayList<>();
        // Java block models: UVs are in the project's resolution, not each texture's own size
        JsonObject meta = o.has("meta") ? o.getAsJsonObject("meta") : null;
        JsonObject res = o.has("resolution") ? o.getAsJsonObject("resolution") : null;
        boolean javaBlock = meta != null && meta.has("model_format") && "java_block".equals(meta.get("model_format").getAsString());
        for (int i = 0; i < texArr.size(); i++) {
            JsonObject t = texArr.get(i).getAsJsonObject();
            String src = t.get("source").getAsString();
            byte[] png = Base64.getDecoder().decode(src.substring(src.indexOf(',') + 1));
            NativeImage image = NativeImage.read(png);
            Identifier id = Identifier.of(BaulooStylesClient.MOD_ID, "cosmetics/hat_" + key + "_" + i);
            MinecraftClient.getInstance().getTextureManager().registerTexture(id,
                    new NativeImageBackedTexture(() -> "hat " + key, image));
            textures.add(id);
            float uw = javaBlock && res != null ? res.get("width").getAsFloat()
                    : t.has("uv_width") ? t.get("uv_width").getAsFloat() : image.getWidth();
            float uh = javaBlock && res != null ? res.get("height").getAsFloat()
                    : t.has("uv_height") ? t.get("uv_height").getAsFloat() : image.getHeight();
            uvSize.add(new float[]{uw, uh});
        }
        List<Quad> quads = new ArrayList<>();
        for (JsonElement el : o.getAsJsonArray("elements")) {
            JsonObject e = el.getAsJsonObject();
            if (e.has("visibility") && !e.get("visibility").getAsBoolean()) {
                continue;
            }
            float[] from = vec(e.getAsJsonArray("from"));
            float[] to = vec(e.getAsJsonArray("to"));
            float[] origin = e.has("origin") ? vec(e.getAsJsonArray("origin")) : new float[]{8, 8, 8};
            float[] rot = e.has("rotation") ? vec(e.getAsJsonArray("rotation")) : new float[]{0, 0, 0};
            Matrix4f turn = new Matrix4f()
                    .translate(origin[0], origin[1], origin[2])
                    .rotateZ((float) Math.toRadians(rot[2]))
                    .rotateY((float) Math.toRadians(rot[1]))
                    .rotateX((float) Math.toRadians(rot[0]))
                    .translate(-origin[0], -origin[1], -origin[2]);
            JsonObject faces = e.getAsJsonObject("faces");
            for (String side : new String[]{"north", "south", "west", "east", "up", "down"}) {
                if (faces == null || !faces.has(side) || faces.get(side).isJsonNull()) {
                    continue;
                }
                JsonObject f = faces.getAsJsonObject(side);
                if (!f.has("texture") || f.get("texture").isJsonNull()) {
                    continue;
                }
                int tex = f.get("texture").getAsInt();
                if (tex < 0 || tex >= textures.size()) {
                    continue;
                }
                float[] corners = corners(side, from, to);
                if (corners == null) {
                    continue;
                }
                float[] uvBox = vec(f.getAsJsonArray("uv"));
                float[] size = uvSize.get(tex);
                float u1 = uvBox[0] / size[0], v1 = uvBox[1] / size[1], u2 = uvBox[2] / size[0], v2 = uvBox[3] / size[1];
                float[] cornerUv = {u1, v1, u2, v1, u2, v2, u1, v2};
                int steps = f.has("rotation") ? Math.floorMod(f.get("rotation").getAsInt() / 90, 4) : 0;
                float[] uv = new float[8];
                float[] pos = new float[12];
                for (int i = 0; i < 4; i++) {
                    int from4 = Math.floorMod(i - steps, 4);
                    uv[i * 2] = cornerUv[from4 * 2];
                    uv[i * 2 + 1] = cornerUv[from4 * 2 + 1];
                    Vector3f p = turn.transformPosition(new Vector3f(corners[i * 3], corners[i * 3 + 1], corners[i * 3 + 2]));
                    // block pixels (y up, 0..16) -> head space (pixels, y down, centred on the head, y 0 = top of the head)
                    pos[i * 3] = p.x - 8;
                    pos[i * 3 + 1] = -8 - p.y;
                    pos[i * 3 + 2] = p.z - 8;
                }
                Vector3f n = turn.transformDirection(normal(side));
                quads.add(new Quad(tex, pos, uv, n.x, -n.y, n.z));
            }
        }
        BaulooStylesClient.LOGGER.info("[Cosmetics] hat {}: {} faces, {} textures", key, quads.size(), textures.size());
        return new Model(textures, quads);
    }

    /** the four corners of a face (top-left, top-right, bottom-right, bottom-left seen from outside) */
    private static float[] corners(String side, float[] a, float[] b) {
        float x1 = a[0], y1 = a[1], z1 = a[2], x2 = b[0], y2 = b[1], z2 = b[2];
        return switch (side) {
            case "north" -> new float[]{x2, y2, z1, x1, y2, z1, x1, y1, z1, x2, y1, z1};
            case "south" -> new float[]{x1, y2, z2, x2, y2, z2, x2, y1, z2, x1, y1, z2};
            case "west" -> new float[]{x1, y2, z1, x1, y2, z2, x1, y1, z2, x1, y1, z1};
            case "east" -> new float[]{x2, y2, z2, x2, y2, z1, x2, y1, z1, x2, y1, z2};
            case "up" -> new float[]{x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2};
            case "down" -> new float[]{x1, y1, z2, x2, y1, z2, x2, y1, z1, x1, y1, z1};
            default -> null;
        };
    }

    private static Vector3f normal(String side) {
        return switch (side) {
            case "north" -> new Vector3f(0, 0, -1);
            case "south" -> new Vector3f(0, 0, 1);
            case "west" -> new Vector3f(-1, 0, 0);
            case "east" -> new Vector3f(1, 0, 0);
            case "up" -> new Vector3f(0, 1, 0);
            default -> new Vector3f(0, -1, 0);
        };
    }

    private static float[] vec(JsonArray a) {
        float[] v = new float[a.size()];
        for (int i = 0; i < v.length; i++) {
            v[i] = a.get(i).getAsFloat();
        }
        return v;
    }
}
