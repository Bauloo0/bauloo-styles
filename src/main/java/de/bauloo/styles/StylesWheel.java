package de.bauloo.styles;

import de.bauloo.styles.BaulooStylesClient.Tab;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The quick wheel: hold its key in game, a ring with your saved looks (MY LOOKS in Presets) shows up,
 * move the mouse towards one and let go - that look is on. No menu needed.
 * Its key and the Vanilla view key are normal Minecraft keys (Controls > Bauloo Styles, or the buttons on
 * the Presets page): V and B on first start.
 */
public final class StylesWheel {

    /** at most this many looks on the ring; more go on the next page (scroll) */
    static final int MAX = 8;

    private static final KeyBinding.Category CATEGORY = KeyBinding.Category.create(Identifier.of(BaulooStylesClient.MOD_ID, "main"));
    // both start without a key: nobody should open the wheel by accident in a fight (set on the Presets page)
    static final KeyBinding WHEEL = new KeyBinding("key.bauloo_styles.wheel", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY);
    static final KeyBinding VANILLA = new KeyBinding("key.bauloo_styles.vanilla", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY);

    private static boolean wasDown;
    /** dev test: the key counts as held, and the mouse sits this far from the middle */
    static boolean testHold;
    static int[] testMouse;

    private StylesWheel() {
    }

    public static void register() {
        KeyBindingHelper.registerKeyBinding(WHEEL);
        KeyBindingHelper.registerKeyBinding(VANILLA);
    }

    // ------------------------------------------------------------- keys

    /** sets a key (from the buttons on the Presets page) and saves it with the other Minecraft keys */
    static void set(KeyBinding binding, InputUtil.Key value) {
        binding.setBoundKey(value == null ? InputUtil.UNKNOWN_KEY : value);
        KeyBinding.updateKeysByCode();
        MinecraftClient.getInstance().options.write();
    }

    static boolean isSet(KeyBinding binding) {
        InputUtil.Key k = KeyBindingHelper.getBoundKeyOf(binding);
        return k != null && !k.equals(InputUtil.UNKNOWN_KEY) && k.getCode() >= 0;
    }

    /** what a button shows: "V", or "None" */
    static String label(KeyBinding binding) {
        return isSet(binding) ? binding.getBoundKeyLocalizedText().getString() : "None";
    }

    public static String label() {
        return label(WHEEL);
    }

    /** the key is held right now (also works while a screen is open) */
    static boolean down(MinecraftClient client) {
        if (testHold) {
            return true;
        }
        if (!isSet(WHEEL)) {
            return false;
        }
        InputUtil.Key k = KeyBindingHelper.getBoundKeyOf(WHEEL);
        if (k.getCategory() == InputUtil.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(client.getWindow().getHandle(), k.getCode()) == GLFW.GLFW_PRESS;
        }
        return InputUtil.isKeyPressed(client.getWindow(), k.getCode());
    }

    /** every client tick: the wheel key went down in game -> the wheel opens; the vanilla key switches */
    static void tick(MinecraftClient client) {
        boolean down = down(client);
        if (down && !wasDown && client.currentScreen == null && client.player != null
                && !InputUtil.isKeyPressed(client.getWindow(), GLFW.GLFW_KEY_F3)) {
            client.setScreen(new WheelScreen());
        }
        wasDown = down;
        while (VANILLA.wasPressed()) {
            if (client.currentScreen == null && client.player != null) {
                VanillaView.toggle();
            }
        }
    }

    // ------------------------------------------------------------- the ring

    static final class WheelScreen extends Screen {

        private static final Identifier CIRCLE = Identifier.of(BaulooStylesClient.MOD_ID, "textures/gui/hud_circle.png");
        private final List<StylesPresets.Preset> all;
        private List<StylesPresets.Preset> looks;
        /** the page you were on last time (kept while the game runs) */
        private static int page;
        private final long opened = System.currentTimeMillis();
        private int hovered = -1;
        private boolean done;
        /** the look you let go on, when it has Extras: asks with or without them */
        private StylesPresets.Preset asking;
        private int askX, askY, askW, askH;

        WheelScreen() {
            super(Text.literal("Quick Wheel"));
            all = new ArrayList<>(StylesPresets.all());
            setPage(page);
        }

        private int pages() {
            return Math.max(1, (all.size() + MAX - 1) / MAX);
        }

        private void setPage(int p) {
            page = Math.floorMod(p, pages());
            looks = all.subList(page * MAX, Math.min(all.size(), page * MAX + MAX));
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
            if (asking == null && pages() > 1 && verticalAmount != 0) {
                setPage(page + (verticalAmount < 0 ? 1 : -1));
            }
            return true;
        }

        @Override
        public boolean shouldPause() {
            return false;
        }

        @Override
        public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
            // no blur: the game stays visible behind the ring
        }

        @Override
        public void render(DrawContext ctx, int mx, int my, float delta) {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (asking != null) {
                ask(ctx, mx, my);
                return;
            }
            if (!done && !down(mc)) {
                // let go of the key: use the look you point at
                pick();
                return;
            }
            if (testMouse != null) {
                mx = width / 2 + testMouse[0];
                my = height / 2 + testMouse[1];
            }
            StylesTheme c = StylesUiConfig.theme();
            float t = Math.min(1F, (System.currentTimeMillis() - opened) / 140F);
            float ease = 1F - (1F - t) * (1F - t) * (1F - t);
            ctx.fill(0, 0, width, height, ((int) (0x70 * ease) << 24));
            int cx = width / 2;
            int cy = height / 2;
            int radius = Math.round(Math.min(96, height * 0.3F) * (0.75F + 0.25F * ease));
            int alpha = Math.round(255 * ease);

            // the dark disc behind the ring
            int disc = radius + 36;
            circle(ctx, cx, cy, disc, StylesTheme.withAlpha(0x101816, Math.round(0xB8 * ease)));
            circle(ctx, cx, cy, radius - 30, StylesTheme.withAlpha(0x0B110F, Math.round(0xD0 * ease)));

            int n = looks.size();
            hovered = -1;
            double dx = mx - cx;
            double dy = my - cy;
            if (n > 0 && dx * dx + dy * dy > 14 * 14) {
                double angle = Math.toDegrees(Math.atan2(dy, dx)) + 90;
                double step = 360.0 / n;
                hovered = (int) Math.floor(((angle + step / 2) % 360 + 360) % 360 / step);
            }

            for (int i = 0; i < n; i++) {
                double a = Math.toRadians(-90 + i * 360.0 / n);
                int sx = cx + (int) Math.round(Math.cos(a) * radius);
                int sy = cy + (int) Math.round(Math.sin(a) * radius);
                slot(ctx, c, looks.get(i), sx, sy, i == hovered, alpha);
            }

            // the middle: the look you point at
            if (n == 0) {
                centered(ctx, "No looks yet", cx, cy - 10, StylesTheme.withAlpha(c.text, alpha), 1F);
                centered(ctx, "Save one in the menu: PRESETS", cx, cy + 4, StylesTheme.withAlpha(c.textSoft, alpha), 0.75F);
            } else if (hovered >= 0) {
                StylesPresets.Preset look = looks.get(hovered);
                centered(ctx, cut(look.name(), (radius - 34) * 2), cx, cy - 8, StylesTheme.withAlpha(c.text, alpha), 1.25F);
                int count = (int) look.styles().values().stream().filter(v -> v != null).count();
                String sub = BaulooStylesConfigScreen.wearing(look) ? "ON NOW" : count + (count == 1 ? " style" : " styles");
                centered(ctx, sub, cx, cy + 7, StylesTheme.withAlpha(BaulooStylesConfigScreen.wearing(look) ? c.good : c.textSoft, alpha), 0.75F);
            } else {
                centered(ctx, "Point at a look", cx, cy - 4, StylesTheme.withAlpha(c.textSoft, alpha), 0.85F);
            }
            if (pages() > 1) {
                // page dots under the name, arrows left and right of the ring
                int dots = pages();
                int dx0 = cx - (dots * 7 - 3) / 2;
                for (int i = 0; i < dots; i++) {
                    int col = i == page ? c.accent : 0x60FFFFFF;
                    ctx.fill(dx0 + i * 7, cy + 20, dx0 + i * 7 + 4, cy + 24, StylesTheme.withAlpha(col, alpha));
                }
                centered(ctx, "<", cx - disc - 8, cy - 4, StylesTheme.withAlpha(c.textSoft, alpha), 1.2F);
                centered(ctx, ">", cx + disc + 8, cy - 4, StylesTheme.withAlpha(c.textSoft, alpha), 1.2F);
            }
            String hint = "Let go of " + label() + " to use it  -  " + (pages() > 1 ? "Scroll for page " + (Math.floorMod(page + 1, pages()) + 1) + "  -  " : "") + "Esc to cancel";
            centered(ctx, hint, cx, cy - disc - 12, StylesTheme.withAlpha(0xFFFFFF, Math.round(alpha * 0.75F)), 0.75F);
        }

        /** one look on the ring: a circle with four of its styles inside, the name under it */
        private void slot(DrawContext ctx, StylesTheme c, StylesPresets.Preset look, int x, int y, boolean hover, int alpha) {
            int size = hover ? 54 : 44;
            boolean on = BaulooStylesConfigScreen.wearing(look);
            int ring = hover ? c.accent : on ? c.good : 0x50FFFFFF;
            circle(ctx, x, y, size / 2 + (hover ? 3 : 1), StylesTheme.withAlpha(ring, hover ? alpha : Math.round(alpha * 0.8F)));
            circle(ctx, x, y, size / 2, StylesTheme.withAlpha(0x17221F, alpha));
            // four styles in the square that fits inside the circle
            List<String> folders = new ArrayList<>();
            for (Tab value : Tab.values()) {
                String folder = look.styles().get(value);
                if (folder != null) {
                    folders.add(folder);
                }
                if (folders.size() == 4) {
                    break;
                }
            }
            int inner = Math.round(size * 0.68F);
            int cell = (inner - 2) / 2;
            int ox = x - (cell * 2 + 2) / 2;
            int oy = y - (cell * 2 + 2) / 2;
            if (folders.isEmpty()) {
                centered(ctx, "Vanilla", x, y - 3, StylesTheme.withAlpha(c.textDim, alpha), 0.6F);
            } else if (folders.size() == 1) {
                picture(ctx, folders.get(0), ox, oy, cell * 2 + 2, alpha);
            } else {
                for (int i = 0; i < folders.size(); i++) {
                    picture(ctx, folders.get(i), ox + (i % 2) * (cell + 2), oy + (i / 2) * (cell + 2), cell, alpha);
                }
            }
            int nameColor = hover ? c.text : c.textSoft;
            centered(ctx, cut(look.name(), 80), x, y + size / 2 + 5, StylesTheme.withAlpha(nameColor, alpha), 0.75F);
        }

        private static void picture(DrawContext ctx, String folder, int x, int y, int s, int alpha) {
            Identifier pic = BaulooStylesConfigScreen.stylePicture(folder);
            if (pic == null) {
                ctx.fill(x, y, x + s, y + s, StylesTheme.withAlpha(0x2A3A35, alpha));
                return;
            }
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, pic, x, y, 0, 0, s, s, 256, 256, 256, 256, (alpha << 24) | 0xFFFFFF);
        }

        private static void circle(DrawContext ctx, int cx, int cy, int r, int color) {
            if (r <= 0) {
                return;
            }
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, CIRCLE, cx - r, cy - r, 0, 0, r * 2, r * 2, 64, 64, 64, 64, color);
        }

        private void centered(DrawContext ctx, String text, int x, int y, int color, float scale) {
            var m = ctx.getMatrices();
            m.pushMatrix();
            m.translate(x - textRenderer.getWidth(text) * scale / 2F, y);
            m.scale(scale, scale);
            ctx.drawText(textRenderer, text, 0, 0, color, true);
            m.popMatrix();
        }

        private String cut(String text, int max) {
            if (textRenderer.getWidth(text) <= max) {
                return text;
            }
            String s = text;
            while (s.length() > 1 && textRenderer.getWidth(s + "...") > max) {
                s = s.substring(0, s.length() - 1);
            }
            return s + "...";
        }

        private void pick() {
            done = true;
            StylesPresets.Preset look = hovered >= 0 && hovered < looks.size() ? looks.get(hovered) : null;
            if (look != null && !look.extras().isEmpty()) {
                // the look has Extras: ask first (the screen stays open for the two buttons)
                asking = look;
                return;
            }
            MinecraftClient.getInstance().setScreen(null);
            if (look != null && !BaulooStylesConfigScreen.wearing(look)) {
                BaulooStylesConfigScreen.useLookInGame(look, false, false);
            }
        }

        /** dev test: answer "with Extras" */
        void testPage(int p) {
            setPage(p);
        }

        void testAnswer() {
            if (asking != null) {
                answer(true);
            }
        }

        private void answer(boolean withExtras) {
            StylesPresets.Preset look = asking;
            asking = null;
            MinecraftClient.getInstance().setScreen(null);
            BaulooStylesConfigScreen.useLookInGame(look, withExtras, false);
        }

        /** "Copy its Extras too?" with two buttons */
        private void ask(DrawContext ctx, int mx, int my) {
            StylesTheme c = StylesUiConfig.theme();
            ctx.fill(0, 0, width, height, 0x90000000);
            askW = Math.min(240, width - 20);
            askH = 74;
            askX = (width - askW) / 2;
            askY = (height - askH) / 2;
            SpotifyHud.roundRect(ctx, askX, askY, askW, askH, 6, StylesTheme.withAlpha(0x131D1A, 0xF2));
            ctx.drawText(textRenderer, cut("Use \"" + asking.name() + "\"", askW - 20), askX + 10, askY + 9, c.text, true);
            ctx.drawText(textRenderer, cut("Copy its Extras too?", askW - 20), askX + 10, askY + 22, c.textSoft, false);
            String[] labels = {"WITH EXTRAS", "STYLES ONLY"};
            int bw = (askW - 26) / 2;
            for (int i = 0; i < 2; i++) {
                int bx = askX + 10 + i * (bw + 6);
                int by = askY + askH - 26;
                boolean hover = mx >= bx && mx < bx + bw && my >= by && my < by + 16;
                int fill = i == 0 ? (hover ? c.accentBright : c.accent) : (hover ? c.surfaceHover : c.surface2);
                SpotifyHud.roundRect(ctx, bx, by, bw, 16, 3, fill);
                int tc = i == 0 ? c.onAccent : c.text;
                ctx.drawText(textRenderer, labels[i], bx + (bw - textRenderer.getWidth(labels[i])) / 2, by + 4, tc, false);
            }
            centered(ctx, "1 / 2 on the keyboard works too  -  Esc to cancel", width / 2, askY + askH + 6,
                    StylesTheme.withAlpha(0xFFFFFF, 0xB0), 0.7F);
        }

        @Override
        public boolean mouseClicked(Click click, boolean doubled) {
            if (asking != null) {
                int bw = (askW - 26) / 2;
                int by = askY + askH - 26;
                for (int i = 0; i < 2; i++) {
                    int bx = askX + 10 + i * (bw + 6);
                    if (click.x() >= bx && click.x() < bx + bw && click.y() >= by && click.y() < by + 16) {
                        answer(i == 0);
                        return true;
                    }
                }
                return true;
            }
            if (!done) {
                pick();
            }
            return true;
        }

        @Override
        public boolean keyPressed(KeyInput input) {
            if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
                done = true;
                asking = null;
                close();
                return true;
            }
            if (asking != null && (input.key() == GLFW.GLFW_KEY_1 || input.key() == GLFW.GLFW_KEY_2)) {
                answer(input.key() == GLFW.GLFW_KEY_1);
            } else if (asking == null && (input.key() == GLFW.GLFW_KEY_RIGHT || input.key() == GLFW.GLFW_KEY_D)) {
                setPage(page + 1);
            } else if (asking == null && (input.key() == GLFW.GLFW_KEY_LEFT || input.key() == GLFW.GLFW_KEY_A)) {
                setPage(page - 1);
            }
            return true;
        }
    }
}
