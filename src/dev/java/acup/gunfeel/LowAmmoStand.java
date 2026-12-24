package acup.gunfeel;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.mojang.blaze3d.platform.NativeImage;

import acup.gunfeel.gl54.Gl54Hud;
import acup.gunfeel.gl54.Gl54Items;
import acup.gunfeel.gl54.GunMag;
import acup.gunfeel.gl54.LowAmmoPlace;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/**
 * runCheckClient -PlowAmmoStand=<dir>: the GL-54's LOW AMMO against the game's own bars, by pixels, in every window, GUI
 * scale and set of rows. Four frames of each on a plain grey screen: the line on, the line off, the mod's HUD off, all of
 * the HUD off. The first two differ in the line, the last two in what the game (and NTM) draw: the line's box must hold
 * none of the latter, nor of the rest of the mod's HUD, and all of the line's pixels must be there.
 */
final class LowAmmoStand {
    private static final String DIR = System.getProperty("ntmgunfeel.lowAmmoStand", "");
    static final boolean ENABLED = !DIR.isBlank();
    static final long TIMEOUT = 1_500_000_000_000L;

    private static final int[][] WINDOWS = {{854, 480}, {1280, 720}, {1920, 1080}};
    private static final int[] SCALES = {1, 2, 3, 0};
    private static final String LONG_NAME = "A grenade launcher with quite a long name of its own";

    /** What the player has: the rows of the bars and the hotbar's sides. */
    private enum Rows { CREATIVE, SURVIVAL, TALL, MOUNT, LEFT_HANDED, INDICATOR }

    // Hud's skip, by ClientCheckHooks: 2 leaves the mod's whole block out
    static volatile int skip;

    private static final Deque<BooleanSupplier> TODO = new ArrayDeque<>();
    private static final List<String> TABLE = new ArrayList<>();
    private static final int[][] SHOTS = new int[4][];
    private static boolean noLayers;
    private static Rows rows = Rows.CREATIVE;
    private static int width, height, pending, letters, moved, checked;
    // how often one window may be taken again: a heart, a bubble or a slot moved between two of its pictures
    private static final int TRIES = 6;
    // wider than LOW AMMO in the game's font with its shadow (46)
    private static final int LINE_WIDTH = 60;
    private static Field nameTimer;

    private LowAmmoStand() {
    }

    static void start() throws Exception {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        Files.createDirectories(Path.of(DIR));
        nameTimer = gui(mc).getClass().getDeclaredField("toolHighlightTimer");
        nameTimer.setAccessible(true);
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Pre.class,
                e -> e.getGuiGraphics().fill(0, 0, e.getGuiGraphics().guiWidth(), e.getGuiGraphics().guiHeight(), 0xFF707070));
        NeoForge.EVENT_BUS.addListener(RenderGuiLayerEvent.Pre.class, e -> {
            // the vignette is over the whole picture and follows the light, the chat's first lines lie on the line's place
            // in a narrow window for some seconds: neither is a bar
            if (noLayers || e.getName().equals(VanillaGuiLayers.CAMERA_OVERLAYS) || e.getName().equals(VanillaGuiLayers.CHAT)) e.setCanceled(true);
        });
        TABLE.add("window\tscale\tgui\trows\tname\tplace\tfromBottom\tletters\tonBars\tonHud\toldPlaceOnBars");
        for (Rows r : Rows.values()) {
            for (String name : new String[] {"", LONG_NAME}) {
                run(() -> dress(r, name));
                TODO.add(() -> dressed(r));
                // the hearts' blink after a change of health
                sleep(80);
                for (int[] w : WINDOWS) for (int s : SCALES) plan(r, name, w, s);
            }
        }
        run(LowAmmoStand::end);
    }

    private static Object gui(Minecraft mc) {
        //? if >=26 {
        return mc.gui.hud;
        //?} else {
        /*return mc.gui;
        *///?}
    }

    static void frame() throws Exception {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        // the item's name up, the air short, the blow's indicator on, as long as the stand goes
        nameTimer.setInt(gui(mc), 40);
        if (rows == Rows.TALL) mc.player.setAirSupply(120);
        if (rows == Rows.INDICATOR) mc.player.resetAttackStrengthTicker();
        // "press ... to dismount" is up for a few seconds only
        //? if >=26 {
        mc.gui.hud.setOverlayMessage(Component.empty(), false);
        mc.gui.toastManager().clear();
        //?} else {
        /*mc.gui.setOverlayMessage(Component.empty(), false);
        mc.getToasts().clear();
        *///?}
        // off the queue first: a step may put others before the rest (compare)
        BooleanSupplier next = TODO.poll();
        if (next != null && !next.getAsBoolean()) TODO.addFirst(next);
    }

    private static void run(Runnable r) {
        TODO.add(() -> {
            r.run();
            return true;
        });
    }

    private static void sleep(int frames) {
        int[] left = {frames};
        TODO.add(() -> --left[0] <= 0);
    }

    private static void dress(Rows r, String name) {
        rows = r;
        Minecraft mc = Minecraft.getInstance();
        mc.options.attackIndicator().set(r == Rows.INDICATOR ? AttackIndicatorStatus.HOTBAR : AttackIndicatorStatus.CROSSHAIR);
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
            p.stopRiding();
            for (String c : List.of("kill @e[type=!player]", "time set noon", "weather clear"))
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
            p.setGameMode(r == Rows.CREATIVE ? GameType.CREATIVE : GameType.SURVIVAL);
            p.setInvulnerable(true);
            p.getInventory().clearContent();
            ItemStack stack = new ItemStack(Gl54Items.GUN.get());
            stack.set(Gl54Items.GUN_MAG.get(), new GunMag(Collections.nCopies(1, "he"), "he", List.of(), true, false));
            if (!name.isEmpty()) stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
            ItemGunBaseNT.setIsDrawn(stack, true);
            ItemGunBaseNT.setIsEquipped(stack, true);
            ItemGunBaseNT.setState(stack, 0, ItemGunBaseNT.GunState.IDLE);
            ItemGunBaseNT.setTimer(stack, 0, 0);
            //? if >=26 {
            p.getInventory().setSelectedSlot(0);
            //?} else {
            /*p.getInventory().selected = 0;
            *///?}
            p.getInventory().setItem(0, stack);
            // the last slots taken: their pictures are on the line's side
            for (int i = 1; i < 9; i++) p.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
            boolean tall = r == Rows.TALL;
            p.setItemSlot(EquipmentSlot.HEAD, tall ? new ItemStack(Items.DIAMOND_HELMET) : ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.CHEST, tall ? new ItemStack(Items.DIAMOND_CHESTPLATE) : ItemStack.EMPTY);
            p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(tall ? 60 : 20);
            p.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(tall ? 20 : 0);
            p.setHealth(p.getMaxHealth());
            p.setAbsorptionAmount(tall ? 20F : 0F);
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(20F);
            p.setMainArm(r == Rows.LEFT_HANDED ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
            p.setItemSlot(EquipmentSlot.OFFHAND, r == Rows.LEFT_HANDED ? new ItemStack(Items.TORCH, 64) : ItemStack.EMPTY);
            if (r == Rows.MOUNT) {
                for (String c : List.of("execute at @p run summon minecraft:horse ~ ~ ~ {NoAI:1b,Tame:1b}", "ride @p mount @e[type=minecraft:horse,limit=1]"))
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
                if (p.getVehicle() instanceof LivingEntity horse) {
                    horse.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60);
                    horse.setHealth(60F);
                }
            }
        }).join();
    }

    // the client has it all
    private static boolean dressed(Rows r) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        return Gl54Items.GUN.get() == p.getMainHandItem().getItem() && (r == Rows.CREATIVE) != mc.gameMode.canHurtPlayer()
                && (r == Rows.MOUNT) == (p.getVehicle() instanceof LivingEntity) && (r == Rows.LEFT_HANDED) == (p.getMainArm() == HumanoidArm.LEFT)
                && (p.getMaxHealth() == 60F) == (r == Rows.TALL);
    }

    private static void plan(Rows r, String name, int[] window, int scale) {
        Minecraft mc = Minecraft.getInstance();
        long[] until = {0L};
        run(() -> {
            until[0] = System.nanoTime() + 15_000_000_000L;
            if (mc.getWindow().getWidth() != window[0] || mc.getWindow().getHeight() != window[1]) mc.getWindow().setWindowed(window[0], window[1]);
            mc.options.guiScale().set(scale);
        });
        TODO.add(() -> {
            boolean there = mc.getWindow().getWidth() == window[0] && mc.getWindow().getHeight() == window[1];
            if (!there && System.nanoTime() > until[0]) throw new IllegalStateException("окно " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight()
                    + " вместо " + window[0] + "x" + window[1]);
            return there;
        });
        sleep(4);
        pictures(r, name, window, scale, TRIES);
    }

    private static void pictures(Rows r, String name, int[] window, int scale, int tries) {
        shoot(0, 0L, 0, false);
        shoot(1, 500L, 0, false);
        shoot(2, 500L, 2, false);
        shoot(3, 500L, 2, true);
        run(() -> compare(r, name, window, scale, tries));
    }

    private static void shoot(int k, long clock, int without, boolean bare) {
        run(() -> {
            Hud.lowClockFixed = clock;
            skip = without;
            noLayers = bare;
        });
        sleep(3);
        run(() -> {
            pending++;
            take(image -> {
                SHOTS[k] = image.makePixelArray();
                //? if <26 {
                /*// 1.21.1 has the red and the blue the other way round
                for (int i = 0; i < SHOTS[k].length; i++) {
                    int c = SHOTS[k][i];
                    SHOTS[k][i] = c & 0xFF00FF00 | c >> 16 & 0xFF | (c & 0xFF) << 16;
                }
                *///?}
                width = image.getWidth();
                height = image.getHeight();
                pending--;
            });
        });
        TODO.add(() -> pending == 0);
    }

    // the frame drawn last, still in the game's own target
    private static void take(Consumer<NativeImage> use) {
        Minecraft mc = Minecraft.getInstance();
        //? if >=26 {
        net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                use.accept(image);
            }
        });
        //?} else {
        /*try (NativeImage image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            use.accept(image);
        }
        *///?}
    }

    private static int differ(int a, int b, int x0, int y0, int x1, int y1) {
        int n = 0;
        for (int y = Math.max(y0, 0); y < Math.min(y1, height); y++) for (int x = Math.max(x0, 0); x < Math.min(x1, width); x++)
            if (((SHOTS[a][y * width + x] ^ SHOTS[b][y * width + x]) & 0xFFFFFF) != 0) n++;
        return n;
    }

    private static void compare(Rows r, String name, int[] window, int scale, int tries) {
        int s = (int) Minecraft.getInstance().getWindow().getGuiScale();
        int x0 = width, y0 = height, x1 = 0, y1 = 0, red = 0;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int i = y * width + x, c = SHOTS[0][i] & 0xFFFFFF;
            if (c == (SHOTS[1][i] & 0xFFFFFF)) continue;
            if (c == (Gl54Hud.LOW_COLOR & 0xFFFFFF)) red++;
            x0 = Math.min(x0, x);
            y0 = Math.min(y0, y);
            x1 = Math.max(x1, x + 1);
            y1 = Math.max(y1, y + 1);
        }
        String what = window[0] + "x" + window[1] + " масштаб " + (scale == 0 ? "авто" : scale) + " " + r + (name.isEmpty() ? "" : " длинное имя");
        // more than a line of text changed between the first two: something of the game's moved, no measure of the line
        if (tries > 1 && (x1 - x0 > LINE_WIDTH * s || y1 - y0 > LowAmmoPlace.LINE * s)) {
            List<BooleanSupplier> rest = new ArrayList<>(TODO);
            TODO.clear();
            pictures(r, name, window, scale, tries - 1);
            TODO.addAll(rest);
            return;
        }
        if (red == 0) {
            ClientSmoke.check(false, "LOW AMMO: надписи нет, " + what);
            save(r, name, window, scale);
            return;
        }
        if (letters == 0) letters = red / (s * s);
        // the letters' top is the line's own; under the gun's picture it is 10 from the bottom
        int fromBottom = (height - y0) / s, under = height - 10 * s, tall = y1 - y0;
        int bars = differ(2, 3, x0, y0, x1, y1), hud = differ(1, 2, x0, y0, x1, y1), old = differ(2, 3, x0, under, x1, under + tall);
        boolean high = fromBottom != 10;
        if (high) moved++;
        checked++;
        TABLE.add(String.join("\t", window[0] + "x" + window[1], String.valueOf(scale), width / s + "x" + height / s, r.name(), name.isEmpty() ? "own" : "long",
                high ? "over" : "under", String.valueOf(fromBottom), red + "=" + letters + "*" + s * s, String.valueOf(bars), String.valueOf(hud), String.valueOf(old)));
        boolean good = bars == 0 && hud == 0 && red == letters * s * s && x1 < width && y1 < height;
        if (!good) ClientSmoke.check(false, "LOW AMMO: " + what + ": на полосах " + bars + ", на HUD мода " + hud + ", букв " + red + " из " + letters * s * s);
        // moved only where its old place was taken
        if (high && old == 0) ClientSmoke.check(false, "LOW AMMO: поднята без нужды, " + what);
        if (!good || name.isEmpty()) save(r, name, window, scale);
    }

    // the frame with the line, its lower right part
    private static void save(Rows r, String name, int[] window, int scale) {
        int w = Math.min(width, 700), h = Math.min(height, 330);
        try (NativeImage out = new NativeImage(w, h, false)) {
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int c = SHOTS[0][(height - h + y) * width + width - w + x] | 0xFF000000;
                //? if >=26 {
                out.setPixel(x, y, c);
                //?} else {
                /*out.setPixelRGBA(x, y, c & 0xFF00FF00 | c >> 16 & 0xFF | (c & 0xFF) << 16);
                *///?}
            }
            out.writeToFile(Path.of(DIR, window[0] + "x" + window[1] + "-s" + scale + "-" + r.name().toLowerCase(java.util.Locale.ROOT) + (name.isEmpty() ? "" : "-long") + ".png"));
        } catch (java.io.IOException e) {
            ClientSmoke.check(false, "LOW AMMO: кадр не записан " + e);
        }
    }

    private static void end() {
        Hud.lowClockFixed = -1L;
        skip = 0;
        noLayers = false;
        try {
            Files.write(Path.of(DIR, "low-ammo.tsv"), TABLE);
        } catch (java.io.IOException e) {
            ClientSmoke.check(false, "LOW AMMO: таблица " + e);
        }
        int all = Rows.values().length * 2 * WINDOWS.length * SCALES.length;
        ClientSmoke.check(checked == all, "LOW AMMO: проверено " + checked + " из " + all + ", поднята в " + moved);
        ClientSmoke.check(moved > 0 && moved < checked, "LOW AMMO: есть и поднятая, и прежняя");
        ClientSmoke.finish();
    }
}
