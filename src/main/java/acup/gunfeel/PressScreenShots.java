package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import com.hbm.blockentity.machine.BlockEntityMachineAmmoPress;

import acup.gunfeel.gl54.Gl54Items;
import acup.gunfeel.gl54.MagContents;
import acup.gunfeel.gl54.PressMemory;
import acup.gunfeel.gl54.PressSync;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

// runCheckClient -PpressShots (with -PstandSize=1920x1080): real frames of the GL-54's two screens of this mod, the ammo
// press's selector with the layouts it remembers (PressScreenExtras: the entries, the selected one's ghost grenades, the
// tooltip under the mouse) and the magazine window (MagScreen), at GUI scales 2 and 3, into notes/gl54/press-shots (or
// -PpressShotsDir). The same scene every run, so a before and an after compare pixel by pixel; meta.tsv says what was on
// screen.
final class PressScreenShots {
    static final boolean ENABLED = Boolean.getBoolean("ntmgunfeel.pressShots");
    private static final Path DIR = Path.of(System.getProperty("ntmgunfeel.pressShotsDir", "../notes/gl54/press-shots"));
    private static final BlockPos O = new BlockPos(8, 100, 8), PRESS = O.offset(0, 0, 3);

    private static final Deque<BooleanSupplier> TODO = new ArrayDeque<>();
    private static final List<String> META = new ArrayList<>();
    private static boolean started;
    private static int wait;
    private static volatile int pending;

    private PressScreenShots() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        mc.options.particles().set(net.minecraft.server.level.ParticleStatus.MINIMAL);
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            for (int x = -6; x <= 6; x++) for (int z = -4; z <= 8; z++) {
                level.setBlock(O.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 0; y <= 6; y++) level.setBlock(O.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            }
            for (String c : new String[] {"time set noon", "weather clear", "gamerule doDaylightCycle false"}) {
                try {
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c);
                } catch (RuntimeException e) {
                    GunFeel.LOGGER.warn("[pressshots] {}: {}", c, e.toString());
                }
            }
            ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            // straight down at the stone floor: behind the screens a still, even picture
            p.teleportTo(level, O.getX() + 0.5, O.getY(), O.getZ() + 0.5, Set.of(), 0F, 90F, false);
            p.setDeltaMovement(0, 0, 0);
            p.getInventory().clearContent();
            level.setBlock(PRESS, BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("hbm", "machine_ammo_press")).defaultBlockState(), 3);
            var be = (BlockEntityMachineAmmoPress) level.getBlockEntity(PRESS);
            // five remembered layouts, the second selected; the grenade slots empty, so its ghosts show
            load(be, "he", "ap", "inc");
            load(be, "smoke", "he");
            load(be, "chlorine", "ap", "ap", "he");
            load(be, "mustard", "he", "he");
            load(be, "airburst", "inc", "acid", "phosgene", "he", "he", "ap", "smoke");
            for (int i = 0; i < 10; i++) be.setItem(i, ItemStack.EMPTY);
            be.selectedRecipe = PressSync.recipes() + 1;
            be.setChanged();
            META.add("#layouts " + ((PressMemory) be).gunfeel$layouts() + " selected " + be.selectedRecipe + " recipes " + PressSync.recipes());
        }).join();
        try {
            Files.createDirectories(DIR);
        } catch (java.io.IOException e) {
            ClientSmoke.check(false, "pressshots: folder " + e);
        }
    }

    private static void load(BlockEntityMachineAmmoPress be, String... kinds) {
        for (int i = 0; i < 10; i++) be.setItem(i, ItemStack.EMPTY);
        for (int i = 0; i < kinds.length; i++) be.setItem(i, new ItemStack(Gl54Items.GRENADES.get(kinds[i]).get()));
        be.setItem(8, new ItemStack(Gl54Items.MAG_EMPTY.get()));
        be.tickServer();
    }

    static void frame() {
        if (!started) {
            started = true;
            sleep(600);
            for (int scale : new int[] {3, 2}) plan(scale);
            TODO.add(PressScreenShots::done);
        }
        if (wait > 0) {
            wait--;
            return;
        }
        var next = TODO.peek();
        if (next != null && next.getAsBoolean()) TODO.poll();
    }

    private static void sleep(int frames) {
        TODO.add(() -> {
            wait = frames;
            return true;
        });
    }

    @SuppressWarnings("removal")
    private static void plan(int scale) {
        var mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        TODO.add(() -> {
            mc.options.guiScale().set(scale);
            mouse(mc, 0, 0);
            server.submit(() -> {
                ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
                p.closeContainer();
                com.hbm.inventory.IGUIProvider.openBlockMenu(p, (BlockEntityMachineAmmoPress) server.overworld().getBlockEntity(PRESS), PRESS);
            }).join();
            return true;
        });
        TODO.add(() -> mc.gui.screen() instanceof com.hbm.client.gui.ScreenMachineAmmoPress && mc.getWindow().getGuiScale() == scale);
        sleep(40);
        // the last page, where the remembered layouts are
        TODO.add(() -> {
            try {
                var sc = (com.hbm.client.gui.ScreenMachineAmmoPress) mc.gui.screen();
                var idx = sc.getClass().getDeclaredField("index");
                idx.setAccessible(true);
                idx.setInt(sc, (Integer) field(sc, "size"));
                META.add("#press s" + scale + " index " + idx.getInt(sc) + " selection " + field(sc, "selection") + " recipes "
                        + ((List<?>) field(sc, "recipes")).size() + " left " + sc.getGuiLeft() + " top " + sc.getGuiTop());
            } catch (ReflectiveOperationException e) {
                ClientSmoke.check(false, "pressshots: page " + e);
            }
            return true;
        });
        sleep(10);
        shotStep("press-s" + scale + ".png");
        // the mouse on the second remembered entry: its tooltip
        TODO.add(() -> {
            try {
                var sc = (com.hbm.client.gui.ScreenMachineAmmoPress) mc.gui.screen();
                int index = (Integer) field(sc, "index"), recipes = ((List<?>) field(sc, "recipes")).size();
                int ind = recipes + 1 - index * 3;
                double x = sc.getGuiLeft() + 16 + 18 * (ind / 3) + 9, y = sc.getGuiTop() + 17 + 18 * (ind % 3) + 9;
                mouse(mc, x, y);
                META.add("#hover s" + scale + " entry 1 ind " + ind + " at " + x + "," + y);
            } catch (ReflectiveOperationException e) {
                ClientSmoke.check(false, "pressshots: mouse " + e);
            }
            return true;
        });
        sleep(10);
        shotStep("press-s" + scale + "-hover.png");
        // the magazine window: a magazine of three grenades used in hand
        TODO.add(() -> {
            mouse(mc, 0, 0);
            server.submit(() -> {
                ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
                p.closeContainer();
                p.getInventory().clearContent();
                p.getInventory().setItem(0, Gl54Items.magazine(new MagContents(List.of("he", "ap", "inc"))));
                p.getInventory().setSelectedSlot(0);
                p.getMainHandItem().getItem().use(p.level(), p, InteractionHand.MAIN_HAND);
            }).join();
            return true;
        });
        TODO.add(() -> mc.gui.screen() instanceof acup.gunfeel.gl54.MagScreen);
        sleep(20);
        shotStep("mag-s" + scale + ".png");
        TODO.add(() -> {
            server.submit(() -> server.getPlayerList().getPlayers().getFirst().closeContainer()).join();
            return true;
        });
        sleep(10);
    }

    private static void shotStep(String name) {
        // no toast, no hotbar, chat or item name over the screens (F1 hides the HUD, not the open screen)
        TODO.add(() -> {
            var mc = Minecraft.getInstance();
            mc.gui.toastManager().clear();
            if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            return true;
        });
        sleep(4);
        TODO.add(() -> {
            shot(name);
            return true;
        });
        TODO.add(() -> pending == 0);
    }

    // the cursor where the screen reads it (the window's pixels), without moving the real one
    private static void mouse(Minecraft mc, double guiX, double guiY) {
        try {
            double k = mc.getWindow().getScreenWidth() / (double) mc.getWindow().getGuiScaledWidth();
            var x = mc.mouseHandler.getClass().getDeclaredField("xpos");
            var y = mc.mouseHandler.getClass().getDeclaredField("ypos");
            x.setAccessible(true);
            y.setAccessible(true);
            x.setDouble(mc.mouseHandler, guiX * k);
            y.setDouble(mc.mouseHandler, guiY * k);
        } catch (ReflectiveOperationException e) {
            ClientSmoke.check(false, "pressshots: cursor " + e);
        }
    }

    private static Object field(Object o, String name) throws ReflectiveOperationException {
        Class<?> c = o.getClass();
        while (c != null) {
            try {
                var f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static void shot(String name) {
        var mc = Minecraft.getInstance();
        pending++;
        net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(DIR.resolve(name));
                META.add("#file " + name + " " + image.getWidth() + "x" + image.getHeight());
            } catch (java.io.IOException e) {
                GunFeel.LOGGER.warn("[pressshots] frame not written", e);
            } finally {
                pending--;
            }
        });
    }

    private static boolean done() {
        try {
            Files.write(DIR.resolve("meta.tsv"), META);
        } catch (Exception e) {
            ClientSmoke.check(false, "pressshots: " + e);
        }
        ClientSmoke.check(true, "pressshots: frames in " + DIR);
        ClientSmoke.finish();
        return true;
    }
}
