package acup.gunfeel.ai;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockLadder;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityMoveHelper;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * An AI mob's legs as a player's (26.2: AiMoveControl; the plain part is core's AiLegs): 26.2's MoveControl walk (not
 * 1.7.10's: that turns 30 degrees a tick and jumps at anything higher within a block), and then: it keeps facing where it is told and steps on its way sideways or back, it is stuck after jumping
 * where it stood, its input in water is a player's, and on a ladder it climbs and goes down the shaft's middle.
 */
public final class AiMoveControl extends EntityMoveHelper {
    /** core's legs: what it faces, when it is stuck, its step, its input in water, what it does on a ladder */
    final AiLegs legs = new AiLegs();
    private final EntityLiving mob;
    // the game's are private: the wanted place and pace kept here (setMoveTo), as EntityMoveHelper keeps them
    private double wantedX, wantedY, wantedZ, speed;

    AiMoveControl(EntityLiving mob) {
        super(mob);
        this.mob = mob;
        wantedX = mob.posX;
        wantedY = mob.posY;
        wantedZ = mob.posZ;
    }

    /**
     * the mod's navigation, legs and jump put in the mob, its step 26.2's, and the game's newer AI on for it (NTM's
     * test dummy has the old)
     */
    public static void fit(EntityLiving mob) {
        AiMob m = (AiMob) mob;
        m.gunfeel$setAi(true);
        mob.stepHeight = 0.6F;
        if (!(mob.getNavigator() instanceof AiNavigator)) m.gunfeel$setNavigator(new AiNavigator(mob, mob.worldObj));
        if (!(mob.getMoveHelper() instanceof AiMoveControl)) m.gunfeel$setMoveHelper(new AiMoveControl(mob));
        if (mob.getJumpHelper().getClass() == net.minecraft.entity.ai.EntityJumpHelper.class) m.gunfeel$setJumpHelper(new AiJumpControl(mob));
    }

    /** face this way this tick, walking or not (from the mob's goal, before the control ticks) */
    public void face(float yaw) {
        legs.face(yaw);
    }

    /** stuck jumping a while ago: it faces its path now (the gunner does not turn its body to the aim) */
    public boolean turned() {
        return legs.turned(mob.ticksExisted);
    }

    /** stuck since asked last (the mover looks for another way), and clears it */
    public boolean stuck() {
        return legs.stuck();
    }

    /** 26.2's MoveControl.Operation, the states its legs go through (1.7.10's own has none: it walks while told) */
    private enum Operation { WAIT, MOVE_TO, JUMPING }

    private Operation operation = Operation.WAIT;

    @Override
    public boolean isUpdating() {
        return operation == Operation.MOVE_TO;
    }

    @Override
    public double getSpeed() {
        return speed;
    }

    /** 26.2's setWantedPosition: a jump under way goes on */
    @Override
    public void setMoveTo(double x, double y, double z, double speed) {
        wantedX = x;
        wantedY = y;
        wantedZ = z;
        this.speed = speed;
        if (operation != Operation.JUMPING) operation = Operation.MOVE_TO;
    }

    @Override
    public void onUpdateMoveHelper() {
        boolean walks = operation == Operation.MOVE_TO, jumps = operation == Operation.JUMPING;
        legs(walks, jumps);
        if (walks || jumps) {
            inWater();
            ladder();
        }
    }

    private void legs(boolean walks, boolean jumps) {
        boolean keep = legs.takeFacing() && !turned() && (walks || jumps && AiLegs.steerJumps);
        // the game sets no sideways step for a mob, and never takes one back
        mob.moveStrafing = 0F;
        walk();
        // on its feet in a ladder's cell, its way on off it beside, not up: the game jumps a mob out of any block with a
        // shape it stands in, the ladder's too (it rose, slid back on to its floor and again). It walks off as on the
        // ground (not in water: there the jump is its float up)
        if (operation == Operation.JUMPING && !jumps && mob.onGround && climbable() && wantedY - mob.posY <= mob.stepHeight && !mob.isInWater()
                && mob.getJumpHelper() instanceof AiJumpControl j) {
            j.cancel();
            operation = Operation.WAIT;
        }
        if (operation == Operation.JUMPING && !jumps) legs.jumped(mob.ticksExisted, mob.posX, mob.posZ);
        // jumping, the game pushes it the way its body faces: facing away from its path that took it off the step, and
        // it jumped again and again where it stood. On to the wanted place instead, as a player jumps holding the keys
        if (jumps && !keep && AiLegs.steerJumps && operation == Operation.JUMPING) {
            steer(mob.rotationYaw);
            return;
        }
        if (!keep) return;
        mob.rotationYaw = legs.faceYaw();
        steer(legs.faceYaw());
    }

    /**
     * 26.2's MoveControl.tick, its walk: turned at most 90 degrees a tick to the wanted place, at its pace; a jump when
     * the place is over a step up within a block (or the mob's width), or the feet are in a block whose top is over them
     * that is no door or fence
     */
    private void walk() {
        if (operation == Operation.MOVE_TO) {
            operation = Operation.WAIT;
            double dx = wantedX - mob.posX, dz = wantedZ - mob.posZ, dy = wantedY - mob.posY;
            if (dx * dx + dy * dy + dz * dz < 2.500000277905201E-7D) {
                mob.setMoveForward(0F);
                return;
            }
            float yaw = (float) (Math.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
            float turn = MathHelper.wrapAngleTo180_float(yaw - mob.rotationYaw);
            mob.rotationYaw += Math.max(-90F, Math.min(90F, turn));
            mob.setAIMoveSpeed(pace());
            if (dy > mob.stepHeight && dx * dx + dz * dz < Math.max(1.0F, mob.width) || inBlock()) {
                mob.getJumpHelper().setJumping();
                operation = Operation.JUMPING;
            }
        } else if (operation == Operation.JUMPING) {
            mob.setAIMoveSpeed(pace());
            if (mob.onGround || mob.isInWater() || mob.handleLavaMovement()) operation = Operation.WAIT;
        } else {
            mob.setMoveForward(0F);
        }
    }

    private float pace() {
        return (float) (speed * mob.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue());
    }

    /** the feet in a block with a collision box whose top is over them, no door or fence (26.2's MoveControl) */
    private boolean inBlock() {
        int x = MathHelper.floor_double(mob.posX), y = MathHelper.floor_double(mob.posY), z = MathHelper.floor_double(mob.posZ);
        Block b = mob.worldObj.getBlock(x, y, z);
        if (b instanceof BlockDoor || b instanceof BlockFence) return false;
        AxisAlignedBB box = b.getCollisionBoundingBoxFromPool(mob.worldObj, x, y, z);
        return box != null && mob.posY < box.maxY;
    }

    /** the step towards the wanted place, as forward and sideways from where it faces (core's AiLegs.steer) */
    private void steer(float yaw) {
        if (!legs.steer(mob.posX, mob.posZ, wantedX, wantedZ, yaw, mob.getAIMoveSpeed())) return;
        mob.setMoveForward(legs.zza);
        mob.moveStrafing = legs.xxa;
    }

    /**
     * in water its input is a player's (core's AiLegs.waterScale); 1.7.10 swims a mob with the newer AI by 0.04 of its
     * input a tick, a player by 0.02: half of it
     */
    private void inWater() {
        if (!mob.isInWater()) return;
        double k = AiLegs.waterScale(mob.moveStrafing, mob.moveForward, speed) * 0.5;
        if (Double.isNaN(k)) return;
        mob.moveStrafing = (float) (mob.moveStrafing * k);
        mob.setMoveForward((float) (mob.moveForward * k));
    }

    /**
     * the feet's cell is climbed: a ladder, or an open hatch over one (not Forge's isLivingOnLadder: with its
     * fullBoundingBoxLadders a mob beside a ladder is on it)
     */
    private boolean climbable() {
        int x = MathHelper.floor_double(mob.posX), y = MathHelper.floor_double(mob.boundingBox.minY), z = MathHelper.floor_double(mob.posZ);
        return mob.worldObj.getBlock(x, y, z).isLadder(mob.worldObj, x, y, z, mob) || hatch(mob.worldObj, x, y, z);
    }

    /**
     * an open vanilla trapdoor with a ladder under it on the same side, climbed as the ladder (26.2's rule; NTM's own
     * trapdoor answers isLadder itself). An open hatch of side meta & 3 stands where a ladder of meta (meta & 3) + 2 does
     */
    public static boolean hatch(World w, int x, int y, int z) {
        if (!(w.getBlock(x, y, z) instanceof BlockTrapDoor)) return false;
        int meta = w.getBlockMetadata(x, y, z);
        return BlockTrapDoor.func_150118_d(meta) && w.getBlock(x, y - 1, z) instanceof BlockLadder
                && w.getBlockMetadata(x, y - 1, z) == (meta & 3) + 2;
    }

    /**
     * On a ladder with the next point of its way well over or under it: no step on (a mob pushing into the shaft's wall
     * climbs, as a player holding a key against it), kept to the middle of the shaft; down it slides, up it climbs at
     * the game's pace on a ladder (core's AiLegs.ladder; 1.7.10 climbs only against a wall, so the climb is set here).
     */
    /**
     * a tick's climb up a ladder, 26.2's: (0.2 - 0.08) x 0.98. 1.7.10 climbs only against a wall, and takes gravity after
     * the move: what is written here is what the tick moves by. Down it lets go: the ladder's clamp gives 0.15 as 26.2's
     */
    private static final double CLIMB = (0.2D - 0.08D) * 0.98D;

    private void ladder() {
        if (!climbable()) return;
        int bx = MathHelper.floor_double(mob.posX), bz = MathHelper.floor_double(mob.posZ);
        double dy = wantedY - mob.posY;
        PathEntity path = mob.getNavigator().getPath();
        PathPoint next = path == null || path.isFinished() ? null : path.getPathPointFromIndex(path.getCurrentPathIndex());
        boolean column = next != null && next.xCoord == bx && next.zCoord == bz;
        if (column) {
            int i = path.getCurrentPathIndex();
            boolean after = i + 1 < path.getCurrentPathLength();
            int afterY = after ? path.getPathPointFromIndex(i + 1).yCoord : 0;
            if (AiLegs.upAtRung(mob.posY, next.yCoord, after, afterY) || AiLegs.downAtRung(mob.posY, next.yCoord, after, afterY)) {
                path.incrementPathIndex();
                next = path.getPathPointFromIndex(path.getCurrentPathIndex());
                dy = next.yCoord - mob.posY;
                column = next.xCoord == bx && next.zCoord == bz;
            }
        }
        int act = AiLegs.ladder(dy, column, mob.onGround, mob.stepHeight);
        if (act == AiLegs.LADDER_WALK) return;
        if (act == AiLegs.LADDER_JUMP) {
            // (26.2 climbs a ladder jumping on it; 1.7.10 only against a wall: the climb set here)
            if (mob.onGround) mob.getJumpHelper().setJumping();
            else mob.motionY = CLIMB;
            return;
        }
        mob.moveStrafing = 0F;
        mob.setMoveForward(0F);
        mob.setAIMoveSpeed(0F);
        mob.motionX = AiLegs.toMiddle(bx + 0.5 - mob.posX);
        mob.motionZ = AiLegs.toMiddle(bz + 0.5 - mob.posZ);
        if (dy > 0) mob.motionY = CLIMB;
    }
}
