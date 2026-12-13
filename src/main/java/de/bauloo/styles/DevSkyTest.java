package de.bauloo.styles;

import de.bauloo.styles.mixin.ButtonPressAccessor;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;

/**
 * Dev check for the version ports (only with bauloo.audit and a "bauloo-skytest" file in the run folder):
 * makes a new world, looks at the sky and takes a screenshot at four times of day with the time changer.
 * Shows that the pack sky and the time changer both work on that version.
 */
final class DevSkyTest {

    private static final int[] TIMES = {1000, 6000, 12800, 18000};
    private static final int WAIT = 200;
    private static final int STEP = 60;

    private DevSkyTest() {
    }

    /** where the camera looks: the sky by default, the ground when the test file says "ground" */
    private static float pitch = -30.0F;
    /** "crystal": an end crystal right in front of the player, to see which texture it gets */
    private static boolean crystal;
    /** "outline": your own player from behind with Player Outline on, at two thicknesses */
    private static boolean outline;
    /** "totem": a totem pop cloud in front of the camera, Totem Pop plus signs, then vanilla */
    private static boolean totem;
    /** "kill": the special kill effects one after another, a few screenshots of each */
    private static boolean kill;
    /** "pet": every pet one after another, seen from the front */
    private static boolean pet;
    /** "xmascos": every Christmas cosmetic one after another, a screenshot of each */
    private static boolean xmascos;
    /** "skyfx": all sky effects at night, looking north, east, south, west and up */
    private static boolean skyfx;
    /** the second set (SkyExtras): fireworks, sleigh, snow, planet, nebula, lanterns, halo */
    private static boolean skynew;
    private static boolean skymenu;
    /** "draw": the draw menu with its 3D preview, small and big, for an item, a block and the anchor */
    private static boolean draw;
    /** "menu": the styles menu, a screenshot of its first page (for mockups) */
    private static boolean menu;
    /** "menu plain": the menu without the tour on top */
    private static boolean plain;
    /** "menu plain world": the menu in the World theme on the platform */
    /** "xmas": the menu in the Christmas theme (with "menu plain") */
    private static boolean xmas;
    /** "menu aichat": the AI chat window with an example */
    private static boolean aiTest;
    /** "mace": every mace effect on a flat field, a few screenshots of each */
    private static boolean mace;
    /** "front": you in third person from the front on the platform, one screenshot (for mockups) */
    private static boolean front;
    /** "lyrics": the Spotify card with made-up test lines, every lyrics style, a few screenshots each */
    private static boolean lyrics;
    /** "drawx": Draw your own with the crosshair target */
    private static boolean drawXhair;
    /** "cos3d": the 3D cosmetics, two screenshots each, then the menu page */
    private static boolean cos3d;
    /** "xhair": the crosshair as Circle (premade), as a drawn one and vanilla, one screenshot each */
    private static boolean xhair;
    /** "skyhand": a sword in the hand, the sky pack off and on again (like changing the sky), screenshots of the hand */
    private static boolean skyhand;
    /** "skysong": the lyrics in the world - Sky Aurora, Sky Sunset, Float - a few screenshots each */
    private static boolean skysong;
    /** "wheel": the quick wheel with five test looks, pointing at two of them, then using one */
    private static boolean wheel;
    private static final float[][] LOOKS = {{180, -22}, {-12, -62}, {0, -88}, {90, -28}};
    /** skynew: ahead (fireworks, sleigh, lanterns), the planet, the nebula, straight up (moon halo), level (snow) */
    private static final float[][] NEW_LOOKS = {{180, -24}, {180, -24}, {-30, -36}, {70, -50}, {0, -88}, {180, 4}};
    private static String[] KILLS = {"ufo", "blackhole", "meteor", "grave", "snap", "rocket", "anvil", "tornado", "freeze"};

    private static void totemCloud(net.minecraft.client.MinecraftClient c) {
        net.minecraft.util.math.Vec3d at = c.player.getEyePos().add(c.player.getRotationVector().multiply(3));
        java.util.Random r = new java.util.Random(1);
        for (int i = 0; i < 60; i++) {
            // the way a real pop goes (through the world, so Particles: Minimal applies)
            c.world.addParticleClient(net.minecraft.particle.ParticleTypes.TOTEM_OF_UNDYING,
                    at.x + r.nextGaussian() * 0.6, at.y + r.nextGaussian() * 0.6, at.z + r.nextGaussian() * 0.6,
                    r.nextGaussian() * 0.05, r.nextGaussian() * 0.05 + 0.05, r.nextGaussian() * 0.05);
        }
    }

    static void start(java.io.File file) {
        try {
            String mode = java.nio.file.Files.readString(file.toPath());
            if (mode.contains("ground")) {
                pitch = 35.0F;
            }
            crystal = mode.contains("crystal");
            outline = mode.contains("outline");
            totem = mode.contains("totem");
            kill = mode.contains("kill");
            if (mode.contains("killsimple")) {
                KILLS = new String[]{"blacklightning", "thunderstorm", "frostbolt", "sworddrop"};
            }
            if (mode.contains("killnew")) {
                KILLS = new String[]{"dragon", "reaper", "blades", "katana"};
                pitch = 12.0F;
            }
            pet = mode.contains("pet");
            cos3d = mode.contains("cos3d");
            xmascos = mode.contains("xmascos");
            if (xmascos || cos3d) {
                pitch = 8.0F;
            }
            skynew = mode.contains("skynew");
            skymenu = mode.contains("skymenu");
            skyfx = mode.contains("skyfx") || skynew;
            draw = mode.contains("draw");
            drawXhair = mode.contains("drawx");
            menu = mode.contains("menu");
            plain = mode.contains("plain");
            xmas = mode.contains("xmas");
            if (xmas) {
                StylesUiConfig.accent = 0xE8364F;
                StylesUiConfig.background = StylesTheme.Background.CHRISTMAS;
            }
            aiTest = mode.contains("aichat");
            plain |= aiTest;
            mace = mode.contains("mace");
            front = mode.contains("front");
            lyrics = mode.contains("lyrics");
            xhair = mode.contains("xhair");
            skyhand = mode.contains("skyhand");
            skysong = mode.contains("skysong");
            wheel = mode.contains("wheel");
            if (front) {
                pitch = 5.0F;
            }
            if (mace) {
                pitch = -18.0F;
            }
            if (pet) {
                pitch = 8.0F;
            }
            if (kill) {
                pitch = -22.0F;
            }
            if (totem) {
                pitch = 0.0F;
            }
            if (outline) {
                pitch = 15.0F;
            }
            if (crystal) {
                pitch = 10.0F;
            }
        } catch (java.io.IOException ignored) {
        }
        int[] t = {0, -1};
        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            t[0]++;
            if (t[0] == 20 && c.getResourcePackManager().getIds().contains("file/skytest")
                    && !c.getResourcePackManager().getEnabledIds().contains("file/skytest")) {
                // the test pack in run/resourcepacks/skytest, on top
                c.getResourcePackManager().enable("file/skytest");
                c.options.refreshResourcePacks(c.getResourcePackManager());
                c.reloadResources();
                BaulooStylesClient.LOGGER.info("[SkyTest] sky pack turned on");
            }
            if (c.world == null || c.player == null) {
                if (t[0] > 4000) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] no world");
                    c.scheduleStop();
                } else if (c.getOverlay() == null && c.currentScreen instanceof TitleScreen && t[0] > 40) {
                    c.setScreen(new SelectWorldScreen(c.currentScreen));
                } else if (c.currentScreen != null && t[0] % 20 == 0) {
                    for (Element e : c.currentScreen.children()) {
                        if (e instanceof ButtonWidget b && b.active && b.getMessage().getString().equals("Create New World")) {
                            BaulooStylesClient.LOGGER.info("[SkyTest] pressing Create New World");
                            ((ButtonPressAccessor) b).baulooStyles$onPress().onPress(b);
                            break;
                        }
                    }
                }
                return;
            }
            if (t[1] < 0) {
                t[1] = t[0];
                c.options.hudHidden = true;
                c.setScreen(null);
                BaulooStylesClient.LOGGER.info("[SkyTest] in world, sky layers: {}", CustomSky.hasSky());
            }
            c.options.hudHidden = true;
            if (menu) {
                int s = t[0] - t[1] - 40;
                if (s == 0) {
                    c.setScreen(new BaulooStylesConfigScreen(null));
                } else if (s == 20 && c.currentScreen instanceof BaulooStylesConfigScreen b) {
                    b.auditShow(0);
                } else if ((xmas || skymenu) && s == 60 && c.currentScreen instanceof BaulooStylesConfigScreen b) {
                    b.testExtra(skymenu ? "SKYFX" : "CROSSHAIR");
                } else if (s == 30 && c.currentScreen instanceof BaulooStylesConfigScreen b && aiTest) {
                    b.testAi();
                } else if (s == 30 && c.currentScreen instanceof BaulooStylesConfigScreen b && !plain) {
                    b.testTour(0);
                } else if (s == 60 && c.currentScreen instanceof BaulooStylesConfigScreen b && !plain) {
                    b.testTour(1);
                } else if (s == 80 && c.currentScreen instanceof BaulooStylesConfigScreen b && !plain) {
                    b.testTour(3);
                } else if (s == 100 && c.currentScreen instanceof BaulooStylesConfigScreen b && !plain) {
                    b.testTour(4);
                } else if (s == 50 || s == 75 || s == 95 || s == 115) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] menu screenshot");
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                } else if (s > 130) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                }
                return;
            }
            if (draw) {
                int s = t[0] - t[1] - 40;
                int[] targets = drawXhair ? new int[]{7} : new int[]{2, 0, 3};
                int n = s / 60;
                int k = s % 60;
                if (s < 0) {
                    return;
                }
                if (n >= targets.length * 2) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                } else if (k == 0) {
                    DrawScreen d = c.currentScreen instanceof DrawScreen ds ? ds : new DrawScreen(null);
                    d.testShow(targets[n / 2], n % 2 == 1);
                    c.setScreen(d);
                } else if (k == 40) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] draw screenshot target {} big {}", targets[n / 2], n % 2 == 1);
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                }
                return;
            }
            if (c.currentScreen != null && !skysong && !cos3d && !(c.currentScreen instanceof StylesWheel.WheelScreen)) {
                c.setScreen(null);   // the pause menu when the window loses focus
            }
            if (crystal && t[0] - t[1] == 20 && c.getServer() != null) {
                net.minecraft.util.math.Vec3d at = new net.minecraft.util.math.Vec3d(c.player.getX(), c.player.getY(), c.player.getZ()).add(c.player.getRotationVector().multiply(3.5)).add(0, 0.5, 0);
                c.getServer().execute(() -> {
                    var w = c.getServer().getOverworld();
                    w.spawnEntity(new net.minecraft.entity.decoration.EndCrystalEntity(w, at.x, at.y, at.z));
                });
            }
            if (pitch > 30 && t[0] - t[1] == 20 && c.getServer() != null) {
                // ground test: a patch of grass with short grass on it right in front of the player
                net.minecraft.util.math.BlockPos feet = c.player.getBlockPos();
                c.getServer().execute(() -> {
                    var w = c.getServer().getOverworld();
                    for (int dx = -6; dx <= 6; dx++) {
                        for (int dz = -6; dz <= 6; dz++) {
                            net.minecraft.util.math.BlockPos p = feet.add(dx, -1, dz);
                            w.setBlockState(p, net.minecraft.block.Blocks.GRASS_BLOCK.getDefaultState());
                            w.setBlockState(p.up(), (dx + dz) % 2 == 0 ? net.minecraft.block.Blocks.SHORT_GRASS.getDefaultState()
                                    : net.minecraft.block.Blocks.AIR.getDefaultState());
                        }
                    }
                });
            }
            if ((kill || mace) && t[0] - t[1] == 20 && c.getServer() != null) {
                // a flat grass field with nothing above it, so every effect is easy to see
                net.minecraft.util.math.BlockPos feet = c.player.getBlockPos();
                c.getServer().execute(() -> {
                    var w = c.getServer().getOverworld();
                    for (int dx = -4; dx <= 16; dx++) {
                        for (int dz = -10; dz <= 10; dz++) {
                            w.setBlockState(feet.add(dx, -1, dz), net.minecraft.block.Blocks.GRASS_BLOCK.getDefaultState());
                            for (int dy = 0; dy < 30; dy++) {
                                w.setBlockState(feet.add(dx, dy, dz), net.minecraft.block.Blocks.AIR.getDefaultState());
                            }
                        }
                    }
                });
            }
            if ((outline || pet || skyfx || front || xmascos || cos3d) && t[0] - t[1] == 10 && c.getServer() != null) {
                // a free platform high up, so the camera behind the player has room
                java.util.UUID id = c.player.getUuid();
                net.minecraft.util.math.BlockPos base = c.player.getBlockPos().up(40);
                c.getServer().execute(() -> {
                    var w = c.getServer().getOverworld();
                    for (int dx = -5; dx <= 5; dx++) {
                        for (int dz = -5; dz <= 5; dz++) {
                            w.setBlockState(base.add(dx, 0, dz), net.minecraft.block.Blocks.SMOOTH_STONE.getDefaultState());
                        }
                    }
                    if (xmascos) { StylesUiConfig.timeOverride = 3000; }
                    var p = c.getServer().getPlayerManager().getPlayer(id);
                    if (p != null) {
                        p.requestTeleport(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
                    }
                });
            }
            if (outline && t[0] - t[1] == 20) {
                c.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
                StylesUiConfig.outline = true;
                StylesUiConfig.outlineSelf = true;
                StylesUiConfig.outlineRainbow = false;
                StylesUiConfig.outlineColor = 0xFF5AC8;
                StylesUiConfig.outlineWidth = 2;
            }
            if (skyfx) {
                int s0 = Math.max(0, t[0] - t[1] - WAIT);
                float[][] looks = skynew ? NEW_LOOKS : LOOKS;
                float[] look = looks[Math.min(looks.length - 1, s0 / 60)];
                c.player.setYaw(look[0]);
                c.player.setPitch(look[1]);
            } else {
                c.player.setPitch(pitch);
                c.player.setYaw(-90.0F);
            }
            int s = t[0] - t[1] - WAIT;
            if (s < 0) {
                return;
            }
            if (totem) {
                if (s == 0) {
                    c.options.getParticles().setValue(net.minecraft.particle.ParticlesMode.MINIMAL);
                    StylesUiConfig.totemPartStyle = 1;
                    StylesUiConfig.totemPartSize = 200;
                    StylesUiConfig.totemPartCustom = true;
                    StylesUiConfig.totemPartColor = 0xFF5AC8;
                    totemCloud(c);
                } else if (s == 6 || s == 66) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] totem screenshot, style {}, particles {}",
                            StylesUiConfig.totemPartStyle, c.particleManager.getDebugString());
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                } else if (s == 60) {
                    StylesUiConfig.totemPartStyle = 0;
                    StylesUiConfig.totemPartSize = 100;
                    StylesUiConfig.totemPartCustom = false;
                    totemCloud(c);
                } else if (s > 100) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                }
                return;
            }
            if (skyfx) {
                if (s == 0) {
                    c.options.getCloudRenderMode().setValue(net.minecraft.client.option.CloudRenderMode.OFF);
                    StylesUiConfig.skyShooting = StylesUiConfig.skyShower = StylesUiConfig.skyAurora = StylesUiConfig.skyMilky = true;
                    StylesUiConfig.skyTwinkle = StylesUiConfig.skyComet = StylesUiConfig.skyConstellations = true;
                    StylesUiConfig.skyBlood = false;
                    StylesUiConfig.skyAurora = false;
                    if (skynew) {
                        StylesUiConfig.skyShooting = StylesUiConfig.skyShower = StylesUiConfig.skyMilky = false;
                        StylesUiConfig.skyTwinkle = StylesUiConfig.skyComet = StylesUiConfig.skyConstellations = false;
                        StylesUiConfig.skyFireworks = StylesUiConfig.skySleigh = StylesUiConfig.skySnow = StylesUiConfig.skyPlanet = true;
                        StylesUiConfig.skyNebula = StylesUiConfig.skyLanterns = StylesUiConfig.skyHalo = true;
                    }
                    SkyEffects.preview();
                }
                if (s % 60 == 0 && s > 0) {
                    SkyEffects.preview();
                }
                if (skynew && s % 60 == 24 && s / 60 < NEW_LOOKS.length) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] skynew early screenshot {}", s / 60);
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                }
                if (s / 60 >= (skynew ? NEW_LOOKS.length : LOOKS.length)) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                } else if (s % 60 == 45) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] skyfx screenshot {}", s / 60);
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                }
                return;
            }
            if (cos3d) {
                String[][] all = {{"head", "demon_horns"}, {"head", "blood_crown"}, {"head", "thunder_crown"}, {"head", "thunder_crown"},
                        {"head", "shadow_flame"}, {"head", "rune_circle"}, {"back", "twin_katanas"}, {"back", "spell_book"}};
                int n = s / 50;
                int k = s % 50;
                c.options.hudHidden = true;
                if (n >= all.length) {
                    // the menu page: Back with the wings on, then Head
                    int m = s - all.length * 50;
                    try {
                        if (m == 0 || m == 40) {
                            StylesUiConfig.cosBack = "dragon_wings";
                            StylesUiConfig.cosHead = "void_crown";
                            BaulooStylesConfigScreen menu = new BaulooStylesConfigScreen(null);
                            for (String f : new String[]{"cosmeticsView", "cosSlot"}) {
                                java.lang.reflect.Field field = BaulooStylesConfigScreen.class.getDeclaredField(f);
                                field.setAccessible(true);
                                field.set(menu, f.equals("cosSlot") ? m == 0 ? Cosmetics.Slot.BACK : Cosmetics.Slot.HEAD : (Object) true);
                            }
                            c.setScreen(menu);
                        }
                    } catch (ReflectiveOperationException e) {
                        BaulooStylesClient.LOGGER.warn("[SkyTest] menu", e);
                    }
                    if ((m == 20 || m == 60) && c.currentScreen instanceof BaulooStylesConfigScreen b) {
                        b.hidePopup();
                    }
                    if (m == 30 || m == 70) {
                        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, "cos3d_menu_" + m + ".png", c.getFramebuffer(), 1, message -> {
                        });
                    } else if (m > 80) {
                        BaulooStylesClient.LOGGER.info("[SkyTest] done");
                        c.scheduleStop();
                    }
                } else if (k == 0) {
                    boolean back = "back".equals(all[n][0]);
                    c.options.setPerspective(back ? net.minecraft.client.option.Perspective.THIRD_PERSON_BACK : net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT);
                    StylesUiConfig.cosHead = back ? "none" : all[n][1];
                    StylesUiConfig.cosBack = back ? all[n][1] : "none";
                    StylesUiConfig.cosCape = "none";
                    StylesUiConfig.cosAura = "none";
                    StylesUiConfig.cosColor = 0x4A8DFF;
                } else if (k == 25 || k == 39) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] cos3d {} {}", all[n][1], k);
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, String.format("cos3d_%d_%d.png", n, k), c.getFramebuffer(), 1, message -> {
                    });
                }
                return;
            }
            if (xmascos) {
                // every Christmas head, aura and cape one after another
                String[][] all = {{"aura", "crow_flock"}, {"aura", "red_storm"}, {"aura", "autumn_wind"}, {"head", "storm_cloud"}, {"head", "kitsune_mask"}, {"head", "moon_kabuto"}, {"aura", "crow_flock"}, {"aura", "red_storm"}, {"aura", "autumn_wind"}, {"head", "storm_cloud"}, {"head", "kitsune_mask"}, {"head", "moon_kabuto"}};
                int n = s / 50;
                int k = s % 50;
                c.options.hudHidden = true;
                if (n < all.length) {
                    if (k == 0) {
                        boolean back = "cape".equals(all[n][0]);
                        c.options.setPerspective(back ? net.minecraft.client.option.Perspective.THIRD_PERSON_BACK : net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT);
                        StylesUiConfig.cosHead = "head".equals(all[n][0]) ? all[n][1] : "none";
                        StylesUiConfig.cosAura = "aura".equals(all[n][0]) ? all[n][1] : "none";
                        StylesUiConfig.cosCape = back ? all[n][1] : "none";
                    } else if ("red_storm".equals(all[n][1]) ? k > 8 && c.player.age % 24 == 4 : "storm_cloud".equals(all[n][1]) ? k > 8 && c.player.age % 60 == 20 || k == 40 : k == 40) {
                        BaulooStylesClient.LOGGER.info("[SkyTest] xmas {} {}", n, all[n][1]);
                        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, String.format("xmas_%02d_%s.png", n, all[n][1]), c.getFramebuffer(), 1, message -> {
                        });
                    }
                } else {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                }
                return;
            }
            if (pet) {
                int n = s / 40;
                int k = s % 40;
                if (n >= Pets.LIST.length) {
                    StylesUiConfig.cosPet = "none";
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                } else if (k == 0) {
                    c.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT);
                    StylesUiConfig.cosPet = Pets.LIST[n][0];
                } else if (k == 30) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] pet screenshot {}", Pets.LIST[n][0]);
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                }
                return;
            }
            if (front) {
                if (s == 0) {
                    c.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT);
                } else if (s == 40) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] front screenshot");
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                } else if (s > 60) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                }
                return;
            }
            if (skysong) {
                c.options.hudHidden = false;
                int n = s / 80;
                int k = s % 80;
                if (n >= 4) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                } else if (n == 3) {
                    // the settings: Spotify page with the font and look tiles
                    if (k == 0) {
                        BaulooStylesConfigScreen b = new BaulooStylesConfigScreen(null);
                        c.setScreen(b);
                        b.testExtra("SPOTIFY");
                    } else if (k == 40) {
                        BaulooStylesClient.LOGGER.info("[SkyTest] skysong menu screenshot");
                        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                        });
                    }
                } else if (k == 0) {
                    StylesUiConfig.spotifyHud = true;
                    StylesUiConfig.spotifyPopup = false;
                    StylesUiConfig.spotifyLyrics = 1;
                    StylesUiConfig.spotifyLyricsWhere = n == 2 ? 2 : 1;
                    StylesUiConfig.spotifyLyricsLook = new int[]{0, 1, 8}[n];
                    StylesUiConfig.spotifyLyricsFont = new int[]{11, 8, 11}[n];
                    c.player.setPitch(n == 2 ? 10 : -8);
                    SpotifyLyrics.test("we light the sky up tonight and we never come down again", "every single neon night", "nothing here is real");
                } else if (k == 14 || k == 30 || k == 52) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] skysong screenshot {} tick {}", n, k);
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                }
                return;
            }
            if (wheel) {
                c.options.hudHidden = false;
                if (s == 0) {
                    String[][] looks = {
                            {"PvP Sweat", "CRYSTAL:crystal_purple", "SWORD:sword_lavander", "ANCHOR:anchor_lavander", "ARMOR:armor_sakura"},
                            {"Ice", "CRYSTAL:crystal_aqua", "SWORD:sword_kesieblueberry", "DEEPSLATE:deepslate_ice", "SNOW:snow_ice"},
                            {"Doge", "CRYSTAL:crystal_doge", "SWORD:sword_doge", "PICKAXE:pickaxe_doge", "INVENTORY:inventory_doge"},
                            {"Red Night", "SNOW:snow_red", "STONE:stone_red", "GRASS:grass_red", "DEEPSLATE:deepslate_red"},
                            {"Low Fire", "FIRE:fire_ultralow"},
                            {"Blue", "CRYSTAL:crystal_blueberry", "DEEPSLATE:deepslate_blue"},
                            {"Pink", "SNOW:snow_pink", "STONE:stone_pink"},
                            {"Lavender", "CRYSTAL:crystal_lavender", "SWORD:sword_lavander"},
                            {"Black", "GRASS:grass_black", "SNOW:snow_black"},
                            {"White", "SNOW:snow_white", "STONE:stone_white"},
                            {"Lime", "GRASS:grass_lime"}};
                    for (String[] look : looks) {
                        java.util.Map<BaulooStylesClient.Tab, String> styles = new java.util.EnumMap<>(BaulooStylesClient.Tab.class);
                        for (int i = 1; i < look.length; i++) {
                            String[] kv = look[i].split(":");
                            styles.put(BaulooStylesClient.Tab.valueOf(kv[0]), kv[1]);
                        }
                        StylesPresets.add(look[0], styles, look[0].equals("PvP Sweat") ? StylesUiConfig.extras() : java.util.Map.of());
                    }
                    StylesWheel.testHold = true;
                    StylesWheel.testMouse = new int[]{0, 0};
                    c.setScreen(new StylesWheel.WheelScreen());
                } else if (s == 10 && c.currentScreen instanceof StylesWheel.WheelScreen w) {
                    w.testPage(1);
                } else if (s == 15) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] wheel screenshot page 2");
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                } else if (s == 18 && c.currentScreen instanceof StylesWheel.WheelScreen w) {
                    w.testPage(0);
                } else if (s == 25) {
                    StylesWheel.testMouse = new int[]{60, -30};
                } else if (s == 45) {
                    StylesWheel.testMouse = new int[]{0, -60};
                } else if (s == 80 && c.currentScreen instanceof StylesWheel.WheelScreen w) {
                    w.testAnswer();
                } else if (s == 20 || s == 40 || s == 60 || s == 75 || s == 150) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] wheel screenshot {}", s);
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                } else if (s == 65) {
                    StylesWheel.testHold = false;
                } else if (s == 160 || s == 260) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] vanilla toggle, before: {}", VanillaView.on());
                    VanillaView.toggle();
                } else if (s == 240 || s == 340) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] vanilla screenshot, on: {}, wearing PvP: {}", VanillaView.on(), BaulooStylesConfigScreen.wearing(StylesPresets.all().get(0)));
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                } else if (s > 350) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done, wearing PvP: {}", BaulooStylesConfigScreen.wearing(StylesPresets.all().get(0)));
                    c.scheduleStop();
                }
                return;
            }
            if (skyhand) {
                c.options.hudHidden = false;
                c.player.setPitch(-15.0F);
                if (s == 0 && c.getServer() != null) {
                    java.util.UUID id = c.player.getUuid();
                    c.getServer().execute(() -> {
                        var sp = c.getServer().getPlayerManager().getPlayer(id);
                        if (sp != null) {
                            sp.getInventory().setStack(0, new net.minecraft.item.ItemStack(net.minecraft.item.Items.DIAMOND_SWORD));
                            sp.getInventory().setStack(1, new net.minecraft.item.ItemStack(net.minecraft.item.Items.ENDER_PEARL, 16));
                            sp.getInventory().setSelectedSlot(0);
                        }
                    });
                }
                var packs = c.getResourcePackManager();
                if (s == 30 || s == 280) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] skyhand screenshot {} sky layers {}", s, CustomSky.hasSky());
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                } else if (s == 40 || s == 70) {
                    // change the sky twice quickly: off, then on again (each reloads the textures)
                    java.util.List<String> en = new java.util.ArrayList<>(packs.getEnabledIds());
                    if (en.contains("file/skytest")) en.remove("file/skytest"); else en.add("file/skytest");
                    packs.setEnabledProfiles(en);
                    c.options.refreshResourcePacks(packs);
                    c.reloadResources();
                    BaulooStylesClient.LOGGER.info("[SkyTest] skyhand sky pack switched");
                } else if (s == 250) {
                    c.player.getInventory().setSelectedSlot(1);
                } else if (s > 300) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                }
                return;
            }
            if (xhair) {
                c.options.hudHidden = false;
                int n = s / 30;
                int k = s % 30;
                if (n >= 3) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                } else if (k == 0) {
                    StylesUiConfig.crosshairCustom = true;
                    StylesUiConfig.crosshairColor = 0xFF5AA0;
                    StylesUiConfig.crosshairMode = n == 0 ? 0 : n == 1 ? 1 : 2;
                    StylesUiConfig.crosshairPremade = "Circle";
                    boolean[] g = StylesCrosshair.premade("Brackets");
                    for (int i = 0; i < 15; i++) {
                        g[7 * 15 + i] = i < 3 || i > 11;
                    }
                    StylesCrosshair.saveDrawn(g);
                } else if (k == 10) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] xhair screenshot {}", StylesCrosshair.MODES[StylesUiConfig.crosshairMode]);
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                }
                return;
            }
            if (lyrics) {
                c.options.hudHidden = false;
                int n = s / 80;
                int k = s % 80;
                if (n >= 3) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                } else if (k == 0) {
                    StylesUiConfig.spotifyHud = true;
                    StylesUiConfig.spotifyPopup = false;
                    StylesUiConfig.spotifyScale = 1.5F;
                    StylesUiConfig.spotifyLyrics = 1;
                    StylesUiConfig.spotifyLyricsWhere = 0;
                    StylesUiConfig.spotifyFont = n;
                    SpotifyLyrics.test("we light the sky up tonight", "every single neon night", "", "nothing here is real");
                } else if (k == 13 || k == 22 || k == 30) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] lyrics screenshot {} tick {}", "font " + n, k);
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                }
                return;
            }
            if (mace) {
                int n = s / 50;
                int k = s % 50;
                if (n >= MaceEffect.EFFECTS.length) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                } else if (k == 0) {
                    StylesUiConfig.maceEffect = MaceEffect.EFFECTS[n][0];
                    StylesUiConfig.maceColor = 0xFF8A2A;
                    MaceEffect.play(MaceEffect.EFFECTS[n][0],
                            new net.minecraft.util.math.Vec3d(c.player.getX() + 5.5, c.player.getY(), c.player.getZ()), 10, 1.8F);
                } else if (k == 2 || k == 6 || k == 14) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] mace screenshot {} tick {}", MaceEffect.EFFECTS[n][0], k);
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                }
                return;
            }
            if (kill) {
                int n = s / 100;
                int k = s % 100;
                if (n >= KILLS.length) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                } else if (k == 0) {
                    StylesUiConfig.killEffect = KILLS[n];
                    StylesUiConfig.killColor = 0x55FF8A;
                    net.minecraft.util.math.Vec3d at = new net.minecraft.util.math.Vec3d(c.player.getX() + 5.5, c.player.getY(), c.player.getZ());
                    KillEffect.play(KILLS[n], at, "Test Dummy", 1);
                } else if (KILLS[0].equals("blacklightning") ? (k == 2 || k == 5 || k == 9 || k == 13 || k == 18 || k == 23)
                        : KILLS[0].equals("dragon") ? (k == 5 || k == 10 || k == 14 || k == 18 || k == 23 || k == 27 || k == 33 || k == 42 || k == 52)
                        : (k == 3 || k == 12 || k == 20 || k == 26 || k == 34 || k == 44)) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] kill screenshot {} tick {}", KILLS[n], k);
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                }
                return;
            }
            if (outline) {
                if (s == 40 || s == 120) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] outline screenshot, width {}", StylesUiConfig.outlineWidth);
                    net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                    });
                } else if (s == 80) {
                    StylesUiConfig.outlineWidth = 5;
                    StylesUiConfig.outlineColor = 0x75D4FF;
                } else if (s > 160) {
                    BaulooStylesClient.LOGGER.info("[SkyTest] done");
                    c.scheduleStop();
                }
                return;
            }
            int i = s / STEP;
            if (i >= TIMES.length) {
                StylesUiConfig.timeOverride = -1;
                BaulooStylesClient.LOGGER.info("[SkyTest] done");
                c.scheduleStop();
                return;
            }
            if (s % STEP == 0) {
                StylesUiConfig.timeOverride = TIMES[i];
            } else if (s % STEP == 40) {
                BaulooStylesClient.LOGGER.info("[SkyTest] screenshot {} at time {}, world time {}", i, TIMES[i], c.world.getTimeOfDay() % 24000L);
                net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory, c.getFramebuffer(), message -> {
                });
            }
        });
    }
}
