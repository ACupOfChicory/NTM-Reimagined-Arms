package acup.gunfeel;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import acup.gunfeel.shock.client.ShockClient;
import acup.gunfeel.shock.client.ShockHud;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

// runCheckClient -PshockShots (with -PstandSize=1920x1080): real frames of the shock's discharges and vignette at the
// screen's edges (ShockHud.arcs, a HUD layer) at GUI scales 3 and 2, into notes/shock/arcs-shots (or -PshockShotsDir).
// The same picture every run, so a before and an after compare pixel by pixel: the shock's clock is held (the client's
// ticks and the shock's start set before every frame), the HUD's glitch is off (ShockHud's own failed switch: the HUD
// drawn as ever), the game's own vignette off, the view neither turns nor shakes (the server's shockCamera and shockShake 0, its file put back at the
// end). Per scale three frames: two pictures of the discharges a frame of theirs apart, and one at a weaker shock (the
// player's own shockGlitch 0.6), so the second and third draw over what the first left. meta.tsv says what was on screen.
final class ShockArcsShots {
    static final boolean ENABLED = Boolean.getBoolean("ntmgunfeel.shockShots");
    private static final Path DIR = Path.of(System.getProperty("ntmgunfeel.shockShotsDir", "../notes/shock/arcs-shots"));
    private static final BlockPos O = new BlockPos(8, 100, 8);
    private static final long START = 990;

    private static final Deque<BooleanSupplier> TODO = new ArrayDeque<>();
    private static final List<String> META = new ArrayList<>();
    private static boolean started, held;
    private static long tick = 1000;
    private static int wait;
    private static volatile int pending;
    private static String fileBefore;
    private static boolean fileExisted;
    private static float glitchBefore;

    private ShockArcsShots() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        mc.options.particles().set(net.minecraft.server.level.ParticleStatus.MINIMAL);
        // the game's own vignette follows the light slowly and shifts a level between runs
        mc.options.vignette().set(false);
        try {
            Path f = file();
            fileExisted = Files.exists(f);
            fileBefore = fileExisted ? Files.readString(f) : "";
            String base = fileBefore.replaceAll("(?m)^(shockCamera|shockShake|shockGlitch|shockGlitchMin)\\s*=.*\\n?", "");
            Files.writeString(f, base + (base.isEmpty() || base.endsWith("\n") ? "" : "\n")
                    + "shockCamera = 0\nshockShake = 0\nshockGlitch = 1\nshockGlitchMin = 0.5\n");
            Files.setLastModifiedTime(f, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
            Files.createDirectories(DIR);
        } catch (java.io.IOException e) {
            ClientSmoke.check(false, "shockshots: files " + e);
        }
        glitchBefore = Config.shockGlitch;
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
                level.setBlock(O.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 0; y <= 6; y++) level.setBlock(O.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            }
            for (String c : new String[] {"time set noon", "weather clear", "gamerule doDaylightCycle false"}) {
                try {
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c);
                } catch (RuntimeException e) {
                    GunFeel.LOGGER.warn("[shockshots] {}: {}", c, e.toString());
                }
            }
            ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            // straight down at the stone floor: behind the edges a still, even picture
            p.teleportTo(level, O.getX() + 0.5, O.getY(), O.getZ() + 0.5, Set.of(), 0F, 90F, false);
            p.setDeltaMovement(0, 0, 0);
            p.getInventory().clearContent();
        }).join();
    }

    static void frame() {
        if (!started) {
            started = true;
            // the server's file is read again every 2 s
            sleep(400);
            TODO.add(() -> {
                set(ShockHud.class, "failed", true);
                ShockClient.start(1_000_000);
                held = true;
                return true;
            });
            for (int scale : new int[] {3, 2}) plan(scale);
            TODO.add(ShockArcsShots::done);
        }
        // the shock's clock, held: at full, the discharges' picture of this tick
        if (held) {
            set(ShockClient.class, "tick", tick);
            set(ShockClient.class, "start", START);
        }
        if (wait > 0) {
            wait--;
            return;
        }
        var next = TODO.peek();
        if (next != null && next.getAsBoolean()) TODO.poll();
    }

    private static void plan(int scale) {
        var mc = Minecraft.getInstance();
        TODO.add(() -> {
            mc.options.guiScale().set(scale);
            Config.shockGlitch = 1F;
            tick = 1000;
            return true;
        });
        TODO.add(() -> mc.getWindow().getGuiScale() == scale);
        sleep(20);
        shotStep("arcs-s" + scale + "-a.png");
        TODO.add(() -> {
            tick = 1002;
            return true;
        });
        sleep(6);
        shotStep("arcs-s" + scale + "-b.png");
        TODO.add(() -> {
            Config.shockGlitch = 0.6F;
            tick = 1004;
            return true;
        });
        sleep(6);
        shotStep("arcs-s" + scale + "-c.png");
    }

    private static void shotStep(String name) {
        TODO.add(() -> {
            var mc = Minecraft.getInstance();
            mc.gui.toastManager().clear();
            mc.gui.hud.getChat().clearMessages(false);
            if (mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            return true;
        });
        sleep(4);
        TODO.add(() -> {
            META.add("#shot " + name + " tick " + tick + " start " + START + " glitch " + ShockClient.glitch() + " scale "
                    + Minecraft.getInstance().getWindow().getGuiScale());
            shot(name);
            return true;
        });
        TODO.add(() -> pending == 0);
    }

    private static void sleep(int frames) {
        TODO.add(() -> {
            wait = frames;
            return true;
        });
    }

    private static void set(Class<?> c, String name, Object value) {
        try {
            Field f = c.getDeclaredField(name);
            f.setAccessible(true);
            f.set(null, value);
        } catch (ReflectiveOperationException e) {
            ClientSmoke.check(false, "shockshots: " + c.getSimpleName() + "." + name + " " + e);
        }
    }

    private static Path file() {
        return net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(ReaimTimes.FILE);
    }

    private static void shot(String name) {
        var mc = Minecraft.getInstance();
        pending++;
        net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(DIR.resolve(name));
                META.add("#file " + name + " " + image.getWidth() + "x" + image.getHeight());
            } catch (java.io.IOException e) {
                GunFeel.LOGGER.warn("[shockshots] frame not written", e);
            } finally {
                pending--;
            }
        });
    }

    private static boolean done() {
        held = false;
        ShockClient.clear();
        set(ShockHud.class, "failed", false);
        Config.shockGlitch = glitchBefore;
        try {
            if (fileExisted) Files.writeString(file(), fileBefore);
            else Files.deleteIfExists(file());
            Files.write(DIR.resolve("meta.tsv"), META);
        } catch (Exception e) {
            ClientSmoke.check(false, "shockshots: " + e);
        }
        ClientSmoke.check(true, "shockshots: frames in " + DIR);
        ClientSmoke.finish();
        return true;
    }
}
