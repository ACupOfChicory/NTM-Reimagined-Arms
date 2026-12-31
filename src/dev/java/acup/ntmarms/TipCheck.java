package acup.ntmarms;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

// What a gun's tooltip promises (BalanceTips) against what the same gun then takes, after HurtTableCheck's table on the same
// server: NTM's own shots at a bare player and at one in four sets, a new gun and a worn out one, and whole blows with blades. PASS or FAIL a line, in
// tips.tsv beside the table.
final class TipCheck {
    private TipCheck() {
    }

    private static final List<String> OUT = new ArrayList<>();
    private static int fails;
    private static HurtTips.Press told;

    /** how many failed; the lines go beside {@code table} */
    static int write(String table) throws java.io.IOException {
        Files.write(Path.of(table).resolveSibling("tips.tsv"), OUT, StandardCharsets.UTF_8);
        OUT.forEach(System.out::println);
        return fails;
    }

    private static void check(String what, boolean ok, String got) {
        if (!ok) fails++;
        OUT.add((ok ? "PASS\t" : "FAIL\t") + what + "\t" + got);
    }

    /** a hit of the shot under way was on an arm, and how far to the side of the target's middle the last one came */
    static boolean arm;
    private static double side;
    /** how many whole hits those of the shot are, each by the part it met */
    private static double parts;
    /** what hurt last burst on a block: a part of a blast, not the round itself */
    private static boolean beside;

    static void struck() {
        arm = false;
        side = Double.NaN;
        parts = 0;
        beside = false;
    }

    /** the number told for the body as an arm takes it */
    static double limb(double told) {
        return arm ? told * HurtNumbers.get().part(HurtNumbers.Part.ARMS) : told;
    }

    static void plan(List<Runnable> steps) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, true, (net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) -> {
            if (e.getEntity() != HurtTableCheck.target) return;
            HurtNumbers.Part part = HeadDamage.part(HurtTableCheck.target);
            arm |= part == HurtNumbers.Part.ARMS;
            parts += part == null ? 1 : HurtNumbers.get().part(part);
            if (ExplosiveDamageBase.impactNow() instanceof net.minecraft.world.phys.HitResult at) {
                side = at.getLocation().x - HurtTableCheck.target.getX();
                beside = at instanceof net.minecraft.world.phys.BlockHitResult;
            }
        });
        steps.add(() -> HurtTableCheck.keys(Map.of("balance", "arms", "balance.door", "true")));
        for (String kit : List.of("bare", "iron", "t51", "rpa", "dns")) {
            for (String gun : List.of("greasegun.p9_fmj", "g3.r556_ap", "spas12.g12", "laser_pistol.capacitor", "congolake.g40_he"))
                shot(steps, HurtTableCheck.kit(kit), gun, "", stack -> {
                });
            shot(steps, HurtTableCheck.kit(kit), "greasegun.p9_fmj", ", worn out", stack ->
                    GunBaseNTItem.setWear(stack, 0, ((GunBaseNTItem) stack.getItem()).getConfig(stack, 0).getDurability(stack)));
        }
        for (String kit : List.of("bare", "t51", "dns")) for (var round : List.<java.util.function.Supplier<com.hbm.items.weapon.sedna.BulletConfig>>of(() -> XFactory12ga.g12_shredder,
                () -> XFactory12ga.g12_shredder_slug, () -> XFactory12ga.g12_shredder_magnum, () -> XFactory12ga.g12_shredder_explosive, () -> XFactory12ga.g12_shredder_anthrax)) {
            burst(steps, HurtTableCheck.kit(kit), round, false);
            burst(steps, HurtTableCheck.kit(kit), round, true);
        }
        for (String kit : List.of("bare", "t51")) {
            two(steps, HurtTableCheck.kit(kit), "carbine", com.hbm.items.ModItems.GUN_CARBINE::get);
            two(steps, HurtTableCheck.kit(kit), "minigun", com.hbm.items.ModItems.GUN_MINIGUN::get);
        }
        steps.add(() -> {
            HurtTableCheck.shoot(new HurtTableCheck.Gun("lil mac", com.hbm.items.ModItems.GUN_HEAVY_REVOLVER_LILMAC::get, () -> com.hbm.items.weapon.sedna.factory.XFactory44.m44_equestrian_pip), stack -> {
            });
            var press = BalanceTips.presses(HurtTableCheck.gunner.getMainHandItem(), HurtTableCheck.target).getFirst();
            check("a round that only calls something down", press == HurtTips.Press.NONE, "told " + press);
        });
        for (String kit : List.of("bare", "t51", "dns")) for (ItemStack blade : blades()) blow(steps, HurtTableCheck.kit(kit), blade);
        steps.add(() -> HurtTableCheck.keys(Map.of("balance", "ntm")));
        steps.add(() -> check("at ntm no tooltip is changed", !BalanceTips.instead(), "changed " + BalanceTips.instead()));
    }

    /** NTM spreads a worn out gun's rounds: one that took nothing went by, and the next is shot, this many in all */
    private static final int TRIES = 4;
    private static int missed;
    private static boolean hit;
    // the DNS suit holds less in the air: the number told is of the moment it was asked in, so a hurt taken after the target
    // has risen or landed is no answer to it, and the shot is made again
    private static boolean air, moved;

    // (a beam strikes while it is shot: struck() goes before the shot)
    private static void asked() {
        air = SuitShock.flying(HurtTableCheck.target);
        moved = false;
    }

    private static void flight(List<Runnable> steps, int ticks) {
        for (int i = 0; i < ticks; i++) steps.add(() -> moved |= HurtTableCheck.target.getHealth() == 100F && SuitShock.flying(HurtTableCheck.target) != air);
    }

    private static void shot(List<Runnable> steps, HurtTableCheck.Kit kit, String name, String state, Consumer<ItemStack> made) {
        HurtTableCheck.Gun gun = HurtTableCheck.GUNS.stream().filter(g -> g.name().equals(name)).findFirst().orElseThrow();
        steps.add(() -> {
            missed = 0;
            hit = false;
            SuitCheck.wear(HurtTableCheck.target, kit, true);
            SuitCheck.fresh(kit);
        });
        rest(steps, 3);
        int tries = state.isEmpty() && !kit.name().equals("dns") ? 1 : TRIES;
        for (int i = 1; i <= tries; i++) {
            boolean last = i == tries;
            steps.add(() -> {
                if (hit) return;
                SuitCheck.fresh(kit);
                struck();
                HurtTableCheck.shoot(gun, made);
                var presses = BalanceTips.presses(HurtTableCheck.gunner.getMainHandItem(), HurtTableCheck.target);
                told = presses.isEmpty() ? null : presses.getFirst();
                asked();
            });
            flight(steps, 6);
            steps.add(() -> {
                if (hit) return;
                float lost = 100F - HurtTableCheck.target.getHealth();
                hit = lost > 0 && !moved;
                if (!hit && !last) {
                    missed++;
                    return;
                }
                // a worn out gun's round may stray into the head
                boolean head = !state.isEmpty() && told != null && Math.abs(1.5 * told.me() - lost) <= 0.02 * told.me() + 0.001;
                //? if <26 {
                /*// NTM: DE looks at a target by 70 lines, and the ground hides the feet from a shell that hits the body: 3 of them
                if (name.startsWith("congolake") && told != null && lost < told.me() && lost >= 0.95 * told.me()) lost = (float) told.me();
                *///?}
                check(name + state + " on " + kit.name() + (head ? ", in the head" : ""), told != null && told.me() > 0 && !moved && (head || Math.abs(told.me() - lost) <= 0.02 * told.me() + 0.001
                                // of a load of shot some may be in the arm and some in the body
                                || arm && lost >= 0.98 * limb(told.me()) - 0.001 && lost <= 1.02 * told.me()),
                        told == null ? "nothing told" : String.format(Locale.ROOT, "told %.4f (bare %.3f), took %.4f, went by before it: %d%s", told.me(), told.bare(), lost, missed, where()));
            });
            rest(steps, 20);
        }
    }

    private static String where() {
        return String.format(Locale.ROOT, "; %s%s, %.2f to the side of one turned to %.0f", beside ? "burst on a block, " : "", arm ? "an arm" : "the body", side, HurtTableCheck.target.yBodyRot);
    }

    /** of the drops that fly at random: so many shots till one has struck */
    private static final int BURSTS = 12;

    // The Shredder's shot in the body, which its drops alone hurt, some of them or none: what was lost is so many drops of
    // the number told. In the floor at the feet the flash hurts by itself, and a drop may come on top
    private static void burst(List<Runnable> steps, HurtTableCheck.Kit kit, java.util.function.Supplier<com.hbm.items.weapon.sedna.BulletConfig> round, boolean floor) {
        steps.add(() -> {
            missed = 0;
            hit = false;
            SuitCheck.wear(HurtTableCheck.target, kit, true);
        });
        rest(steps, 3);
        for (int i = 1; i <= BURSTS; i++) {
            boolean last = i == BURSTS;
            steps.add(() -> {
                if (hit) return;
                SuitCheck.fresh(kit);
                var by = HurtTableCheck.gunner;
                // half a block before the target's feet
                if (floor) by.setXRot((float) Math.toDegrees(Math.atan2(by.getEyeHeight(), by.distanceTo(HurtTableCheck.target) - 0.5)));
                struck();
                HurtTableCheck.shoot(new HurtTableCheck.Gun("shredder", com.hbm.items.ModItems.GUN_AUTOSHOTGUN_SHREDDER::get, round), stack -> {
                });
                told = BalanceTips.presses(by.getMainHandItem(), HurtTableCheck.target).getFirst();
                asked();
            });
            flight(steps, 15);
            steps.add(() -> {
                if (hit) return;
                float lost = 100F - HurtTableCheck.target.getHealth();
                // a drop that burst beside the target tells nothing of the number: another is shot, while there are any left
                hit = lost > 0 && !moved && (floor || !beside);
                if (!hit && !last && (moved || !floor)) {
                    missed++;
                    return;
                }
                hit = true;
                var one = told.pieces();
                double left = floor ? lost - told.me() : lost, cap = kit.name().equals("dns") ? 8 : 17, drops = left / one.me();
                // a drop in the head counts for one and a half; one that bursts beside the target brings a part of itself, and
                // takes no more than a whole one
                boolean whole = Math.abs(2 * drops - Math.round(2 * drops)) <= 0.06 * Math.max(1, drops) && Math.round(2 * drops) >= (floor ? 0 : 2) && Math.round(2 * drops) != 1
                        // an arm and a leg take less than the body
                        || !floor && Math.abs(drops - parts) <= 0.03 * Math.max(1, drops)
                        || !floor && beside && drops > 0 && drops <= 1.03;
                // the head has no cap: one drop in it is told by its force, uncut
                var force = told.shot().hit();
                double head = force == null ? 0 : told.mob() * NtmApi.drops(round.get()).damageMult / force.ntm() * force.hp() * 1.5;
                check("shredder " + BalanceFinal.ammoName(round.get()) + (floor ? " at the feet" : " in the body") + " on " + kit.name(), lost > 0 && (whole || arm && drops >= 0.83 || (cap < 17 ? Math.abs(lost - cap) <= 0.02 * cap : lost >= 16.66 && lost <= 20.05 || lost >= 40) || kit.name().equals("bare") && !floor && Math.abs(lost - head) <= 0.02 * head),
                        String.format(Locale.ROOT, "told %d drops of %.4f (bare %.3f), the flash %.4f (bare %.3f); took %.4f: %.3f drops%s, went by before it: %d%s", one.count(), one.me(), one.bare(), told.me(), told.bare(),
                                lost, drops, floor ? " above the flash" : "", missed, where()));
            });
            rest(steps, 20);
        }
    }

    // The Duplex, two bullets a shot: the number told is of both, and one may go by
    private static void two(List<Runnable> steps, HurtTableCheck.Kit kit, String name, java.util.function.Supplier<net.minecraft.world.item.Item> gun) {
        steps.add(() -> SuitCheck.wear(HurtTableCheck.target, kit, true));
        rest(steps, 3);
        steps.add(() -> {
            SuitCheck.fresh(kit);
            struck();
            HurtTableCheck.shoot(new HurtTableCheck.Gun(name, gun, acup.ntmarms.ammo.Duplex::r762), stack -> {
                    });
            told = BalanceTips.presses(HurtTableCheck.gunner.getMainHandItem(), HurtTableCheck.target).getFirst();
        });
        rest(steps, 6);
        steps.add(() -> {
            float lost = 100F - HurtTableCheck.target.getHealth();
            double both = lost / told.me();
            check(name + ", duplex on " + kit.name(), Math.abs(both - 1) <= 0.02 || Math.abs(both - 0.5) <= 0.01 || arm && (Math.abs(both - 0.925) <= 0.02 || Math.abs(both - 0.85) <= 0.02 || Math.abs(both - 0.425) <= 0.01),
                    String.format(Locale.ROOT, "told %.4f (bare %.3f), took %.4f: %.3f of it%s", told.me(), told.bare(), lost, both, where()));
        });
        rest(steps, 20);
    }

    // a sword of the game's, one with Sharpness, a tool with no line in the table, NTM's, a hammer, the one that bursts
    private static List<ItemStack> blades() {
        ItemStack sharp = new ItemStack(Items.DIAMOND_SWORD);
        sharp.enchant(HurtTableCheck.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 1);
        List<ItemStack> out = new ArrayList<>(List.of(new ItemStack(Items.IRON_SWORD), sharp, new ItemStack(Items.IRON_PICKAXE)));
        for (String s : List.of("desh_sword", "cmb_sword", "schrabidium_hammer", "ullapool_caber"))
            out.add(new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("hbm", s)).orElseThrow()));
        return out;
    }

    private static void blow(List<Runnable> steps, HurtTableCheck.Kit kit, ItemStack blade) {
        steps.add(() -> {
            SuitCheck.wear(HurtTableCheck.target, kit, true);
            HurtTableCheck.gunner.setItemSlot(EquipmentSlot.MAINHAND, blade.copy());
        });
        rest(steps, 20);
        steps.add(() -> {
            // nobody's connection ticks it: its hand's rest
            for (int i = 0; i < 50; i++) HurtTableCheck.gunner.doTick();
            SuitCheck.fresh(kit);
            var tip = BalanceTips.blow(HurtTableCheck.gunner.getMainHandItem(), HurtTableCheck.target);
            HurtTableCheck.gunner.attack(HurtTableCheck.target);
            float lost = 100F - HurtTableCheck.target.getHealth();
            // the caber's swing and its blast are two hurts, the half second lets the greater in: up to 8 % less
            double less = BuiltInRegistries.ITEM.getKey(blade.getItem()).toString().equals("hbm:ullapool_caber") ? 0.08 : 0.02;
            check(BuiltInRegistries.ITEM.getKey(blade.getItem()).getPath() + (blade.isEnchanted() ? ", sharp" : "") + " on " + kit.name(),
                    tip != null && tip.me() > 0 && lost <= 1.02 * tip.me() + 0.001 && lost >= (1 - less) * tip.me() - 0.001,
                    tip == null ? "nothing told" : String.format(Locale.ROOT, "told %.4f (bare %.3f), took %.4f; rest %.2f, stun %.2f, drink %.2f", tip.me(), tip.bare(), lost, tip.rest(), tip.stun(), tip.drink()));
        });
        rest(steps, 20);
    }

    private static void rest(List<Runnable> steps, int ticks) {
        for (int i = 0; i < ticks; i++) steps.add(() -> {
        });
    }
}
