package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiMoveControl;
import acup.gunfeel.ai.AiNavigator;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BodyControl;
import acup.gunfeel.smoke.SmokeSight;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.potion.Potion;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.Vec3;

/**
 * What core does to a body in 1.7.10 (26.2: EntityBodyControl): each method the game's call on the entity, a mob's
 * navigation (PathNavigate), its legs (EntityMoveHelper, the mod's AiMoveControl for an AI mob) and its look
 * (EntityLookHelper).
 */
final class EntityBodyControl implements BodyControl {
    @Override
    public void removeEffect(Body b, int which) {
        ((EntityLivingBase) EntityBody.entity(b)).removePotionEffect(switch (which) {
            case Body.EFFECT_REGENERATION -> Potion.regeneration.id;
            case Body.EFFECT_RESISTANCE -> Potion.resistance.id;
            default -> throw new IllegalArgumentException("no effect " + which);
        });
    }

    /** 1.7.10 has no action bar: the line goes to the player's chat */
    @Override
    public void tellBar(Body b, String key, int arg) {
        if (EntityBody.entity(b) instanceof EntityPlayerMP sp) sp.addChatMessage(new ChatComponentTranslation(key, arg));
    }

    private static EntityLiving mob(Body b) {
        return (EntityLiving) EntityBody.entity(b);
    }

    @Override
    public void stance(Body b, byte stance) {
        Stances.take((EntityLivingBase) EntityBody.entity(b), stance);
    }

    @Override
    public void stanceBox(Body b, byte stance, double[] out) {
        b.typeBox(out);
        out[4] = out[1] + b.height(stance);
    }

    @Override
    public void speed(Body b, double modifier) {
        mob(b).getNavigator().setSpeed(modifier);
    }

    @Override
    public void stop(Body b) {
        mob(b).getNavigator().clearPathEntity();
    }

    @Override
    public boolean done(Body b) {
        return mob(b).getNavigator().noPath();
    }

    @Override
    public boolean walk(Body b, long[] cells, boolean reached, double modifier) {
        EntityLiving mob = mob(b);
        PathPoint[] points = new PathPoint[cells.length];
        for (int i = 0; i < cells.length; i++) {
            int x = PosLong.blockX(cells[i]), y = PosLong.blockY(cells[i]), z = PosLong.blockZ(cells[i]);
            // 26.2's trimPath: a node on a cauldron one up
            if (mob.worldObj.getBlock(x, y, z) == Blocks.cauldron) y++;
            points[i] = new PathPoint(x, y, z);
        }
        // (1.7.10's path has no "reached": a path is walked to its last point either way)
        PathEntity p = new PathEntity(points);
        return mob.getNavigator() instanceof AiNavigator n ? n.walk(p, modifier) : mob.getNavigator().setPath(p, modifier);
    }

    @Override
    public int pathNext(Body b) {
        PathEntity p = mob(b).getNavigator().getPath();
        return p == null ? 0 : p.getCurrentPathIndex();
    }

    @Override
    public @Nullable Object path(Body b) {
        return mob(b).getNavigator().getPath();
    }

    @Override
    public boolean pathDone(Object path) {
        return ((PathEntity) path).isFinished();
    }

    @Override
    public int pathIndex(Object path) {
        return ((PathEntity) path).getCurrentPathIndex();
    }

    @Override
    public int pathSize(Object path) {
        return ((PathEntity) path).getCurrentPathLength();
    }

    @Override
    public long pathCell(Object path, int i) {
        PathPoint p = ((PathEntity) path).getPathPointFromIndex(i);
        return PosLong.block(p.xCoord, p.yCoord, p.zCoord);
    }

    /**
     * 26.2's hasLineOfSight: eyes to eyes, the blocks' collision boxes in the way (grass and flowers not), fluids seen
     * through, 128 blocks at most, another world never (1.7.10's canEntityBeSeen stops at grass); thick smoke hides
     * (MixinSmokeSight)
     */
    @Override
    public boolean sees(Body from, Body to) {
        if (!(EntityBody.entity(from) instanceof EntityLivingBase l))
            throw new IllegalArgumentException("BodyControl.sees: from a living body only, not " + EntityBody.entity(from).getClass().getSimpleName());
        Entity t = EntityBody.entity(to);
        if (t.worldObj != l.worldObj) return false;
        double[] a = new double[3], c = new double[3];
        from.eye(a);
        to.eye(c);
        double dx = c[0] - a[0], dy = c[1] - a[1], dz = c[2] - a[2];
        if (dx * dx + dy * dy + dz * dz > 128.0D * 128.0D) return false;
        return l.worldObj.func_147447_a(Vec3.createVectorHelper(a[0], a[1], a[2]), Vec3.createVectorHelper(c[0], c[1], c[2]), false, true, false) == null
                && !SmokeSight.hides(l, t, c[1]);
    }

    @Override
    public void want(Body b, double x, double y, double z, double modifier) {
        mob(b).getMoveHelper().setMoveTo(x, y, z, modifier);
    }

    @Override
    public boolean stuck(Body b) {
        return mob(b).getMoveHelper() instanceof AiMoveControl legs && legs.stuck();
    }

    @Override
    public void yRot(Body b, float v) {
        EntityBody.entity(b).rotationYaw = v;
    }

    @Override
    public void yHeadRot(Body b, float v) {
        if (EntityBody.entity(b) instanceof EntityLivingBase l) l.rotationYawHead = v;
    }

    @Override
    public void yBodyRot(Body b, float v) {
        ((EntityLivingBase) EntityBody.entity(b)).renderYawOffset = v;
    }

    @Override
    public void xRot(Body b, float v) {
        EntityBody.entity(b).rotationPitch = v;
    }

    @Override
    public void face(Body b, float yaw) {
        if (mob(b).getMoveHelper() instanceof AiMoveControl legs) legs.face(yaw);
    }

    @Override
    public boolean turned(Body b) {
        return mob(b).getMoveHelper() instanceof AiMoveControl legs && legs.turned();
    }

    @Override
    public void lookAt(Body b, double x, double y, double z, float yMax, float xMax) {
        mob(b).getLookHelper().setLookPosition(x, y, z, yMax, xMax);
    }

    @Override
    public void snap(Body b, double x, double y, double z, float yRot, float xRot) {
        Entity e = EntityBody.entity(b);
        // (setLocationAndAngles sets the place a tick ago to the same, as 26.2's snapTo)
        e.setLocationAndAngles(x, y + e.yOffset - e.ySize, z, yRot, xRot);
    }

    @Override
    public void place(Body b, double x, double y, double z) {
        Entity e = EntityBody.entity(b);
        e.setPosition(x, y + e.yOffset - e.ySize, z);
    }

    @Override
    public void oldPosAndRot(Body b) {
        Entity e = EntityBody.entity(b);
        e.prevPosX = e.lastTickPosX = e.posX;
        e.prevPosY = e.lastTickPosY = e.posY;
        e.prevPosZ = e.lastTickPosZ = e.posZ;
        e.prevRotationYaw = e.rotationYaw;
        e.prevRotationPitch = e.rotationPitch;
    }
}
