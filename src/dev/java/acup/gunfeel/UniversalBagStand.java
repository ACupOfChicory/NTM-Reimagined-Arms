package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import com.hbm.handler.KeybindType;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import acup.gunfeel.gl54.Gl54Items;
import acup.gunfeel.gl54.GrenadeKind;
import acup.gunfeel.gl54.GrenadeMagazine;
import acup.gunfeel.gl54.MagContents;
import acup.gunfeel.gl54.MagLogic;

/**
 * runCheckClient -PbagStand=<dir>: the universal ammo bag in the game. First on the server every gun of the registry with
 * every round it takes: counted without end, chosen, loaded full, nothing of the inventory taken, nothing dropped, and none
 * of it without the bag. Then five guns as a player has them (the wheel, the choice, the reload, shots, the reload), with
 * frames of the bag in the hand and in the inventory, the wheels and the HUD in <dir>.
 */
final class UniversalBagStand {
    private static final String DIR = System.getProperty("ntmgunfeel.bagStand", "");
    static final boolean ENABLED = !DIR.isBlank();
    static final long TIMEOUT = 900_000_000_000L;
    private static final BlockPos O = new BlockPos(8, 100, 8);
    private static final int BAG_SLOT = 20;
    // what the GL-54 is asked for by hand: any but the first, which it would take unasked
    private static final GrenadeKind GRENADE = GrenadeKind.values()[GrenadeKind.values().length - 1];

    /** A gun played by hand: the round it is asked for (the last one it takes, or the first whose item's name has this). */
    private record Play(String name, String gun, String round) {
    }

    private static final List<Play> PLAYS = List.of(new Play("g3", "hbm:gun_g3", ""), new Play("minigun", "hbm:gun_minigun", ""),
            new Play("uzi-akimbo", "hbm:gun_uzi_akimbo", ""), new Play("secret", "", "ammo_secret"), new Play("gl54", "ntmgunfeel:gun_gl54", ""));

    private static final Deque<BooleanSupplier> TODO = new ArrayDeque<>();
    private static long until;
    private static int pending, saved, wanted;
    private static BulletConfig asked;
    private static List<ItemStack> kept = List.of();
    private static List<String> lay = List.of();

    private UniversalBagStand() {
    }

    static void start() {
        try {
            Files.createDirectories(Path.of(DIR));
        } catch (java.io.IOException e) {
            check(false, "папка кадров: " + e);
        }
        onServer(p -> {
            ServerLevel level = (ServerLevel) p.level();
            for (int x = -10; x <= 10; x++) for (int z = -6; z <= 14; z++) {
                level.setBlock(O.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 0; y <= 8; y++) level.setBlock(O.offset(x, y, z), (z == 12 ? Blocks.STONE_BRICKS : Blocks.AIR).defaultBlockState(), 3);
            }
            var server = level.getServer();
            for (String c : new String[] {"time set noon", "weather clear", "difficulty peaceful"})
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c);
            p.setGameMode(GameType.SURVIVAL);
            //? if >=26 {
            p.teleportTo(level, O.getX() + 0.5, O.getY(), O.getZ() + 0.5, Set.of(), 0F, 0F, false);
            p.getInventory().setSelectedSlot(0);
            //?} else {
            /*p.teleportTo(level, O.getX() + 0.5, O.getY(), O.getZ() + 0.5, Set.of(), 0F, 0F);
            p.getInventory().selected = 0;
            *///?}
            return null;
        });
        pause(3000);
        TODO.add(() -> {
            onServer(UniversalBagStand::everyGun);
            return true;
        });
        look();
        for (Play play : PLAYS) play(play);
        TODO.add(() -> {
            if (pending > 0) return false;
            check(saved == wanted && saved > 0, "кадров записано " + saved + " из " + wanted);
            ClientSmoke.finish();
            return true;
        });
    }

    static void frame() {
        if (System.nanoTime() < until) return;
        BooleanSupplier next = TODO.peek();
        if (next != null && next.getAsBoolean()) TODO.poll();
    }

    // ---- every gun on the server

    private static Void everyGun(ServerPlayer p) {
        ItemStack bag = new ItemStack(item("ntmgunfeel:universal_ammo_bag"));
        check(!bag.isEmpty() && bag.hasFoil(), "сумка есть и блестит");
        List<String> lay = floor(p);
        int guns = 0, pairs = 0, grenades = 0, belts = 0, bare = 0;
        List<String> wrong = new ArrayList<>(), other = new ArrayList<>();
        for (Item it : BuiltInRegistries.ITEM) {
            if (!(it instanceof GunBaseNTItem gun)) continue;
            String id = BuiltInRegistries.ITEM.getKey(it).toString();
            ItemStack stack = StandNtm.bound(new ItemStack(it));
            Magazine<?> first = AmmoLock.primary(stack);
            if (first == null) {
                other.add(id);
                continue;
            }
            guns++;
            if (first instanceof GrenadeMagazine gl) {
                grenades += everyMagazine(p, stack, gl, bag, wrong);
                continue;
            }
            List<BulletConfig> accepted = AmmoLock.accepted(first);
            if (accepted.isEmpty()) {
                other.add(id + " (" + first.getClass().getSimpleName() + ")");
                continue;
            }
            long items = accepted.stream().filter(c -> c.ammoItem != null).count();
            if (items > RadialDial.MAX) wrong.add(id + ": патронов " + items + ", в колесе " + RadialDial.MAX);
            if (first instanceof MagazineBelt) belts++;
            for (BulletConfig c : accepted) {
                String at = id + " / " + name(c);
                if (c.ammoItem == null) {
                    bare++;
                    lay(p, stack, bag);
                    if (AmmoLock.count(c, p.getInventory()) != 0) wrong.add(at + ": патрон без предмета показан");
                    continue;
                }
                pairs++;
                lay(p, stack, ItemStack.EMPTY);
                empty(gun, stack);
                if (AmmoLock.count(c, p.getInventory()) != 0) wrong.add(at + ": без сумки патроны есть");
                AmmoLock.select(p, c.id);
                if (AmmoLock.chosen(stack) == c) wrong.add(at + ": без сумки выбран");
                for (Magazine<?> m : magazines(gun, stack)) {
                    if (m instanceof MagazineSingleTypeBase && m.canReload(stack, p.getInventory())) wrong.add(at + ": без сумки заряжается");
                    if (m instanceof MagazineBelt && m.getAmount(stack, p.getInventory()) != 0) wrong.add(at + ": без сумки лента полна");
                }

                lay(p, stack, bag);
                List<ItemStack> before = copy(p);
                if (AmmoLock.count(c, p.getInventory()) != AmmoLock.INFINITE) wrong.add(at + ": с сумкой не бесконечен");
                rest(gun, stack);
                AmmoLock.select(p, c.id);
                boolean takes = false;
                for (Magazine<?> m : magazines(gun, stack)) {
                    if (!AmmoLock.accepted(m).contains(c)) continue;
                    takes = true;
                    String bad = m instanceof MagazineBelt b ? belt(p, stack, b, c) : m instanceof MagazineSingleTypeBase s ? single(p, stack, s, c) : "другой магазин";
                    if (bad != null) wrong.add(at + ": " + bad);
                }
                if (!takes) wrong.add(at + ": ни один магазин его не берёт");
                if (!same(before, copy(p))) wrong.add(at + ": инвентарь изменился");
            }
        }
        lay(p, ItemStack.EMPTY, ItemStack.EMPTY);
        List<String> lies = floor(p);
        check(lies.equals(lay), "на полу до " + lay + ", после " + lies);
        GunFeel.LOGGER.info("[bag-stand] не патроны-предметы: {}", other);
        for (String w : wrong) GunFeel.LOGGER.info("[bag-stand] FAIL {}", w);
        check(guns > 50 && belts > 0 && grenades == GrenadeKind.values().length,
                "стволов " + guns + ", пар ствол-патрон " + pairs + ", ленточных " + belts + ", видов гранат " + grenades + ", патронов без предмета " + bare);
        check(wrong.isEmpty(), "неверных пар " + wrong.size() + (wrong.isEmpty() ? "" : ": " + wrong.subList(0, Math.min(8, wrong.size()))));
        return null;
    }

    // the chosen round loaded full from an empty magazine, topped up after a few are gone, and the lock on it
    private static String single(ServerPlayer p, ItemStack stack, MagazineSingleTypeBase mag, BulletConfig c) {
        var inv = p.getInventory();
        int cap = mag.getCapacity(stack);
        mag.setAmount(stack, 0);
        if (!mag.canReload(stack, inv)) return "не заряжается";
        for (int n = 0; n <= cap && mag.getAmount(stack, inv) < cap; n++) mag.reloadAction(stack, inv);
        if (mag.getType(stack, inv) != c) return "заряжен " + name((BulletConfig) mag.getType(stack, inv));
        if (mag.getAmount(stack, inv) != cap) return "в магазине " + mag.getAmount(stack, inv) + " из " + cap;
        if (cap > 1) {
            GunBaseNTItem.setValueInt(stack, AmmoLock.NEXT, 0);
            mag.setAmount(stack, 1);
            if (!mag.canReload(stack, inv)) return "неполный не заряжается";
            for (int n = 0; n <= cap && mag.getAmount(stack, inv) < cap; n++) mag.reloadAction(stack, inv);
            if (mag.getType(stack, inv) != c || mag.getAmount(stack, inv) != cap) return "неполный дозаряжен не тем";
        }
        GunBaseNTItem.setValueInt(stack, AmmoLock.KEY, 1);
        mag.setAmount(stack, 0);
        mag.reloadAction(stack, inv);
        boolean kept = mag.getType(stack, inv) == c && mag.getAmount(stack, inv) > 0;
        GunBaseNTItem.setValueInt(stack, AmmoLock.KEY, 0);
        GunBaseNTItem.setValueInt(stack, AmmoLock.NEXT, c.id + 1);
        return kept ? null : "замок не держит";
    }

    private static String belt(ServerPlayer p, ItemStack stack, MagazineBelt mag, BulletConfig c) {
        var inv = p.getInventory();
        if (mag.getType(stack, inv) != c) return "лента подаёт " + name(mag.getType(stack, inv));
        //? if >=26 {
        mag.consumeAmmo(stack, inv, 5);
        //?} else {
        /*mag.useUpAmmo(stack, inv, 5);
        *///?}
        return mag.getAmount(stack, inv) == 9999 ? null : "в ленте " + mag.getAmount(stack, inv);
    }

    // the GL-54: every kind's magazine; how many kinds it loaded
    private static int everyMagazine(ServerPlayer p, ItemStack stack, GrenadeMagazine mag, ItemStack bag, List<String> wrong) {
        int n = 0;
        // the same choice from ordinary magazines, without the bag
        for (GrenadeKind k : GrenadeKind.values()) {
            lay(p, stack, ItemStack.EMPTY);
            for (GrenadeKind o : GrenadeKind.values())
                p.getInventory().setItem(9 + o.ordinal(), Gl54Items.magazine(new MagContents(java.util.Collections.nCopies(MagLogic.CAPACITY, o.key))));
            swap(p, stack, mag, k);
            if (!of(stack, k)) wrong.add("GL-54 / " + k.key + ", обычный магазин: в пушке " + GrenadeMagazine.gun(stack).mag());
        }
        mag.setAmount(stack, 0);
        for (GrenadeKind k : GrenadeKind.values()) {
            List<String> full = java.util.Collections.nCopies(MagLogic.CAPACITY, k.key);
            lay(p, stack, ItemStack.EMPTY);
            GunBaseNTItem.setState(stack, 0, GunBaseNTItem.GunState.IDLE);
            GrenadeMagazine.select(p, full);
            if (mag.canReload(stack, p.getInventory())) wrong.add("GL-54 / " + k.key + ": без сумки заряжается");
            lay(p, stack, bag);
            List<ItemStack> before = copy(p);
            swap(p, stack, mag, k);
            if (of(stack, k)) n++;
            else wrong.add("GL-54 / " + k.key + ": в магазине " + GrenadeMagazine.gun(stack).mag());
            if (!same(before, copy(p))) wrong.add("GL-54 / " + k.key + ": инвентарь изменился");
        }
        return n;
    }

    // the kind chosen and loaded as NTM's reload does it: its last step tells the magazine that the swap is over
    private static void swap(ServerPlayer p, ItemStack stack, GrenadeMagazine mag, GrenadeKind k) {
        GunBaseNTItem.setState(stack, 0, GunBaseNTItem.GunState.IDLE);
        GrenadeMagazine.select(p, java.util.Collections.nCopies(MagLogic.CAPACITY, k.key));
        if (!mag.canReload(stack, p.getInventory())) return;
        mag.reloadAction(stack, p.getInventory());
        mag.setAmountAfterReload(stack, mag.getAmount(stack, p.getInventory()));
    }

    private static boolean of(ItemStack stack, GrenadeKind k) {
        List<String> in = GrenadeMagazine.gun(stack).mag();
        return in.size() >= MagLogic.CAPACITY - 1 && in.stream().allMatch(k.key::equals);
    }

    // the items lying around, each with its place
    private static List<String> floor(ServerPlayer p) {
        return ((ServerLevel) p.level()).getEntitiesOfClass(ItemEntity.class, new AABB(O).inflate(30)).stream()
                .map(e -> e.getId() + ":" + e.getItem() + " " + e.blockPosition().toShortString()).sorted().toList();
    }

    private static List<Magazine<?>> magazines(GunBaseNTItem gun, ItemStack stack) {
        List<Magazine<?>> out = new ArrayList<>();
        for (int i = 0; i < gun.getConfigCount(); i++) {
            Receiver[] receivers = NtmApi.receivers(gun.getConfig(stack, i), stack);
            if (receivers != null) for (Receiver r : receivers) if (r.getMagazine(stack) != null) out.add(r.getMagazine(stack));
        }
        return out;
    }

    private static void empty(GunBaseNTItem gun, ItemStack stack) {
        for (Magazine<?> m : magazines(gun, stack)) if (m instanceof MagazineSingleTypeBase) m.setAmount(stack, 0);
        rest(gun, stack);
    }

    // both guns of a pair at rest: a choice waits for that
    private static void rest(GunBaseNTItem gun, ItemStack stack) {
        for (int i = 0; i < gun.getConfigCount(); i++) GunBaseNTItem.setState(stack, i, GunBaseNTItem.GunState.IDLE);
    }

    // the gun in the hand, the bag (or nothing) and a stone in the inventory
    private static void lay(ServerPlayer p, ItemStack gun, ItemStack bag) {
        p.getInventory().clearContent();
        p.getInventory().setItem(0, gun);
        p.getInventory().setItem(BAG_SLOT, bag.copy());
        p.getInventory().setItem(BAG_SLOT + 1, new ItemStack(Items.COBBLESTONE, 7));
    }

    // everything but the gun and NTM's copy of a pair in the other hand
    private static List<ItemStack> copy(ServerPlayer p) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 1; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            out.add(com.hbm.items.weapon.sedna.AkimboGhost.isGhost(s) ? ItemStack.EMPTY : s.copy());
        }
        return out;
    }

    private static boolean same(List<ItemStack> a, List<ItemStack> b) {
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return a.size() == b.size();
    }

    // ---- as a player has it

    // the bag in the hand and in the inventory, next to NTM's infinite one
    private static void look() {
        TODO.add(() -> {
            onServer(p -> {
                lay(p, new ItemStack(item("ntmgunfeel:universal_ammo_bag")), new ItemStack(item("ntmgunfeel:universal_ammo_bag")));
                p.getInventory().setItem(BAG_SLOT + 1, new ItemStack(item("hbm:ammo_bag_infinite")));
                return null;
            });
            return true;
        });
        pause(2000);
        shot("bag-hand");
        TODO.add(() -> {
            screen(new InventoryScreen(Minecraft.getInstance().player));
            return true;
        });
        pause(700);
        shot("bag-inventory");
        TODO.add(() -> {
            screen(null);
            return true;
        });
    }

    private static void play(Play play) {
        TODO.add(() -> {
            onServer(p -> {
                give(p, play);
                return null;
            });
            return true;
        });
        pause(3000);
        TODO.add(() -> {
            Minecraft mc = Minecraft.getInstance();
            ItemStack stack = mc.player.getMainHandItem();
            boolean open = RadialMenu.open(stack);
            int n = RadialMenu.choices().size();
            boolean gl = AmmoLock.primary(stack) instanceof GrenadeMagazine;
            long all = gl ? GrenadeKind.values().length : AmmoLock.accepted(AmmoLock.primary(stack)).stream().filter(c -> c.ammoItem != null).count();
            check(open && n == all, play.name + ": в колесе " + n + " из " + all);
            RadialMenu.move(0, -80);
            return true;
        });
        pause(500);
        shot("wheel-" + play.name);
        TODO.add(() -> {
            RadialMenu.close();
            onServer(p -> {
                ItemStack stack = p.getMainHandItem();
                if (AmmoLock.primary(stack) instanceof GrenadeMagazine)
                    GrenadeMagazine.select(p, java.util.Collections.nCopies(MagLogic.CAPACITY, GRENADE.key));
                else AmmoLock.select(p, asked.id);
                return null;
            });
            return true;
        });
        loaded(play.name + ": выбранный заряжен");
        pause(500);
        shot("hud-" + play.name);
        TODO.add(() -> {
            keys(play, true);
            return true;
        });
        pause(600);
        TODO.add(() -> {
            keys(play, false);
            return true;
        });
        pause(2500);
        TODO.add(() -> {
            onServer(p -> {
                ItemStack stack = p.getMainHandItem();
                boolean belt = AmmoLock.primary(stack) instanceof MagazineBelt;
                int[] left = amounts(p, stack);
                float wear = GunBaseNTItem.getWear(stack, 0);
                check(wear > 0, play.name + ": стрелял, износ " + wear + ", в магазинах " + java.util.Arrays.toString(left));
                for (int i = 0; i < left.length; i++)
                    check(belt ? left[i] == 9999 : left[i] < capacity(stack, i), play.name + ": после выстрелов в магазине " + (i + 1) + ": " + left[i]);
                NtmApi.key((GunBaseNTItem) stack.getItem(), p, stack, KeybindType.RELOAD, true);
                NtmApi.key((GunBaseNTItem) stack.getItem(), p, stack, KeybindType.RELOAD, false);
                return null;
            });
            return true;
        });
        loaded(play.name + ": дозаряжен по R");
        TODO.add(() -> {
            onServer(p -> {
                List<ItemStack> now = copy(p);
                boolean same = same(kept, now);
                check(same, play.name + ": инвентарь не изменился" + (same ? "" : ": было " + kept + ", стало " + now));
                List<String> lies = floor(p);
                check(lies.equals(lay), play.name + ": на полу до " + lay + ", после " + lies);
                return null;
            });
            return true;
        });
    }

    private static void give(ServerPlayer p, Play play) {
        ItemStack stack = ItemStack.EMPTY;
        asked = null;
        if (!play.gun.isEmpty()) {
            stack = new ItemStack(item(play.gun));
            List<BulletConfig> accepted = AmmoLock.accepted(AmmoLock.primary(stack)).stream().filter(c -> c.ammoItem != null).toList();
            if (!accepted.isEmpty()) asked = accepted.get(accepted.size() - 1);
        } else for (Item it : BuiltInRegistries.ITEM) {
            // the first gun with a magazine of more than one that takes such a round
            if (!(it instanceof GunBaseNTItem g) || g.getConfigCount() != 1) continue;
            ItemStack s = new ItemStack(it);
            if (!(AmmoLock.primary(s) instanceof MagazineSingleTypeBase m) || m.getCapacity(s) < 4) continue;
            asked = AmmoLock.accepted(m).stream().filter(c -> c.ammoItem != null && name(c).contains(play.round)).findFirst().orElse(null);
            if (asked != null) {
                stack = s;
                break;
            }
        }
        check(!stack.isEmpty(), play.name + ": " + BuiltInRegistries.ITEM.getKey(stack.getItem()) + ", патрон " + (asked == null ? "магазин" : name(asked)));
        empty((GunBaseNTItem) stack.getItem(), stack);
        lay(p, stack, new ItemStack(item("ntmgunfeel:universal_ammo_bag")));
        kept = copy(p);
        lay = floor(p);
    }

    // every magazine full of the round asked for and the gun at rest again
    private static void loaded(String what) {
        long[] end = {0};
        TODO.add(() -> {
            if (end[0] == 0) end[0] = System.nanoTime() + 25_000_000_000L;
            boolean late = System.nanoTime() > end[0];
            String[] state = {""};
            boolean ok = onServer(p -> {
                ItemStack stack = p.getMainHandItem();
                GunBaseNTItem gun = (GunBaseNTItem) stack.getItem();
                boolean full = true;
                int i = 0;
                for (Magazine<?> m : magazines(gun, stack)) {
                    int n = m.getAmount(stack, p.getInventory());
                    Object type = m.getType(stack, p.getInventory());
                    state[0] += " " + n + "/" + capacity(stack, i++) + (type instanceof BulletConfig c && c.ammoItem != null ? " " + name(c) : "");
                    full &= m instanceof MagazineBelt ? n == 9999 : n >= m.getCapacity(stack);
                    if (m instanceof GrenadeMagazine) {
                        full &= of(stack, GRENADE);
                        state[0] += " " + GrenadeMagazine.gun(stack).mag();
                    } else full &= type == asked;
                }
                for (int c = 0; c < gun.getConfigCount(); c++) full &= GunBaseNTItem.getState(stack, c) == GunBaseNTItem.GunState.IDLE;
                return full;
            });
            if (!ok && !late) {
                until = System.nanoTime() + 100_000_000L;
                return false;
            }
            check(ok, what + ":" + state[0]);
            return true;
        });
    }

    private static int[] amounts(ServerPlayer p, ItemStack stack) {
        return magazines((GunBaseNTItem) stack.getItem(), stack).stream().mapToInt(m -> m.getAmount(stack, p.getInventory())).toArray();
    }

    private static int capacity(ItemStack stack, int i) {
        return magazines((GunBaseNTItem) stack.getItem(), stack).get(i).getCapacity(stack);
    }

    private static void keys(Play play, boolean down) {
        onServer(p -> {
            ItemStack stack = p.getMainHandItem();
            GunBaseNTItem gun = (GunBaseNTItem) stack.getItem();
            NtmApi.key(gun, p, stack, KeybindType.GUN_PRIMARY, down);
            if (gun.getConfigCount() > 1) NtmApi.key(gun, p, stack, KeybindType.GUN_SECONDARY, down);
            return null;
        });
    }

    // ---- helpers

    private static Item item(String id) {
        return McApi.value(BuiltInRegistries.ITEM, Identifier.parse(id));
    }

    private static String name(BulletConfig c) {
        if (c == null) return "ничем";
        return c.id + ":" + (c.ammoItem == null ? "без предмета" : BuiltInRegistries.ITEM.getKey(c.ammoStack().getItem()));
    }

    private static void screen(Screen s) {
        //? if >=26 {
        Minecraft.getInstance().gui.setScreen(s);
        //?} else {
        /*Minecraft.getInstance().setScreen(s);
        *///?}
    }

    private static void pause(long ms) {
        TODO.add(() -> {
            until = System.nanoTime() + ms * 1_000_000L;
            return true;
        });
    }

    private static void shot(String name) {
        TODO.add(() -> {
            Minecraft mc = Minecraft.getInstance();
            Path file = Path.of(DIR, name + ".png");
            pending++;
            wanted++;
            //? if >=26 {
            net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> write(image, file));
            //?} else {
            /*write(net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget()), file);
            *///?}
            return true;
        });
    }

    private static void write(NativeImage image, Path file) {
        try (image) {
            image.writeToFile(file);
            saved++;
        } catch (Exception e) {
            check(false, "кадр " + file + ": " + e);
        }
        pending--;
    }

    private static <T> T onServer(Function<ServerPlayer, T> f) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        List<T> out = new ArrayList<>();
        server.submit(() -> {
            out.add(f.apply(server.getPlayerList().getPlayers().get(0)));
        }).join();
        return out.get(0);
    }

    private static void check(boolean ok, String text) {
        ClientSmoke.check(ok, "сумка: " + text);
    }
}
