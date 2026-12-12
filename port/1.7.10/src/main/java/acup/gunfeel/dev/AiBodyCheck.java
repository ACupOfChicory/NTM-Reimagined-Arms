package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.entity.mob.EntityDummy;
import com.hbm.entity.mob.EntityFBI;

import acup.gunfeel.CoreServices;
import acup.gunfeel.EntityBody;
import acup.gunfeel.PosLong;
import acup.gunfeel.ai.AiMoveControl;
import acup.gunfeel.ai.AiNavigator;
import acup.gunfeel.ai.Stance;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BodyControl;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

/**
 * An AI mob's body in a running server (the AI's legs, 1.7.10-ai-body.md section 7): NTM's test dummy and FBI agent
 * with the mod's navigation and legs walk paths given through BodyControl: straight at a walk's pace, round a corner
 * through each cell's middle, backwards facing away; lie down and get up; the navigation refuses a path of another's.
 */
public final class AiBodyCheck {
    private static final Logger LOG = LogManager.getLogger("AiBodyCheck");
    private static final int Y = 210;

    private final WorldServer level;
    private final BodyControl control = CoreServices.load(BodyControl.class, BodyControl.MISSING);
    private final List<String> wrong = new ArrayList<>();
    private int x0, z0;

    private AiBodyCheck(WorldServer level) {
        this.level = level;
    }

    public static void run(MinecraftServer server) {
        AiBodyCheck c = new AiBodyCheck(server.worldServerForDimension(0));
        c.x0 = c.level.getSpawnPoint().posX + 40;
        c.z0 = c.level.getSpawnPoint().posZ;
        c.floor(c.x0 - 3, c.z0 - 3, c.x0 + 24, c.z0 + 24);
        c.straight(new EntityDummy(c.level), c.z0);
        c.straight(new EntityFBI(c.level), c.z0 + 4);
        c.corner(new EntityDummy(c.level));
        c.backwards(new EntityDummy(c.level));
        c.stances(new EntityDummy(c.level));
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("; ", c.wrong));
    }

    private void floor(int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                level.setBlock(x, Y - 1, z, Blocks.stone);
                for (int y = Y; y < Y + 3; y++) level.setBlockToAir(x, y, z);
            }
    }

    private Body put(EntityLiving mob, double x, double z, float yaw) {
        mob.setLocationAndAngles(x, Y, z, yaw, 0F);
        // NTM's dummy walks at 0.1; the AI spawns it at 0.25 (26.2's AiSpawn)
        if (mob instanceof EntityDummy) mob.getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.25D);
        level.spawnEntityInWorld(mob);
        mob.tasks.taskEntries.clear();
        mob.targetTasks.taskEntries.clear();
        AiMoveControl.fit(mob);
        if (!(mob.getMoveHelper() instanceof AiMoveControl)) wrong.add(name(mob) + " legs not the mod's");
        if (!(mob.getNavigator() instanceof AiNavigator)) wrong.add(name(mob) + " navigation not the mod's");
        return EntityBody.of(mob);
    }

    private static String name(EntityLiving mob) {
        return mob.getClass().getSimpleName();
    }

    private int walk(EntityLiving mob, Body b, long[] cells) {
        if (!control.walk(b, cells, true, 1.0)) wrong.add(name(mob) + " walk refused");
        int ticks = 0;
        for (; ticks < 300 && !control.done(b); ticks++) {
            mob.onUpdate();
        }
        if (!control.done(b)) wrong.add(name(mob) + " path not done in 300 ticks");
        return ticks;
    }

    /** 12 cells east: there, at the walk's pace */
    private void straight(EntityLiving mob, int z) {
        Body b = put(mob, x0 + 0.5, z + 0.5, -90F);
        long[] cells = new long[13];
        for (int i = 0; i <= 12; i++) cells[i] = PosLong.block(x0 + i, Y, z);
        // the pace once under way: 10 ticks, then 10 more measured
        control.walk(b, cells, true, 1.0);
        for (int i = 0; i < 10; i++) mob.onUpdate();
        double from = mob.posX;
        for (int i = 0; i < 10; i++) mob.onUpdate();
        double pace = (mob.posX - from) / 10, sp = mob.getAIMoveSpeed();
        int ticks = walk(mob, b, cells);
        double dx = mob.posX - (x0 + 0.5);
        LOG.info("{} straight: {} blocks of 12, {} ticks more, pace {} blocks a tick (speed {})", name(mob), f(dx), ticks, f(pace),
                f(sp));
        if (dx < 11) wrong.add(name(mob) + " straight: " + f(dx) + " of 12");
        // 26.2's pace on flat ground for a speed under 1: 0.98 s^2 / 0.454 blocks a tick
        double want = 0.98 * sp * sp / 0.454;
        if (Math.abs(pace - want) > want * 0.05) wrong.add(name(mob) + " straight: pace " + f(pace) + ", 26.2's " + f(want));
        // the same cells again: on from where it is, not from the first
        control.walk(b, cells, true, 1.0);
        if (!control.done(b) && control.pathNext(b) == 0) wrong.add(name(mob) + " walked again from the first node");
        control.stop(b);
        mob.setDead();
    }

    /** an L: 6 east, then 6 south, by the middle of the corner cell */
    private void corner(EntityLiving mob) {
        Body b = put(mob, x0 + 0.5, z0 + 10.5, -90F);
        List<Long> c = new ArrayList<>();
        for (int i = 0; i <= 6; i++) c.add(PosLong.block(x0 + i, Y, z0 + 10));
        for (int i = 1; i <= 6; i++) c.add(PosLong.block(x0 + 6, Y, z0 + 10 + i));
        long[] cells = c.stream().mapToLong(Long::longValue).toArray();
        // the corner's middle: (x0 + 6.5, z0 + 10.5)
        double[] near = { Double.MAX_VALUE };
        if (!control.walk(b, cells, true, 1.0)) wrong.add("corner: walk refused");
        for (int i = 0; i < 300 && !control.done(b); i++) {
            mob.onUpdate();
            double dx = mob.posX - (x0 + 6.5), dz = mob.posZ - (z0 + 10.5);
            near[0] = Math.min(near[0], Math.sqrt(dx * dx + dz * dz));
        }
        double ex = mob.posX - (x0 + 6.5), ez = mob.posZ - (z0 + 16.5);
        LOG.info("corner: nearest the corner's middle {}, end off by {}", f(near[0]), f(Math.sqrt(ex * ex + ez * ez)));
        if (near[0] > 0.45) wrong.add("corner cut: " + f(near[0]) + " from its middle");
        if (ex * ex + ez * ez > 1) wrong.add("corner: not at the end");
        mob.setDead();
    }

    /** facing west, it walks east: backwards, its yaw kept */
    private void backwards(EntityLiving mob) {
        Body b = put(mob, x0 + 0.5, z0 + 20.5, 90F);
        long[] cells = new long[9];
        for (int i = 0; i <= 8; i++) cells[i] = PosLong.block(x0 + i, Y, z0 + 20);
        control.walk(b, cells, true, 1.0);
        int ticks = 0;
        for (; ticks < 300 && !control.done(b); ticks++) {
            control.face(b, 90F);
            mob.onUpdate();
        }
        double dx = mob.posX - (x0 + 0.5);
        LOG.info("backwards: {} blocks of 8 in {} ticks, yaw {}", f(dx), ticks, f(mob.rotationYaw));
        if (dx < 7) wrong.add("backwards: " + f(dx) + " of 8");
        if (Math.abs(net.minecraft.util.MathHelper.wrapAngleTo180_float(mob.rotationYaw - 90F)) > 1) wrong.add("backwards: yaw " + mob.rotationYaw);
        // another's path refused (NTM's FBI sets one every tick)
        if (mob.getNavigator().setPath(new PathEntity(new PathPoint[] { new PathPoint(x0, Y, z0) }), 1.0)) wrong.add("another's path taken");
        mob.setDead();
    }

    private void stances(EntityLiving mob) {
        Body b = put(mob, x0 + 10.5, z0 + 20.5, 0F);
        float h = mob.height;
        control.stance(b, Stance.PRONE);
        if (b.stance() != Stance.PRONE || mob.height >= h) wrong.add("prone: stance " + b.stance() + ", height " + mob.height + " of " + h);
        control.stance(b, Stance.STAND);
        if (b.stance() != Stance.STAND || Math.abs(mob.height - h) > 1E-3F) wrong.add("stand: stance " + b.stance() + ", height " + mob.height + " of " + h);
        mob.setDead();
    }

    private static String f(double v) {
        return String.format(java.util.Locale.ROOT, "%.3f", v);
    }
}
