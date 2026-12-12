package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * An AI mob's navigation: it walks the path core found (PathSearch), as 26.2's PathNavigation follows one, and finds
 * none itself. 1.7.10's PathNavigate cannot: it cuts to the farthest node of the same height in a straight line (round
 * the corners core planned), takes a node within the mob's whole width, follows nothing on a ladder or in a fall, and
 * its fields are private. Only the mod sets its path ({@link #walk}); the mob's own code (NTM's FBI sets one every
 * tick) is refused.
 */
public final class AiNavigator extends PathNavigate implements AiNavigation {
    private final EntityLiving mob;
    private final World level;
    private @Nullable PathEntity path;
    private double speed;
    private int tick;
    // the stuck check (every 100 ticks) and the time spent on the next node
    private int lastStuckCheck;
    private double stuckX, stuckY, stuckZ;
    private int timeoutX = Integer.MIN_VALUE, timeoutY, timeoutZ;
    private long timeoutTimer, lastTimeoutCheck;
    private double timeoutLimit;
    private boolean owned = true;

    AiNavigator(EntityLiving mob, World level) {
        super(mob, level);
        this.mob = mob;
        this.level = level;
    }

    @Override public void gunfeel$setAiOwned(boolean owned) { this.owned = owned; }
    @Override public boolean gunfeel$aiOwned() { return owned; }

    // ---- the game's way in: no search, no path of another's

    @Override public @Nullable PathEntity getPathToXYZ(double x, double y, double z) { return null; }
    @Override public @Nullable PathEntity getPathToEntityLiving(Entity e) { return null; }
    @Override public boolean tryMoveToXYZ(double x, double y, double z, double speed) { return false; }
    @Override public boolean tryMoveToEntityLiving(Entity e, double speed) { return false; }

    @Override
    public boolean setPath(@Nullable PathEntity p, double speed) {
        return !owned && walk(p, speed);
    }

    @Override public @Nullable PathEntity getPath() { return path; }
    @Override public boolean noPath() { return path == null || path.isFinished(); }
    @Override public void clearPathEntity() { path = null; }
    @Override public void setSpeed(double speed) { this.speed = speed; }

    /**
     * 26.2's PathNavigation.moveTo(path, modifier): the same nodes as the path walked keep it and how far it got (its
     * trimPath, a node on a cauldron one up, is EntityBodyControl's, where the path is made)
     */
    public boolean walk(@Nullable PathEntity p, double speed) {
        if (p == null) {
            path = null;
            return false;
        }
        if (!p.isSamePath(path)) path = p;
        if (noPath()) return false;
        this.speed = speed;
        lastStuckCheck = tick;
        stuckX = mob.posX;
        stuckY = surfaceY();
        stuckZ = mob.posZ;
        return true;
    }

    @Override
    public void onUpdateNavigation() {
        tick++;
        if (noPath()) return;
        if (mob.onGround || mob.isInWater() || mob.handleLavaMovement() || mob.isRiding()) {
            follow();
        } else {
            // falling or on a ladder: past the next node's height in its column, on to the one after
            PathPoint n = next();
            if (surfaceY() > n.yCoord && !mob.onGround && MathHelper.floor_double(mob.posX) == n.xCoord && MathHelper.floor_double(mob.posZ) == n.zCoord)
                path.incrementPathIndex();
        }
        if (noPath()) return;
        PathPoint n = next();
        double x = n.xCoord + centre(), z = n.zCoord + centre();
        mob.getMoveHelper().setMoveTo(x, groundY(n), z, speed);
    }

    private PathPoint next() {
        return path.getPathPointFromIndex(path.getCurrentPathIndex());
    }

    /** 26.2's getEntityPosAtNode: a node's middle for the mob's width */
    private double centre() {
        return (int) (mob.width + 1.0F) * 0.5D;
    }

    /** 26.2's GroundPathNavigation.getGroundY: on the floor of the node's cell, its block under's top */
    private double groundY(PathPoint n) {
        int x = n.xCoord, y = n.yCoord - 1, z = n.zCoord;
        Block under = level.getBlock(x, y, z);
        if (under.getMaterial() == Material.air) return n.yCoord;
        AxisAlignedBB box = under.getCollisionBoundingBoxFromPool(level, x, y, z);
        return box == null ? y : box.maxY;
    }

    /** 26.2's getTempMobPos's height: in water the top of the water (16 at most), else the feet rounded */
    private double surfaceY() {
        if (mob.isInWater()) {
            int x = MathHelper.floor_double(mob.posX), z = MathHelper.floor_double(mob.posZ);
            int y = MathHelper.floor_double(mob.boundingBox.minY);
            int top = y;
            for (int i = 0; i < 16 && level.getBlock(x, top, z).getMaterial() == Material.water; i++) top++;
            return top > y ? top - 1 : y;
        }
        return MathHelper.floor_double(mob.boundingBox.minY + 0.5D);
    }

    /** 26.2's followThePath: the next node reached by the mob's middle, or a corner turned; then the stuck checks */
    private void follow() {
        double sy = surfaceY();
        float w = mob.width;
        double near = w > 0.75F ? w / 2.0F : 0.75F - w / 2.0F;
        PathPoint n = next();
        double dx = Math.abs(mob.posX - (n.xCoord + 0.5D)), dy = Math.abs(mob.boundingBox.minY - n.yCoord), dz = Math.abs(mob.posZ - (n.zCoord + 0.5D));
        if (dx < near && dz < near && dy < 1.0D || corner(sy)) path.incrementPathIndex();
        stuck(sy);
    }

    /** 26.2's shouldTargetNextNodeInDirection: near this node, and the one after lies back past it */
    private boolean corner(double sy) {
        int i = path.getCurrentPathIndex();
        if (i + 1 >= path.getCurrentPathLength()) return false;
        PathPoint a = path.getPathPointFromIndex(i), b = path.getPathPointFromIndex(i + 1);
        double ax = a.xCoord + 0.5D - mob.posX, ay = a.yCoord - sy, az = a.zCoord + 0.5D - mob.posZ;
        double la = ax * ax + ay * ay + az * az;
        if (la >= 4.0D) return false;
        double bx = b.xCoord + 0.5D - mob.posX, by = b.yCoord - sy, bz = b.zCoord + 0.5D - mob.posZ;
        double lb = bx * bx + by * by + bz * bz;
        if (!(lb < la) && !(la < 0.5D)) return false;
        double na = Math.sqrt(la), nb = Math.sqrt(lb);
        if (na < 1E-4 || nb < 1E-4) return false;
        return (ax * bx + ay * by + az * bz) / (na * nb) < 0.0D;
    }

    /** 26.2's doStuckDetection: too little way in 100 ticks, or too long on one node: the walk stops */
    private void stuck(double sy) {
        float pace = mob.getAIMoveSpeed();
        if (tick - lastStuckCheck > 100) {
            float f = pace >= 1.0F ? pace : pace * pace;
            float g = f * 100.0F * 0.25F;
            double dx = mob.posX - stuckX, dy = sy - stuckY, dz = mob.posZ - stuckZ;
            if (dx * dx + dy * dy + dz * dz < g * g) clearPathEntity();
            lastStuckCheck = tick;
            stuckX = mob.posX;
            stuckY = sy;
            stuckZ = mob.posZ;
        }
        if (noPath()) return;
        PathPoint n = next();
        long time = level.getTotalWorldTime();
        if (n.xCoord == timeoutX && n.yCoord == timeoutY && n.zCoord == timeoutZ) {
            timeoutTimer += time - lastTimeoutCheck;
        } else {
            timeoutX = n.xCoord;
            timeoutY = n.yCoord;
            timeoutZ = n.zCoord;
            timeoutTimer = 0;
            double dx = n.xCoord + 0.5D - mob.posX, dy = n.yCoord - sy, dz = n.zCoord + 0.5D - mob.posZ;
            timeoutLimit = pace > 0.0F ? Math.sqrt(dx * dx + dy * dy + dz * dz) / pace * 20.0D : 0.0D;
        }
        if (timeoutLimit > 0.0D && timeoutTimer > timeoutLimit * 3.0D) {
            timeoutX = Integer.MIN_VALUE;
            timeoutTimer = 0;
            timeoutLimit = 0.0D;
            clearPathEntity();
        }
        lastTimeoutCheck = time;
    }
}
