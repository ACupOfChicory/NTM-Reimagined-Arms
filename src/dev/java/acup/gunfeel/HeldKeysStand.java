package acup.gunfeel;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import com.hbm.client.Keybinds;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.mojang.blaze3d.platform.Window;

import acup.gunfeel.tacz.CrawlKey;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// runCheckClient -PheldKeysStand: a gun key held as the player comes back to a gun (HeldGunKeys). NTM's own keys go
// down and up, its poll and its packets do the rest. A survival player with an Uzi, stone and a double barrel:
//  - the aim held from the Uzi to the stone and back, each way by the wheel and by the number key, WAYS x TIMES: how
//    often the Uzi aims again (every time; what the server saw is in the log); let go, it never does. The wheel turns
//    between two ticks, so the server hears of the slot before the gun key; a number key works in the tick, the slot
//    goes after;
//  - the aim held from gun to gun: the second gun does not aim by itself; over a block to another gun, each of the ways:
//    counted only, a line to compare the versions by;
//  - the aim let go in the tick of the way back, and in the middle of the drawing: the gun does not aim;
//  - the aim held in a minecart, over a block: as on foot; let go over the block, the gun does not aim;
//  - the aim held as the player dies, and a press still waiting for a gun then: the player come back does not aim;
//  - the fire key held from the Uzi to the stone and back: no shot out of the drawing, a new click fires;
//  - the key already down as the window comes back, the gun idle: standing it fires, crawling it does not, out of a
//    sprint it does after the delay; the Uzi's first key and the double barrel's second;
//  - a menu opened and closed with the aim held: the game itself lets a mouse button go, the gun stays lowered.
// Lines "[heldkeys] ..." in the log, PASS/FAIL in the report.
final class HeldKeysStand {
    static final boolean ENABLED = Boolean.getBoolean("ntmgunfeel.heldKeysStand");
    private static final BlockPos O = new BlockPos(8, 100, 8);
    private static final int UZI = 0, STONE = 1, DOUBLE = 2;
    private static final String[] NAMES = {"Uzi, спуск", "двустволка, вторая клавиша"};

    private static final int TIMES = 6;
    private static final String[] WAYS = {"колесо, колесо", "колесо, цифра", "цифра, колесо", "цифра, цифра"};

    private static int step, until, n0, t0, gun, way, time;
    private static final int[] AIMED = new int[WAYS.length];
    private static boolean letGoWell = true, tracing;
    private static String seen = "";
    private static Field focused;
    private static ServerPlayer dead;
    private static final List<Integer> BULLETS = Collections.synchronizedList(new ArrayList<>());

    private HeldKeysStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        try {
            focused = Window.class.getDeclaredField("focused");
            focused.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            fail("подготовка: " + e);
            return;
        }
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (!e.getLevel().isClientSide() && e.getEntity() instanceof BulletBaseMK4Entity) BULLETS.add(now());
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            if (!tracing) return;
            ItemStack held = player().getMainHandItem();
            String now = held.getItem() instanceof GunBaseNTItem ? "Uzi " + GunBaseNTItem.getState(held, 0) + " прицел " + GunBaseNTItem.getIsAiming(held)
                    + " клавиша " + GunBaseNTItem.getTertiary(held, 0) : "блок";
            if (now.equals(seen)) return;
            seen = now;
            GunFeel.LOGGER.info("[heldkeys] сервер, тик {}: {}", now(), now);
        });
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            for (int x = -8; x <= 8; x++) for (int z = -30; z <= 60; z++) {
                level.setBlock(O.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 0; y <= 6; y++) level.setBlock(O.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            }
            player().setGameMode(GameType.SURVIVAL);
            place(player());
        }).join();
        step = 0;
        until = now() + 40;
    }

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().getFirst();
    }

    private static void place(ServerPlayer p) {
        p.teleportTo(p.level(), 8.5, O.getY(), 8.5, Set.of(), 0F, 0F, false);
        p.setDeltaMovement(0, 0, 0);
        p.getInventory().setItem(UZI, ProneFireStand.loaded(ModItems.GUN_UZI.get()));
        p.getInventory().setItem(STONE, new ItemStack(Items.STONE));
        p.getInventory().setItem(DOUBLE, ProneFireStand.loaded(ModItems.GUN_DOUBLE_BARREL.get()));
    }

    private static <T> T onServer(Function<ServerPlayer, T> f) {
        Object[] out = new Object[1];
        Minecraft.getInstance().getSingleplayerServer().submit(() -> out[0] = f.apply(player())).join();
        @SuppressWarnings("unchecked")
        T t = (T) out[0];
        return t;
    }

    private static int now() {
        return Minecraft.getInstance().getSingleplayerServer().getTickCount();
    }

    private static boolean aiming() {
        return onServer(p -> p.getMainHandItem().getItem() instanceof GunBaseNTItem && GunBaseNTItem.getIsAiming(p.getMainHandItem()));
    }

    private static String state() {
        return onServer(p -> p.getMainHandItem().getItem() instanceof GunBaseNTItem
                ? GunBaseNTItem.getState(p.getMainHandItem(), 0).name() : "не ствол");
    }

    // the button that is the held gun's second key, or its aim
    private static KeyMapping button(boolean aim) {
        return aim == AimButton.swapFor(Minecraft.getInstance().player) ? Keybinds.GUN_SECONDARY : Keybinds.GUN_TERTIARY;
    }

    private static void letGo() {
        Keybinds.GUN_PRIMARY.setDown(false);
        Keybinds.GUN_SECONDARY.setDown(false);
        Keybinds.GUN_TERTIARY.setDown(false);
    }

    private static void slot(int slot) {
        Minecraft.getInstance().player.getInventory().setSelectedSlot(slot);
    }

    // the slot as the player picks it: the wheel between ticks, a number key in the next one
    private static void pick(int slot, boolean number) {
        if (number) KeyMapping.click(Minecraft.getInstance().options.keyHotbarSlots[slot].getKey());
        else slot(slot);
    }

    private static void command(String c) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> server.getCommands().performPrefixedCommand(player().createCommandSourceStack()
                .withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER), c)).join();
    }

    // the aim key's packet as the server takes it, whatever the hand holds
    private static void waitingPress(ServerPlayer p) {
        com.hbm.packet.action.ServerActions.keybind(p, com.hbm.handler.KeybindType.GUN_TERTIARY, true);
    }

    // the gun taken back with the aim held is to aim
    private static void returned(boolean ok, String text) {
        check(ok, text);
    }

    private static void check(boolean ok, String text) {
        GunFeel.LOGGER.info("[heldkeys] {} {}", ok ? "PASS" : "FAIL", text);
        ClientSmoke.check(ok, "зажатая клавиша: " + text);
    }

    private static void fail(String text) {
        check(false, text);
        ClientSmoke.finish();
        step = 999;
    }

    private static void wait(int ticks, int next) {
        until = now() + ticks;
        step = next;
    }

    // the key goes down while the window is away, and the window is back before NTM's next look at its keys
    private static void backWithTheKeyDown() throws Exception {
        Window window = Minecraft.getInstance().getWindow();
        boolean was = focused.getBoolean(window);
        focused.setBoolean(window, false);
        (gun == 0 ? Keybinds.GUN_PRIMARY : button(false)).setDown(true);
        focused.setBoolean(window, was);
        n0 = BULLETS.size();
        t0 = now();
    }

    private static int shots() {
        return BULLETS.size() - n0;
    }

    static void frame() {
        if (step == 999 || now() < until) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            switch (step) {
                case 0 -> {
                    slot(UZI);
                    if (!mc.isWindowActive()) {
                        fail("окно стенда не в фокусе: NTM не смотрит на клавиши");
                        return;
                    }
                    wait(40, 1);
                }
                // ---- the aim, over a block
                case 1 -> {
                    button(true).setDown(true);
                    tracing = time == 0;
                    if (tracing) GunFeel.LOGGER.info("[heldkeys] прицел: {}", WAYS[way]);
                    wait(10, 2);
                }
                case 2 -> {
                    if (!aiming()) {
                        fail("прицел зажат, а Uzi не целится: " + WAYS[way]);
                        return;
                    }
                    pick(STONE, way >= 2);
                    wait(10, 3);
                }
                case 3 -> {
                    if (!state().equals("не ствол")) {
                        fail("в руке не блок: " + WAYS[way]);
                        return;
                    }
                    pick(UZI, way % 2 == 1);
                    wait(40, 4);
                }
                case 4 -> {
                    if (aiming()) AIMED[way]++;
                    letGo();
                    wait(5, 5);
                }
                case 5 -> {
                    letGoWell &= !aiming();
                    tracing = false;
                    if (++time == TIMES) {
                        time = 0;
                        check(AIMED[way] == TIMES, "ствол, блок и снова ствол с зажатым прицелом (" + WAYS[way] + "): целится " + AIMED[way] + " из " + TIMES);
                        way++;
                    }
                    if (way < WAYS.length) {
                        wait(10, 1);
                        return;
                    }
                    check(letGoWell, "прицел отпущен: Uzi не целится");
                    button(true).setDown(true);
                    wait(10, 6);
                }
                // ---- from gun to gun
                case 6 -> {
                    slot(DOUBLE);
                    wait(40, 7);
                }
                case 7 -> {
                    check(!aiming() && state().equals("IDLE"), "со ствола на ствол с зажатым прицелом: второй сам не целится, " + state());
                    letGo();
                    way = 0;
                    wait(5, 40);
                }
                // ---- over a block to another gun
                case 40 -> {
                    letGo();
                    onServer(p -> {
                        place(p);
                        return null;
                    });
                    slot(UZI);
                    wait(40, 41);
                }
                case 41 -> {
                    button(true).setDown(true);
                    wait(10, 42);
                }
                case 42 -> {
                    pick(STONE, way >= 2);
                    wait(10, 43);
                }
                case 43 -> {
                    pick(DOUBLE, way % 2 == 1);
                    wait(40, 44);
                }
                case 44 -> {
                    GunFeel.LOGGER.info("[heldkeys] ствол, блок и другой ствол с зажатым прицелом ({}): {}, {}", WAYS[way], aiming() ? "целится" : "не целится", state());
                    letGo();
                    wait(10, 45);
                }
                case 45 -> {
                    check(!aiming(), "другой ствол после блока, прицел отпущен (" + WAYS[way] + "): не целится");
                    way++;
                    if (way == WAYS.length) way = 0;
                    wait(5, way == 0 ? 50 : 40);
                }
                // ---- let go on the way back: way 0 by the wheel, 1 by the number; time 0 at once, 1 in the drawing
                case 50 -> {
                    slot(UZI);
                    wait(40, 51);
                }
                case 51 -> {
                    button(true).setDown(true);
                    wait(10, 52);
                }
                case 52 -> {
                    slot(STONE);
                    wait(10, 53);
                }
                case 53 -> {
                    pick(UZI, way == 1);
                    if (time == 0) letGo();
                    wait(5, 54);
                }
                case 54 -> {
                    check(state().equals("DRAWING"), "Uzi достаётся, " + state());
                    letGo();
                    wait(40, 55);
                }
                case 55 -> {
                    check(!aiming() && state().equals("IDLE"), "прицел отпущен " + (time == 0 ? "сразу при возврате" : "посреди доставания")
                            + (way == 0 ? " (колесо)" : " (цифра)") + ": Uzi не целится, " + state());
                    if (++time == 2) {
                        time = 0;
                        way++;
                    }
                    if (way == 2) way = 0;
                    wait(5, way == 0 && time == 0 ? 60 : 50);
                }
                // ---- in a minecart
                case 60 -> {
                    button(true).setDown(true);
                    wait(10, 61);
                }
                case 61 -> {
                    command("summon minecraft:minecart 8.5 " + O.getY() + " 8.5");
                    command("ride @p mount @e[type=minecraft:minecart,limit=1,sort=nearest]");
                    wait(20, 62);
                }
                case 62 -> {
                    check(onServer(p -> p.isPassenger()), "сел в вагонетку");
                    GunFeel.LOGGER.info("[heldkeys] сел с зажатым прицелом: {}", aiming() ? "целится" : "не целится");
                    slot(STONE);
                    wait(10, 63);
                }
                case 63 -> {
                    slot(UZI);
                    wait(40, 64);
                }
                case 64 -> {
                    returned(onServer(p -> p.isPassenger()) && aiming(), "в вагонетке, ствол, блок и снова ствол с зажатым прицелом: " + (aiming() ? "целится" : "не целится"));
                    slot(STONE);
                    wait(10, 65);
                }
                case 65 -> {
                    letGo();
                    wait(5, 66);
                }
                case 66 -> {
                    slot(UZI);
                    wait(40, 67);
                }
                case 67 -> {
                    check(!aiming(), "в вагонетке, прицел отпущен над блоком: Uzi не целится");
                    command("ride @p dismount");
                    command("kill @e[type=minecraft:minecart]");
                    wait(20, 68);
                }
                case 68 -> {
                    check(!aiming() && !onServer(p -> p.isPassenger()), "вышел из вагонетки: Uzi не целится");
                    button(true).setDown(true);
                    wait(10, 70);
                }
                // ---- death with the aim held, the things kept
                case 70 -> {
                    check(aiming(), "перед смертью Uzi целится");
                    command("gamerule minecraft:keep_inventory true");
                    command("kill @p");
                    wait(20, 71);
                }
                case 71 -> {
                    check(mc.player.isDeadOrDying(), "игрок умер");
                    mc.player.respawn();
                    wait(60, 72);
                }
                case 72 -> {
                    check(!mc.player.isDeadOrDying() && !state().equals("не ствол"), "игрок ожил со стволом в руке, " + state());
                    boolean down = Keybinds.GUN_SECONDARY.isDown() || Keybinds.GUN_TERTIARY.isDown();
                    check(!down && !aiming(), "ожил: кнопку игра сама считает отпущенной, Uzi не целится");
                    letGo();
                    slot(STONE);
                    wait(10, 73);
                }
                case 73 -> { // the press came over the block, and the player died before the slot did
                    dead = onServer(p -> {
                        waitingPress(p);
                        return p;
                    });
                    command("kill @p");
                    wait(20, 74);
                }
                case 74 -> {
                    mc.player.respawn();
                    wait(60, 75);
                }
                case 75 -> {
                    check(player() != dead && player().equals(dead), "игрок ожил ещё раз, тем же номером");
                    slot(UZI);
                    wait(40, 76);
                }
                case 76 -> {
                    check(!aiming() && state().equals("IDLE"), "нажатие осталось у умершего: Uzi у ожившего не целится, " + state());
                    dead = null;
                    onServer(p -> {
                        place(p);
                        return null;
                    });
                    wait(40, 10);
                }
                // ---- the fire key, over a block
                case 10 -> {
                    n0 = BULLETS.size();
                    Keybinds.GUN_PRIMARY.setDown(true);
                    wait(10, 11);
                }
                case 11 -> {
                    check(shots() > 0, "спуск зажат: Uzi стреляет, пуль " + shots());
                    slot(STONE);
                    wait(10, 12);
                }
                case 12 -> {
                    n0 = BULLETS.size();
                    slot(UZI);
                    wait(60, 13);
                }
                case 13 -> {
                    check(shots() == 0 && state().equals("IDLE"),
                            "ствол, блок и снова ствол с зажатым спуском: из доставания не стреляет, пуль " + shots() + ", " + state());
                    letGo();
                    wait(5, 14);
                }
                case 14 -> {
                    n0 = BULLETS.size();
                    Keybinds.GUN_PRIMARY.setDown(true);
                    wait(5, 15);
                }
                case 15 -> {
                    letGo();
                    check(shots() > 0, "новое нажатие стреляет: пуль " + shots());
                    gun = 0;
                    wait(20, 20);
                }
                // ---- the key down as the window comes back: standing, crawling, out of a sprint
                case 20 -> {
                    onServer(p -> {
                        place(p);
                        return null;
                    });
                    slot(gun == 0 ? UZI : DOUBLE);
                    wait(40, 21);
                }
                case 21 -> {
                    backWithTheKeyDown();
                    wait(8, 22);
                }
                case 22 -> {
                    check(shots() > 0, NAMES[gun] + ", вернулся стоя с зажатой: стреляет, пуль " + shots());
                    letGo();
                    onServer(p -> {
                        place(p);
                        return null;
                    });
                    wait(20, 220);
                }
                case 220 -> { // on the ground again after the way back to the place: in the air no one lies down
                    KeyMapping.click(CrawlKey.CRAWL_KEY.getKey());
                    wait(20, 23);
                }
                case 23 -> {
                    check(ProneClient.localLying() && onServer(Prone::serverLying), NAMES[gun] + ": лёг");
                    mc.options.keyUp.setDown(true);
                    wait(10, 24);
                }
                case 24 -> {
                    check(onServer(p -> ProneFire.blocks(p, p.getMainHandItem())) && state().equals("IDLE"),
                            NAMES[gun] + ": ползёт, ствол в покое, " + state());
                    backWithTheKeyDown();
                    wait(15, 25);
                }
                case 25 -> {
                    check(shots() == 0, NAMES[gun] + ", вернулся ползком с зажатой: не стреляет, пуль " + shots());
                    letGo();
                    mc.options.keyUp.setDown(false);
                    KeyMapping.click(CrawlKey.CRAWL_KEY.getKey());
                    wait(30, 26);
                }
                case 26 -> {
                    onServer(p -> {
                        place(p);
                        return null;
                    });
                    wait(40, 27);
                }
                case 27 -> {
                    mc.options.keyUp.setDown(true);
                    mc.options.keySprint.setDown(true);
                    wait(15, 28);
                }
                case 28 -> {
                    check(onServer(p -> p.isSprinting()) && state().equals("IDLE"), NAMES[gun] + ": бежит, ствол в покое, " + state());
                    backWithTheKeyDown();
                    wait(20, 29);
                }
                case 29 -> {
                    int first = shots() > 0 ? BULLETS.get(n0) - t0 : -1;
                    check(first >= 2, NAMES[gun] + ", вернулся на бегу с зажатой: первый выстрел через " + first + " тиков, пуль " + shots());
                    letGo();
                    mc.options.keyUp.setDown(false);
                    mc.options.keySprint.setDown(false);
                    gun++;
                    wait(20, gun < NAMES.length ? 20 : 30);
                }
                // ---- a menu
                case 30 -> {
                    onServer(p -> {
                        place(p);
                        return null;
                    });
                    slot(UZI);
                    wait(40, 31);
                }
                case 31 -> {
                    button(true).setDown(true);
                    wait(10, 32);
                }
                case 32 -> {
                    check(aiming(), "перед меню Uzi целится");
                    mc.gui.setScreen(new InventoryScreen(mc.player));
                    wait(10, 33);
                }
                case 33 -> {
                    check(!aiming(), "в меню Uzi не целится");
                    mc.gui.setScreen(null);
                    wait(20, 34);
                }
                case 34 -> {
                    boolean down = Keybinds.GUN_SECONDARY.isDown() || Keybinds.GUN_TERTIARY.isDown();
                    check(!down && !aiming(), "меню закрыто: кнопку мыши игра сама считает отпущенной, Uzi не целится, как в 1.0.3");
                    letGo();
                    ClientSmoke.finish();
                    step = 999;
                }
                default -> {
                }
            }
        } catch (Throwable t) {
            GunFeel.LOGGER.error("[heldkeys] failed", t);
            fail(t.toString());
        }
    }
}
