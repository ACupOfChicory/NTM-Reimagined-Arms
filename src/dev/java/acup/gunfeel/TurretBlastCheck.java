package acup.gunfeel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import com.hbm.blockentity.turret.TurretBaseNTBlockEntity;
import com.hbm.blockentity.turret.TurretChekhovBlockEntity;
import com.hbm.blockentity.turret.TurretFritzBlockEntity;
import com.hbm.blockentity.turret.TurretJeremyBlockEntity;
import com.hbm.blockentity.turret.TurretMaxwellBlockEntity;
import com.hbm.blockentity.turret.TurretRichardBlockEntity;
import com.hbm.blockentity.turret.TurretTauonBlockEntity;
import com.hbm.blocks.ModBlocks;
import com.hbm.entity.ModEntities;
import com.hbm.entity.mob.FBIEntity;
import com.hbm.entity.projectile.ArtilleryRocketEntity;
import com.hbm.entity.projectile.ArtilleryShellEntity;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactoryAccelerator;
import com.hbm.items.weapon.sedna.factory.XFactoryRocket;
import com.hbm.items.weapon.sedna.factory.XFactoryTurret;

import acup.gunfeel.ai.AiLeanBase;
import acup.gunfeel.ai.Stance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * What the turrets do to a mob whose body is known (an FBI agent, its pose put here as a leaning bot's is:
 * a server with no client has no pose of its own, and a check without one never sees the parts), on a dedicated server
 * (a dev run only: ./gradlew runCheckTurretBlast -PnoAssets, 26.2 and 1.21.1). -Dntmgunfeel.checkTurretBlast=file.
 * Jeremy's shells, Richard's rocket, the artillery's shell and the HIMARS's rocket go off before the mob, behind it, on
 * top of it, and the rocket at its head and at its legs. Each twice, blastParts as it is and off (NTM's own damage): the
 * health taken is to be the same, and no part's multiplier on it (the damage after HeadDamage is the one before it).
 * Then a player's rocket: that one still goes by the parts.
 *
 * <p>After the blasts, the turrets' own hits: a Chekhov's bullet and Jeremy's APFSDS at the head and at the legs, the
 * Tauon and the Maxwell at the agent side-on (their beam meets an arm), and the Fritz's flame and burning. No part's
 * multiplier on them, and a bullet's hit is NTM's own number for it, the head's bonus of NTM's round and all. A player's
 * same bullet still goes by the parts. Then what a player's client says it hit, on a skin's outer layer too
 * (SkinLayerCheck), and last the rubber slug (RubberCheck). Exit 1 if something is not so.
 */
public final class TurretBlastCheck {
    public static final String PROPERTY = "ntmgunfeel.checkTurretBlast";
    private static final int Y = 150;
    private static final Vec3 AT = new Vec3(4.5, Y, 4.5);
    /** a shot has this long to come and hurt, and its last hurt this long to be over */
    private static final int WAIT = 200, REST = 25, BURN = 200;

    /** an agent that burns: NTM's own is proof against fire, and the Fritz's flame would do nothing to it */
    private static final class Agent extends FBIEntity {
        Agent(ServerLevel level) {
            super(ModEntities.FBI.get(), level);
        }

        @Override
        public boolean fireImmune() {
            return false;
        }
    }

    /** {@code turret}: whose blast it is, a turret's or a player's */
    private record Shot(String what, boolean turret, Supplier<Entity> make) {
    }

    private static final List<Shot> SHOTS = new ArrayList<>();
    /**
     * A hit past the blasts: {@code fire} is called each tick till the agent is hurt, or, {@code burns}, for a time, with
     * the ticks since the first; {@code side}: the agent stands side-on to it
     */
    private record Hit(String what, boolean turret, boolean side, boolean burns, IntConsumer fire) {
    }

    private static final List<Hit> HITS = new ArrayList<>();
    private static final List<String> OUT = new ArrayList<>();
    private static ServerLevel level;
    private static FBIEntity agent;
    private static boolean failed;
    private static int tick, step, hit, fired, hurtAt;
    private static float before, after, lost, real, multiplier, came, wanted;
    private static boolean side, turretsDone, skinDone;

    private TurretBlastCheck() {
    }

    public static void registerIfAsked() {
        String file = System.getProperty(PROPERTY);
        if (file == null || file.isBlank()) return;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, LivingIncomingDamageEvent.class, e -> {
            if (e.getEntity() == agent) came = e.getAmount();
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingDamageEvent.Pre.class, e -> {
            if (e.getEntity() == agent) before += e.getNewDamage();
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDamageEvent.Pre.class, e -> {
            if (e.getEntity() == agent) after += e.getNewDamage();
        });
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, started -> {
            level = started.getServer().overworld();
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced(x, z, true);
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                try {
                    if (!turretsDone) {
                        turretsDone = step();
                        if (turretsDone) agent.discard();
                        return;
                    }
                    if (!skinDone && !(skinDone = SkinLayerCheck.step(level, AT, TurretBlastCheck::judge))) return;
                    if (!RubberCheck.step(level, TurretBlastCheck::judge)) return;
                } catch (Throwable ex) {
                    failed = true;
                    OUT.add("FAIL\tcrashed: " + ex);
                    for (StackTraceElement s : ex.getStackTrace()) OUT.add("    at " + s);
                }
                OUT.add(failed ? "SOME FAILED" : "ALL OK");
                finish(file, failed ? 1 : 0);
            });
        });
    }

    private static void finish(String file, int code) {
        try {
            Path f = Path.of(file);
            Files.createDirectories(f.getParent());
            Files.write(f, OUT);
        } catch (IOException ex) {
            ex.printStackTrace();
            code = 1;
        }
        OUT.forEach(System.out::println);
        Runtime.getRuntime().halt(code);
    }

    private static void judge(boolean ok, String what) {
        OUT.add((ok ? "PASS\t" : "FAIL\t") + what);
        if (!ok) failed = true;
    }

    private static void plan() {
        var jeremy = new TurretJeremyBlockEntity(new BlockPos(0, Y + 40, 0), ModBlocks.TURRET_JEREMY.get().defaultBlockState());
        var richard = new TurretRichardBlockEntity(new BlockPos(0, Y + 40, 0), ModBlocks.TURRET_RICHARD.get().defaultBlockState());
        BulletConfig rocket = null;
        for (BulletConfig c : XFactoryRocket.rocket_ml) if (rocket == null && c.onImpact == XFactoryRocket.LAMBDA_STANDARD_EXPLODE) rocket = c;
        if (rocket == null) throw new IllegalStateException("no rocket that only blows up");
        BulletConfig he = rocket;
        Vec3 front = AT.add(0, 0, 1.4), behind = AT.add(0.4, 0, -1.6);
        for (var at : List.of(front, behind)) {
            String where = at == front ? " before it" : " behind it";
            // (a shell that strikes the mob itself hurts it as a bullet too, which is no blast)
            SHOTS.add(new Shot("Jeremy's shell" + where, true, () -> down(jeremy, XFactoryTurret.shell_normal, at)));
            SHOTS.add(new Shot("Jeremy's explosive shell" + where, true, () -> down(jeremy, XFactoryTurret.shell_explosive, at)));
            SHOTS.add(new Shot("Richard's rocket" + where, true, () -> down(richard, he, at)));
            SHOTS.add(new Shot("the artillery's shell" + where, true, () -> shell(at)));
            SHOTS.add(new Shot("the HIMARS's rocket" + where, true, () -> missile(at)));
        }
        SHOTS.add(new Shot("Richard's rocket on top of it", true, () -> down(richard, he, AT)));
        SHOTS.add(new Shot("the artillery's shell on top of it", true, () -> shell(AT)));
        SHOTS.add(new Shot("the HIMARS's rocket on top of it", true, () -> missile(AT)));
        SHOTS.add(new Shot("Richard's rocket at its head", true, () -> bullet(richard, he, AT.add(0, 1.7, 7), 180F, 0F)));
        SHOTS.add(new Shot("Richard's rocket at its legs", true, () -> bullet(richard, he, AT.add(0, 0.4, 7), 180F, 0F)));
        SHOTS.add(new Shot("a player's rocket before it", false, () -> {
            var b = down(null, he, front);
            b.setThrower(FakePlayerFactory.getMinecraft(level));
            return b;
        }));

        var chekhov = new TurretChekhovBlockEntity(new BlockPos(0, Y + 40, 0), ModBlocks.TURRET_CHEKHOV.get().defaultBlockState());
        for (boolean head : new boolean[] {true, false}) {
            String where = head ? " at its head" : " at its legs";
            HITS.add(new Hit("a Chekhov's bullet" + where, true, false, false, t -> strike(t, chekhov, XFactory50.bmg50_fmj, head)));
            HITS.add(new Hit("Jeremy's APFSDS" + where, true, false, false, t -> strike(t, jeremy, XFactoryTurret.shell_ap, head)));
            HITS.add(new Hit("a player's bullet" + where, false, false, false, t -> strike(t, null, XFactory50.bmg50_fmj, head)));
        }
        var tauon = beside(new TurretTauonBlockEntity(new BlockPos(4, Y, -1), ModBlocks.TURRET_TAUON.get().defaultBlockState()));
        // aside of the Tauon: a turret's housing stops a beam
        var maxwell = beside(new TurretMaxwellBlockEntity(new BlockPos(1, Y, -1), ModBlocks.TURRET_MAXWELL.get().defaultBlockState()));
        var fritz = new TurretFritzBlockEntity(new BlockPos(4, Y, 0), ModBlocks.TURRET_FRITZ.get().defaultBlockState());
        beside(fritz);
        HITS.add(new Hit("the Tauon's beam", true, true, false, t -> {
            tauon.setItem(1, XFactoryAccelerator.tau_uranium.ammoStack().copyWithCount(64));
            fire(tauon);
        }));
        HITS.add(new Hit("the Maxwell's beam", true, true, false, t -> fire(maxwell)));
        HITS.add(new Hit("the Fritz's flame", true, true, true, t -> {
            fritz.tank.setTankType(diesel());
            fritz.tank.setFill(fritz.tank.getMaxFill());
            fire(fritz);
        }));
    }

    // a turret that shoots by itself: it is in no block of the world, only ticked here
    private static <T extends TurretBaseNTBlockEntity> T beside(T turret) {
        turret.setLevel(level);
        return turret;
    }

    private static void fire(TurretBaseNTBlockEntity turret) {
        turret.isOn = true;
        turret.targetMobs = true;
        turret.setPower(turret.getMaxPower());
        turret.target = agent;
        turret.tickServer();
    }

    private static Fluid diesel() {
        for (var e : BuiltInRegistries.FLUID.entrySet()) if (e.getKey().toString().endsWith("hbm:diesel]")) return e.getValue();
        throw new IllegalStateException("no diesel");
    }

    // one bullet, level, at the head's or the shins' height
    private static void strike(int t, TurretBaseNTBlockEntity turret, BulletConfig round, boolean head) {
        if (t != 0) return;
        var b = bullet(turret, round, AT.add(0.05, head ? 1.65 : 0.3, 7), 180F, 0F);
        if (turret == null) b.setThrower(FakePlayerFactory.getMinecraft(level));
        // NTM's own head by the height: the top two head heights of the box
        wanted = b.damage * (head && round.headshotMult > 1F ? round.headshotMult : 1F);
        level.addFreshEntity(b);
    }

    private static BulletBaseMK4Entity down(TurretBaseNTBlockEntity turret, BulletConfig round, Vec3 at) {
        return bullet(turret, round, at.add(0, 8, 0), 0F, 90F);
    }

    static BulletBaseMK4Entity bullet(TurretBaseNTBlockEntity turret, BulletConfig round, Vec3 from, float yaw, float pitch) {
        // (NTM takes radians here, up as plus)
        var b = new BulletBaseMK4Entity(level, round, 30F, 0F, (float) Math.toRadians(yaw), (float) -Math.toRadians(pitch));
        move(b, from, b.getYRot(), b.getXRot());
        if (turret != null) BalanceFinal.turretFired(turret, b);
        return b;
    }

    private static Entity shell(Vec3 at) {
        var shell = new ArtilleryShellEntity(ModEntities.ARTILLERY_SHELL.get(), level);
        move(shell, at.add(0, 24, 0), 0, 0);
        shell.setThrowableHeading(0, -1, 0, 2F, 0F);
        shell.setTarget(at.x, at.y, at.z);
        shell.setType(0);
        return shell;
    }

    private static Entity missile(Vec3 at) {
        var rocket = new ArtilleryRocketEntity(ModEntities.HIMARS.get(), level);
        // aslant: NTM's steering has no course for one that flies straight down
        move(rocket, at.add(2, 24, 2), 0, 0);
        rocket.setThrowableHeading(-2, -24, -2, 2F, 0F);
        rocket.setTarget(at.x, at.y, at.z);
        rocket.setType(0);
        return rocket;
    }

    static void move(Entity e, Vec3 to, float yaw, float pitch) {
        //? if >=26 {
        e.snapTo(to.x, to.y, to.z, yaw, pitch);
        //?} else {
        /*e.moveTo(to.x, to.y, to.z, yaw, pitch);
        *///?}
    }

    /** the ground as it was: a shell digs, and leaves things about */
    private static void ground() {
        BlockState stone = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        for (int x = -6; x <= 15; x++) for (int z = -6; z <= 15; z++) for (int y = -3; y <= 5; y++) {
            BlockPos p = new BlockPos(x, Y + y, z);
            BlockState want = y < 0 ? stone : air;
            if (level.getBlockState(p) != want) level.setBlock(p, want, 2);
        }
        for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(-32, Y - 8, -32, 40, Y + 60, 40))) if (e != agent) e.discard();
    }

    /** true: all is done */
    private static boolean step() {
        tick++;
        // the chunks and their entities are loaded
        if (tick < 100) return false;
        if (tick == 100) {
            ground();
            agent = new Agent(level);
            agent.setNoAi(true);
            move(agent, AT, 0, 0);
            agent.getAttribute(Attributes.MAX_HEALTH).setBaseValue(10000);
            level.addFreshEntity(agent);
            plan();
            fired = -1;
            return false;
        }
        lost += agent.getMaxHealth() - agent.getHealth();
        if (lost > 0 && agent.getHealth() < agent.getMaxHealth()) hurtAt = tick;
        agent.setHealth(agent.getMaxHealth());
        agent.setDeltaMovement(Vec3.ZERO);
        agent.clearFire();
        move(agent, AT, side ? 90 : 0, 0);
        agent.setYBodyRot(side ? 90 : 0);
        // (the body turns after the head)
        agent.setYHeadRot(side ? 90 : 0);
        // bare: no armour takes a part of a hit
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) agent.setItemSlot(slot, ItemStack.EMPTY);
        // no client draws it
        ModelHits.put(level, agent, agent.yBodyRot, AiLeanBase.boxes(Stance.STAND, false, 0F, agent.yBodyRot));
        if (tick < 130) return false;
        if (step == 2 * SHOTS.size()) return hits();
        if (fired >= 0) {
            if (hurtAt == 0 ? tick - fired < WAIT : tick - hurtAt < REST) return false;
            done();
            if (step == 2 * SHOTS.size()) {
                BlastParts.stand = null;
                hit = -1;
                return hits();
            }
        }
        ground();
        BlastParts.stand = step % 2 == 0 ? null : Boolean.FALSE;
        lost = before = after = 0;
        hurtAt = 0;
        fired = tick;
        level.addFreshEntity(SHOTS.get(step / 2).make().get());
        return false;
    }

    /** the hits past the blasts, a tick; true: all is done */
    private static boolean hits() {
        if (hit >= 0) {
            Hit h = HITS.get(hit);
            int t = tick - fired;
            boolean over = h.burns ? t >= BURN : hurtAt == 0 ? t >= WAIT : tick - hurtAt >= REST;
            if (!over) {
                if (h.burns ? t < BURN / 2 : hurtAt == 0) h.fire.accept(t);
                return false;
            }
            float m = after / before;
            String numbers = String.format(Locale.ROOT, "%.4f taken, the part's multiplier %.4f", lost, m);
            if (!Float.isNaN(wanted)) numbers += String.format(Locale.ROOT, ", %.4f came in, NTM's %.4f", came, wanted);
            if (h.turret) judge(lost > 0 && Math.abs(m - 1) <= 1e-4F && (Float.isNaN(wanted) || Math.abs(came - wanted) <= 1e-3F * wanted), h.what + ": " + numbers);
            else judge(lost > 0 && Math.abs(m - 1) > 0.01F, h.what + ", by its part: " + numbers);
        }
        if (++hit == HITS.size()) return true;
        ground();
        side = HITS.get(hit).side;
        lost = before = after = 0;
        came = wanted = Float.NaN;
        hurtAt = 0;
        // (it has turned by the next tick)
        fired = tick + 1;
        return false;
    }

    private static void done() {
        Shot shot = SHOTS.get(step / 2);
        if (step++ % 2 == 0) {
            real = lost;
            multiplier = after / before;
            return;
        }
        boolean same = lost > 0 && Math.abs(real - lost) <= 1e-3F * lost, plain = Math.abs(multiplier - 1) <= 1e-4F;
        String numbers = String.format(Locale.ROOT, "%.4f of NTM's %.4f, the parts' multiplier %.4f", real, lost, multiplier);
        if (shot.turret) judge(same && plain, shot.what + ": " + numbers);
        else judge(real > 0 && Math.abs(multiplier - 1) > 0.01F, shot.what + ", by its parts: " + numbers);
    }
}
