package acup.gunfeel;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;

import com.hbm.handler.KeybindType;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.Lego;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.items.weapon.sedna.mods.XWeaponModManager;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

// A part of runCheckHurts: whichever round is loaded, the shot, the hurt and the tooltip go by one line of the balance's
// table, the round's own. Every gun, each of its barrels (a pair's second, a second magazine) and each round it takes, the
// ones a conversion kit lets it take too, is fired at a player, by NTM's own code; the other barrels hold another round,
// so a name asked of the wrong magazine shows. What is not so is in gun-rounds.txt with its reason, or it fails; so does a
// line there that is true no more.
final class NameCheck {
    private static final String LISTED = "/gun-rounds.txt", TABLE = "/ntmgunfeel-one-balance.tsv";
    /** a shot may go by */
    private static final int TRIES = 4;

    private NameCheck() {
    }

    /** {@code kit}: the conversion it takes the round with, or null; {@code second}: by the second key */
    private record Case(Item gun, String name, @Nullable ItemStack kit, int config, int receiver, BulletConfig round, boolean second) {
        String id() {
            return name + "." + BalanceFinal.ammoName(round);
        }

        String line() {
            return called(HurtWhat.shot(id(), false, false));
        }

        /** the lines its shot and its hurt may go by: its own, and what the second key does by the balance's rules */
        Set<String> right() {
            if (!second) return Set.of(line());
            return switch (name) {
                // the charge is no round of the magazine: a line of its own
                case "tau" -> Set.of(line(), "tau." + BalanceFinalBase.CHARGED);
                // a blow with the gun
                case "hangman" -> Set.of("BLADE:hangman_smack");
                case "mandrake" -> Set.of("BLADE:mandrake_butt");
                case "selfcharger" -> Set.of("BLADE:plasma_bayonet");
                // two shells at once: the second finds the target shocked and is REPEAT of a slug of the same gun
                case "spas12" -> round == acup.gunfeel.shock.ShockAmmo.config() ? Set.of(line(), "spas12.g12_slug") : Set.of(line());
                default -> Set.of(line());
            };
        }

        boolean fires() {
            return !(second && Set.of("hangman", "mandrake", "selfcharger").contains(name));
        }

        /** goes off or bursts on for long after the shot */
        boolean slow() {
            return line().contains("nuke") || line().contains("folly");
        }

        String told() {
            return line() + (config + receiver > 0 ? ", barrel " + config + "." + receiver : "") + (second ? ", second key" : "")
                    + (kit == null ? "" : ", with " + BuiltInRegistries.ITEM.getKey(kit.getItem()).getPath());
        }
    }

    private static final List<String> OUT = new ArrayList<>();
    private static final List<Entity> SHOT = new ArrayList<>();
    private static final List<String> HURT = new ArrayList<>();
    private static final Set<String> FIRED = new TreeSet<>();
    /** what share of a slug each shock shell on one already shocked was */
    private static final List<Float> REPEATS = new ArrayList<>();
    private static String held = "-";
    private static final Set<String> USED = new HashSet<>();
    /** rounds of one gun with one name: the table cannot tell them apart */
    private static final Set<String> TWINS = new TreeSet<>();
    private static @Nullable String tip;
    private static boolean listening, done;
    private static int fails;

    static int write(String table) throws IOException {
        Files.write(Path.of(table).resolveSibling("names.tsv"), OUT, StandardCharsets.UTF_8);
        OUT.stream().filter(s -> !s.startsWith("PASS")).forEach(System.out::println);
        return fails;
    }

    private static void check(String what, boolean ok, String got) {
        if (!ok) fails++;
        OUT.add((ok ? "PASS\t" : "FAIL\t") + what + "\t" + got);
    }

    private static String called(HurtWhat what) {
        return what.of() == HurtWhat.Of.SHOT ? what.name() + "." + what.ammo() : what.of() + ":" + what.name();
    }

    static void plan(List<Runnable> steps) throws IOException {
        Set<String> lines = new HashSet<>();
        for (String[] c : rows(TABLE)) if (c[0].equals("shot")) lines.add(c[1] + "." + c[2]);
        Map<String, String> listed = new LinkedHashMap<>();
        for (String[] c : rows(LISTED)) listed.put(c[0] + " " + c[1], c[2]);
        if (lines.isEmpty()) throw new IllegalStateException("no lines in " + TABLE);

        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (listening && e.getEntity() instanceof Projectile) SHOT.add(e.getEntity());
        });
        steps.add(() -> {
            HurtTableCheck.keys(Map.of("balance", "arms", "balance.door", "true"));
            SuitCheck.wear(HurtTableCheck.target, HurtTableCheck.kit("bare"), true);
            HurtDoorBase.onLoss(loss -> {
                if (listening && loss.target() == EntityBody.of(HurtTableCheck.target)) HURT.add(loss.what() == null ? "UNKNOWN:no mark" : called(loss.what()));
            });
        });
        List<Case> cases = cases();
        // the ones that go on bursting long after come last
        cases.sort(java.util.Comparator.comparing(Case::slow));
        for (Case c : cases) one(steps, c, lines, listed);
        for (String twin : TWINS) steps.add(() -> outcome(twin, List.of("two rounds of one name"), listed, twin));
        steps.add(() -> {
            listening = false;
            Set<String> reached = new HashSet<>(cases.stream().flatMap(c -> c.right().stream()).toList());
            for (String line : new TreeSet<>(lines))
                if (!reached.contains(line)) outcome(line, List.of("no gun takes it"), listed, "no gun takes it");
            for (String l : listed.keySet()) if (!USED.contains(l)) check("listed " + l, false, "true no more: take it out of the list");
            check("all", cases.size() > 300, cases.size() + " shots, " + reached.size() + " lines");
        });
    }

    private static List<String[]> rows(String resource) throws IOException {
        List<String[]> out = new ArrayList<>();
        try (InputStream in = NameCheck.class.getResourceAsStream(resource); BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String s; (s = r.readLine()) != null; ) if (!s.isBlank() && !s.startsWith("#")) out.add(s.split("\t"));
        }
        return out;
    }

    // ---------------------------------------------------------------- what can be loaded

    private static List<Case> cases() {
        List<Case> out = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof GunBaseNTItem gun)) continue;
            String name = BalanceFinal.Reads.gunName0(item);
            if (name == null) {
                outcomeless(item);
                continue;
            }
            Set<String> seen = new HashSet<>();
            take(out, gun, name, null, seen);
            //? if >=26 {
            for (Item mod : XWeaponModManager.modItems()) {
                ItemStack kit = new ItemStack(mod);
                if (XWeaponModManager.declarationFor(item, mod) != null) take(out, gun, name, kit, seen);
            }
            //?} else {
            /*for (Item mod : XWeaponModManager.stackToMod.keySet()) {
                ItemStack kit = new ItemStack(mod);
                if (XWeaponModManager.modFromStack(new ItemStack(item), kit, 0) != null) take(out, gun, name, kit, seen);
            }
            *///?}
            if (seen.isEmpty()) outcomeless(item);
        }
        return out;
    }

    // a gun that takes no round of NTM's kind: told of, so that one new among them is seen
    private static void outcomeless(Item item) {
        OUT.add("INFO\t" + BuiltInRegistries.ITEM.getKey(item).getPath() + "\ttakes no rounds");
    }

    private static void take(List<Case> out, GunBaseNTItem gun, String name, @Nullable ItemStack kit, Set<String> seen) {
        ItemStack stack = made(gun, kit);
        Map<String, BulletConfig> named = new LinkedHashMap<>();
        for (int c = 0; c < gun.getConfigCount(); c++) {
            GunConfig config = gun.getConfig(stack, c);
            Receiver[] all = NtmApi.receivers(config, stack);
            for (int r = 0; r < all.length; r++) for (BulletConfig round : rounds(all[r], stack)) {
                BulletConfig other = named.put(BalanceFinal.ammoName(round), round);
                if (other != null && other != round) TWINS.add(name + "." + BalanceFinal.ammoName(round));
                if (!seen.add(c + "." + r + "." + round.id)) continue;
                out.add(new Case(gun, name, kit, c, r, round, false));
                var second = config.getPressSecondary(stack);
                if (r != 0 || second == null || second == Lego.LAMBDA_TOGGLE_AIM) continue;
                // no shot: another mode of fire, the lock-on, the grenade's range, the coin
                if (second == Lego.LAMBDA_STANDARD_CLICK_SECONDARY || Set.of("stinger", "gl54", "n_i_4_n_i").contains(name)) {
                    if (seen.add("second " + c)) OUT.add("INFO\t" + name + "\tits second key fires nothing");
                    continue;
                }
                out.add(new Case(gun, name, kit, c, r, round, true));
            }
        }
    }

    private static Collection<BulletConfig> rounds(Receiver receiver, ItemStack stack) {
        Magazine<?> mag = receiver.getMagazine(stack);
        if (mag == null) return List.of();
        List<BulletConfig> many = AmmoLock.accepted(mag);
        if (!many.isEmpty()) return new ArrayList<>(many);
        return mag.getType(stack, null) instanceof BulletConfig only ? List.of(only) : List.of();
    }

    private static ItemStack made(Item gun, @Nullable ItemStack kit) {
        ItemStack stack = new ItemStack(gun);
        if (kit != null) for (int c = 0; c < ((GunBaseNTItem) gun).getConfigCount(); c++) XWeaponModManager.install(HurtTableCheck.level, stack, c, kit.copy());
        return stack;
    }

    // ---------------------------------------------------------------- a shot

    private static void one(List<Runnable> steps, Case c, Set<String> lines, Map<String, String> listed) {
        steps.add(() -> {
            done = false;
            tip = null;
            HURT.clear();
            FIRED.clear();
            REPEATS.clear();
            held = "-";
        });
        String[] trouble = {null};
        for (int i = 0; i < TRIES; i++) {
            steps.add(() -> {
                if (done) return;
                clean();
                SuitCheck.fresh(HurtTableCheck.kit("bare"));
                listening = true;
                try {
                    trouble[0] = shoot(c);
                } catch (RuntimeException | LinkageError e) {
                    trouble[0] = "it cannot be shot: " + e;
                }
            });
            // a held key spins up or charges first
            for (int t = 0; t < (c.second ? 30 : 0); t++) {
                boolean last = t == 29;
                steps.add(() -> {
                    if (done) return;
                    ItemStack stack = HurtTableCheck.gunner.getMainHandItem();
                    ((GunBaseNTItem) stack.getItem()).inventoryTick(stack, HurtTableCheck.level, HurtTableCheck.gunner, EquipmentSlot.MAINHAND);
                    if (!last) return;
                    held = GunBaseNTItem.getAnimTimer(stack, c.config) + " ticks, " + GunBaseNTItem.getLastAnim(stack, c.config);
                    key(stack, c.round, false);
                });
            }
            for (int t = 0; t < (c.slow() ? 80 : 12); t++) steps.add(() -> {
                if (!done) names();
            });
            steps.add(() -> {
                if (done) return;
                names();
                done = trouble[0] != null || HURT.stream().anyMatch(s -> s.indexOf(':') < 0);
            });
        }
        steps.add(() -> {
            listening = false;
            String want = c.line();
            List<String> bad = new ArrayList<>();
            if (trouble[0] != null) bad.add(trouble[0]);
            Set<String> right = c.right();
            if (!lines.contains(want)) bad.add("no line in the table");
            if (FIRED.isEmpty() == c.fires()) bad.add(c.fires() ? "nothing fired" : "it fired");
            if (REPEATS.stream().anyMatch(k -> Math.abs(k - acup.gunfeel.shock.ShockServer.REPEAT) > 1e-6)) bad.add("a repeat of " + REPEATS + " of a slug");
            for (String s : FIRED) if (!right.contains(s)) bad.add("fired as " + s);
            if (HURT.isEmpty()) {
                bad.add("hurt nobody");
                OUT.add("INFO\t" + c.told() + "\t" + String.join("; ", SHOT.stream().map(e -> e.getType().getDescriptionId() + " of " + BalanceFinal.pairOf(e) + " after " + e.tickCount + " ticks "
                        + (e.isRemoved() ? "gone at " : "flies at ") + e.position().subtract(HurtTableCheck.target.position())).toList())
                        + "; the target has " + HurtTableCheck.target.getHealth() + "; the key held " + held);
            }
            for (String s : new TreeSet<>(HURT)) if (!right.contains(s) && !s.startsWith("BURN:")) bad.add("hurt as " + s);
            if (!want.equals(tip)) bad.add("told as " + tip);
            outcome(c.told(), bad, listed, want);
        });
    }

    // what is wrong and not listed fails; what is listed is wrong in just that way
    private static void outcome(String what, List<String> bad, Map<String, String> listed, String got) {
        List<String> left = new ArrayList<>(), known = new ArrayList<>();
        String line = what.split(",")[0];
        for (String b : bad) {
            String key = line + " " + b;
            if (listed.containsKey(key)) {
                USED.add(key);
                known.add(b + " (" + listed.get(key) + ")");
            } else left.add(b);
        }
        check(what, left.isEmpty(), left.isEmpty() ? known.isEmpty() ? got : "listed: " + String.join("; ", known) : String.join("; ", left));
    }

    private static void clean() {
        List<Entity> all = new ArrayList<>();
        HurtTableCheck.level.getAllEntities().forEach(all::add);
        for (Entity e : all) if (!(e instanceof net.minecraft.world.entity.LivingEntity)) e.discard();
        SHOT.clear();
    }

    private static void names() {
        for (Entity e : SHOT) {
            String pair = BalanceFinal.pairOf(e);
            if (pair == null) continue;
            FIRED.add(called(HurtWhat.shot(pair, false, false)));
            if (e instanceof com.hbm.entity.projectile.BulletBaseMK4Entity b && b.config == acup.gunfeel.shock.ShockAmmo.config() && pair.endsWith(".g12_slug"))
                REPEATS.add(share(e));
        }
    }

    private static float share(Entity bullet) {
        try {
            var f = BalanceFinalBase.class.getDeclaredField("SHARE");
            f.setAccessible(true);
            return ((Map<?, ?>) f.get(null)).get(bullet) instanceof Float k ? k : 1F;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** what stands in the way of the shot, or null */
    private static @Nullable String shoot(Case c) {
        ItemStack stack = made(c.gun, c.kit);
        GunBaseNTItem gun = (GunBaseNTItem) c.gun;
        for (int i = 0; i < gun.getConfigCount(); i++) {
            for (Receiver r : NtmApi.receivers(gun.getConfig(stack, i), stack))
                for (BulletConfig other : rounds(r, stack)) if (other != c.round) {
                    load(r, stack, other);
                    break;
                }
            GunBaseNTItem.setState(stack, i, GunBaseNTItem.GunState.IDLE);
            GunBaseNTItem.setTimer(stack, i, 0);
        }
        GunConfig config = gun.getConfig(stack, c.config);
        Receiver receiver = NtmApi.receivers(config, stack)[c.receiver];
        load(receiver, stack, c.round);
        SimpleContainer inv = inventory(c.round);
        if (receiver.getMagazine(stack).getType(stack, inv) != c.round) return "it does not load";
        GunBaseNTItem.setIsDrawn(stack, true);
        GunBaseNTItem.setIsEquipped(stack, true);
        if (BalanceAim.key(stack) != BalanceAim.Key.NONE) GunBaseNTItem.setIsAiming(stack, true);
        HurtTableCheck.gunner.setItemSlot(EquipmentSlot.MAINHAND, stack);
        // a belt is fed from what is carried, and the gun's own tick looks there
        HurtTableCheck.gunner.getInventory().setItem(20, inv.getItem(0).copy());
        if (c.second) key(stack, c.round, true);
        else receiver.getOnFire(stack).accept(stack, new GunBaseNTItem.LambdaContext(config, HurtTableCheck.gunner, inv, c.config));
        names();
        // the tooltip has a press for each barrel, in this order
        int at = c.receiver;
        for (int i = 0; i < c.config; i++) at += NtmApi.receivers(gun.getConfig(stack, i), stack).length;
        var press = BalanceTips.presses(stack, HurtTableCheck.target).get(at);
        tip = press == null ? "nothing" : press.shot() == null ? "harmless" : press.shot().gun() + "." + press.shot().ammo();
        return null;
    }

    private static void key(ItemStack stack, BulletConfig round, boolean down) {
        ((GunBaseNTItem) stack.getItem()).handleKeybind(HurtTableCheck.gunner, inventory(round), stack, KeybindType.GUN_SECONDARY, down);
    }

    private static SimpleContainer inventory(BulletConfig round) {
        SimpleContainer inv = new SimpleContainer(1);
        if (round.ammoItem != null) inv.setItem(0, new ItemStack(round.ammoItem.get(), 64));
        return inv;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void load(Receiver receiver, ItemStack stack, BulletConfig round) {
        Magazine magazine = receiver.getMagazine(stack);
        // each grenade is of its own kind: there is none to set
        if (magazine instanceof acup.gunfeel.gl54.GrenadeMagazine && round instanceof acup.gunfeel.gl54.GrenadeType grenade) {
            stack.set(acup.gunfeel.gl54.Gl54Items.GUN_MAG.get(), new acup.gunfeel.gl54.GunMag(List.of(grenade.kind, grenade.kind), grenade.kind, List.of(), true, false));
            return;
        }
        magazine.setType(stack, round);
        magazine.setAmount(stack, Math.max(1, magazine.getCapacity(stack)));
    }
}
