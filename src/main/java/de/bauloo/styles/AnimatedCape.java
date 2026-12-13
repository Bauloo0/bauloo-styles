package de.bauloo.styles;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;

import java.awt.image.BufferedImage;
import java.io.IOException;

/**
 * An animated cape: a list of frames played on the outside of the cape. The texture is smooth
 * (linear filtering with mipmaps, so thin lines don't flicker when the cape is small on screen).
 * Frames are read in the background the first time the cape is worn, and can be released again.
 */
public final class AnimatedCape {

    /** Where the frames come from (jar resources, a folder, ...). */
    public interface FrameSource {
        int count();

        BufferedImage read(int index) throws IOException;
    }

    private static final int UNIT = 32;                 // texture pixels per vanilla cape pixel
    private static final int TEX_W = 64 * UNIT, TEX_H = 32 * UNIT;
    private static final int FACE_W = 10 * UNIT, FACE_H = 16 * UNIT;
    private static final int MIPS = 6;                  // 2048 -> 64; the face offsets stay whole numbers

    private final Identifier id;
    private final FrameSource source;
    private final long frameMs;
    private final boolean tintable;
    private int tint = -1;
    /** every frame with its smaller versions (mipmaps), worked out once while loading */
    private volatile NativeImage[][] frames;
    /** the frames in the cosmetics colour, filled in the background; null = not recoloured */
    private Tinted tinted;
    /** the parts that do not move, worked out while loading; freed once they are on the graphics card */
    private NativeImage[] still;
    /** all frames are there (before that only the first one is shown) */
    private volatile boolean complete;
    /** the running load; release() clears it and the loader stops at the next frame */
    private Object run;
    /** one cape at a time: they are big, and several at once made the whole PC lag */
    private static final java.util.concurrent.Semaphore SLOT = new java.util.concurrent.Semaphore(1, true);
    /** after a failed load (e.g. the cloud download) wait a bit before trying again */
    private volatile long retryAt;
    private Texture texture;
    private int shown = -1;

    public AnimatedCape(Identifier id, FrameSource source, int fps) {
        this(id, source, fps, false);
    }

    /** tintable: the cape takes the cosmetics colour when "Recolor cape" is on (hue swapped, light kept) */
    public AnimatedCape(Identifier id, FrameSource source, int fps, boolean tintable) {
        this.id = id;
        this.source = source;
        this.frameMs = 1000L / Math.max(1, fps);
        this.tintable = tintable;
    }

    private static NativeImage recolored(NativeImage src, int rgb) {
        float[] target = java.awt.Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, null);
        float[] hsb = new float[3];
        NativeImage out = new NativeImage(src.getWidth(), src.getHeight(), false);
        for (int y = 0; y < src.getHeight(); y++) {
            for (int x = 0; x < src.getWidth(); x++) {
                int c = src.getColorArgb(x, y);
                java.awt.Color.RGBtoHSB((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, hsb);
                // only coloured pixels change; greys and whites stay as they are
                float s = hsb[1] < 0.08F ? hsb[1] : Math.min(1F, hsb[1] * 0.4F + target[1] * 0.6F);
                out.setColorArgb(x, y, (c & 0xFF000000) | (java.awt.Color.HSBtoRGB(hsb[1] < 0.08F ? hsb[0] : target[0], s, hsb[2]) & 0xFFFFFF));
            }
        }
        return out;
    }

    /** an image with all its mipmaps; the image itself is the first one */
    private static NativeImage[] levels(NativeImage image) {
        NativeImage[] out = new NativeImage[MIPS];
        out[0] = image;
        for (int mip = 1; mip < MIPS; mip++) {
            out[mip] = AtlasWriter.half(out[mip - 1]);
        }
        return out;
    }

    private static void free(NativeImage[][] all) {
        for (NativeImage[] frame : all) {
            if (frame != null) {
                for (NativeImage n : frame) {
                    n.close();
                }
            }
        }
    }

    /** All frames in one colour. Recolouring is slow, so a background thread does it, once per colour. */
    private static final class Tinted {
        private final NativeImage[][] source;
        private final NativeImage[][] done;
        private final int rgb;
        private boolean stopped;

        Tinted(NativeImage[][] source, int rgb, int first) {
            this.source = source;
            this.rgb = rgb;
            this.done = new NativeImage[source.length][];
            Thread t = new Thread(() -> {
                for (int i = 0; i < source.length; i++) {
                    if (!make((first + i) % source.length)) {
                        return;
                    }
                }
            }, "Bauloo Cape Colour");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            t.start();
        }

        /** one frame at a time under the lock, so stop() never frees an image that is being read */
        private boolean make(int i) {
            NativeImage[] made;
            synchronized (source[i]) {
                synchronized (this) {
                    if (stopped) {
                        return false;
                    }
                }
                made = levels(recolored(source[i][0], rgb));
            }
            synchronized (this) {
                if (stopped) {
                    free(new NativeImage[][]{made});
                    return false;
                }
                done[i] = made;
                return true;
            }
        }

        synchronized NativeImage[] get(int i) {
            return done[i];
        }

        synchronized void stop() {
            stopped = true;
            free(done);
            java.util.Arrays.fill(done, null);
        }
    }

    /** The texture to draw right now, or null while the frames are still loading. Render thread only. */
    public Identifier current() {
        NativeImage[][] ready = frames;
        if (ready == null) {
            startLoading();
            return null;
        }
        if (texture == null) {
            texture = new Texture(id);
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, texture);
            synchronized (this) {
                texture.writeRegion(still, 0, 0);
                free(new NativeImage[][]{still});
                still = null;
            }
        }
        boolean all = complete;
        ready = frames;
        int want = all && tintable && StylesUiConfig.cosCapeTint ? StylesUiConfig.cosColor & 0xFFFFFF : -1;
        int frame = all ? (int) ((System.currentTimeMillis() / frameMs) % ready.length) : 0;
        if (want != tint) {
            tint = want;
            shown = -1;
            if (tinted != null) {
                tinted.stop();
            }
            tinted = tint < 0 ? null : new Tinted(ready, tint, frame);
        }
        if (frame != shown) {
            NativeImage[] image = tinted == null ? ready[frame] : tinted.get(frame);
            if (image != null) {
                shown = frame;
                texture.writeRegion(image, UNIT, UNIT);
            }
        }
        return id;
    }

    /** Frees the frames and the texture (render thread); the next current() loads them again. */
    public synchronized void release() {
        NativeImage[][] old = frames;
        frames = null;
        run = null;
        complete = false;
        if (still != null) {
            free(new NativeImage[][]{still});
            still = null;
        }
        shown = -1;
        tint = -1;
        if (tinted != null) {
            tinted.stop();
            tinted = null;
        }
        if (texture != null) {
            MinecraftClient.getInstance().getTextureManager().destroyTexture(id);
            texture = null;
        }
        if (old != null) {
            for (NativeImage[] frame : old) {
                if (frame == null) {
                    continue;
                }
                // waits for a frame that is being recoloured right now
                synchronized (frame) {
                    free(new NativeImage[][]{frame});
                }
            }
        }
    }

    private synchronized void startLoading() {
        if (run != null || System.currentTimeMillis() < retryAt) {
            return;
        }
        Object mine = new Object();
        run = mine;
        Thread t = new Thread(() -> load(mine), "Bauloo Animated Cape");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private synchronized boolean stopped(Object mine) {
        return run != mine;
    }

    /** nothing loaded: wait a bit before trying again. Broken later on: play the frames that are there. */
    private synchronized void loadFailed(Object mine, int have) {
        if (run != mine) {
            return;
        }
        if (have > 0) {
            frames = java.util.Arrays.copyOf(frames, have);
            complete = true;
        } else {
            run = null;
            retryAt = System.currentTimeMillis() + 30_000L;
        }
    }

    private void load(Object mine) {
        int have = 0;
        boolean slot = false;
        try {
            int count = source.count();
            // the first frame may have to be downloaded: other capes must not wait for that
            BufferedImage img = count <= 0 || stopped(mine) ? null : source.read(0);
            SLOT.acquireUninterruptibly();
            slot = true;
            NativeImage[][] out = new NativeImage[Math.max(0, count)][];
            for (int i = 0; i < count; i++) {
                if (stopped(mine)) {
                    return;
                }
                if (i > 0) {
                    img = source.read(i);
                }
                if (img == null) {
                    BaulooStylesClient.LOGGER.warn("Animated cape {}: frame {} missing", id, i);
                    break;
                }
                NativeImage[] made = levels(face(img));
                NativeImage[] parts = i == 0 ? levels(stillParts(made[0])) : null;
                synchronized (this) {
                    if (run != mine) {
                        free(new NativeImage[][]{made, parts});
                        return;
                    }
                    out[i] = made;
                    if (i == 0) {
                        still = parts;
                        frames = out;
                    }
                    have = i + 1;
                    if (have == count) {
                        complete = true;
                    }
                }
            }
            if (have < count || count <= 0) {
                loadFailed(mine, have);
            }
        } catch (Exception e) {
            BaulooStylesClient.LOGGER.warn("Animated cape {} could not load: {}", id, e.toString());
            loadFailed(mine, have);
        } finally {
            if (slot) {
                SLOT.release();
            }
        }
    }

    /** one frame in the size of the cape's outside */
    private static NativeImage face(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int[] row = new int[w];
        NativeImage n = new NativeImage(FACE_W, FACE_H, false);
        for (int y = 0; y < FACE_H; y++) {
            img.getRGB(0, y * h / FACE_H, w, 1, row, 0, w);
            for (int x = 0; x < FACE_W; x++) {
                n.setColorArgb(x, y, 0xFF000000 | row[x * w / FACE_W]);
            }
        }
        return n;
    }

    /** Everything that doesn't move: dark edges, the darker inside, the elytra part. */
    private static NativeImage stillParts(NativeImage face) {
        NativeImage all = new NativeImage(TEX_W, TEX_H, true);
        int edge = 0xFF101014;
        for (int y = 0; y < TEX_H; y++) {
            for (int x = 0; x < TEX_W; x++) {
                all.setColorArgb(x, y, edge);
            }
        }
        // inside of the cape (12,1): a darker still frame
        for (int y = 0; y < FACE_H; y++) {
            for (int x = 0; x < FACE_W; x++) {
                int c = face.getColorArgb(x, y);
                all.setColorArgb(12 * UNIT + x, UNIT + y, 0xFF000000
                        | (((c >> 16) & 0xFF) * 5 / 10) << 16 | (((c >> 8) & 0xFF) * 5 / 10) << 8 | (c & 0xFF) * 5 / 10);
            }
        }
        // elytra part (22,0) 24x22: the frame stretched over it
        int ew = 24 * UNIT, eh = 22 * UNIT;
        for (int y = 0; y < eh; y++) {
            for (int x = 0; x < ew; x++) {
                all.setColorArgb(22 * UNIT + x, y, face.getColorArgb(x * FACE_W / ew, y * FACE_H / eh));
            }
        }
        return all;
    }

    /** A cape-sized GPU texture with its own mipmaps and smooth sampling. */
    private static final class Texture extends AbstractTexture {

        Texture(Identifier id) {
            GpuDevice device = RenderSystem.getDevice();
            this.glTexture = device.createTexture(id::toString, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                    TextureFormat.RGBA8, TEX_W, TEX_H, 1, MIPS);
            this.glTextureView = device.createTextureView(this.glTexture);
            this.sampler = RenderSystem.getSamplerCache().get(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                    FilterMode.LINEAR, FilterMode.LINEAR, true);
        }

        /** Writes an image with its mipmaps at (x, y) of the texture. */
        void writeRegion(NativeImage[] levels, int x, int y) {
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            for (int mip = 0; mip < MIPS; mip++) {
                NativeImage level = levels[mip];
                encoder.writeToTexture(this.glTexture, level, mip, 0, x >> mip, y >> mip, level.getWidth(), level.getHeight(), 0, 0);
            }
        }
    }
}
