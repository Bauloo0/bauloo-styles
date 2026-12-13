package de.bauloo.styles;

import de.bauloo.styles.BaulooStylesClient.Tab;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Draw your own: paint a 16x16 texture pixel by pixel. A drawing is saved as a private upload
 * named drawn_*.zip, so it shows up in its collection like any style - but it never leaves this PC:
 * preset sharing, preset keys and EXPORT all leave drawings out (bauloo's wish).
 * The crosshair is the one target without a collection: 31 x 31 (the top left of a 32 wide canvas),
 * and SAVE makes it your crosshair right away (Extras > Crosshair, shape Draw), with every pixel in its colour.
 * Its effects (CrosshairFx) are switched on here too and apply right away.
 * Items (totem, pearl, gap, sword) can move: an ANIMATION makes the frames from the drawing (shine, pulse, ...)
 * or you draw every frame yourself ("Own frames"); SAVE writes an animated texture (strip + .mcmeta).
 */
public class DrawScreen extends Screen {

    /** What can be drawn: the collection, its label and where the texture goes. */
    private record Target(Tab tab, String label, String texture) {
    }

    private static final List<Target> TARGETS = List.of(
            new Target(Tab.CRYSTAL, "Crystal", "textures/entity/end_crystal/end_crystal.png"),
            new Target(Tab.OBSIDIAN, "Obsidian", "textures/block/obsidian.png"),
            new Target(Tab.ANCHOR, "Anchor", "textures/block/respawn_anchor_side0.png"),
            new Target(Tab.TOTEM, "Totem", "textures/item/totem_of_undying.png"),
            new Target(Tab.PEARL, "Pearl", "textures/item/ender_pearl.png"),
            new Target(Tab.GAP, "Gap", "textures/item/golden_apple.png"),
            new Target(Tab.SWORD, "Sword", "textures/item/netherite_sword.png"),
            new Target(null, "Crosshair", ""));

    public static final String DRAWN = "drawn_";
    private static final String META =
            "{\"pack\": {\"description\": \"Drawn with Bauloo Styles\", \"pack_format\": 75, \"min_format\": 65, \"max_format\": 9999}}\n";
    /** the six core faces of the crystal (vanilla 128x64 layout): front, right, back, left, top, bottom */
    private static final int[][] CORE = {{80, 16}, {96, 16}, {112, 16}, {64, 16}, {96, 0}, {80, 0}};
    private static final String[] CRYSTAL_SIDES = {"Front", "Right", "Back", "Left", "Top", "Bottom"};
    private static final String[] ANCHOR_SIDES = {"Sides", "Top", "Bottom"};

    private enum Tool { PENCIL, ERASER, FILL, PICK }

    private static final String[] ANIMS = {"Off", "Shine", "Pulse", "Rainbow", "Fire", "Electric", "Sparkle", "Drip", "Wave",
            "Own frames"};
    private static final int OWN = ANIMS.length - 1;
    private static final int[] ANIM_COLORS = {0xFFFFFFFF, 0xFFFFD646, 0xFF5AD7FF, 0xFFFF78C8, 0xFFE8364F, 0xFFAA6EFF};
    private static final int MAX_FRAMES = 16;
    private int anim;
    private int animFps = 10;
    private int animStrength = 85;
    private int animColor = 0xFFFFFFFF;
    private boolean bladeOnly = true;
    /** Own frames: every frame; the one at frameAt is being painted in px (its slot is only current after a switch) */
    private final List<int[]> frames = new ArrayList<>();
    private int frameAt;
    private boolean onion = true;

    private final Screen parent;
    private int target = 3;
    private Tool tool = Tool.PENCIL;
    private boolean mirror;
    private int[] px = new int[256];
    /** crosshair pixels per side: 15 or 31 */
    private int xres = 31;
    /** the crosshair canvas is 32 wide so both sizes fit */
    private static final int XSTRIDE = 32;
    private int[] base = new int[256];
    /** the texture as it is in the game now (crystal: the full sheet, scaled to 128x64) */
    private BufferedImage full;
    /** anchor: the five charge levels as 16x16, so the drawing keeps the charge marks */
    private final List<int[]> anchorSides = new ArrayList<>();
    /**
     * The sides you paint on their own: crystal 6 (front, right, back, left, top, bottom), anchor 3
     * (sides, top, bottom), everything else 1. px is the side you paint right now; its slot here is
     * only up to date after selectFace / snapshot.
     */
    private int[][] faces = {new int[256]};
    private int[][] faceBases = {new int[256]};
    private int face;
    /** crystal: one drawing on every side of the core (like it always was) */
    private boolean sameAll = true;
    private boolean painting3d;
    private final DrawPreview3D preview3d = new DrawPreview3D();
    /** the 3D model fills the big area instead of the canvas */
    private boolean big;
    private boolean turning;
    private final ArrayDeque<int[]> undo = new ArrayDeque<>();
    private final ArrayDeque<int[]> redo = new ArrayDeque<>();
    private int color = 0xFF9B5CFF;
    private float hue = 0.74F;
    private float value = 1.0F;
    private String name = "";
    private boolean nameFocused;
    private String message = "";
    private boolean painting;
    private int dragBar; // 0 none, 1 hue, 2 brightness

    // layout, set every frame
    private int canvasX;
    private int canvasY;
    private int cell;
    private int barX;
    private int barW;
    private int viewX;
    private int viewY;
    private int viewW;
    private int viewH;
    private final List<Hit> hits = new ArrayList<>();

    private record Hit(int x, int y, int w, int h, Runnable action) {
    }

    public DrawScreen(Screen parent) {
        super(Text.literal("Draw your own"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (full == null) {
            load();
        }
    }

    // ---------------------------------------------------------------- textures

    private Target current() {
        return TARGETS.get(target);
    }

    /** drawing the crosshair (31 x 31, no collection) */
    private boolean xhair() {
        return current().tab() == null;
    }

    /** pixels per side on the canvas: 15 or 31 for the crosshair, 16 for everything else */
    private int n() {
        return xhair() ? xres : 16;
    }

    /** row length of px */
    private int stride() {
        return xhair() ? XSTRIDE : 16;
    }

    private static BufferedImage read(String path) {
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            var resource = mc.getResourceManager().getResource(Identifier.ofVanilla(path));
            if (resource.isEmpty()) {
                return null;
            }
            try (InputStream in = resource.get().getInputStream()) {
                return ImageIO.read(in);
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** The image scaled to w x h by picking pixels (keeps the pixel look of HD packs). */
    private static BufferedImage scaled(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out.setRGB(x, y, src.getRGB(x * src.getWidth() / w, y * src.getHeight() / h));
            }
        }
        return out;
    }

    private static int[] grid(BufferedImage img, int ox, int oy) {
        int[] g = new int[256];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                g[y * 16 + x] = img.getRGB(ox + x, oy + y);
            }
        }
        return g;
    }

    /** Starts from the texture you see in the game right now. */
    private void load() {
        Target t = current();
        anchorSides.clear();
        anim = 0;
        frames.clear();
        frameAt = 0;
        face = 0;
        sameAll = true;
        if (xhair()) {
            // starts from the crosshair you have now; the eraser makes pixels see-through
            full = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            xres = 31; // always 31 x 31 now: 15 x 15 was too coarse (bauloo); older 15 x 15 drawings are scaled up
            base = new int[XSTRIDE * XSTRIDE];
            int[] start = StylesCrosshair.current(XSTRIDE, xres);
            faceBases = new int[][]{base};
            faces = new int[][]{start.clone()};
            px = start.clone();
            mirror = true;
            big = false;
            undo.clear();
            redo.clear();
            return;
        }
        px = new int[256];
        BufferedImage img = read(t.texture());
        if (img == null) {
            message = "Could not load the " + t.label().toLowerCase(Locale.ROOT) + " texture";
            base = new int[256];
        } else if (t.tab() == Tab.CRYSTAL) {
            full = scaled(img, 128, 64);
            base = grid(full, 80, 16);
        } else {
            // animated textures are tall strips: only the first frame
            full = scaled(img.getSubimage(0, 0, img.getWidth(), Math.min(img.getHeight(), img.getWidth())), 16, 16);
            base = grid(full, 0, 0);
            if (t.tab() == Tab.ANCHOR) {
                for (int i = 0; i <= 4; i++) {
                    BufferedImage side = read("textures/block/respawn_anchor_side" + i + ".png");
                    anchorSides.add(side == null ? base.clone() : grid(scaled(side.getSubimage(0, 0, side.getWidth(),
                            Math.min(side.getHeight(), side.getWidth())), 16, 16), 0, 0));
                }
            }
        }
        if (t.tab() == Tab.CRYSTAL && full != null) {
            faceBases = new int[6][];
            for (int i = 0; i < 6; i++) {
                faceBases[i] = grid(full, CORE[i][0], CORE[i][1]);
            }
        } else if (t.tab() == Tab.ANCHOR) {
            faceBases = new int[][]{base, block16("textures/block/respawn_anchor_top_off.png", base),
                    block16("textures/block/respawn_anchor_bottom.png", base)};
        } else {
            faceBases = new int[][]{base};
        }
        faces = new int[faceBases.length][];
        for (int i = 0; i < faces.length; i++) {
            faces[i] = faceBases[i].clone();
        }
        System.arraycopy(base, 0, px, 0, 256);
        undo.clear();
        redo.clear();
    }

    /** A block texture as 16x16 (first frame), or the fallback when it can't be read. */
    private static int[] block16(String path, int[] fallback) {
        BufferedImage img = read(path);
        if (img == null) {
            return fallback.clone();
        }
        return grid(scaled(img.getSubimage(0, 0, img.getWidth(), Math.min(img.getHeight(), img.getWidth())), 16, 16), 0, 0);
    }

    /** The names of the sides you can pick, or none when there is just one. */
    private String[] sideNames() {
        return current().tab() == Tab.CRYSTAL ? CRYSTAL_SIDES : current().tab() == Tab.ANCHOR ? ANCHOR_SIDES : new String[0];
    }

    private int[] faceNow(int i) {
        return i == face ? px : faces[i];
    }

    /** Paint another side from now on: the one you were on is kept, the new one goes onto the canvas. */
    private void selectFace(int i) {
        if (i == face || i < 0 || i >= faces.length) {
            return;
        }
        faces[face] = px.clone();
        face = i;
        System.arraycopy(faces[i], 0, px, 0, px.length);
        base = faceBases[i];
    }

    /** crystal: back to one drawing for all sides (the side you are on) */
    private void allSides() {
        if (!sameAll) {
            remember();
            sameAll = true;
        }
    }

    /** crystal: paint this side on its own; leaving "All" first gives every side the drawing you see now */
    private void oneSide(int i) {
        if (sameAll) {
            remember();
            sameAll = false;
            for (int k = 0; k < faces.length; k++) {
                faces[k] = px.clone();
            }
        }
        selectFace(i);
    }

    // undo holds every side at once: [side, sameAll, side 0 pixels, side 1 pixels, ...]
    private int[] snapshot() {
        faces[face] = px.clone();
        int len = px.length;
        int[] out = new int[2 + faces.length * len];
        out[0] = face;
        out[1] = sameAll ? 1 : 0;
        for (int i = 0; i < faces.length; i++) {
            System.arraycopy(faces[i], 0, out, 2 + i * len, len);
        }
        return out;
    }

    private void restore(int[] snap) {
        int len = px.length;
        if (snap.length != 2 + faces.length * len) {
            return;
        }
        face = snap[0];
        sameAll = snap[1] == 1;
        for (int i = 0; i < faces.length; i++) {
            faces[i] = new int[len];
            System.arraycopy(snap, 2 + i * len, faces[i], 0, len);
        }
        System.arraycopy(faces[face], 0, px, 0, len);
        base = faceBases[face];
    }

    private void undoStep() {
        if (!undo.isEmpty()) {
            redo.push(snapshot());
            restore(undo.pop());
        }
    }

    private void redoStep() {
        if (!redo.isEmpty()) {
            undo.push(snapshot());
            restore(redo.pop());
        }
    }

    // ---------------------------------------------------------------- editing

    private void remember() {
        undo.push(snapshot());
        if (undo.size() > 60) {
            undo.removeLast();
        }
        redo.clear();
    }

    private void set(int x, int y) {
        int st = stride();
        int value = tool == Tool.ERASER ? base[y * st + x] : color;
        px[y * st + x] = value;
        if (mirror && xhair()) {
            // the crosshair mirrors to all four sides around its middle pixel
            int m = xres - 1;
            px[y * st + m - x] = value;
            px[(m - y) * st + x] = value;
            px[(m - y) * st + m - x] = value;
            return;
        }
        if (mirror) {
            px[y * 16 + 15 - x] = tool == Tool.ERASER ? base[y * 16 + 15 - x] : color;
        }
    }

    private void fill(int x, int y) {
        int st = stride();
        int from = px[y * st + x];
        if (from == color) {
            return;
        }
        ArrayDeque<int[]> todo = new ArrayDeque<>();
        todo.add(new int[]{x, y});
        while (!todo.isEmpty()) {
            int[] p = todo.poll();
            if (p[0] < 0 || p[0] >= n() || p[1] < 0 || p[1] >= n() || px[p[1] * st + p[0]] != from) {
                continue;
            }
            px[p[1] * st + p[0]] = color;
            todo.add(new int[]{p[0] + 1, p[1]});
            todo.add(new int[]{p[0] - 1, p[1]});
            todo.add(new int[]{p[0], p[1] + 1});
            todo.add(new int[]{p[0], p[1] - 1});
        }
    }

    private void paintAt(double mx, double my, boolean start) {
        int x = (int) Math.floor((mx - canvasX) / cell);
        int y = (int) Math.floor((my - canvasY) / cell);
        if (x < 0 || x >= n() || y < 0 || y >= n()) {
            return;
        }
        paintCell(x, y, start);
    }

    /** Paints on the 3D model: id is side * 256 + pixel, from DrawPreview3D.pickAt. */
    private void paint3d(int id, boolean start) {
        boolean oneDrawing = current().tab() == Tab.CRYSTAL && sameAll;
        if (start) {
            // remember first, then switch sides, so one undo takes back the whole stroke
            if (tool != Tool.PICK) {
                remember();
            }
            if (!oneDrawing) {
                selectFace(id / 256);
            }
            paintCell(id % 16, id % 256 / 16, false, true);
            return;
        }
        if (tool == Tool.FILL || tool == Tool.PICK) {
            return;
        }
        if (!oneDrawing) {
            selectFace(id / 256);
        }
        paintCell(id % 16, id % 256 / 16, false);
    }

    private void paintCell(int x, int y, boolean start) {
        paintCell(x, y, start, start);
    }

    /** start: remember for undo; first: the first touch (fill and pick only work on that) */
    private void paintCell(int x, int y, boolean start, boolean first) {
        if (tool == Tool.PICK) {
            if ((px[y * stride() + x] >>> 24) != 0) {
                setColor(px[y * stride() + x]);
            }
            tool = Tool.PENCIL;
            return;
        }
        if (start) {
            remember();
        }
        if (tool == Tool.FILL) {
            if (first) {
                fill(x, y);
            }
        } else {
            set(x, y);
        }
    }

    private void setColor(int argb) {
        color = argb | 0xFF000000;
        float[] hsv = StylesTheme.toHsv(color & 0xFFFFFF);
        hue = hsv[0];
        saturation = hsv[1];
        value = hsv[2];
    }

    /** the colours in the drawing, most used first, at most 12 */
    private List<Integer> used() {
        java.util.Map<Integer, Integer> count = new java.util.HashMap<>();
        for (int p : px) {
            if ((p >>> 24) != 0) {
                count.merge(p, 1, Integer::sum);
            }
        }
        List<Integer> out = new ArrayList<>(count.keySet());
        out.sort((a, b) -> count.get(b) - count.get(a));
        return out.size() > 12 ? out.subList(0, 12) : out;
    }

    // ---------------------------------------------------------------- saving

    private String slug() {
        String s = name.trim().replaceAll("[^A-Za-z0-9 _-]", "").replace(' ', '_');
        return s.isEmpty() ? "" : s.substring(0, Math.min(24, s.length()));
    }

    private static byte[] png(BufferedImage img) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static BufferedImage image16(int[] g) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 256; i++) {
            img.setRGB(i % 16, i / 16, g[i]);
        }
        return img;
    }

    private void save() {
        if (xhair()) {
            StylesCrosshair.saveColored(px, XSTRIDE, xres);
            StylesUiConfig.save();
            message = "Saved - this is your crosshair now (Extras > Crosshair)";
            return;
        }
        String slug = slug();
        if (slug.isEmpty()) {
            message = "Give your drawing a name first";
            nameFocused = true;
            return;
        }
        Target t = current();
        try {
            java.util.Map<String, byte[]> files = new java.util.LinkedHashMap<>();
            String dir = "assets/minecraft/";
            if (t.tab() == Tab.CRYSTAL) {
                BufferedImage sheet = new BufferedImage(128, 64, BufferedImage.TYPE_INT_ARGB);
                sheet.getGraphics().drawImage(full, 0, 0, null);
                if (glassSheet != null) {
                    // the glass of the style you picked (the left half of the top: both cages use it)
                    for (int y = 0; y < 32; y++) {
                        for (int x = 0; x < 64; x++) {
                            sheet.setRGB(x, y, glassSheet.getRGB(x, y));
                        }
                    }
                }
                for (int k = 0; k < CORE.length; k++) {
                    int[] g = sameAll ? px : faceNow(k);
                    for (int i = 0; i < 256; i++) {
                        sheet.setRGB(CORE[k][0] + i % 16, CORE[k][1] + i / 16, g[i]);
                    }
                }
                files.put(dir + t.texture(), png(sheet));
            } else if (t.tab() == Tab.ANCHOR) {
                // every charge level: the drawing, plus the pixels that show the charge in that level
                int[] sides = faceNow(0);
                int[] empty = anchorSides.isEmpty() ? faceBases[0] : anchorSides.get(0);
                for (int level = 0; level <= 4; level++) {
                    int[] side = anchorSides.isEmpty() ? faceBases[0] : anchorSides.get(level);
                    int[] out = sides.clone();
                    for (int i = 0; i < 256; i++) {
                        if (side[i] != empty[i]) {
                            out[i] = side[i];
                        }
                    }
                    files.put(dir + "textures/block/respawn_anchor_side" + level + ".png", png(image16(out)));
                }
                // top and bottom only when you painted them
                if (!java.util.Arrays.equals(faceNow(1), faceBases[1])) {
                    files.put(dir + "textures/block/respawn_anchor_top_off.png", png(image16(faceNow(1))));
                }
                if (!java.util.Arrays.equals(faceNow(2), faceBases[2])) {
                    files.put(dir + "textures/block/respawn_anchor_bottom.png", png(image16(faceNow(2))));
                }
            } else if (animOn()) {
                // an animated texture: every frame under each other, plus how long each frame stays
                if (ownFrames()) {
                    frames.set(frameAt, px.clone());
                }
                int n = frameCount();
                BufferedImage strip = new BufferedImage(16, 16 * n, BufferedImage.TYPE_INT_ARGB);
                for (int f = 0; f < n; f++) {
                    int[] g = animFrame(f);
                    for (int i = 0; i < 256; i++) {
                        strip.setRGB(i % 16, f * 16 + i / 16, g[i]);
                    }
                }
                files.put(dir + t.texture(), png(strip));
                int ticks = Math.max(1, Math.round(20F / animFps));
                files.put(dir + t.texture() + ".mcmeta",
                        ("{\"animation\": {\"frametime\": " + ticks + "}}\n").getBytes(StandardCharsets.UTF_8));
            } else {
                files.put(dir + t.texture(), png(image16(px)));
            }
            Path folder = StylesUploadManager.root().resolve(t.tab().prefix);
            Files.createDirectories(folder);
            Path zip = folder.resolve(DRAWN + slug + ".zip");
            try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
                out.putNextEntry(new ZipEntry("pack.mcmeta"));
                out.write(META.getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
                for (var e : files.entrySet()) {
                    out.putNextEntry(new ZipEntry(e.getKey()));
                    out.write(e.getValue());
                    out.closeEntry();
                }
            }
            // the picture next to the zip is the preview in the menu
            Files.write(folder.resolve(DRAWN + slug + ".png"), png(scaled(image16(faceNow(0)), 128, 128)));
            StylesUploadManager.changed();
            StylesUploadManager.sync(t.tab().prefix);
            count = -1;
            message = "Saved - pick it in " + t.tab().title + " (it is marked LOCAL)";
        } catch (IOException e) {
            message = "Could not save: " + e.getMessage();
        }
    }

    // ---------------------------------------------------------------- count for the menu

    private static int count = -1;
    private static int countVersion = -1;

    /** How many drawings are on this PC (for the My Drawings row). */
    public static int count() {
        if (count < 0 || countVersion != StylesUploadManager.version()) {
            int n = 0;
            for (Target t : TARGETS) {
                if (t.tab() == null) {
                    continue; // the crosshair is a setting, not a file
                }
                for (Path p : StylesUploadManager.list(t.tab().prefix)) {
                    if (p.getFileName().toString().startsWith(DRAWN)) {
                        n++;
                    }
                }
            }
            count = n;
            countVersion = StylesUploadManager.version();
        }
        return count;
    }

    /** A drawing never leaves this PC: sharing, keys and export skip it. */
    public static boolean isDrawing(Path upload) {
        return upload != null && upload.getFileName().toString().startsWith(DRAWN);
    }

    public static boolean isDrawingFolder(String folder) {
        return folder != null && folder.startsWith("bauloo_upload_") && folder.contains("_" + DRAWN);
    }

    // ---------------------------------------------------------------- drawing the screen

    private static void box(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x + 1, y, x + w - 1, y + h, color);
        ctx.fill(x, y + 1, x + 1, y + h - 1, color);
        ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private static void outline(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x + 1, y, x + w - 1, y + 1, color);
        ctx.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
        ctx.fill(x, y + 1, x + 1, y + h - 1, color);
        ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void button(DrawContext ctx, int x, int y, int w, int h, String label, boolean on, boolean primary,
                        int mx, int my, Runnable action) {
        StylesTheme c = StylesUiConfig.theme();
        boolean hover = in(mx, my, x, y, w, h);
        int fill = primary ? (hover ? c.accentBright : c.accent) : on ? c.accentTint : hover ? c.surfaceHover : c.surface2;
        box(ctx, x, y, w, h, fill);
        if (on) {
            outline(ctx, x, y, w, h, c.accent);
        }
        int tc = primary ? c.onAccent : on ? c.accentBright : hover ? c.text : c.textSoft;
        ctx.drawText(textRenderer, label, x + (w - textRenderer.getWidth(label)) / 2, y + (h - 8) / 2, tc, false);
        hits.add(new Hit(x, y, w, h, action));
    }

    // ---------------------------------------------------------------- the new layout (bauloo, 2026-12-11)

    /** 12 x 12 pixel icons for the tool buttons ('#' = drawn) */
    private static final java.util.Map<String, String[]> ICONS = java.util.Map.of(
            "pencil", new String[]{"..........##", ".........#.#", "........#.#.", ".......#.#..", "......#.#...", ".....#.#....",
                    "....#.#.....", "...#.#......", "..##.#......", ".####.......", ".###........", "##.........."},
            "eraser", new String[]{"............", "......####..", ".....#....#.", "....#....#.#", "...#....#..#", "..#....#..#.",
                    ".#######..#.", ".#.....#.#..", ".#.....##...", ".#######....", "............", "############"},
            "fill", new String[]{"....##......", "...#..#.....", "...#..##....", "..#.##..#...", ".#.####..#..", "#.######..#.",
                    ".#.######.#.", "..#.#####.#.", "...#.###..##", "....#.#...##", ".....#....##", "..........#."},
            "pick", new String[]{"........###.", ".......#####", "......######", ".....#.####.", "....#.#.##..", "...#.#.#....",
                    "..#.#.#.....", ".#.#.#......", "#.#.#.......", "##.#........", "###.........", "............"},
            "mirror", new String[]{".....##.....", "..#..##..#..", ".##..##..##.", "###..##..###", "###..##..###", ".##..##..##.",
                    "..#..##..#..", ".....##.....", ".....##.....", ".....##.....", ".....##.....", "............"},
            "undo", new String[]{"............", "...#........", "..##........", ".#######....", "########....", ".#######.#..",
                    "..##......#.", "...#......#.", "..........#.", ".........#..", "......###...", "............"},
            "redo", new String[]{"............", "........#...", "........##..", "....#######.", "....########", "..#.#######.",
                    ".#......##..", ".#......#...", ".#..........", "..#.........", "...###......", "............"});

    /** the colours to click: greys, then the basics (the texture's own colours come first, see palette()) */
    private static final int[] BASICS = {
            0xFFFFFFFF, 0xFFC8C8C8, 0xFF8C8C8C, 0xFF505050, 0xFF1E1E1E, 0xFF000000,
            0xFFE8364F, 0xFFFF6E96, 0xFFFF9628, 0xFFFFDC3C, 0xFF965A28, 0xFF5A3219,
            0xFF50D25A, 0xFF1E823C, 0xFF5AD7FF, 0xFF286EDC, 0xFF9B5CFF, 0xFF5A28A0};

    /** "More colours": the colour square (saturation x brightness) and the hue bar */
    private boolean moreColours;
    private float saturation = 0.75F;
    private int squareX;
    private int squareY;
    private int squareW;
    private int squareH;

    /** crystal: whose glass goes around your core ("" = the glass you have in the game now) */
    private String glassId = "";
    private BufferedImage glassSheet;
    private String glassLoading = "";
    private int glassScroll;
    private boolean showGlass = true;
    private boolean spin = true;

    private void icon(DrawContext ctx, String name, int x, int y, int col) {
        String[] rows = ICONS.get(name);
        for (int r = 0; r < rows.length; r++) {
            for (int k = 0; k < rows[r].length(); k++) {
                if (rows[r].charAt(k) == '#') {
                    ctx.fill(x + k, y + r, x + k + 1, y + r + 1, col);
                }
            }
        }
    }

    private void iconButton(DrawContext ctx, int x, int y, String icon, String tip, boolean on, int mx, int my, Runnable action) {
        StylesTheme c = StylesUiConfig.theme();
        boolean hover = in(mx, my, x, y, 18, 18);
        box(ctx, x, y, 18, 18, on ? c.accent : hover ? c.surfaceHover : c.surface2);
        icon(ctx, icon, x + 3, y + 3, on ? c.onAccent : hover ? c.text : c.textSoft);
        hits.add(new Hit(x, y, 18, 18, action));
        if (hover) {
            tooltipText = tip;
        }
    }

    private String tooltipText = "";
    /** small windows: 0 = the colours, 1 = sides / animation / effects */
    private int leftPanel;

    /** every side back to the texture you started from */
    private void startOver() {
        remember();
        for (int i = 0; i < faces.length; i++) {
            faces[i] = faceBases[i].clone();
        }
        System.arraycopy(faceBases[face], 0, px, 0, px.length);
    }

    /** the red number and the title of a step */
    private void step(DrawContext ctx, int n, String title, int x, int y) {
        StylesTheme c = StylesUiConfig.theme();
        box(ctx, x, y, 11, 11, c.accent);
        ctx.drawText(textRenderer, String.valueOf(n), x + 6 - textRenderer.getWidth(String.valueOf(n)) / 2, y + 2, c.onAccent, false);
        ctx.drawText(textRenderer, title, x + 15, y + 2, c.text, false);
    }

    /** the swatches: up to 6 colours of the texture, then the basics */
    private List<Integer> palette() {
        List<Integer> out = new ArrayList<>(used());
        if (out.size() > 6) {
            out = new ArrayList<>(out.subList(0, 6));
        }
        while (out.size() < 6 && out.size() > 0) {
            out.add(0);
        }
        for (int b : BASICS) {
            out.add(b);
        }
        return out;
    }

    private void colourFromSquare() {
        color = 0xFF000000 | StylesTheme.hsv(hue, saturation, value);
    }

    // ---------------------------------------------------------------- glass

    private List<StylesCloud.Style> glassStyles() {
        return StylesCloud.of(Tab.CRYSTAL.prefix);
    }

    /** the six glass sides (front, right, back, left, top, bottom), like CORE but 64 to the left */
    private int[][] glassFaces() {
        BufferedImage src = glassSheet != null ? glassSheet : full;
        if (src == null || src.getWidth() < 128) {
            return null;
        }
        int[][] out = new int[6][];
        for (int i = 0; i < 6; i++) {
            out[i] = grid(src, CORE[i][0] - 64, CORE[i][1]);
        }
        return out;
    }

    private void pickGlass(StylesCloud.Style s) {
        if (s == null) {
            glassId = "";
            glassSheet = null;
            glassLoading = "";
            return;
        }
        glassLoading = s.id();
        StylesCloud.download(s).thenAccept(ok -> MinecraftClient.getInstance().execute(() -> {
            if (!s.id().equals(glassLoading)) {
                return; // picked another one meanwhile
            }
            glassLoading = "";
            BufferedImage sheet = ok ? crystalSheet(StylesCloud.packPath(s)) : null;
            if (sheet == null) {
                message = ok ? "That style has no crystal glass" : "Could not download " + s.name();
                return;
            }
            glassId = s.id();
            glassSheet = sheet;
            message = "";
        }));
    }

    /** the end crystal texture of a pack zip, scaled to 128 x 64, or null */
    private static BufferedImage crystalSheet(Path zip) {
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(zip.toFile())) {
            var e = z.stream().filter(x -> x.getName().endsWith("textures/entity/end_crystal/end_crystal.png")).findFirst();
            if (e.isEmpty()) {
                return null;
            }
            try (InputStream in = z.getInputStream(e.get())) {
                BufferedImage img = ImageIO.read(in);
                return img == null ? null : scaled(img, 128, 64);
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** "Glass": the glass you have now, then every crystal style of the cloud (arrows when they don't fit) */
    private void glassRow(DrawContext ctx, int x, int y, int w, int mx, int my, boolean compact) {
        StylesTheme c = StylesUiConfig.theme();
        int t = compact ? 18 : 22;
        int ty = compact ? y : y + 13;
        ctx.drawText(textRenderer, "Glass", x, compact ? y + 5 : y + 2, c.text, false);
        if (compact) {
            // the label sits in front of the chips
            int lw = textRenderer.getWidth("Glass") + 6;
            if (in(mx, my, x, y, lw, t)) {
                tooltipText = "Take the glass from any crystal style - you paint the core";
            }
            x += lw;
            w -= lw;
        } else {
            ctx.drawText(textRenderer, textRenderer.trimToWidth("Take the glass from any crystal style - you paint the core", w - 40),
                    x + 36, y + 2, c.textDim, false);
        }
        List<StylesCloud.Style> list = glassStyles();
        int room = (w - 2 * 14) / (t + 3);
        int total = list.size() + 1;
        glassScroll = Math.max(0, Math.min(glassScroll, Math.max(0, total - room)));
        int gx = x;
        if (total > room) {
            button(ctx, gx, ty, 12, t, "<", false, false, mx, my, () -> glassScroll = Math.max(0, glassScroll - room / 2));
            gx += 14;
        }
        for (int i = glassScroll; i < Math.min(total, glassScroll + room); i++) {
            StylesCloud.Style s = i == 0 ? null : list.get(i - 1);
            String id = s == null ? "" : s.id();
            boolean on = id.equals(glassId) && glassLoading.isEmpty() || id.equals(glassLoading);
            boolean hover = in(mx, my, gx, ty, t, t);
            box(ctx, gx, ty, t, t, on ? c.accent : hover ? c.surfaceHover : c.surface2);
            ctx.fill(gx + 2, ty + 2, gx + t - 2, ty + t - 2, 0xFF46567A);
            if (s == null) {
                int[][] g = full != null && full.getWidth() >= 128 ? new int[][]{grid(full, 16, 16)} : null;
                if (g != null) {
                    tiny(ctx, g[0], gx + 3, ty + 3, t - 6);
                }
            } else {
                Identifier pic = StylesCloud.preview(s);
                if (pic != null) {
                    ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, pic, gx + 2, ty + 2, 0, 0,
                            t - 4, t - 4, t - 4, t - 4);
                }
            }
            if (id.equals(glassLoading) && !id.isEmpty()) {
                ctx.fill(gx + 2, ty + 2, gx + t - 2, ty + t - 2, 0x99000000);
                ctx.drawText(textRenderer, "...", gx + t / 2 - 6, ty + t / 2 - 4, c.text, false);
            }
            if (hover) {
                tooltipText = s == null ? "The glass you have now" : s.name();
            }
            hits.add(new Hit(gx, ty, t, t, () -> pickGlass(s)));
            gx += t + 3;
        }
        if (total > room) {
            button(ctx, x + w - 12, ty, 12, t, ">", false, false, mx, my, () -> glassScroll += room / 2);
        }
    }

    /** a 16 x 16 drawing at 1 GUI pixel per pixel */
    private static void tiny(DrawContext ctx, int[] g, int x, int y, int n) {
        for (int i = 0; i < 256; i++) {
            if ((g[i] >>> 24) != 0) {
                ctx.fill(x + i % 16 * n / 16, y + i / 16 * n / 16, x + i % 16 * n / 16 + 1, y + i / 16 * n / 16 + 1, g[i]);
            }
        }
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        StylesTheme c = StylesUiConfig.theme();
        hits.clear();
        tooltipText = "";
        ctx.fill(0, 0, width, height, c.backdrop);
        int x0 = 8;
        int y0 = 8;
        int x1 = width - 8;
        int y1 = height - 8;
        box(ctx, x0, y0, x1 - x0, y1 - y0, c.frame);

        ctx.drawText(textRenderer, "Draw your own", x0 + 10, y0 + 9, c.text, false);
        button(ctx, x1 - 60, y0 + 8, 50, 16, "BACK", false, false, mx, my, this::close);

        // 1: what to draw
        step(ctx, 1, "What do you want to draw?", x0 + 10, y0 + 24);
        int cx = x0 + 10;
        // small windows: less air around the names, so the last one stays inside the panel
        int names = 0;
        for (Target t : TARGETS) {
            names += textRenderer.getWidth(t.label()) + 4;
        }
        int air = Math.max(4, Math.min(14, (x1 - x0 - 16 - names) / TARGETS.size()));
        for (int i = 0; i < TARGETS.size(); i++) {
            String label = TARGETS.get(i).label();
            int w = textRenderer.getWidth(label) + air;
            final int index = i;
            button(ctx, cx, y0 + 39, w, 16, label, i == target, false, mx, my, () -> {
                if (index != target) {
                    target = index;
                    full = null;
                    load();
                    message = "";
                }
            });
            cx += w + 4;
        }
        int top = y0 + 63;
        boolean crystal = current().tab() == Tab.CRYSTAL;
        // small windows / big GUI scale: everything a bit tighter
        boolean compact = height < 330;
        if (crystal) {
            glassRow(ctx, x0 + 10, top - 2, x1 - x0 - 20, mx, my, compact);
            top += compact ? 24 : 38;
        }
        int bottom = y1 - 10;

        // three columns: colour | canvas | preview + save
        int inner = x1 - x0 - 20;
        int leftW = Math.max(110, Math.min(170, inner * 24 / 100));
        int rightW = Math.max(120, Math.min(210, inner * 27 / 100));
        int leftX = x0 + 10;
        int rightX = x1 - 10 - rightW;
        int midX = leftX + leftW + 12;
        int midW = rightX - 12 - midX;

        // 2: colour
        step(ctx, 2, "Pick a colour", leftX, top);
        int ly = top + 16;
        // small windows: the colours and the target's extras (sides, animation, effects) take turns
        String extra = xhair() ? "Effects" : isItem() ? "Animation" : sideNames().length > 0 ? "Sides" : null;
        boolean tabs = compact && extra != null;
        if (tabs) {
            int hw = (leftW - 3) / 2;
            button(ctx, leftX, ly, hw, 14, "Colour", leftPanel == 0, false, mx, my, () -> leftPanel = 0);
            button(ctx, leftX + hw + 3, ly, leftW - hw - 3, 14, extra, leftPanel == 1, false, mx, my, () -> leftPanel = 1);
            ly += 18;
        }
        if (!tabs || leftPanel == 0) {
            List<Integer> pal = palette();
            int per = 6;
            int sw = (leftW - 16 - (per - 1) * 3) / per;
            if (compact && sw > 13) {
                // smaller swatches, more per row, so the sides / animation still fit under them
                sw = 13;
                per = Math.max(6, (leftW - 16 + 3) / (sw + 3));
            }
            int rows = (pal.size() + per - 1) / per;
            int cardH = 8 + rows * (sw + 3) + 20 + (moreColours ? 74 : 0);
            box(ctx, leftX, ly, leftW, cardH, c.surface);
            for (int i = 0; i < pal.size(); i++) {
                int col = pal.get(i);
                int bx = leftX + 8 + i % per * (sw + 3);
                int by = ly + 8 + i / per * (sw + 3);
                if ((col >>> 24) == 0) {
                    continue;
                }
                box(ctx, bx, by, sw, sw, col);
                if ((col | 0xFF000000) == color) {
                    outline(ctx, bx - 1, by - 1, sw + 2, sw + 2, 0xFFFFFFFF);
                }
                hits.add(new Hit(bx, by, sw, sw, () -> setColor(col)));
            }
            int my2 = ly + 8 + rows * (sw + 3);
            button(ctx, leftX + 8, my2, leftW - 16, 14, moreColours ? "Fewer colours" : "More colours...", moreColours, false, mx, my,
                    () -> moreColours = !moreColours);
            if (moreColours) {
                // the square: saturation left to right, brightness top to bottom; the hue bar under it
                squareX = leftX + 8;
                squareY = my2 + 20;
                squareW = leftW - 16;
                squareH = 44;
                int step = 2;
                for (int yy = 0; yy < squareH; yy += step) {
                    for (int xx = 0; xx < squareW; xx += step) {
                        ctx.fill(squareX + xx, squareY + yy, squareX + Math.min(squareW, xx + step), squareY + Math.min(squareH, yy + step),
                                0xFF000000 | StylesTheme.hsv(hue, xx / (float) (squareW - 1), 1 - yy / (float) (squareH - 1)));
                    }
                }
                int kx = squareX + Math.round(saturation * (squareW - 1));
                int ky = squareY + Math.round((1 - value) * (squareH - 1));
                outline(ctx, kx - 2, ky - 2, 5, 5, 0xFFFFFFFF);
                hits.add(new Hit(squareX, squareY, squareW, squareH, () -> dragBar = 3));
                int hueY = squareY + squareH + 4;
                barX = squareX;
                barW = squareW;
                for (int i = 0; i < squareW; i++) {
                    ctx.fill(squareX + i, hueY, squareX + i + 1, hueY + 6, 0xFF000000 | StylesTheme.hsv(i / (float) squareW, 1F, 1F));
                }
                int hk = squareX + Math.round(hue * (squareW - 1));
                ctx.fill(hk - 1, hueY - 2, hk + 1, hueY + 8, 0xFFFFFFFF);
                hits.add(new Hit(squareX, hueY - 3, squareW, 12, () -> dragBar = 1));
                ctx.drawText(textRenderer, String.format("#%06X", color & 0xFFFFFF), squareX, hueY + 11, c.textDim, false);
                box(ctx, squareX + squareW - 14, hueY + 9, 14, 10, color);
            }
            ly += cardH + 6;
        }
        if (!tabs || leftPanel == 1) {
            // what belongs to this target: crosshair effects, item animation, the sides
            if (xhair()) {
                ly += effectsBox(ctx, leftX, ly, leftW, mx, my) + 6;
            }
            if (isItem()) {
                ly += animBox(ctx, leftX, ly, leftW, mx, my) + 6;
            }
            String[] sides = sideNames();
            if (sides.length > 0) {
                ly += sidePicker(ctx, leftX, ly, leftW, sides, mx, my) + 6;
            }
        }

        // 3: paint - the tools next to the title, the canvas under it
        step(ctx, 3, "Paint", midX, top);
        int toolW = 4 * 20 + 26 + 20 + 26;
        boolean toolsBelow = midX + 52 + toolW > rightX - 6;
        int tx = toolsBelow ? midX : midX + 52;
        int toolY = toolsBelow ? top + 14 : top - 4;
        String[][] tools = {{"pencil", "Pencil"}, {"eraser", "Eraser"}, {"fill", "Fill"}, {"pick", "Pick a colour from the drawing"}};
        for (int i = 0; i < tools.length; i++) {
            Tool t = Tool.values()[i];
            iconButton(ctx, tx, toolY, tools[i][0], tools[i][1], tool == t, mx, my, () -> tool = t);
            tx += 20;
        }
        iconButton(ctx, tx, toolY, "mirror", "Mirror", mirror, mx, my, () -> mirror = !mirror);
        tx += 26;
        iconButton(ctx, tx, toolY, "undo", "Undo (Ctrl+Z)", false, mx, my, this::undoStep);
        tx += 20;
        iconButton(ctx, tx, toolY, "redo", "Redo (Ctrl+Y)", false, mx, my, this::redoStep);
        tx += 26;
        int canvasTop = toolsBelow ? top + 36 : top + 18;
        int n = n();
        int room = Math.min(bottom - canvasTop - (ownFrames() ? 60 : 0), midW);
        cell = Math.max(4, room / n);
        int size = cell * n;
        canvasX = midX + Math.max(0, (midW - size) / 2);
        canvasY = canvasTop;
        box(ctx, canvasX - 3, canvasY - 3, size + 6, size + 6, c.base);
        int[] onionUnder = ownFrames() && onion && frameAt > 0 && !big ? frames.get(frameAt - 1) : null;
        for (int y = 0; y < n && !big; y++) {
            for (int x = 0; x < n; x++) {
                int p = px[y * stride() + x];
                int px0 = canvasX + x * cell;
                int py0 = canvasY + y * cell;
                if ((p >>> 24) < 255) {
                    int check = ((x + y) % 2 == 0) ? 0xFF2A2230 : 0xFF1C1622;
                    ctx.fill(px0, py0, px0 + cell, py0 + cell, check);
                }
                if (onionUnder != null && (onionUnder[y * 16 + x] >>> 24) != 0 && onionUnder[y * 16 + x] != p) {
                    ctx.fill(px0, py0, px0 + cell, py0 + cell, 0x55000000 | (onionUnder[y * 16 + x] & 0xFFFFFF));
                    if ((p >>> 24) == 0) {
                        continue;
                    }
                }
                if ((p >>> 24) != 0) {
                    ctx.fill(px0, py0, px0 + cell, py0 + cell, p);
                }
            }
        }
        if (big) {
            viewX = canvasX;
            viewY = canvasY;
            viewW = size;
            viewH = size;
            int hover = in(mx, my, viewX, viewY, viewW, viewH) && !turning ? preview3d.pickAt(mx, my) : -1;
            model(ctx, hover);
            String hint = "Left: paint - Right drag: turn - Scroll: zoom";
            if (textRenderer.getWidth(hint) > size - 8) {
                hint = "L: paint - R: turn - Wheel: zoom";
            }
            ctx.drawText(textRenderer, textRenderer.trimToWidth(hint, size - 8), canvasX + 4, canvasY + size - 12, c.textDim, false);
        }
        if (cell >= (xhair() ? 5 : 8) && !big) {
            for (int k = 1; k < n; k++) {
                ctx.fill(canvasX + k * cell, canvasY, canvasX + k * cell + 1, canvasY + size, 0x10000000);
                ctx.fill(canvasX, canvasY + k * cell, canvasX + size, canvasY + k * cell + 1, 0x10000000);
            }
        }
        if (mirror && !big) {
            ctx.fill(canvasX + size / 2, canvasY, canvasX + size / 2 + 1, canvasY + size, 0x88FFCF5A);
            if (xhair()) {
                ctx.fill(canvasX, canvasY + size / 2, canvasX + size, canvasY + size / 2 + 1, 0x88FFCF5A);
            }
        }
        if (!big && in(mx, my, canvasX, canvasY, size, size)) {
            int hx = canvasX + (mx - canvasX) / cell * cell;
            int hy = canvasY + (my - canvasY) / cell * cell;
            outline(ctx, hx - 1, hy - 1, cell + 2, cell + 2, 0xFFFFFFFF);
        }
        if (ownFrames() && !big) {
            frameStrip(ctx, canvasX, canvasY + size + 8, size, mx, my);
        }

        // 4: preview, name and save
        step(ctx, 4, "Name it and save", rightX, top);
        int sy = top + 16;
        int saveBlock = xhair() ? 30 : 64;
        boolean tight = !xhair() && bottom - sy - saveBlock - 6 < 70;
        if (tight) {
            saveBlock = 20; // name and SAVE in one row
        }
        int prevH = Math.max(22, Math.min(rightW + 24, bottom - sy - saveBlock - 6));
        box(ctx, rightX, sy, rightW, prevH, c.surface);
        if (!tight) {
            ctx.drawText(textRenderer, xhair() ? "IN THE GAME" : big ? "DRAWING" : "3D PREVIEW", rightX + 8, sy + 7, c.textDim, false);
        }
        if (!xhair()) {
            button(ctx, rightX + rightW - 50, sy + 4, 42, 14, big ? "SMALL" : "BIG", big, false, mx, my, () -> {
                big = !big;
                painting = false;
                turning = false;
            });
        }
        int toggles = crystal && prevH >= 80 ? 16 : 0;
        if (xhair()) {
            viewW = 0;
            viewH = 0;
            if (prevH >= 40) {
                crosshairPreview(ctx, rightX + 4, sy + 18, rightW - 8, prevH - 22);
            }
        } else if (prevH < 40) {
            if (!big) {
                viewW = 0;
                viewH = 0;
            }
        } else if (big) {
            int pc = Math.max(1, Math.min(rightW - 16, prevH - 24 - toggles) / 16);
            int pvx = rightX + (rightW - pc * 16) / 2;
            int[] shown = previewTex();
            for (int i = 0; i < 256; i++) {
                if ((shown[i] >>> 24) != 0) {
                    int x = pvx + i % 16 * pc;
                    int y = sy + 20 + i / 16 * pc;
                    ctx.fill(x, y, x + pc, y + pc, shown[i]);
                }
            }
        } else {
            viewX = rightX + 4;
            viewY = sy + 18;
            viewW = rightW - 8;
            viewH = prevH - 20 - toggles;
            model(ctx, -1);
        }
        if (toggles > 0) {
            int ty = sy + prevH - 16;
            int gw = textRenderer.getWidth("Glass") + 16;
            button(ctx, rightX + 6, ty, gw, 12, "Glass", showGlass, false, mx, my, () -> showGlass = !showGlass);
            button(ctx, rightX + 9 + gw, ty, textRenderer.getWidth("Spin") + 16, 12, "Spin", spin, false, mx, my, () -> spin = !spin);
        }

        int ny = sy + prevH + 6;
        if (xhair()) {
            int hw = (rightW - 4) / 2;
            button(ctx, rightX, ny, hw, 18, "START OVER", false, false, mx, my, () -> {
                remember();
                px = new int[XSTRIDE * XSTRIDE];
            });
            button(ctx, rightX + hw + 4, ny, hw, 18, "SAVE", false, true, mx, my, this::save);
        } else {
            int nameW = tight ? rightW - 50 : rightW;
            box(ctx, rightX, ny, nameW, 16, c.base);
            if (nameFocused) {
                outline(ctx, rightX, ny, nameW, 16, c.accent);
            }
            String shown = name.isEmpty() && !nameFocused ? "Name your drawing" : name
                    + (nameFocused && (System.currentTimeMillis() / 500) % 2 == 0 ? "_" : "");
            ctx.drawText(textRenderer, textRenderer.trimToWidth(shown, nameW - 8), rightX + 5, ny + 4,
                    name.isEmpty() && !nameFocused ? c.textDim : c.text, false);
            hits.add(new Hit(rightX, ny, nameW, 16, () -> nameFocused = true));
            if (tight) {
                button(ctx, rightX + nameW + 4, ny, 46, 16, "SAVE", false, true, mx, my, this::save);
            } else {
                button(ctx, rightX, ny + 20, rightW, 20, "SAVE", false, true, mx, my, this::save);
            }
            // no room under SAVE: "Start over" is the preview's title then
            String again = "Start over";
            int ax = rightX;
            int ay = tight ? sy + 7 : ny + 46;
            boolean ah = in(mx, my, ax, ay - 1, textRenderer.getWidth(again), 10);
            ctx.drawText(textRenderer, again, ax + (tight ? 8 : 0), ay, ah ? c.text : c.textDim, false);
            hits.add(new Hit(ax, ay - 1, textRenderer.getWidth(again) + (tight ? 8 : 0), 11, this::startOver));
            String only = "Only on this PC";
            if (!tight && textRenderer.getWidth(again) + textRenderer.getWidth(only) + 10 <= rightW) {
                ctx.drawText(textRenderer, only, rightX + rightW - textRenderer.getWidth(only), ny + 46, c.textDim, false);
            }
        }
        if (!message.isEmpty()) {
            ctx.drawText(textRenderer, textRenderer.trimToWidth(message, x1 - x0 - 20), x0 + 10, y1 - 12, c.good, false);
        }
        if (!tooltipText.isEmpty()) {
            int tw = textRenderer.getWidth(tooltipText) + 8;
            int ttx = Math.min(mx + 8, width - tw - 2);
            ctx.fill(ttx, my + 10, ttx + tw, my + 23, 0xF0101814);
            ctx.drawText(textRenderer, tooltipText, ttx + 4, my + 13, c.text, false);
        }
    }

    /** sky and grass with the crosshair at its real size and big, with its effects playing */
    private void crosshairPreview(DrawContext ctx, int x, int y, int w, int h) {
        int horizon = y + h * 3 / 5;
        ctx.fillGradient(x, y, x + w, horizon, 0xFF6E9FE0, 0xFFA9C8F0);
        ctx.fillGradient(x, horizon, x + w, y + h, 0xFF5E9A45, 0xFF3F6E2E);
        int n = xres;
        int[] g = new int[n * n];
        for (int i = 0; i < n * n; i++) {
            g[i] = px[(i / n) * XSTRIDE + i % n];
        }
        float unit = CrosshairFx.unitFor(n);
        // big: as large as fits (ring included), at most 3 GUI pixels per vanilla pixel
        float big = Math.max(unit, Math.min(3F * StylesCrosshair.SIZE / n, (h - 12) / (n + 8F)));
        ctx.enableScissor(x, y, x + w, y + h);
        CrosshairFx.render(ctx, g, n, x + w / 4F, y + h / 2F, unit, StylesUiConfig.crosshairOutline, true);
        CrosshairFx.render(ctx, g, n, x + w * 5 / 8F, y + h / 2F, big, StylesUiConfig.crosshairOutline, true);
        ctx.disableScissor();
    }

    // ---------------------------------------------------------------- animation

    private boolean animOn() {
        return isItem() && anim != 0;
    }

    private boolean ownFrames() {
        return isItem() && anim == OWN;
    }

    private int frameCount() {
        if (ownFrames()) {
            return frames.size();
        }
        return switch (anim) {
            case 3 -> 16;
            case 4, 5 -> 8;
            default -> 12;
        };
    }

    /** frame f of the animation: drawn by you, or made from the drawing */
    private int[] animFrame(int f) {
        if (ownFrames()) {
            return f == frameAt ? px : frames.get(f);
        }
        return makeFrame(px, anim, f, frameCount(), animColor, animStrength / 100F,
                bladeOnly && current().tab() == Tab.SWORD);
    }

    /** what the previews show: the animation playing, or the drawing while you paint */
    private int[] previewTex() {
        if (!animOn() || painting || (ownFrames() && frames.size() < 2)) {
            return px;
        }
        int n = frameCount();
        int f = (int) ((System.currentTimeMillis() * animFps / 1000) % n);
        return animFrame(f);
    }

    private static float noise(int x, int y, int f) {
        int h = x * 374761393 + y * 668265263 + f * 1442695041;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535F;
    }

    private static int mixRgb(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (a & 0xFF000000) | (r << 16) | (g << 8) | bl;
    }

    /**
     * One frame made from a 16x16 drawing. Only drawn pixels change (the outline of the item stays), and with
     * bladeOnly only the blade of a sword (everything up and right of the handle in the bottom left corner).
     */
    static int[] makeFrame(int[] src, int kind, int f, int n, int color, float strength, boolean bladeOnly) {
        int[] out = src.clone();
        float ph = f / (float) n;
        for (int i = 0; i < 256; i++) {
            int p = src[i];
            if ((p >>> 24) == 0) {
                continue;
            }
            int x = i % 16;
            int y = i / 16;
            int diag = x + (15 - y);
            if (bladeOnly && diag <= 12) {
                continue;
            }
            float bright = Math.max((p >> 16) & 0xFF, Math.max((p >> 8) & 0xFF, p & 0xFF)) / 255F;
            out[i] = switch (kind) {
                case 1 -> { // Shine: a light band runs up the blade
                    float pos = -4 + ph * 34;
                    yield mixRgb(p, color, Math.max(0, 1 - Math.abs(diag - pos) / 2.2F) * strength);
                }
                case 2 -> mixRgb(p, color, strength * 0.55F * (0.5F - 0.5F * (float) Math.cos(ph * Math.PI * 2)));
                case 3 -> { // Rainbow: colours run along it, light stays light
                    float h = ((x + y) / 30F + ph) % 1F;
                    int rb = 0xFF000000 | StylesTheme.hsv(h, 0.7F, 0.15F + 0.85F * bright);
                    yield mixRgb(p, rb, strength);
                }
                case 4 -> { // Fire: orange to yellow, flickering upwards
                    float k = noise(x, y + f, f / 2);
                    int fire = mixRgb(0xFFFF5A14, 0xFFFFDC50, k * 0.7F + bright * 0.3F);
                    yield mixRgb(p, fire, strength * 0.85F);
                }
                case 5 -> { // Electric: darker, with sparks in the colour
                    int dark = mixRgb(p, 0xFF283C78, 0.4F * strength);
                    yield noise(x, y, f) < 0.11F ? mixRgb(dark, color == 0xFFFFFFFF ? 0xFF96E6FF : color, strength) : dark;
                }
                case 6 -> { // Sparkle: a few pixels twinkle
                    float k = noise(x, y, f / 2);
                    yield k < 0.06F ? mixRgb(p, color, strength) : k < 0.1F ? mixRgb(p, color, strength * 0.4F) : p;
                }
                case 7 -> { // Drip: the colour runs down
                    float band = ((y - ph * 16 - x * 0.35F) % 7 + 7) % 7;
                    yield mixRgb(p, color, band < 2 ? strength * (1 - band / 2) : 0);
                }
                case 8 -> mixRgb(p, color, strength * 0.45F * (0.5F + 0.5F * (float) Math.sin((diag / 10F - ph) * Math.PI * 2)));
                default -> p;
            };
        }
        return out;
    }

    private void setAnim(int i) {
        if (i == anim) {
            return;
        }
        if (anim == OWN && !frames.isEmpty()) {
            frames.set(frameAt, px.clone());
        }
        anim = i;
        if (i == OWN && frames.isEmpty()) {
            frames.add(px.clone());
            frameAt = 0;
        }
    }

    private void selectFrame(int i) {
        if (i == frameAt || i < 0 || i >= frames.size()) {
            return;
        }
        frames.set(frameAt, px.clone());
        frameAt = i;
        System.arraycopy(frames.get(i), 0, px, 0, 256);
        undo.clear();
        redo.clear();
    }

    /** a new frame after this one: a copy of it, or the empty texture */
    private void addFrame(boolean copy) {
        if (frames.size() >= MAX_FRAMES) {
            message = "At most " + MAX_FRAMES + " frames";
            return;
        }
        int[] next = copy ? px.clone() : base.clone();
        frames.set(frameAt, px.clone());
        frames.add(frameAt + 1, next);
        frameAt++;
        System.arraycopy(next, 0, px, 0, 256);
        undo.clear();
        redo.clear();
    }

    private void deleteFrame() {
        if (frames.size() <= 1) {
            return;
        }
        frames.remove(frameAt);
        frameAt = Math.min(frameAt, frames.size() - 1);
        System.arraycopy(frames.get(frameAt), 0, px, 0, 256);
        undo.clear();
        redo.clear();
    }

    /** Own frames: a thumbnail per frame (click = paint it), then + / COPY / DELETE / ONION */
    private void frameStrip(DrawContext ctx, int x, int y, int w, int mx, int my) {
        StylesTheme c = StylesUiConfig.theme();
        int n = frames.size();
        int ps = Math.max(1, Math.min(2, (w - 4) / Math.max(1, n) / 18));
        int th = 16 * ps + 4;
        for (int i = 0; i < n; i++) {
            int fx = x + i * (th + 3);
            final int k = i;
            box(ctx, fx, y, th, th, i == frameAt ? c.accent : c.surface2);
            int[] g = i == frameAt ? px : frames.get(i);
            for (int p = 0; p < 256; p++) {
                if ((g[p] >>> 24) != 0) {
                    int gx = fx + 2 + p % 16 * ps;
                    int gy = y + 2 + p / 16 * ps;
                    ctx.fill(gx, gy, gx + ps, gy + ps, g[p]);
                }
            }
            hits.add(new Hit(fx, y, th, th, () -> selectFrame(k)));
        }
        int by = y + th + 4;
        int bx = x;
        String[] labels = {"+ NEW", "COPY", "DELETE", "ONION"};
        for (int i = 0; i < labels.length; i++) {
            int bw = textRenderer.getWidth(labels[i]) + 12;
            final int k = i;
            button(ctx, bx, by, bw, 14, labels[i], i == 3 && onion, false, mx, my, () -> {
                switch (k) {
                    case 0 -> addFrame(false);
                    case 1 -> addFrame(true);
                    case 2 -> deleteFrame();
                    default -> onion = !onion;
                }
            });
            bx += bw + 4;
        }
        String info = "Frame " + (frameAt + 1) + " / " + n;
        if (bx + textRenderer.getWidth(info) + 4 <= x + w) {
            ctx.drawText(textRenderer, info, bx + 4, by + 3, c.textDim, false);
        }
    }

    /** ANIMATION: the kinds as chips, then speed, strength, colour and Blade only; returns the height */
    private int animBox(DrawContext ctx, int x, int y, int w, int mx, int my) {
        StylesTheme c = StylesUiConfig.theme();
        int cx = x + 8;
        int rows = 1;
        for (String a : ANIMS) {
            int cw = textRenderer.getWidth(a) + 10;
            if (cx + cw > x + w - 8) {
                rows++;
                cx = x + 8;
            }
            cx += cw + 3;
        }
        boolean made = anim != 0 && anim != OWN;
        int h = 20 + rows * 17 + (anim == 0 ? 0 : 17) + (made ? 34 : 0) + 2;
        box(ctx, x, y, w, h, c.surface);
        ctx.drawText(textRenderer, "ANIMATION", x + 8, y + 7, c.textDim, false);
        cx = x + 8;
        int cy = y + 18;
        for (int i = 0; i < ANIMS.length; i++) {
            int cw = textRenderer.getWidth(ANIMS[i]) + 10;
            if (cx + cw > x + w - 8) {
                cx = x + 8;
                cy += 17;
            }
            final int k = i;
            button(ctx, cx, cy, cw, 14, ANIMS[i], anim == i, false, mx, my, () -> setAnim(k));
            cx += cw + 3;
        }
        cy += 17;
        if (anim == 0) {
            return h;
        }
        // speed
        ctx.drawText(textRenderer, "Speed " + animFps + " fps", x + 8, cy + 3, c.text, false);
        button(ctx, x + w - 44, cy, 16, 14, "-", false, false, mx, my, () -> animFps = Math.max(2, animFps - 2));
        button(ctx, x + w - 24, cy, 16, 14, "+", false, false, mx, my, () -> animFps = Math.min(20, animFps + 2));
        cy += 17;
        if (!made) {
            return h;
        }
        ctx.drawText(textRenderer, "Strength " + animStrength + "%", x + 8, cy + 3, c.text, false);
        button(ctx, x + w - 44, cy, 16, 14, "-", false, false, mx, my, () -> animStrength = Math.max(10, animStrength - 15));
        button(ctx, x + w - 24, cy, 16, 14, "+", false, false, mx, my, () -> animStrength = Math.min(100, animStrength + 15));
        cy += 17;
        int sz = 12;
        for (int i = 0; i < ANIM_COLORS.length; i++) {
            int col = ANIM_COLORS[i];
            int bx = x + 8 + i * (sz + 4);
            box(ctx, bx, cy + 1, sz, sz, col);
            if (col == animColor) {
                outline(ctx, bx - 1, cy, sz + 2, sz + 2, c.gold);
            }
            hits.add(new Hit(bx, cy + 1, sz, sz, () -> animColor = col));
        }
        // the pen colour as animation colour
        int bx = x + 8 + ANIM_COLORS.length * (sz + 4);
        box(ctx, bx, cy + 1, sz, sz, color);
        ctx.drawText(textRenderer, "pen", bx + sz + 3, cy + 3, c.textDim, false);
        hits.add(new Hit(bx, cy + 1, sz, sz, () -> animColor = color));
        if (current().tab() == Tab.SWORD) {
            int bw = textRenderer.getWidth("Blade only") + 10;
            button(ctx, x + w - 8 - bw, cy, bw, 14, "Blade only", bladeOnly, false, mx, my, () -> bladeOnly = !bladeOnly);
        }
        return h;
    }

    private static final String[][] FX = {
            {"Cooldown ring", "Ring"}, {"Red on players", "Red"}, {"Hit marker", "Hit X"}, {"Glow", "Glow"},
            {"Rainbow", "Rainbow"}, {"Spin on crit", "Spin"}, {"Breathe", "Breathe"}, {"Opens moving", "Spread"}};

    private static boolean fxOn(int i) {
        return switch (i) {
            case 0 -> StylesUiConfig.xfxRing;
            case 1 -> StylesUiConfig.xfxRed;
            case 2 -> StylesUiConfig.xfxHit;
            case 3 -> StylesUiConfig.xfxGlow;
            case 4 -> StylesUiConfig.xfxRainbow;
            case 5 -> StylesUiConfig.xfxSpin;
            case 6 -> StylesUiConfig.xfxBreathe;
            default -> StylesUiConfig.xfxSpread;
        };
    }

    private static void fxToggle(int i) {
        switch (i) {
            case 0 -> StylesUiConfig.xfxRing = !StylesUiConfig.xfxRing;
            case 1 -> StylesUiConfig.xfxRed = !StylesUiConfig.xfxRed;
            case 2 -> StylesUiConfig.xfxHit = !StylesUiConfig.xfxHit;
            case 3 -> StylesUiConfig.xfxGlow = !StylesUiConfig.xfxGlow;
            case 4 -> StylesUiConfig.xfxRainbow = !StylesUiConfig.xfxRainbow;
            case 5 -> StylesUiConfig.xfxSpin = !StylesUiConfig.xfxSpin;
            case 6 -> StylesUiConfig.xfxBreathe = !StylesUiConfig.xfxBreathe;
            default -> StylesUiConfig.xfxSpread = !StylesUiConfig.xfxSpread;
        }
        StylesUiConfig.save();
    }

    /** EFFECTS: 8 switches in two columns, they apply right away; returns the height */
    private int effectsBox(DrawContext ctx, int x, int y, int w, int mx, int my) {
        StylesTheme c = StylesUiConfig.theme();
        int h = 20 + 4 * 17;
        box(ctx, x, y, w, h, c.surface);
        ctx.drawText(textRenderer, "EFFECTS", x + 8, y + 7, c.textDim, false);
        String note = "apply right away";
        ctx.drawText(textRenderer, note, x + w - 8 - textRenderer.getWidth(note), y + 7, c.textDim, false);
        int cw = (w - 19) / 2;
        boolean longNames = true;
        for (String[] f : FX) {
            longNames &= textRenderer.getWidth(f[0]) + 8 <= cw;
        }
        for (int i = 0; i < FX.length; i++) {
            final int k = i;
            int bx = x + 8 + (i % 2) * (cw + 3);
            int by = y + 19 + (i / 2) * 17;
            button(ctx, bx, by, cw, 14, FX[i][longNames ? 0 : 1], fxOn(i), false, mx, my, () -> fxToggle(k));
        }
        return h;
    }

    private List<String> wrap(String text, int w) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (textRenderer.getWidth(next) > w && !line.isEmpty()) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(next);
            }
        }
        if (!line.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        boolean onButton = hits.stream().anyMatch(h -> in(mx, my, h.x(), h.y(), h.w(), h.h()));
        if (!onButton && in(mx, my, viewX, viewY, viewW, viewH)) {
            nameFocused = false;
            int id = big && click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT ? preview3d.pickAt(mx, my) : -1;
            if (id >= 0) {
                painting3d = true;
                paint3d(id, true);
                return true;
            }
            if (doubled) {
                preview3d.reset();
            }
            turning = true;
            return true;
        }
        if (!big && in(mx, my, canvasX, canvasY, cell * n(), cell * n())) {
            nameFocused = false;
            if (click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                int x = (int) ((mx - canvasX) / cell);
                int y = (int) ((my - canvasY) / cell);
                if ((px[y * stride() + x] >>> 24) != 0) {
                    setColor(px[y * stride() + x]);
                }
                return true;
            }
            painting = true;
            paintAt(mx, my, true);
            return true;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (in(mx, my, h.x(), h.y(), h.w(), h.h())) {
                nameFocused = false;
                h.action().run();
                if (dragBar != 0) {
                    dragBars(mx, my);
                }
                return true;
            }
        }
        nameFocused = false;
        return super.mouseClicked(click, doubled);
    }

    private void dragBars(double mx, double my) {
        if (dragBar == 3) {
            saturation = (float) Math.max(0, Math.min(1, (mx - squareX) / Math.max(1, squareW - 1)));
            value = (float) Math.max(0, Math.min(1, 1 - (my - squareY) / Math.max(1, squareH - 1)));
        } else {
            hue = (float) Math.max(0, Math.min(1, (mx - barX) / Math.max(1, barW - 1)));
        }
        colourFromSquare();
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (turning) {
            preview3d.drag(offsetX, offsetY);
            return true;
        }
        if (painting3d) {
            int id = preview3d.pickAt(click.x(), click.y());
            if (id >= 0) {
                paint3d(id, false);
            }
            return true;
        }
        if (painting && tool != Tool.FILL && tool != Tool.PICK) {
            paintAt(click.x(), click.y(), false);
            return true;
        }
        if (dragBar != 0) {
            dragBars(click.x(), click.y());
            return true;
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        painting = false;
        painting3d = false;
        turning = false;
        dragBar = 0;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (in(mouseX, mouseY, viewX, viewY, viewW, viewH)) {
            preview3d.scroll(verticalAmount);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    /** The 3D model with every side as it is now. */
    private void model(DrawContext ctx, int hover) {
        Tab t = current().tab();
        if (isItem()) {
            preview3d.render(ctx, viewX, viewY, viewW, viewH, new int[][]{previewTex()}, new int[]{0}, true, hover);
            return;
        }
        int[][] tex = new int[6][];
        int[] ids = new int[6];
        for (int i = 0; i < 6; i++) {
            if (t == Tab.CRYSTAL && !sameAll) {
                tex[i] = faceNow(i);
                ids[i] = i;
            } else if (t == Tab.ANCHOR) {
                int f = i < 4 ? 0 : i - 3;
                tex[i] = faceNow(f);
                ids[i] = f;
            } else {
                tex[i] = px;
                ids[i] = face;
            }
        }
        int[][] glass = t == Tab.CRYSTAL && showGlass ? glassFaces() : null;
        preview3d.render(ctx, viewX, viewY, viewW, viewH, tex, ids, false, glass, spin, hover);
    }

    /** "SIDE YOU PAINT" with a chip per side (crystal: All first); returns its height. */
    private int sidePicker(DrawContext ctx, int x, int y, int w, String[] sides, int mx, int my) {
        StylesTheme c = StylesUiConfig.theme();
        boolean crystal = current().tab() == Tab.CRYSTAL;
        List<String> labels = new ArrayList<>();
        if (crystal) {
            labels.add("All");
        }
        labels.addAll(List.of(sides));
        // lay the chips out in rows first, so the box gets the right height
        int cx = x + 8;
        int rows = 1;
        for (String l : labels) {
            int cw = textRenderer.getWidth(l) + 10;
            if (cx + cw > x + w - 8) {
                rows++;
                cx = x + 8;
            }
            cx += cw + 3;
        }
        int h = 20 + rows * 17;
        box(ctx, x, y, w, h, c.surface);
        ctx.drawText(textRenderer, "SIDE YOU PAINT", x + 8, y + 7, c.textDim, false);
        cx = x + 8;
        int cy = y + 18;
        for (int i = 0; i < labels.size(); i++) {
            String l = labels.get(i);
            int cw = textRenderer.getWidth(l) + 10;
            if (cx + cw > x + w - 8) {
                cx = x + 8;
                cy += 17;
            }
            int side = crystal ? i - 1 : i;
            boolean on = crystal ? (side < 0 ? sameAll : !sameAll && face == side) : face == side;
            button(ctx, cx, cy, cw, 14, l, on, false, mx, my, () -> {
                if (side < 0) {
                    allSides();
                } else if (crystal) {
                    oneSide(side);
                } else {
                    selectFace(side);
                }
            });
            cx += cw + 3;
        }
        return h;
    }

    /** Items are thin like in your hand, blocks and the crystal are cubes. */
    private boolean isItem() {
        Tab t = current().tab();
        return t == Tab.TOTEM || t == Tab.PEARL || t == Tab.GAP || t == Tab.SWORD;
    }

    /** dev test only: show a target, small or big */
    void testShow(int index, boolean bigView) {
        if (index != target || full == null) {
            target = index;
            full = null;
            load();
        }
        big = bigView && !xhair();
        if (xhair()) {
            int keep = color;
            tool = Tool.PENCIL;
            mirror = true;
            color = 0xFFFF50C8;
            set(3, 3);
            set(4, 4);
            color = 0xFF5AD7FF;
            set(7, 7);
            color = keep;
            if (bigView) {
                save();
                BaulooStylesClient.LOGGER.info("[SkyTest] crosshair saved: mode {} colors {}", StylesUiConfig.crosshairMode,
                        StylesUiConfig.crosshairPixelColors.length());
            }
            return;
        }
        if (bigView && current().tab() == Tab.ANCHOR) {
            int keep = color;
            color = 0xFFB45AFF;
            for (int i = 0; i < 6; i++) {
                paint3d(256 + (5 + i) * 16 + 5 + i, i == 0);
            }
            color = keep;
        }
        if (bigView && current().tab() == Tab.CRYSTAL) {
            oneSide(0);
            for (int i = 0; i < 16; i++) {
                px[i * 16 + i] = 0xFFFF50C8;
            }
        }
    }

    @Override
    public void removed() {
        preview3d.close();
        super.removed();
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        boolean ctrl = (input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
        if (nameFocused) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && !name.isEmpty()) {
                name = name.substring(0, name.length() - 1);
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER) {
                nameFocused = false;
                save();
                return true;
            }
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                nameFocused = false;
                return true;
            }
        }
        if (ctrl && key == GLFW.GLFW_KEY_Z && !undo.isEmpty()) {
            undoStep();
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_Y && !redo.isEmpty()) {
            redoStep();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (!nameFocused || !input.isValidChar()) {
            return false;
        }
        String typed = input.asString();
        if (typed.matches("[A-Za-z0-9 _-]") && name.length() < 20) {
            name += typed;
        }
        return true;
    }

    @Override
    public void close() {
        MinecraftClient.getInstance().setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
