package acup.gunfeel;

import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.hbm.render.anim.HbmAnimations;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// The guns used as in a game (runCheckClient -Ptrace -Pscenario=game -PscenarioGuns=<id,...|all>): the server is told of the
// keys and does the rest in its own ticks and time, so an animation is cut where the game cuts it: by the reload's end on
// the server, by a shot the moment one is let, by a jam. TraceScenario plays every animation alone and to its end, and
// sees none of that. Each part is written from before its key to half a second after the gun is at rest again; "played" in
// the trace is every animation the client was told of. tools/hand_check.py looks for the hands' jumps in it ("jump").
final class GameScenario {
    // before the first key of a part and after its end, in ticks; the longest part
    private static final int BEFORE = 6, AFTER = 11, LONGEST = 600;

    private enum Part {
        RELOAD, EMPTY, ONE, CUT, MID, INSPECT, INSPECT_CUT, JAM, BURST, AIMED, DRY, DRAW
    }

    private static final List<Item> guns = new ArrayList<>();
    private static List<Part> parts = List.of();
    private static int gun = -1, part, tick, quiet, seen;
    private static boolean fired;
    // written by the server's thread, read by the client's: the part that goes on ("gun part"), or null
    private static volatile String now;
    // the other way: an animation plays; the gun has come to the client
    private static volatile boolean plays, over;
    private static volatile Item held;
    private static String written;
    private static Object lastAnim;
    private static long origin;
    private static int slot;

    private GameScenario() {
    }

    static void start(List<Item> list) {
        guns.addAll(list);
        ArmsFrame.traceBody = true;
        origin = System.nanoTime();
        Trace.client(() -> (System.nanoTime() - origin) / 50_000_000L, () -> (System.nanoTime() - origin) % 50_000_000L / 5e7);
        GunClock.use(System::nanoTime);
        Trace.scenario = true;
        Trace.recording = false;
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            if (!over) tick(e.getServer().getPlayerList().getPlayers().getFirst());
        });
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> frame());
    }

    // ---------------------------------------------------------------- the server: the player's fingers

    private static void tick(ServerPlayer p) {
        if (gun < 0) {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            //? if >=26 {
            p.teleportTo(p.level().getServer().overworld(), 8.5, 110, 8.5, java.util.Set.of(), 0, 0, false);
            //?} else {
            /*p.teleportTo(p.getServer().overworld(), 8.5, 110, 8.5, java.util.Set.of(), 0, 0);
            *///?}
            gun = 0;
            give(p);
            return;
        }
        p.getFoodData().setFoodLevel(20);
        ItemStack stack = p.getInventory().getItem(0);
        if (part < 0) {
            // the draw of a gun just given is over
            quiet = held == guns.get(gun) && state(stack) == GunState.IDLE && !plays ? quiet + 1 : 0;
            if (quiet > AFTER || ++tick > LONGEST) next(p);
            return;
        }
        if (tick >= BEFORE && now == null) return;
        Part now = parts.get(part);
        if (tick >= BEFORE) keys(p, stack, now, tick - BEFORE);
        tick++;
        boolean busy = state(stack) != GunState.IDLE || plays;
        quiet = busy ? 0 : quiet + 1;
        if (tick > BEFORE + least(now) && quiet >= AFTER || tick > LONGEST) next(p);
    }

    // a part lasts at least so many ticks from its first key
    private static int least(Part p) {
        return switch (p) {
            case BURST, AIMED -> 50;
            case DRAW -> 40;
            default -> 12;
        };
    }

    private static GunState state(ItemStack stack) {
        return stack.getItem() instanceof ItemGunBaseNT ? ItemGunBaseNT.getState(stack, 0) : GunState.IDLE;
    }

    private static IMagazine<?> magazine(ItemStack stack) {
        var receivers = ((ItemGunBaseNT) stack.getItem()).getConfig(stack, 0).getReceivers(stack);
        return receivers == null || receivers.length == 0 ? null : receivers[0].getMagazine(stack);
    }

    private static void press(ServerPlayer p, ItemStack stack, EnumKeybind key, boolean down) {
        ((ItemGunBaseNT) stack.getItem()).handleKeybind(p, stack, key, down);
    }

    // t: ticks since the part's first key
    private static void keys(ServerPlayer p, ItemStack stack, Part now, int t) {
        switch (now) {
            case RELOAD, EMPTY, ONE, JAM, INSPECT -> {
                if (t == 0) press(p, stack, EnumKeybind.RELOAD, true);
                if (t == 2) press(p, stack, EnumKeybind.RELOAD, false);
            }
            // a shot the very tick the reload lets one, or as if by a player who does not wait: halfway
            case CUT, MID, INSPECT_CUT -> {
                if (t == 0) press(p, stack, EnumKeybind.RELOAD, true);
                if (t == 2) press(p, stack, EnumKeybind.RELOAD, false);
                boolean due = now == Part.CUT ? t > 2 && state(stack) == GunState.IDLE : t >= (now == Part.MID ? 24 : 8);
                if (due && !fired) {
                    press(p, stack, EnumKeybind.GUN_PRIMARY, true);
                    if (state(stack) == GunState.COOLDOWN) fired = true;
                    else press(p, stack, EnumKeybind.GUN_PRIMARY, false);
                } else press(p, stack, EnumKeybind.GUN_PRIMARY, false);
            }
            // the trigger held; pulled anew where the gun fires once a pull
            case BURST, AIMED -> {
                int from = now == Part.AIMED ? 14 : 0;
                if (now == Part.AIMED && t == 0) press(p, stack, EnumKeybind.GUN_TERTIARY, true);
                if (now == Part.AIMED && t == 2) press(p, stack, EnumKeybind.GUN_TERTIARY, false);
                boolean pull = t >= from && t < 60;
                if (pull && state(stack) == GunState.IDLE) press(p, stack, EnumKeybind.GUN_PRIMARY, false);
                press(p, stack, EnumKeybind.GUN_PRIMARY, pull);
            }
            case DRY -> {
                if (t == 0) press(p, stack, EnumKeybind.GUN_PRIMARY, true);
                if (t == 4) press(p, stack, EnumKeybind.GUN_PRIMARY, false);
            }
            case DRAW -> {
                if (t == 0) slot = 1;
                if (t == 12) slot = 0;
            }
        }
    }

    private static void give(ServerPlayer p) {
        p.getInventory().clearContent();
        ItemStack stack = new ItemStack(guns.get(gun));
        //? if <26 {
        /*if (stack.getItem() instanceof ItemGunBaseNT g && g.isInert(stack)) ItemGunBaseNT.setCorruptedMeta(stack);
        *///?}
        p.getInventory().setItem(0, stack);
        part = -1;
        tick = quiet = 0;
        now = null;
        var all = new ArrayList<>(List.of(Part.values()));
        IMagazine<?> mag = magazine(stack);
        var receiver = ((ItemGunBaseNT) stack.getItem()).getConfig(stack, 0).getReceivers(stack)[0];
        // one round at a time: a single one is another way through the animations than many
        boolean single = mag != null && receiver.getReloadCycleDuration(stack) > 0;
        if (!single || mag.getCapacity(stack) < 3) all.remove(Part.ONE);
        if (!single) all.remove(Part.MID);
        if (mag == null || mag.getCapacity(stack) < 2) all.remove(Part.RELOAD);
        if (!AimButton.aims((ItemGunBaseNT) stack.getItem(), stack)) {
            all.remove(Part.AIMED);
            GunFeel.LOGGER.info("сценарий game: {} {} пропущено: does not aim", id(), Part.AIMED);
        }
        parts = all;
    }

    // the next part, or the next gun: the magazine, the ammunition and the wear as the part needs them
    private static void next(ServerPlayer p) {
        if (part >= 0 && tick > LONGEST) GunFeel.LOGGER.warn("сценарий game: {} {} не кончился", id(), parts.get(part));
        now = null;
        tick = quiet = 0;
        fired = false;
        if (++part >= parts.size()) {
            if (++gun >= guns.size()) over = true;
            else give(p);
            return;
        }
        Part next = parts.get(part);
        ItemStack stack = p.getInventory().getItem(0);
        press(p, stack, EnumKeybind.GUN_PRIMARY, false);
        ItemGunBaseNT.setIsAiming(stack, false);
        var config = ((ItemGunBaseNT) stack.getItem()).getConfig(stack, 0);
        ItemGunBaseNT.setWear(stack, 0, next == Part.JAM ? config.getDurability(stack) : 0F);
        for (int i = 1; i < 9; i++) p.getInventory().setItem(i, ItemStack.EMPTY);
        IMagazine<?> mag = magazine(stack);
        if (mag != null) {
            int cap = mag.getCapacity(stack);
            mag.setAmount(stack, switch (next) {
                case RELOAD -> cap / 2;
                case ONE -> cap - 1;
                case EMPTY, DRY, CUT, MID, JAM -> 0;
                default -> cap;
            });
            List<BulletConfig> takes = AmmoLock.accepted(mag);
            if (next != Part.DRY && !takes.isEmpty()) for (int i = 2; i < 6; i++) {
                ItemStack ammo = takes.getFirst().ammoStack().copy();
                ammo.setCount(ammo.getMaxStackSize());
                p.getInventory().setItem(i, ammo);
            }
        }
        now = id() + " " + next.name().toLowerCase(java.util.Locale.ROOT);
    }

    private static String id() {
        return BuiltInRegistries.ITEM.getKey(guns.get(gun)).toString();
    }

    // ---------------------------------------------------------------- the client: only looks

    private static void frame() {
        Minecraft mc = Minecraft.getInstance();
        // frames are still drawn while the world closes, after the scene has put the slot out of the hotbar
        if (mc.player == null || slot < 0) return;
        //? if >=26 {
        mc.player.getInventory().setSelectedSlot(slot);
        //?} else {
        /*mc.player.getInventory().selected = slot;
        *///?}
        held = mc.player.getMainHandItem().getItem();
        HbmAnimations.Animation anim = HbmAnimations.getRelevantAnim(0);
        plays = anim != null;
        String is = now;
        if (is != null && !is.equals(written)) {
            String[] named = is.split(" ");
            origin = System.nanoTime();
            Trace.recording = true;
            TestLog.c(-1, "segment", "gun", named[0], "part", named[1], "time", "real");
            seen++;
        }
        if (is == null) Trace.recording = false;
        else if (anim != lastAnim) TestLog.c(-1, "played", "anim", anim == null ? "none" : HbmAnimations.getGunAnimation(0));
        written = is;
        lastAnim = anim;
        if (!over) return;
        slot = -1;
        Trace.recording = false;
        GunClock.use(null);
        ClientSmoke.check(!guns.isEmpty() && seen >= guns.size() * 8, "сценарий game: пушек " + guns.size() + ", частей " + seen);
        ClientSmoke.finish();
    }
}
