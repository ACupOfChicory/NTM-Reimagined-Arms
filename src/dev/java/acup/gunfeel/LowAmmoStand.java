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
import acup.gunfeel.gl54.MagContents;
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
 * none of the latter, nor of the rest of the mod's HUD, and all of the line's pixels must be there. Then the gun's ammo
 * menu in survival: its caption on none of the game's bars, each sector taken by pointing at it, and the gun's crosshair
 * away while it is open and back after it, by a slot changed or a screen opened too; another gun's stays.
 */
final class LowAmmoStand {
    private static final String DIR = System.getProperty("ntmgunfeel.lowAmmoStand", "");
    static final boolean ENABLED = !DIR.isBlank();
    static final long TIMEOUT = 1_800_000_000_000L;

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
    private static final int GREY = 0x707070;
    // the held item's name is up
    private static boolean named = true;
    private static int menus;

    private LowAmmoStand() {
    }

    static void start() throws Exception {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        Files.createDirectories(Path.of(DIR));
        nameTimer = gui(mc).getClass().getDeclaredField("toolHighlightTimer");
        nameTimer.setAccessible(true);
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Pre.class,
                e -> e.getGuiGraphics().fill(0, 0, e.getGuiGraphics().guiWidth(), e.getGuiGraphics().guiHeight(), 0xFF000000 | GREY));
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
        run(() -> dress(Rows.SURVIVAL, ""));
        TODO.add(() -> dressed(Rows.SURVIVAL));
        run(LowAmmoStand::magazines);
        TODO.add(() -> RadialMenu.choices().size() == KINDS.length);
        sleep(80);
        for (int[] w : WINDOWS) for (int s : new int[] {2, 3, 0}) {
            window(w, s);
            menu(w, s, false);
            menu(w, s, true);
        }
        window(WINDOWS[1], 2);
        closedBy("другой предмет в руке", () -> slot(1), () -> slot(0));
        closedBy("открыт экран", () -> screen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player)), () -> screen(null));
        otherGun();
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
        nameTimer.setInt(gui(mc), named ? 40 : 0);
        mc.player.setAirSupply(rows == Rows.TALL ? 120 : mc.player.getMaxAirSupply());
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
            // the air short in the rows before comes back slowly, its bubbles up all the while
            p.setAirSupply(p.getMaxAirSupply());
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
        window(window, scale);
        pictures(r, name, window, scale, TRIES);
    }

    private static void window(int[] window, int scale) {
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
    }

    // ---------------------------------------------------------------- the ammo menu

    private static final String[] KINDS = {"he", "smoke", "inc", "ap", "airburst"};

    // magazines of so many contents, a sector each
    private static void magazines() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
            for (int i = 0; i < KINDS.length; i++) p.getInventory().setItem(9 + i, Gl54Items.magazine(MagContents.filled(KINDS[i], 8)));
        }).join();
    }

    /**
     * The open menu in one window: turned at each sector, that one is told and slides out on that side; none of it is cut
     * off at the top or laid on the hotbar, the hearts, the food or the held item's name, if that is {@code up} (240
     * and 270 high have no room over the name, it gives way: not looked at there); 360 high the caption begins under
     * the crosshair (lower there is no room for both, the bars go first: only told) and the menu stands in the middle,
     * as long as there is no name. It does not sink when the name fades.
     */
    private static void menu(int[] window, int scale, boolean up) {
        String what = window[0] + "x" + window[1] + " масштаб " + (scale == 0 ? "авто" : scale) + (up ? ", имя видно" : "");
        int n = KINDS.length;
        int[][] shots = new int[n + 2][];
        int[] hovered = new int[n];
        run(() -> {
            Hud.lowClockFixed = 500L;
            skip = 0;
            noLayers = false;
            named = up;
        });
        sleep(4);
        grab(p -> SHOTS[0] = p);
        run(() -> ClientSmoke.check(RadialMenu.open(Minecraft.getInstance().player.getMainHandItem()), "меню патронов открылось, " + what));
        for (int i = 0; i < n; i++) {
            int k = i;
            run(() -> {
                double a = RadialDial.TAU * k / n;
                RadialMenu.move(Math.sin(a) * 1000, -Math.cos(a) * 1000);
            });
            rest(600);
            run(() -> hovered[k] = RadialDial.hovered(n));
            grab(p -> shots[k] = p);
        }
        run(() -> named = false);
        rest(100);
        grab(p -> shots[n] = p);
        run(RadialMenu::close);
        sleep(4);
        grab(p -> shots[n + 1] = p);
        run(() -> {
            named = true;
            judge(what, window[0] + "x" + window[1] + "-s" + scale + (up ? "-name" : ""), shots, hovered, n, up);
        });
    }

    // the menu left open, shut by the game's own tick
    private static void closedBy(String what, Runnable shut, Runnable back) {
        Minecraft mc = Minecraft.getInstance();
        int[][] p = new int[3][];
        sleep(4);
        grab(q -> p[0] = q);
        run(() -> RadialMenu.open(mc.player.getMainHandItem()));
        rest(300);
        grab(q -> p[1] = q);
        run(shut);
        rest(300);
        run(() -> {
            ClientSmoke.check(!RadialMenu.isOpen(), "меню патронов закрылось: " + what);
            back.run();
        });
        rest(1000);
        grab(q -> p[2] = q);
        run(() -> {
            int[] open = crosshair(p[0], p[1]), after = crosshair(p[0], p[2]);
            ClientSmoke.check(open[0] > 0 && open[1] == 0 && after[1] == after[0], "прицел GL-54, " + what + ": точек " + open[0] + ", при меню " + open[1] + ", после " + after[1]);
        });
    }

    private static void slot(int i) {
        //? if >=26 {
        Minecraft.getInstance().player.getInventory().setSelectedSlot(i);
        //?} else {
        /*Minecraft.getInstance().player.getInventory().selected = i;
        *///?}
    }

    private static void screen(net.minecraft.client.gui.screens.Screen s) {
        //? if >=26 {
        Minecraft.getInstance().gui.setScreen(s);
        //?} else {
        /*Minecraft.getInstance().setScreen(s);
        *///?}
    }

    // a G3 and its rounds: its crosshair is in the open menu's middle as without it
    private static void otherGun() {
        Minecraft mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        int[][] p = new int[2][];
        var g3 = net.minecraft.core.registries.BuiltInRegistries.ITEM.stream()
                .filter(i -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i).toString().equals("hbm:gun_g3")).findFirst().orElseThrow();
        run(() -> server.submit(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            player.getInventory().setItem(0, new ItemStack(g3));
            player.getInventory().setItem(9, com.hbm.items.weapon.sedna.factory.XFactory556mm.r556_sp.ammoStack().copyWithCount(64));
        }).join());
        TODO.add(() -> mc.player.getMainHandItem().getItem() == g3 && !RadialMenu.choices().isEmpty());
        // drawn, the crosshair's gap at rest
        rest(3000);
        grab(q -> p[0] = q);
        run(() -> ClientSmoke.check(RadialMenu.open(mc.player.getMainHandItem()), "меню патронов G3 открылось"));
        rest(600);
        grab(q -> p[1] = q);
        run(() -> {
            RadialMenu.close();
            int[] c = crosshair(p[0], p[1]);
            // the lowest tick's tip lies under the ring
            ClientSmoke.check(c[0] > 0 && c[1] <= c[0] && c[1] >= c[0] * .9, "прицел G3: точек " + c[0] + ", при меню " + c[1]);
            write("menu-g3", p[1], width / 2 - 260, 0, 520, height);
        });
    }

    // round the middle, where the plain picture has nothing but the crosshair: how many of its pixels, how many of them
    // the other one shows just so
    private static int[] crosshair(int[] plain, int[] p) {
        int s = (int) Minecraft.getInstance().getWindow().getGuiScale(), all = 0, same = 0;
        for (int y = height / 2 - 20 * s; y < height / 2 + 28 * s; y++) for (int x = width / 2 - 20 * s; x < width / 2 + 20 * s; x++) {
            int i = y * width + x;
            if ((plain[i] & 0xFFFFFF) == GREY) continue;
            all++;
            if (((p[i] ^ plain[i]) & 0xFFFFFF) == 0) same++;
        }
        return new int[] {all, same};
    }

    // the picture without its crosshair: what the menu, open, is drawn on
    private static int[] bare(int[] plain) {
        int s = (int) Minecraft.getInstance().getWindow().getGuiScale();
        int[] p = plain.clone();
        for (int y = height / 2 - 20 * s; y < height / 2 + 28 * s; y++) java.util.Arrays.fill(p, y * width + width / 2 - 20 * s, y * width + width / 2 + 20 * s, 0xFF000000 | GREY);
        return p;
    }

    private static void rest(long ms) {
        long[] until = {0L};
        run(() -> until[0] = System.nanoTime() + ms * 1_000_000L);
        TODO.add(() -> System.nanoTime() > until[0]);
        sleep(3);
    }

    private static void grab(Consumer<int[]> use) {
        run(() -> {
            pending++;
            take(image -> {
                use.accept(pixels(image));
                pending--;
            });
        });
        TODO.add(() -> pending == 0);
    }

    private static void judge(String what, String file, int[][] shots, int[] hovered, int n, boolean name) {
        int s = (int) Minecraft.getInstance().getWindow().getGuiScale(), high = height / s, wrong = 0, top = height, onBars = 0, cross = 0, caption = height;
        int[] closed = SHOTS[0], plain = bare(closed);
        int points = crosshair(closed, closed)[0], shown = 0, back = crosshair(closed, shots[n + 1])[1];
        for (int k = 0; k <= n; k++) shown = Math.max(shown, crosshair(closed, shots[k])[1]);
        float middle = middle(plain, shots[0], s);
        // the same sector is out in both, each against its own picture without the menu: with the name and after it
        float sunk = middle(shots[n + 1], shots[n], s) - middle(plain, shots[n - 1], s);
        StringBuilder told = new StringBuilder();
        for (int k = 0; k < n; k++) {
            int seen = side(plain, shots[k], width / 2F, middle, s, n);
            if (hovered[k] != k || seen != k) {
                wrong++;
                told.append(" [").append(k).append(": указан ").append(hovered[k]).append(", выдвинут ").append(seen).append(']');
            }
            for (int y = 0; y < height; y++) for (int x = Math.max(0, width / 2 - 130 * s); x < Math.min(width, width / 2 + 130 * s); x++) {
                int i = y * width + x;
                boolean own = (plain[i] & 0xFFFFFF) != GREY;
                if ((closed[i] & 0xFFFFFF) != GREY && Math.abs(x - width / 2) < 20 * s && y >= height / 2 && y < height / 2 + 50 * s) cross = Math.max(cross, y);
                if (((shots[k][i] ^ plain[i]) & 0xFFFFFF) == 0) continue;
                top = Math.min(top, y);
                if (own && y >= height - 62 * s) onBars++;
                if (y > middle + (RadialDial.R_OUT + 10) * s) caption = Math.min(caption, y);
            }
        }
        float up = (height / 2F - middle) / s;
        menus++;
        boolean good = wrong == 0 && top > 0 && (onBars == 0 || name && high < 300) && (cross < caption || high < 360) && caption < height && (high < 360 || name || Math.abs(up) <= 0.5F) && Math.abs(sunk) <= 1;
        String line = "меню патронов, " + what + " (" + width / s + "x" + high + "): не тот сектор " + wrong + told + ", на полосах игры " + onBars + ", верх " + top / s + ", середина выше экранной на " + up
                + ", после имени сдвиг " + sunk / s + ", прицел до " + cross / s + ", подпись с " + caption / s;
        TABLE.add("menu\t" + line);
        ClientSmoke.check(good, line);
        ClientSmoke.check(points > 0 && shown == 0 && back == points, "прицел GL-54, " + what + ": точек " + points + ", при меню " + shown + ", после него " + back);
        int w = Math.min(width, 260 * s);
        write("menu-" + file, shots[0], (width - w) / 2, 0, w, height);
        if (!name) write("menu-closed-" + file, shots[n + 1], (width - w) / 2, 0, w, height);
    }

    // the menu's middle row, by what is drawn at its left and right ends
    private static float middle(int[] plain, int[] p, int s) {
        int y0 = height, y1 = 0;
        for (int side = -1; side <= 1; side += 2) for (int y = 0; y < height; y++) {
            int i = y * width + width / 2 + side * (int) (RadialDial.R_OUT * 0.95F * s);
            if (((p[i] ^ plain[i]) & 0xFFFFFF) == 0) continue;
            y0 = Math.min(y0, y);
            y1 = Math.max(y1, y + 1);
        }
        return (y0 + y1) / 2F;
    }

    // the sector on whose side the menu reaches past its ring
    private static int side(int[] plain, int[] p, float cx, float cy, int s, int n) {
        double sx = 0, sy = 0;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            double dx = x + 0.5 - cx, dy = y + 0.5 - cy, r = Math.sqrt(dx * dx + dy * dy) / s;
            int i = y * width + x;
            if (r < RadialDial.R_OUT + 3 || r > RadialDial.R_OUT + 9 || ((p[i] ^ plain[i]) & 0xFFFFFF) == 0) continue;
            sx += dx / r;
            sy += dy / r;
        }
        if (sx == 0 && sy == 0) return -1;
        return Math.floorMod((int) Math.round(Math.atan2(sx, -sy) / (Math.PI * 2 / n)), n);
    }

    // ---------------------------------------------------------------- LOW AMMO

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
        grab(p -> SHOTS[k] = p);
    }

    // ARGB on both versions: 1.21.1 turns its own order round itself here, in setPixelRGBA it does not
    private static int[] pixels(NativeImage image) {
        int[] p = image.makePixelArray();
        width = image.getWidth();
        height = image.getHeight();
        return p;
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

    // 1.21.1 draws the text's FF5555 as FC5454
    private static boolean isRed(int c) {
        int want = Gl54Hud.LOW_COLOR;
        for (int b = 0; b < 24; b += 8) if (Math.abs((c >> b & 0xFF) - (want >> b & 0xFF)) > 4) return false;
        return true;
    }

    private static void compare(Rows r, String name, int[] window, int scale, int tries) {
        int s = (int) Minecraft.getInstance().getWindow().getGuiScale();
        int x0 = width, y0 = height, x1 = 0, y1 = 0, red = 0;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int i = y * width + x, c = SHOTS[0][i] & 0xFFFFFF;
            if (c == (SHOTS[1][i] & 0xFFFFFF)) continue;
            if (isRed(c)) red++;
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
        write(window[0] + "x" + window[1] + "-s" + scale + "-" + r.name().toLowerCase(java.util.Locale.ROOT) + (name.isEmpty() ? "" : "-long"), SHOTS[0], width - w, height - h, w, h);
    }

    private static void write(String file, int[] p, int x0, int y0, int w, int h) {
        try (NativeImage out = new NativeImage(w, h, false)) {
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int c = p[(y0 + y) * width + x0 + x] | 0xFF000000;
                //? if >=26 {
                out.setPixel(x, y, c);
                //?} else {
                /*out.setPixelRGBA(x, y, c & 0xFF00FF00 | c >> 16 & 0xFF | (c & 0xFF) << 16);
                *///?}
            }
            out.writeToFile(Path.of(DIR, file + ".png"));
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
        ClientSmoke.check(menus == WINDOWS.length * 3 * 2, "меню патронов: окон " + menus);
        ClientSmoke.finish();
    }
}
