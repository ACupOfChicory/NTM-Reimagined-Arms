package acup.ntmarms;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.effect.FireLingeringEntity;
import com.hbm.entity.grenade.GrenadeBouncyGenericEntity;
import com.hbm.entity.grenade.GrenadeUniversalEntity;
import com.hbm.entity.logic.NukeExplosionMK3Entity;
import com.hbm.extprop.LivingHazards;
import com.hbm.items.ModItems;
import com.hbm.items.armor.ArmorNCRPARanged;
import com.hbm.items.weapon.grenade.GrenadeExtraItem.EnumGrenadeExtra;
import com.hbm.items.weapon.grenade.GrenadeFillingItem.EnumGrenadeFilling;
import com.hbm.items.weapon.grenade.GrenadeFuzeItem.EnumGrenadeFuze;
import com.hbm.items.weapon.grenade.GrenadeShellItem.EnumGrenadeShell;
import com.hbm.items.weapon.grenade.GrenadeUniversalItem;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactoryAccelerator;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;
import com.hbm.items.weapon.sedna.factory.XFactoryRocket;

import acup.ntmarms.HurtDoorBase.By;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;

// The one door's blasts on a server (after SuitCheck, on HurtTableCheck's stand): every mine, charge, grenade and rocket goes
// off by NTM's own code, and each loss has to be told by that thing's name, under the cap and as whoever's it is.
final class BlastCheck {
    private BlastCheck() {
    }

    private static final List<String> OUT = new ArrayList<>();
    private static final List<HurtDoorBase.Loss> LOSSES = new ArrayList<>();
    private static int fails;
    private static List<Runnable> steps;

    static void check(String what, boolean ok, String got) {
        if (!ok) fails++;
        OUT.add((ok ? "PASS\t" : "FAIL\t") + what + "\t" + got);
    }

    private static void near(String what, double want, double got) {
        check(what, Math.abs(want - got) <= 0.02 * want + 0.05, String.format(Locale.ROOT, "want %.3f, got %.3f", want, got));
    }

    /** how many failed; the lines go beside {@code table} */
    static int write(String table) throws java.io.IOException {
        Files.write(Path.of(table).resolveSibling("blasts.tsv"), OUT, StandardCharsets.UTF_8);
        OUT.forEach(System.out::println);
        return fails;
    }

    private static void rest(int ticks) {
        for (int i = 0; i < ticks; i++) steps.add(() -> {
        });
    }

    private static String told() {
        var out = new ArrayList<String>();
        for (var l : LOSSES) out.add(String.format(Locale.ROOT, "%s %s%s %.3f", l.what() == null ? "nameless" : l.what().name(), l.by(), l.capped() ? "" : " uncapped", l.health()));
        return out.toString();
    }

    private static float lost() {
        return 100F - HurtTableCheck.target.getHealth();
    }

    private static void begin(HurtTableCheck.Kit kit) {
        SuitCheck.wear(HurtTableCheck.target, kit, true);
        SuitCheck.fresh(kit);
        LOSSES.clear();
    }

    /**
     * {@code act} beside a target in {@code kit}, looked at {@code after} ticks later: all of it told as {@code what} of {@code by}
     * under the cap; {@code want}: the HP it takes, NaN: whatever the cap lets through in that time
     */
    private static final java.util.regex.Pattern NUKES = java.util.regex.Pattern.compile("^(fatman\\.nuke_(?!hive)|folly\\.secret_folly_nuke)");

    private static void goes(HurtTableCheck.Kit kit, String name, String what, By by, double want, int after, Runnable act) {
        steps.add(() -> {
            begin(kit);
            TipCheck.struck();
            act.run();
        });
        rest(after);
        steps.add(() -> {
            check(name + " is " + what + " of " + by, !LOSSES.isEmpty()
                    && LOSSES.stream().allMatch(l -> l.what() != null && l.what().name().equals(what) && l.by() == by && (l.capped() || NUKES.matcher(name).find())), told());
            // the middle of a nuclear blast goes past it
            if (Double.isNaN(want) && LOSSES.stream().anyMatch(l -> !l.capped())) check(name + ": the middle has no cap", lost() > 17.05, "lost " + lost());
            else if (Double.isNaN(want)) check(name + ": the cap holds it", lost() <= 20.05 * (1 + after / 20) || lost() >= 40, "lost " + lost());
            // a charge's middle is inside its block: with no cap the way from there shows
            else if (want >= 40) check(name + ": HP", lost() >= Math.min(want, 100) * 0.9 && lost() <= want * 1.02, String.format(Locale.ROOT, "want %.3f, got %.3f", want, lost()));
            else near(name + (TipCheck.arm ? ", in an arm" : "") + ": HP", Math.min(TipCheck.limb(want), HurtTableCheck.target.getMaxHealth()), lost());
            tidy();
        });
        rest(25);
    }

    // The share of the nuclear .50's blast at a body whose pose the server does not know: 26.2's round goes off on the body,
    // 1.21.1's on NTM's margin 0.3 of a block before it, and of its 24 blocks the balance's blast has a third
    //? if >=26 {
    private static final double SHORT = 1;
    //?} else {
    /*private static final double SHORT = 1 - 0.3 / 24 * 3;
    *///?}

    private static void tidy() {
        for (Entity e : HurtTableCheck.level.getEntitiesOfClass(Entity.class, new AABB(HurtTableCheck.target.blockPosition()).inflate(40),
                e -> e instanceof FireLingeringEntity || e instanceof NukeExplosionMK3Entity
                        || e instanceof com.hbm.entity.logic.NukeExplosionMK5Entity || e instanceof com.hbm.entity.effect.FalloutRainEntity || e instanceof net.minecraft.world.entity.projectile.Projectile)) e.discard();
        LivingHazards burns = NtmApi.hazards(HurtTableCheck.target);
        burns.fire = burns.phosphorus = burns.balefire = burns.blackFire = 0;
    }

    private static void griefing(boolean on) {
        HurtStandGame.griefing(HurtTableCheck.level, on);
    }

    /** a mob of NTM's {@code away} blocks from the target, looking at it; it is in no level, only its own code is run */
    private static <T extends net.minecraft.world.entity.Mob> T mob(java.util.function.Supplier<net.minecraft.world.entity.EntityType<T>> type, double away) {
        T mob = HurtStandGame.make(type.get(), HurtTableCheck.level);
        HurtStandGame.move(mob, HurtTableCheck.target.getX(), HurtTableCheck.target.getY(), HurtTableCheck.target.getZ() - away, 0F, 0F);
        return mob;
    }

    /** a Nuclear Creeper three blocks away; charged: as lightning leaves it */
    private static void creeper(boolean charged, boolean grief) {
        var creeper = mob(com.hbm.entity.ModEntities.CREEPER_NUCLEAR::get, 3);
        if (charged) creeper.thunderHit(HurtTableCheck.level, HurtStandGame.make(net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT, HurtTableCheck.level));
        if (creeper.isPowered() != charged) throw new IllegalStateException("the creeper's charge");
        griefing(grief);
        try {
            own(com.hbm.entity.mob.CreeperNuclearEntity.class, creeper, "detonate", new Class<?>[]{net.minecraft.server.level.ServerLevel.class}, HurtTableCheck.level);
        } finally {
            griefing(true);
        }
    }

    /** what NTM keeps to the mob's own class: a touch, a tick of dying */
    private static void own(Class<?> of, Object mob, String method, Class<?>[] types, Object... args) {
        try {
            var m = of.getDeclaredMethod(method, types);
            m.setAccessible(true);
            m.invoke(mob, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** a UFO shot down three blocks away, at the end of its fall */
    private static void ufo() {
        var ufo = mob(com.hbm.entity.ModEntities.UFO::get, 3);
        ufo.deathTime = 19;
        own(com.hbm.entity.mob.UFOEntity.class, ufo, "tickDeath", new Class<?>[0]);
    }

    private static void mass() {
        own(com.hbm.entity.mob.MassEntity.class, mob(com.hbm.entity.ModEntities.MASS::get, 1), "doPush", new Class<?>[]{Entity.class}, HurtTableCheck.target);
    }

    /** a Digger throws stones out of the floor; one of them is brought before the target, the others are gone */
    private static void digger() {
        var digger = mob(com.hbm.entity.ModEntities.GLYPHID_DIGGER::get, 4);
        digger.setTarget(HurtTableCheck.target);
        digger.groundSlam();
        var stones = HurtTableCheck.level.getEntitiesOfClass(com.hbm.entity.projectile.RubbleEntity.class, new AABB(HurtTableCheck.target.blockPosition()).inflate(16));
        check("a Digger throws stones", !stones.isEmpty(), "" + stones.size());
        for (int i = 1; i < stones.size(); i++) stones.get(i).discard();
        if (stones.isEmpty()) return;
        var stone = stones.getFirst();
        stone.setPos(HurtTableCheck.target.getX(), HurtTableCheck.target.getY() + 1, HurtTableCheck.target.getZ() - 1.5);
        stone.setDeltaMovement(0, 0, 0.8);
    }

    /** its HP by the table, one hurt of it off a bare body */
    private static double once(String item) {
        return HurtDoorBase.capped(HurtNumbers.get(), null, HurtNumbers.get().once(item, null).force().hp());
    }

    /** a mine or a charge where the target stands */
    private static void block(Block block) {
        BlockPos at = HurtTableCheck.target.blockPosition();
        HurtTableCheck.level.setBlockAndUpdate(at, block.defaultBlockState());
        HurtStandGame.trigger(block, HurtTableCheck.level, at);
        if (HurtTableCheck.level.getBlockState(at).is(block)) HurtTableCheck.level.removeBlock(at, false);
    }

    private static void grenade(EnumGrenadeShell shell, EnumGrenadeFilling filling, @Nullable EnumGrenadeExtra extra, LivingEntity by) {
        var g = new GrenadeUniversalEntity(HurtTableCheck.level, by, GrenadeUniversalItem.make(shell, filling, EnumGrenadeFuze.S3, extra));
        inside(g);
        g.explode();
    }

    private static void inside(Entity e) {
        e.setPos(HurtTableCheck.target.getX(), HurtTableCheck.target.getY() + 0.5, HurtTableCheck.target.getZ());
    }

    private static EnumGrenadeShell shell(EnumGrenadeFilling filling) {
        for (EnumGrenadeShell shell : EnumGrenadeShell.values()) if (HurtStandGame.fits(filling, shell)) return shell;
        throw new IllegalStateException("no shell for " + filling);
    }

    // ---------------------------------------------------------------- the pauses

    /** a rocket off the shoulder of the gunner, with a gun of its own in the hand; whether it has left */
    private static boolean shoulder() {
        var gunner = HurtTableCheck.gunner;
        ItemStack gun = new ItemStack(ModItems.GUN_G3.get());
        GunBaseNTItem.setState(gun, 0, GunBaseNTItem.GunState.IDLE);
        gunner.setItemSlot(EquipmentSlot.MAINHAND, gun);
        ItemStack rockets = new ItemStack(XFactoryRocket.rocket_ncrpa[0].ammoItem.get(), 8);
        gunner.getInventory().setItem(20, rockets);
        ArmorNCRPARanged.fireRocket(gun, new GunBaseNTItem.LambdaContext(((GunBaseNTItem) gun.getItem()).getConfig(gun, 0), gunner, gunner.getInventory(), 0), false);
        boolean left = gunner.getInventory().getItem(20).getCount() < 8;
        gunner.getInventory().setItem(20, ItemStack.EMPTY);
        return left;
    }

    private static final HurtTableCheck.Gun PANZERSCHRECK = new HurtTableCheck.Gun("", ModItems.GUN_PANZERSCHRECK::get, () -> XFactoryRocket.rocket_rpzb[0]);
    private static final HurtTableCheck.Gun LIBERATOR = new HurtTableCheck.Gun("", ModItems.GUN_LIBERATOR::get, () -> XFactory12ga.g12);
    private static final HurtTableCheck.Gun FLAMER = new HurtTableCheck.Gun("", ModItems.GUN_FLAMER::get, () -> XFactoryFlamer.flame_diesel);
    private static final HurtTableCheck.Gun NUCLEAR = new HurtTableCheck.Gun("", ModItems.GUN_AMAT::get, acup.ntmarms.ammo.NuclearBmg::config);

    private static final HurtTableCheck.Gun TAU = new HurtTableCheck.Gun("", ModItems.GUN_TAU::get, () -> XFactoryAccelerator.tau_uranium);

    /** the Tau Cannon let go after {@code ticks} of its charge */
    private static void charged(int ticks) {
        ItemStack stack = HurtTableCheck.loaded(TAU);
        GunBaseNTItem.setLastAnim(stack, 0, com.hbm.render.anim.AnimationEnums.GunAnimation.SPINUP);
        GunBaseNTItem.setAnimTimer(stack, 0, ticks);
        var gunner = HurtTableCheck.gunner;
        XFactoryAccelerator.LAMBDA_TAU_SECONDARY_RELEASE.accept(stack,
                new GunBaseNTItem.LambdaContext(((GunBaseNTItem) stack.getItem()).getConfig(stack, 0), gunner, gunner.getInventory(), 0));
    }

    private static final HurtTableCheck.Gun LASER = new HurtTableCheck.Gun("missile_launcher_laser.redstone", ModItems.GUN_MISSILE_LAUNCHER_LASER::get, () -> XFactoryRocket.laser);
    private static final HurtTableCheck.Gun FATMAN = new HurtTableCheck.Gun("fatman.nuke_high", ModItems.GUN_FATMAN::get, () -> com.hbm.items.weapon.sedna.factory.XFactoryCatapult.nuke_high);
    private static final HurtTableCheck.Gun FOLLY = new HurtTableCheck.Gun("folly.secret_folly_nuke", ModItems.GUN_FOLLY::get, () -> com.hbm.items.weapon.sedna.factory.XFactoryFolly.folly_nuke);

    private static final HurtTableCheck.Gun TOTS = new HurtTableCheck.Gun("fatman.nuke_tots", ModItems.GUN_FATMAN::get, () -> com.hbm.items.weapon.sedna.factory.XFactoryCatapult.nuke_tots);
    private static final HurtTableCheck.Gun HIVE = new HurtTableCheck.Gun("fatman.nuke_hive", ModItems.GUN_FATMAN::get, () -> com.hbm.items.weapon.sedna.factory.XFactoryCatapult.nuke_hive);

    // every pellet of it goes off
    private static final HurtTableCheck.Gun TENS = new HurtTableCheck.Gun("double_barrel.g10_explosive", ModItems.GUN_DOUBLE_BARREL::get, () -> com.hbm.items.weapon.sedna.factory.XFactory10ga.g10_explosive);

    private static final HurtTableCheck.Gun FOUR_BARRELS = new HurtTableCheck.Gun("liberator.g12_explosive", ModItems.GUN_LIBERATOR::get, () -> com.hbm.items.weapon.sedna.factory.XFactory12ga.g12_explosive);

    /**
     * a grenade of the GL-54 bursts in the target's chest, as one that has struck them does: all its fragments meet them
     * and take the round's line, no more
     */
    private static void fragments(acup.ntmarms.gl54.frag.FragSpec spec, String worn, boolean on) {
        String name = "a GL-54's " + spec.kind().key + " in the chest at " + worn;
        steps.add(() -> {
            begin(HurtTableCheck.kit(worn));
            var level = HurtTableCheck.level;
            var target = HurtTableCheck.target;
            var gunner = HurtTableCheck.gunner;
            var type = acup.ntmarms.gl54.Gl54Ammo.type(spec.kind().key);
            var grenade = new com.hbm.entity.projectile.BulletBaseMK4Entity(level, gunner, type, 45F, 0F, target.getX(), target.getY() + 1.2, target.getZ() - 1.3, 0, 0, 1);
            BalanceFinal.fired(grenade, gunner, acup.ntmarms.gl54.Gl54Items.GUN.get(), type);
            acup.ntmarms.gl54.frag.FragBurst.burst(spec, level, gunner, grenade, target.position().add(0, 1.2, 0), new net.minecraft.world.phys.Vec3(0, 0, 1), 54L);
            var n = HurtNumbers.get();
            double line = HurtDoorBase.capped(n, null, HurtRule.hurt(n, n.shot("gl54", "gl54_grenade_" + spec.kind().key, null).blast(), 1, n.set(worn.equals("bare") ? null : worn, null), on, false, false, 0));
            double sum = LOSSES.stream().filter(l -> l.what() != null && l.what().name().equals("gl54") && l.by() == By.PLAYER).mapToDouble(HurtDoorBase.Loss::health).sum();
            check(name + ": its line and no more", sum <= line + 0.01 && sum > line * 0.9, "lost " + sum + " of " + line + ", " + told().substring(0, Math.min(200, told().length())));
            tidy();
        });
        rest(25);
    }

    // MixinNamedB92 and MixinNamedB92Beam are 26.2's so far
    //? if >=26 {
    /** the B92 with {@code charges} is let go at the target */
    private static void b92(int charges) {
        ItemStack stack = new ItemStack(ModItems.GUN_B92.get());
        com.hbm.items.weapon.GunB92Item.setPower(stack, charges);
        var gunner = HurtTableCheck.gunner;
        gunner.setItemSlot(EquipmentSlot.MAINHAND, stack);
        stack.getItem().releaseUsing(stack, HurtTableCheck.level, gunner, stack.getUseDuration(gunner) - 20);
    }

    /** one with all its charges is cocked once more by {@code holder} */
    private static void overload(net.minecraft.world.entity.LivingEntity holder) {
        ItemStack stack = new ItemStack(ModItems.GUN_B92.get());
        com.hbm.items.weapon.GunB92Item.setPower(stack, com.hbm.items.weapon.GunB92Item.MAX_POWER);
        com.hbm.items.weapon.GunB92Item.setAnimation(stack, com.hbm.items.weapon.GunB92Item.RELOAD_FRAME);
        stack.getItem().inventoryTick(stack, HurtTableCheck.level, holder, EquipmentSlot.MAINHAND);
    }
    //?}

    // the shot under way is the laser launcher's: what comes of it is noted
    private static boolean laser;

    /** {@code g} is fired from seven blocks: the laser and the shot at the target's body, a shell at the floor a block before it (a Folly's flies through whoever is too near) */
    private static void afar(HurtTableCheck.Gun g) {
        laser = g == LASER;
        var target = HurtTableCheck.target;
        HurtStandGame.move(target, target.getX(), target.getY(), target.getZ() + 5, 180F, 0F);
        ItemStack stack = HurtTableCheck.loaded(g);
        var gunner = HurtTableCheck.gunner;
        gunner.setXRot((float) Math.toDegrees(g == LASER || g == TENS || g == FOUR_BARRELS ? Math.atan2(gunner.getEyeHeight() - 1.1, 7) : Math.atan2(gunner.getEyeHeight(), 6)));
        if (g == FOLLY) {
            // it fires for a player who has aimed it for five seconds
            GunBaseNTItem.setIsAiming(stack, true);
            GunBaseNTItem.setLastAnim(stack, 0, com.hbm.render.anim.AnimationEnums.GunAnimation.SPINUP);
            GunBaseNTItem.setAnimTimer(stack, 0, 100);
        }
        var round = g.round().get();
        var inv = new net.minecraft.world.SimpleContainer(1);
        if (round.ammoItem != null) inv.setItem(0, new ItemStack(round.ammoItem.get(), 64));
        var gun = (GunBaseNTItem) stack.getItem();
        gun.handleKeybind(gunner, inv, stack, com.hbm.handler.KeybindType.GUN_PRIMARY, true);
        gun.handleKeybind(gunner, inv, stack, com.hbm.handler.KeybindType.GUN_PRIMARY, false);
        if (g == LASER) {
            var beams = HurtTableCheck.level.getEntitiesOfClass(com.hbm.entity.projectile.BulletBeamBaseEntity.class, gunner.getBoundingBox().inflate(32));
            var told = new StringBuilder("aims " + GunBaseNTItem.getIsAiming(stack) + ", left " + NtmApi.receivers(gun.getConfig(stack, 0), stack)[0].getMagazine(stack).getAmount(stack, inv)
                    + ", state " + GunBaseNTItem.getState(stack, 0) + ", target " + target.position() + ", gunner " + gunner.position());
            for (var b : beams) told.append(", a beam of ").append(b.damage).append(" from ").append(b.position()).append(" by ").append(b.getXRot()).append(' ').append(b.getYRot());
            check("the laser launcher lets a beam out", !beams.isEmpty(), told.toString());
        }
    }

    /** a round whose blast NTM leaves to a wave or a beam: told by the gun and the round, of the player's, under the cap */
    private static void rounds() {
        for (var g : List.of(LASER, TENS, FOUR_BARRELS, TOTS, HIVE, FATMAN, FOLLY)) for (String worn : List.of("bare", "t51", "hev")) {
            String gun = g.name().substring(0, g.name().indexOf('.')), round = g.name().substring(gun.length() + 1);
            goes(HurtTableCheck.kit(worn), g.name() + " at " + worn, gun, By.PLAYER, Double.NaN, 15, () -> afar(g));
            steps.add(() -> check(g.name() + " at " + worn + ": its round", !LOSSES.isEmpty() && LOSSES.stream().allMatch(l -> l.what() != null && round.equals(l.what().ammo())),
                    LOSSES.isEmpty() ? "" : String.valueOf(LOSSES.getFirst().what())));
            if (worn.equals("bare")) steps.add(() -> {
                var line = HurtNumbers.get().shot(gun, round, null);
                double one = line.blast().hp() / line.blasts();
                check(g.name() + ": one of its " + line.blasts() + " blasts takes no more than its part, " + one, LOSSES.stream().filter(l -> l.what() != null && l.what().blast()).allMatch(l -> l.health() <= one + 0.01)
                        // the one that makes the press an overkill brings what the cap held of those before it
                        || lost() >= 40 && LOSSES.stream().filter(l -> l.health() > one + 0.01).count() == 1, told());
            });
        }
    }

    /** {@code part} of a shot of {@code round} by the table, on the DNS suit */
    private static double tauAtDns(String round, double part) {
        var n = HurtNumbers.get();
        return Math.min(8, HurtRule.hurt(n, n.shot("tau", round, null).hit(), part, n.set("dns", null), true, false, false, 0));
    }

    /** a loaded one is shot; whether the round has left it */
    private static boolean launched(HurtTableCheck.Gun g) {
        HurtTableCheck.shoot(g);
        ItemStack stack = HurtTableCheck.gunner.getMainHandItem();
        var receiver = NtmApi.receivers(((GunBaseNTItem) stack.getItem()).getConfig(stack, 0), stack)[0];
        return receiver.getMagazine(stack).getAmount(stack, null) == 0;
    }

    private static void pauses(HurtTableCheck.Kit bare, String mode, boolean held) {
        steps.add(() -> {
            begin(bare);
            check(mode + "a Panzerschreck fires", launched(PANZERSCHRECK), "");
        });
        rest(3);
        steps.add(() -> check(mode + "a Liberator right after it " + (held ? "waits" : "fires"), launched(LIBERATOR) != held, ""));
        rest(45);
        steps.add(() -> check(mode + "a Liberator two seconds later fires", launched(LIBERATOR), ""));
        rest(45);
        steps.add(() -> {
            begin(bare);
            check(mode + "a rocket leaves the shoulder", shoulder(), "");
        });
        rest(20);
        steps.add(() -> check(mode + "with another gun in the hand the next one " + (held ? "waits" : "leaves"), shoulder() != held, ""));
        rest(65);
        steps.add(() -> check(mode + "four seconds later it leaves", shoulder(), ""));
        rest(10);
        steps.add(BlastCheck::tidy);
        rest(25);
    }

    // ---------------------------------------------------------------- the crabs' discharge

    private static final Map<String, float[]> ZAPS = new java.util.LinkedHashMap<>();

    /**
     * A crab stands by a player of 20 HP for a second and a tick, nobody else near: NTM shares the discharge among all who
     * are, the crab too, and takes it from the player's own health. Remembered: the first discharge's HP and the whole second's.
     */
    private static void crab(String mode, HurtTableCheck.Kit kit, boolean taint) {
        var crab = new net.minecraft.world.entity.Mob[1];
        String key = mode + (taint ? " a Taint Crab" : " a Tesla Crab") + " at " + kit.name();
        var target = HurtTableCheck.target;
        steps.add(() -> {
            target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(20);
            begin(kit);
            target.setHealth(20F);
            // away from the stand's shooter: its share would be taken off the player's
            crab[0] = taint ? mob(com.hbm.entity.ModEntities.TAINT_CRAB::get, -8) : mob(com.hbm.entity.ModEntities.TESLA_CRAB::get, -2);
            crab[0].setNoAi(true);
            crab[0].setNoGravity(true);
            HurtTableCheck.level.addFreshEntity(crab[0]);
            ZAPS.put(key, new float[2]);
        });
        for (int i = 0; i <= 20; i++) {
            boolean first = i == 0;
            steps.add(() -> {
                // nothing ticks a player without a client: the pause between two hurts passes here
                if (!first && target.invulnerableTime > 0) target.invulnerableTime--;
                crab[0].tick();
                float[] zap = ZAPS.get(key);
                zap[1] = 20F - target.getHealth();
                if (first) zap[0] = zap[1];
            });
        }
        steps.add(() -> {
            crab[0].discard();
            target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
            tidy();
        });
        rest(25);
    }

    /**
     * What a UFO's end three blocks away and a touch of MASS take, off a player of 20 HP and off one of 1024: the first is
     * what a player lives through, the second shows NTM's whole damage and whether it asks for the target's health
     */
    private static void ends(String mode, HurtTableCheck.Kit kit, boolean ufo, int health) {
        var target = HurtTableCheck.target;
        steps.add(() -> {
            target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(health);
            begin(kit);
            target.setHealth(health);
            if (ufo) ufo();
            else mass();
        });
        rest(4);
        steps.add(() -> {
            float lost = health - target.getHealth();
            ZAPS.put(mode + (ufo ? " a UFO shot down" : " a touch of MASS") + " at " + kit.name() + ", " + health + " HP", new float[]{lost, lost});
            target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
            tidy();
        });
        rest(25);
    }

    // NTM's discharge passes by iron, T-51b and HEV (its faraday_armor); diamond and DNS are not of those
    private static void mobsBeside(String mode) {
        var diamond = new HurtTableCheck.Kit("diamond", () -> net.minecraft.world.item.Items.DIAMOND_HELMET, () -> net.minecraft.world.item.Items.DIAMOND_CHESTPLATE,
                () -> net.minecraft.world.item.Items.DIAMOND_LEGGINGS, () -> net.minecraft.world.item.Items.DIAMOND_BOOTS, 0F, 0F, false);
        for (boolean taint : new boolean[]{false, true}) {
            for (String worn : List.of("bare", "iron", "t51", "hev", "dns")) crab(mode, HurtTableCheck.kit(worn), taint);
            crab(mode, diamond, taint);
        }
        for (boolean ufo : new boolean[]{false, true}) for (int health : new int[]{20, 1024}) {
            for (String worn : List.of("bare", "iron", "t51", "hev", "dns")) ends(mode, HurtTableCheck.kit(worn), ufo, health);
            ends(mode, diamond, ufo, health);
        }
    }

    /** a mob without a line of its own hurts nobody more than NTM has it */
    private static void noStronger() {
        ZAPS.forEach((key, ours) -> {
            if (!key.startsWith("arms")) return;
            String name = key.substring(4).trim();
            float[] ntm = ZAPS.get("ntm " + name);
            // NTM's DNS lets no hit of anybody in, and the balance has taken that off on purpose: nothing to compare with
            if (name.contains(" at dns")) {
                check(name + ": the suit's own cap", ours[1] <= 8.01, String.format(Locale.ROOT, "%.2f, NTM's %.2f", ours[1], ntm[1]));
                return;
            }
            check(name + ": no stronger than NTM's", ours[0] <= ntm[0] + 0.05 && ours[1] <= ntm[1] + 0.05,
                    String.format(Locale.ROOT, "the first %.2f, NTM's %.2f; in all %.2f, NTM's %.2f", ours[0], ntm[0], ours[1], ntm[1]));
        });
        check("NTM's crabs do hurt a bare player", ZAPS.get("ntm a Tesla Crab at bare")[0] > 0 && ZAPS.get("ntm a Taint Crab at bare")[0] > 0, "");
    }

    // ---------------------------------------------------------------- the fires

    private static void burns(HurtTableCheck.Kit bare, String name, String what, By by, boolean capped, int after, Runnable light) {
        steps.add(() -> {
            begin(bare);
            light.run();
        });
        // NTM looks at a player's burnings every tick; nothing ticks this one. Past the second of the blast's cap, too
        for (int i = 0; i < after; i++) steps.add(() -> com.hbm.handler.EntityEffectHandler.onUpdate(HurtTableCheck.target));
        steps.add(() -> {
            LOSSES.clear();
            HurtTableCheck.burnOnce();
            check(name + " burns as " + by + "'s", !LOSSES.isEmpty()
                    && LOSSES.stream().allMatch(l -> l.what() != null && l.what().name().equals(what) && l.by() == by && l.capped() == capped), told());
            tidy();
        });
        rest(25);
    }

    // ---------------------------------------------------------------- the plan

    static void plan(List<Runnable> to) {
        steps = to;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true, (net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) -> {
            if (laser && e.getEntity() == HurtTableCheck.target) OUT.add("NOTE\tthe laser's hurt\tof " + e.getOriginalAmount() + ", by the door " + e.getAmount() + (e.isCanceled() ? ", called off" : "")
                    + ", " + HurtDoorBase.on() + " " + new HurtDoor.Source(e.getSource(), 0F).shot() + " " + e.getSource().getMsgId() + " blast " + new HurtDoor.Source(e.getSource(), 0F).blast());
        });
        HurtDoorBase.onLoss(LOSSES::add);
        var bare = HurtTableCheck.kit("bare");
        var t51 = HurtTableCheck.kit("t51");
        var dns = HurtTableCheck.kit("dns");
        var gunner = HurtTableCheck.gunner;
        steps.add(() -> HurtTableCheck.keys(Map.of("balance", "arms")));
        BlastPoseCheck.plan(steps);

        Map.of("mine_ap", com.hbm.blocks.ModBlocks.MINE_AP, "mine_he", com.hbm.blocks.ModBlocks.MINE_HE, "mine_fat", com.hbm.blocks.ModBlocks.MINE_FAT,
                "charge_dynamite", com.hbm.blocks.ModBlocks.CHARGE_DYNAMITE, "charge_c4", com.hbm.blocks.ModBlocks.CHARGE_C4)
                // the dynamite charge's blast is felt by how far the eyes are, not the feet
                .forEach((name, block) -> goes(bare, name, name, By.THING, name.equals("charge_dynamite") ? Double.NaN : once(name), 4, () -> block((Block) block.get())));
        goes(bare, "mine_shrap with its shards", "mine_shrap", By.THING, Double.NaN, 30, () -> block(com.hbm.blocks.ModBlocks.MINE_SHRAP.get()));
        goes(bare, "a stick of dynamite", "stick_dynamite", By.PLAYER, once("stick_dynamite"), 4, () -> {
            var stick = new GrenadeBouncyGenericEntity(HurtTableCheck.level, gunner).setType(ModItems.STICK_DYNAMITE.get());
            inside(stick);
            stick.explode();
        });

        for (EnumGrenadeFilling filling : EnumGrenadeFilling.values()) {
            if (filling == EnumGrenadeFilling.SCHRAB) continue;
            String name = "grenade_" + filling.name().toLowerCase(Locale.ROOT);
            boolean flies = filling == EnumGrenadeFilling.CLUSTER || filling == EnumGrenadeFilling.CLUSTER_HEAVY || filling == EnumGrenadeFilling.LASER;
            goes(bare, name, name, By.PLAYER, flies ? Double.NaN : once(name), flies ? 40 : 4, () -> grenade(shell(filling), filling, null, gunner));
        }
        goes(bare, "HE in a sleeve", "grenade_frag", By.PLAYER, Double.NaN, 10,
                () -> grenade(EnumGrenadeShell.FRAG, EnumGrenadeFilling.HE, EnumGrenadeExtra.FRAG_SLEEVE, gunner));
        // most of NTM's grenades spare the one who has thrown them, the nuclear one does not
        goes(bare, "one's own nuclear grenade", "grenade_nuclear", By.SELF, once("grenade_nuclear"), 4,
                () -> grenade(EnumGrenadeShell.NUKE, EnumGrenadeFilling.NUCLEAR, null, HurtTableCheck.target));

        goes(bare, "the NCRPA suit's rocket", "ncrpa_rocket", By.PLAYER, Double.NaN, 8, BlastCheck::shoulder);
        goes(bare, "the Back-Mounted Tesla Coil", "back_tesla", By.THING, Double.NaN, 2, () -> {
            SuitCheck.wear(gunner, t51, true);
            ModItems.BACK_TESLA.get().modUpdate(gunner, gunner.getItemBySlot(EquipmentSlot.CHEST));
            for (EquipmentSlot slot : HurtTableCheck.WORN) gunner.setItemSlot(slot, ItemStack.EMPTY);
        });

        // the nuclear .50 is four fifths of a Fat Mine
        goes(t51, "a Fat Mine at T-51b", "mine_fat", By.THING, HurtDoorBase.capped(HurtNumbers.get(), null, HurtRule.hurt(HurtNumbers.get(), HurtNumbers.get().once("mine_fat", null).force(), 1, HurtNumbers.get().set("t51", null), true, false, false, 1)), 4, () -> block(com.hbm.blocks.ModBlocks.MINE_FAT.get()));
        goes(t51, "a nuclear .50 at T-51b", "amat", By.PLAYER, 15.4 * SHORT, 6, () -> HurtTableCheck.shoot(NUCLEAR));
        goes(dns, "a Fat Mine at DNS", "mine_fat", By.THING, 1.3 / 0.8, 4, () -> block(com.hbm.blocks.ModBlocks.MINE_FAT.get()));
        goes(dns, "a nuclear .50 at DNS", "amat", By.PLAYER, 1.3 * SHORT, 6, () -> HurtTableCheck.shoot(NUCLEAR));

        // thirteen units of uranium in a full charge, four in one of thirty ticks
        goes(dns, "a Tau's full charge at DNS", "tau", By.PLAYER, tauAtDns("tau_uranium_charge", 1), 6, () -> charged(130));
        goes(dns, "a Tau's short charge at DNS", "tau", By.PLAYER, tauAtDns("tau_uranium_charge", 4 / 13D), 6, () -> charged(30));
        goes(dns, "a Tau's quick shot at DNS", "tau", By.PLAYER, tauAtDns("tau_uranium", 1), 6, () -> HurtTableCheck.shoot(TAU));

        double stone = HurtDoorBase.capped(HurtNumbers.get(), null, HurtNumbers.get().mob("entity_glyphid_digger").force(15, HurtKind.MELEE).hp());
        goes(bare, "a Digger's stone", "entity_glyphid_digger", By.MOB, stone, 6, BlastCheck::digger);
        goes(bare, "a Tesla Crab's discharge", "entity_tesla_crab", By.MOB, Double.NaN, 1, () -> mob(com.hbm.entity.ModEntities.TESLA_CRAB::get, 2).tick());
        goes(bare, "a Taint Crab's discharge", "entity_taint_crab", By.MOB, Double.NaN, 1, () -> mob(com.hbm.entity.ModEntities.TAINT_CRAB::get, 4).tick());
        for (String worn : List.of("bare", "t51", "hev")) goes(HurtTableCheck.kit(worn), "a touch of MASS at " + worn, "entity_mass", By.MOB, Double.NaN, 1, BlastCheck::mass);
        for (String worn : List.of("bare", "t51", "hev"))
            goes(HurtTableCheck.kit(worn), "a Nuclear Creeper that breaks nothing at " + worn, "entity_mob_nuclear_creeper", By.MOB, Double.NaN, 4, () -> creeper(false, false));

        pauses(bare, "", true);

        burns(bare, "a flamethrower's fire", "fire", By.PLAYER, true, 25, () -> HurtTableCheck.shoot(FLAMER));
        burns(bare, "a phosphorus grenade's fire", "fire", By.PLAYER, true, 25,
                () -> grenade(EnumGrenadeShell.FRAG, EnumGrenadeFilling.WP, null, gunner));
        burns(bare, "one's own phosphorus", "fire", By.SELF, true, 25,
                () -> grenade(EnumGrenadeShell.FRAG, EnumGrenadeFilling.WP, null, HurtTableCheck.target));
        burns(bare, "nobody's fire", "fire", By.WORLD, false, 1, () -> NtmApi.hazards(HurtTableCheck.target).fire = 40);

        // the last with the balance: they eat the ground
        for (String worn : List.of("bare", "t51", "hev")) {
            goes(HurtTableCheck.kit(worn), "a Nuclear Creeper at " + worn, "entity_mob_nuclear_creeper", By.MOB, Double.NaN, 4, () -> creeper(false, true));
            goes(HurtTableCheck.kit(worn), "a UFO shot down at " + worn, "entity_ufo", By.MOB, Double.NaN, 4, BlastCheck::ufo);
            goes(HurtTableCheck.kit(worn), "a charged one that breaks nothing at " + worn, "entity_mob_nuclear_creeper", By.MOB, Double.NaN, 4, () -> creeper(true, false));
            goes(HurtTableCheck.kit(worn), "a charged Nuclear Creeper at " + worn, "entity_mob_nuclear_creeper", By.MOB, Double.NaN, 15, () -> creeper(true, true));
        }
        for (var spec : List.of(acup.ntmarms.gl54.frag.FragSpec.AIRBURST, acup.ntmarms.gl54.frag.FragSpec.AP, acup.ntmarms.gl54.frag.FragSpec.INCENDIARY)) {
            fragments(spec, "bare", false);
            fragments(spec, "t51", true);
        }
        mobsBeside("arms");
        rounds();
        for (String worn : List.of("bare", "t51", "hev")) {
            //? if >=26 {
            goes(HurtTableCheck.kit(worn), "a B92 at " + worn, "b92", By.PLAYER, Double.NaN, 15, () -> b92(1));
            goes(HurtTableCheck.kit(worn), "ten charges of a B92 at " + worn, "b92", By.PLAYER, Double.NaN, 15, () -> b92(10));
            goes(HurtTableCheck.kit(worn), "another's B92 cocked too often at " + worn, "b92_overload", By.PLAYER, Double.NaN, 15, () -> overload(HurtTableCheck.gunner));
            goes(HurtTableCheck.kit(worn), "one's own B92 cocked too often at " + worn, "b92_overload", By.SELF, Double.NaN, 15, () -> overload(HurtTableCheck.target));
            //?}
        }
        goes(bare, "grenade_schrab", "grenade_schrab", By.PLAYER, once("grenade_schrab"), 30,
                () -> grenade(EnumGrenadeShell.NUKE, EnumGrenadeFilling.SCHRAB, null, gunner));

        steps.add(() -> HurtTableCheck.keys(Map.of("balance", "ntm")));
        steps.add(() -> {
            begin(bare);
            block(com.hbm.blocks.ModBlocks.MINE_AP.get());
        });
        rest(4);
        steps.add(() -> check("ntm: a mine hurts and nothing is told", LOSSES.isEmpty() && lost() > 0, "lost " + lost() + ", " + told()));
        rest(25);
        for (boolean ufo : new boolean[]{false, true}) {
            steps.add(() -> {
                begin(t51);
                if (ufo) ufo();
                else creeper(false, false);
            });
            rest(4);
            steps.add(() -> {
                check("ntm: " + (ufo ? "a UFO shot down" : "a Nuclear Creeper") + " hurts past the cap and nothing is told", LOSSES.isEmpty() && lost() > 17.05, "lost " + lost() + ", " + told());
                tidy();
            });
            rest(25);
        }
        mobsBeside("ntm");
        //? if >=26 {
        for (boolean overload : new boolean[]{false, true}) {
            steps.add(() -> {
                begin(bare);
                if (overload) overload(HurtTableCheck.gunner);
                else b92(1);
            });
            rest(15);
            steps.add(() -> {
                check("ntm: a B92" + (overload ? " cocked too often" : "") + " hurts past the cap and nothing is told", LOSSES.isEmpty() && lost() > 17.05, "lost " + lost() + ", " + told());
                tidy();
            });
            rest(25);
        }
        //?}
        for (var g : List.of(FATMAN, FOLLY)) {
            steps.add(() -> {
                begin(bare);
                afar(g);
            });
            rest(15);
            steps.add(() -> {
                check("ntm: " + g.name() + " hurts past the cap and nothing is told", LOSSES.isEmpty() && lost() > 17.05, "lost " + lost() + ", " + told());
                tidy();
            });
            rest(25);
        }
        steps.add(BlastCheck::noStronger);
        pauses(bare, "ntm: ", false);
    }
}
