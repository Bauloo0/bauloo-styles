package de.bauloo.styles;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Keeps the shapes of the sky effects on the graphics card: a shape is sent there once when it
 * changes, and every frame in between only says "draw it again". Sending all of it on every
 * frame is what made the sky effects cost so many FPS.
 */
final class SkyGpu {

    private static RenderPipeline solid, light;
    private static boolean broken;
    private static Object iris;
    private static java.lang.reflect.Method shaders;

    static {
        if (FabricLoader.getInstance().isModLoaded("iris")) {
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                iris = api.getMethod("getInstance").invoke(null);
                shaders = api.getMethod("isShaderPackInUse");
            } catch (Throwable t) {
                broken = true;
            }
        }
    }

    private SkyGpu() {
    }

    /** false with a shader pack on (it draws the world its own way) or when it did not work: the normal way then */
    static boolean usable() {
        if (broken) {
            return false;
        }
        try {
            return iris == null || !(Boolean) shaders.invoke(iris);
        } catch (Throwable t) {
            broken = true;
            return false;
        }
    }

    /** the shape on the graphics card */
    static final class Shape {
        private GpuBuffer buffer;
        private int quads;

        /** pos: three numbers per corner, col: one ARGB per corner */
        void upload(float[] pos, int[] col, int n) {
            if (buffer != null) {
                buffer.close();
                buffer = null;
            }
            quads = n;
            if (n == 0) {
                return;
            }
            ByteBuffer data = ByteBuffer.allocateDirect(n * 4 * 16).order(ByteOrder.nativeOrder());
            for (int i = 0; i < n * 4; i++) {
                int c = col[i];
                data.putFloat(pos[i * 3]).putFloat(pos[i * 3 + 1]).putFloat(pos[i * 3 + 2])
                        .putInt((c & 0xFF00FF00) | (c >> 16 & 0xFF) | (c & 0xFF) << 16);
            }
            data.flip();
            buffer = RenderSystem.getDevice().createBuffer(() -> "Bauloo sky effect", GpuBuffer.USAGE_VERTEX, data);
        }
    }

    /** Draws a shape; m is where the effect sits, bright makes it darker below 1. False when that failed. */
    static boolean draw(Shape shape, Matrix4f m, boolean glow, float bright) {
        if (shape.quads == 0) {
            return true;
        }
        try {
            GpuBuffer vertices = shape.buffer;
            RenderSystem.ShapeIndexBuffer order = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
            int count = shape.quads * 6;
            GpuBuffer indices = order.getIndexBuffer(count);
            GpuTextureView color = MinecraftClient.getInstance().getFramebuffer().getColorAttachmentView();
            GpuTextureView depth = MinecraftClient.getInstance().getFramebuffer().getDepthAttachmentView();
            Matrix4fStack mv = RenderSystem.getModelViewStack();
            mv.pushMatrix();
            try {
                mv.mul(m);
                GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                        .write(mv, new Vector4f(bright, bright, bright, 1), new Vector3f(), new Matrix4f());
                try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                        .createRenderPass(() -> "Bauloo sky effect", color, OptionalInt.empty(), depth, OptionalDouble.empty())) {
                    pass.setPipeline(pipeline(glow));
                    RenderSystem.bindDefaultUniforms(pass);
                    pass.setUniform("DynamicTransforms", transforms);
                    pass.setVertexBuffer(0, vertices);
                    pass.setIndexBuffer(indices, order.getIndexType());
                    pass.drawIndexed(0, 0, count, 1);
                }
            } finally {
                mv.popMatrix();
            }
            return true;
        } catch (Throwable t) {
            broken = true;
            BaulooStylesClient.LOGGER.warn("Sky effects: the fast way does not work here, using the normal one: {}", t.toString());
            return false;
        }
    }

    /**
     * Like the lightning of the game, but nothing hides what is drawn after it (the order of the shapes does not
     * matter then). glow adds its light; without it the shape covers what is behind it.
     */
    private static RenderPipeline pipeline(boolean glow) {
        RenderPipeline p = glow ? light : solid;
        if (p == null) {
            p = RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET)
                    .withLocation(Identifier.of(BaulooStylesClient.MOD_ID, glow ? "pipeline/sky_glow" : "pipeline/sky_solid"))
                    .withVertexShader("core/rendertype_lightning")
                    .withFragmentShader("core/rendertype_lightning")
                    .withBlend(glow ? BlendFunction.LIGHTNING : BlendFunction.TRANSLUCENT)
                    .withCull(false)
                    .withDepthWrite(false)
                    .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
                    .build();
            if (glow) {
                light = p;
            } else {
                solid = p;
            }
        }
        return p;
    }
}
