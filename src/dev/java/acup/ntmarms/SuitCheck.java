package acup.ntmarms;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.hbm.entity.grenade.GrenadeUniversalEntity;
import com.hbm.items.ModItems;
import com.hbm.items.tool.SwordAbilityPowerItem;
import com.hbm.items.armor.ArmorSuitEffects;
import com.hbm.items.armor.ModArmorItem;
import com.hbm.items.weapon.grenade.GrenadeFillingItem.EnumGrenadeFilling;
import com.hbm.items.weapon.grenade.GrenadeFuzeItem.EnumGrenadeFuze;
import com.hbm.items.weapon.grenade.GrenadeShellItem.EnumGrenadeShell;
import com.hbm.items.weapon.grenade.GrenadeUniversalItem;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory9mm;
import com.hbm.items.weapon.sedna.factory.XFactoryEnergy;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

// The sets under an electric shock and in the air (SuitShock), after HurtTableCheck's table on the same server: every
// weapon that shocks by its own shot, what the shocked set still does, the DNS suit's flight and its price, the pace of
// a set's wearer, dry Lunar Cybernetics; and that none of it is there with the switch at ntm. PASS or FAIL a line, in
// suits.tsv beside the table.
final class SuitCheck {
    private SuitCheck() {
    }

    private static final List<String> OUT = new ArrayList<>();
    private static int fails;
    private static List<Runnable> steps;

    private static void check(String what, boolean ok, String got) {
        if (!ok) fails++;
        OUT.add((ok ? "PASS\t" : "FAIL\t") + what + "\t" + got);
    }

    private static void near(String what, double want, double got) {
        check(what, Math.abs(want - got) <= 0.02 * want + 0.01, String.format(Locale.ROOT, "want %.3f, got %.3f", want, got));
    }

    /** how many failed; the lines go beside {@code table} */
    static int write(String table) throws java.io.IOException {
        Files.write(Path.of(table).resolveSibling("suits.tsv"), OUT, StandardCharsets.UTF_8);
        OUT.forEach(System.out::println);
        return fails;
    }

    private static ServerPlayer target() {
        return HurtTableCheck.target;
    }

    private static void rest(int ticks) {
        for (int i = 0; i < ticks; i++) steps.add(() -> {
        });
    }

    static void wear(ServerPlayer p, HurtTableCheck.Kit kit, boolean charged) {
        for (EquipmentSlot slot : HurtTableCheck.WORN) {
            ItemStack stack = kit.of(slot);
            HurtTableCheck.full(stack);
            if (!charged && stack.getItem() instanceof ModArmorItem armor && armor.isPowered()) armor.setCharge(stack, 0);
            p.setItemSlot(slot, stack);
        }
    }

    static void fresh(HurtTableCheck.Kit kit) {
        SuitStates.clear();
        acup.ntmarms.shock.ShockServer.clear();
        HurtDoorBase.forgetLedgers();
        HurtTableCheck.begin(kit);
    }

    private static float lost() {
        return 100F - target().getHealth();
    }

    private static boolean dnsFlies() {
        return ArmorSuitEffects.jetpackKind(target()) == ArmorSuitEffects.Jetpack.DNS;
    }

    private static final HurtTableCheck.Gun FOLLY = new HurtTableCheck.Gun("", ModItems.GUN_AMAT_SUBTLETY::get, () -> XFactory50.bmg50_sm);
    private static final HurtTableCheck.Gun TESLA = new HurtTableCheck.Gun("", ModItems.GUN_TESLA_CANNON::get, () -> XFactoryEnergy.energy_tesla);
    // one bullet, far under the cap
    private static final HurtTableCheck.Gun PISTOL = new HurtTableCheck.Gun("", ModItems.GUN_GREASEGUN::get, () -> XFactory9mm.p9_fmj);
    private static final HurtTableCheck.Gun BUCK = new HurtTableCheck.Gun("", ModItems.GUN_SPAS12::get, () -> XFactory12ga.g12);
    private static final HurtTableCheck.Gun TASER = new HurtTableCheck.Gun("", ModItems.GUN_SPAS12::get, acup.ntmarms.shock.ShockAmmo::config);

    /** {@code act} on the DNS suit, {@code after} ticks later: shocked or not */
    private static void shocks(HurtTableCheck.Kit kit, String name, Runnable act, int after, boolean want) {
        steps.add(() -> {
            wear(target(), kit, true);
            fresh(kit);
        });
        rest(2);
        steps.add(act);
        rest(after);
        steps.add(() -> check(name + (want ? " shocks" : " does not shock"), SuitShock.on(target()) == want && dnsFlies() != want,
                "shocked " + SuitShock.on(target()) + ", flies " + dnsFlies() + ", lost " + lost()));
        rest(20);
    }

    private static void shot(HurtTableCheck.Kit kit, String name, Runnable before, double want) {
        steps.add(() -> {
            fresh(kit);
            before.run();
            HurtTableCheck.shoot(FOLLY);
        });
        rest(6);
        steps.add(() -> near(name, want, lost()));
        rest(20);
    }

    private static void four(HurtTableCheck.Kit kit, String name, Runnable before, double want) {
        steps.add(() -> {
            fresh(kit);
            before.run();
            for (int i = 0; i < 4; i++) {
                target().invulnerableTime = 0;
                HurtTableCheck.mobHit(20000F);
            }
            // the common one grows with the hit up to full health; 0 asks for that one
            if (want > 0) near(name, want, lost());
            else check(name, lost() >= 16.95 && lost() <= 20.05, "lost " + lost());
        });
        rest(25);
    }

    private static void shock(ServerPlayer p) {
        SuitStates.shock(p.getUUID(), HurtNumbers.get(), HurtTableCheck.level.getGameTime());
    }

    private static boolean pace(double most) {
        var speed = target().getAttribute(Attributes.MOVEMENT_SPEED);
        return speed.getValue() <= speed.getBaseValue() * most + 1e-6;
    }

    /** the player list's own list: the one it gives is read-only */
    @SuppressWarnings("unchecked")
    private static List<ServerPlayer> online() {
        try {
            var players = net.minecraft.server.players.PlayerList.class.getDeclaredField("players");
            players.setAccessible(true);
            return (List<ServerPlayer>) players.get(HurtTableCheck.level.getServer().getPlayerList());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------------------------------------------------------------- what the rest of the balance hears of a loss

    private static final List<HurtDoorBase.Loss> LOSSES = new ArrayList<>();

    /** {@code act} on a target in {@code kit}: told as {@code by}'s ({@code null}: nothing told), in all what is gone of it */
    private static void loss(HurtTableCheck.Kit kit, String name, HurtDoorBase.@org.jspecify.annotations.Nullable By by, Runnable act) {
        steps.add(() -> {
            fresh(kit);
            LOSSES.clear();
            act.run();
        });
        rest(6);
        steps.add(() -> {
            float health = 0, yellow = 0, shield = 0;
            boolean whose = !LOSSES.isEmpty();
            for (var loss : LOSSES) {
                health += loss.health();
                yellow += loss.yellow();
                shield += loss.shield();
                whose &= loss.by() == by;
            }
            check(name + ": " + (by == null ? "nothing told" : "told as " + by), by == null ? LOSSES.isEmpty() && lost() > 0 : whose, "" + LOSSES);
            if (by == null) return;
            near(name + ": health", lost(), health);
            near(name + ": yellow hearts", kit.yellow() - target().getAbsorptionAmount(), yellow);
            near(name + ": NTM's shield", kit.shield() - NtmApi.player(target()).shield, shield);
        });
        rest(20);
    }

    private static void losses(String mode, boolean told) {
        var bare = HurtTableCheck.kit("bare");
        var soft = new HurtTableCheck.Kit("soft", bare.head(), bare.chest(), bare.legs(), bare.feet(), 3F, 2F, false);
        steps.add(() -> wear(target(), bare, true));
        loss(bare, mode + "a bullet", told ? HurtDoorBase.By.PLAYER : null, () -> HurtTableCheck.shoot(PISTOL));
        if (!told) return;
        loss(bare, "over the cap", HurtDoorBase.By.PLAYER, () -> HurtTableCheck.shoot(FOLLY));
        loss(soft, "a shield and yellow hearts", HurtDoorBase.By.PLAYER, () -> HurtTableCheck.shoot(PISTOL));
        loss(bare, "a mob", HurtDoorBase.By.MOB, () -> HurtTableCheck.mobHit(6F));
        loss(bare, "a fall", HurtDoorBase.By.WORLD, () -> HurtStandGame.hurt(target(), HurtTableCheck.level, HurtTableCheck.level.damageSources().fall(), 5F));
    }

    private static void electric(boolean full) {
        ItemStack stack = new ItemStack(ModItems.ELEC_SWORD.get());
        SwordAbilityPowerItem sword = (SwordAbilityPowerItem) stack.getItem();
        sword.setCharge(stack, full ? sword.getMaxCharge(stack) : 0);
        HurtTableCheck.gunner.setItemSlot(EquipmentSlot.MAINHAND, stack);
        for (int i = 0; i < 40; i++) HurtTableCheck.gunner.doTick();
        HurtTableCheck.gunner.attack(target());
    }

    static void plan(List<Runnable> to) {
        steps = to;
        var dns = HurtTableCheck.kit("dns");
        var bare = HurtTableCheck.kit("bare");
        var lunar = new HurtTableCheck.Kit("bj", ModItems.BJ_HELMET::get, ModItems.BJ_PLATE::get, ModItems.BJ_LEGS::get, ModItems.BJ_BOOTS::get, 0F, 0F, false);
        // NTM's suits and the mod's are ticked for those of the player list; the target is only in the level
        steps.add(() -> online().add(target()));

        steps.add(() -> HurtTableCheck.keys(Map.of("balance", "arms")));
        shocks(dns, "Tesla Cannon", () -> HurtTableCheck.shoot(TESLA), 6, true);
        shocks(dns, "shock shell", () -> HurtTableCheck.shoot(TASER), 6, true);
        shocks(dns, "buckshot", () -> HurtTableCheck.shoot(BUCK), 6, false);
        shocks(dns, "EMP grenade", () -> {
            var g = new GrenadeUniversalEntity(HurtTableCheck.level, HurtTableCheck.gunner,
                    GrenadeUniversalItem.make(EnumGrenadeShell.FRAG, EnumGrenadeFilling.EMP, EnumGrenadeFuze.S3));
            g.setPos(target().getX(), target().getY() + 0.5, target().getZ() - 1);
            g.explode();
            g.discard();
        }, 2, true);
        shocks(dns, "HE grenade", () -> {
            var g = new GrenadeUniversalEntity(HurtTableCheck.level, HurtTableCheck.gunner,
                    GrenadeUniversalItem.make(EnumGrenadeShell.FRAG, EnumGrenadeFilling.HE, EnumGrenadeFuze.S3));
            g.setPos(target().getX(), target().getY() + 0.5, target().getZ() - 1);
            g.explode();
            g.discard();
        }, 2, false);
        shocks(dns, "Electric Sword", () -> electric(true), 2, true);
        shocks(dns, "Electric Sword without a charge", () -> electric(false), 2, false);

        steps.add(() -> HurtDoorBase.onLoss(loss -> {
            if (loss.target() == EntityBody.of(target())) LOSSES.add(loss);
        }));
        losses("", true);

        // the table's words for the DNS suit against Folly: on the ground, shocked, dry, in the air
        steps.add(() -> wear(target(), dns, true));
        shot(dns, "Folly at DNS", () -> { }, 2.39);
        shot(dns, "Folly at DNS shocked", () -> shock(target()), 5.34);
        four(dns, "DNS loses by its own cap", () -> { }, 8);
        four(dns, "DNS shocked loses by the common one", () -> shock(target()), 0);

        // the owner's set
        double[] plain = {0};
        steps.add(() -> {
            wear(target(), bare, true);
            wear(HurtTableCheck.gunner, dns, true);
        });
        for (int i = 0; i < 2; i++) {
            boolean shocked = i == 0;
            steps.add(() -> {
                fresh(bare);
                if (shocked) shock(HurtTableCheck.gunner);
                HurtTableCheck.shoot(PISTOL);
            });
            rest(6);
            steps.add(() -> {
                if (shocked) plain[0] = lost();
                else near("a DNS suit's owner hits half as hard again, not in a shock", plain[0] * 1.5, lost());
            });
            rest(20);
        }
        steps.add(() -> wear(HurtTableCheck.gunner, bare, true));

        // three seconds by the clock, the second bolt in vain, and the set's effects gone at once
        steps.add(() -> {
            wear(target(), dns, true);
            fresh(dns);
        });
        rest(5);
        steps.add(() -> {
            check("the set gives its speed", target().hasEffect(HurtStandGame.SPEED) || target().hasEffect(HurtStandGame.JUMP), "" + target().getActiveEffects());
            HurtTableCheck.shoot(TESLA);
        });
        rest(6);
        steps.add(() -> {
            check("the shocked set gives nothing", !target().hasEffect(HurtStandGame.SPEED) && !target().hasEffect(HurtStandGame.JUMP), "" + target().getActiveEffects());
            check("a shock is no empty battery", !ArmorSuitEffects.hasFullSet(target(), ModArmorItem.Suit.DNS) && ArmorSuitEffects.hasFullSet(target(), ModArmorItem.Suit.DNS, false), "");
        });
        rest(34);
        steps.add(() -> {
            HurtTableCheck.shoot(TESLA);
        });
        rest(22);
        steps.add(() -> check("the second bolt adds nothing", !SuitShock.on(target()) && dnsFlies(), "flies " + dnsFlies()));
        rest(20);

        // the flight: in the air with the pack on, five seconds of a hold after a hit, its price
        long[] charge = {0};
        steps.add(() -> {
            fresh(dns);
            NtmApi.player(target()).enableBackpack = true;
            target().setOnGround(false);
            charge[0] = plate();
        });
        rest(10);
        steps.add(() -> {
            check("DNS is in the air", SuitShock.flying(target()), "");
            long spent = charge[0] - plate();
            check("the flight costs its plate", spent >= 9 * SuitStates.FLIGHT_COST && spent <= 12 * SuitStates.FLIGHT_COST + 12_000, "HE " + spent);
            HurtTableCheck.shoot(FOLLY);
        });
        rest(6);
        steps.add(() -> {
            near("Folly at DNS in the air", 3.49, lost());
            check("a hit holds the flight", SuitStates.held(target().getUUID(), HurtTableCheck.level.getGameTime()), "");
        });
        rest(100);
        steps.add(() -> {
            check("five seconds of it", !SuitStates.held(target().getUUID(), HurtTableCheck.level.getGameTime()), "");
            NtmApi.player(target()).enableBackpack = false;
            target().setOnGround(true);
        });

        // the pace: the suit's sprint adds two and a half times the walk's in NTM
        steps.add(() -> {
            fresh(dns);
            target().setSprinting(true);
        });
        rest(4);
        steps.add(() -> {
            check("DNS sprints at 1.35 of a sprint", pace(1.35 * 1.3), "" + target().getAttribute(Attributes.MOVEMENT_SPEED).getValue());
            target().setSprinting(false);
        });

        // Lunar Cybernetics without a charge
        steps.add(() -> {
            fresh(lunar);
            wear(target(), lunar, false);
        });
        rest(5);
        steps.add(() -> check("dry Lunar Cybernetics do not kill", lost() == 0 && !target().getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "lost " + lost()));

        //? if >=26 {
        // the blood given costs as much as the bag heals, whatever is worn; 1.21.1's bag sets the health and hurts nobody
        var t51 = HurtTableCheck.kit("t51");
        steps.add(() -> {
            wear(target(), t51, true);
            fresh(t51);
            // the hurt of NTM's empty bag, not the bag: that one takes nothing of a FakePlayer
            HurtStandGame.hurt(target(), HurtTableCheck.level, HurtTableCheck.level.damageSources().source(com.hbm.lib.ModDamageTypes.BLOOD_LOSS), 5F);
            near("blood given in T-51b", 5, lost());
        });
        //?}

        // nothing of it with the switch at ntm
        steps.add(() -> HurtTableCheck.keys(Map.of("balance", "ntm")));
        shocks(dns, "ntm: Tesla Cannon", () -> HurtTableCheck.shoot(TESLA), 6, false);
        losses("ntm: ", false);
        long[] ntm = {0};
        steps.add(() -> {
            wear(target(), dns, true);
            fresh(dns);
            NtmApi.player(target()).enableBackpack = true;
            target().setOnGround(false);
            target().setSprinting(true);
            ntm[0] = plate();
        });
        rest(10);
        steps.add(() -> {
            check("ntm: the flight is free", ntm[0] - plate() < SuitStates.FLIGHT_COST, "HE " + (ntm[0] - plate()));
            check("ntm: DNS sprints as NTM has it", !pace(3), "" + target().getAttribute(Attributes.MOVEMENT_SPEED).getValue());
            NtmApi.player(target()).enableBackpack = false;
            target().setSprinting(false);
            online().remove(target());
        });
    }

    private static long plate() {
        ItemStack stack = target().getItemBySlot(EquipmentSlot.CHEST);
        return ((ModArmorItem) stack.getItem()).getCharge(stack);
    }
}
