package acup.gunfeel.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;

/**
 * An AI mob's legs as a player's: walking, it keeps facing where it aims and steps along its path sideways or back,
 * as a player walks with the keys while looking anywhere (and NTM fires a mob's bullet the way its body faces). The
 * game's own control turns a walking mob to its path, at most 90 degrees a tick: a mob made to face its target
 * every tick could never walk away from it, and stood turning on the spot. Running (faster than a walk: a player
 * sprints only ahead) it faces its path, as the game has it; so does a mob with nothing to face this tick.
 */
//? if >=26 {
public final class AiMoveControl extends MoveControl<Mob> {
//?} else {
/*public final class AiMoveControl extends MoveControl {
*///?}
    /** core's legs: what it faces, when it is stuck, its step, its input in water, what it does on a ladder */
    final AiLegs legs = new AiLegs();

    AiMoveControl(Mob mob) {
        super(mob);
    }

    /** face this way this tick, walking or not (from the mob's goal, before the control ticks) */
    public void face(float yaw) {
        legs.face(yaw);
    }

    /** stuck jumping a while ago: it faces its path now (the gunner does not turn its body to the aim) */
    public boolean turned() {
        return legs.turned(mob.tickCount);
    }

    /** stuck since asked last (the mover looks for another way), and clears it */
    public boolean stuck() {
        return legs.stuck();
    }

    @Override
    public void tick() {
        boolean walks = operation == Operation.MOVE_TO, jumps = operation == Operation.JUMPING;
        legs();
        if (walks || jumps) inWater();
        if (walks || jumps) ladder();
    }

    /**
     * On a ladder with the next point of its way well over or under it: no step on (the path's next point may be the
     * cell beside the shaft's foot, and a mob pushing into the shaft's wall on a ladder is lifted up it, as a player
     * holding a key against it), kept to the middle of the shaft; down it slides, up it climbs as a player jumping on it
     * (core's AiLegs.ladder).
     */
    private void ladder() {
        if (!mob.onClimbable()) return;
        double dy = wantedY - mob.getY();
        // the next point a rung straight over or under it: on to it all the way (let go short of it, it slid back)
        var path = mob.getNavigation().getPath();
        BlockPos next = path == null || path.isDone() ? null : path.getNextNodePos();
        boolean column = next != null && next.getX() == mob.getBlockX() && next.getZ() == mob.getBlockZ();
        // up at the rung it went for, or down at the rung it slid to: on to the next point (the game's walk takes the
        // next point only on the ground, or falling past one: up a ladder it kept to the same rung, and a way found
        // from halfway down a long shaft begins at its own rung: held there, it hung in the shaft for good)
        if (column) {
            boolean after = path.getNextNodeIndex() + 1 < path.getNodeCount();
            int afterY = after ? path.getNodePos(path.getNextNodeIndex() + 1).getY() : 0;
            if (AiLegs.upAtRung(mob.getY(), next.getY(), after, afterY) || AiLegs.downAtRung(mob.getY(), next.getY(), after, afterY)) {
                path.advance();
                next = path.getNextNodePos();
                dy = next.getY() - mob.getY();
                column = next.getX() == mob.getBlockX() && next.getZ() == mob.getBlockZ();
            }
        }
        int act = AiLegs.ladder(dy, column, mob.onGround(), mob.maxUpStep());
        if (act == AiLegs.LADDER_WALK) return;
        if (act == AiLegs.LADDER_JUMP) {
            mob.getJumpControl().jump();
            return;
        }
        mob.setXxa(0F);
        mob.setZza(0F);
        mob.setSpeed(0F);
        var v = mob.getDeltaMovement();
        mob.setDeltaMovement(AiLegs.toMiddle(mob.getBlockX() + 0.5 - mob.getX()), v.y, AiLegs.toMiddle(mob.getBlockZ() + 0.5 - mob.getZ()));
        // (the jump control ticks after the legs and sets the jump it was asked for: set straight, it was undone)
        if (dy > 0) mob.getJumpControl().jump();
    }

    private void legs() {
        boolean turned = turned();
        boolean walks = operation == Operation.MOVE_TO, jumps = operation == Operation.JUMPING;
        boolean keep = legs.takeFacing() && !turned && (walks || jumps && AiLegs.steerJumps);
        double wx = wantedX, wz = wantedZ;
        // the game sets sideways steps only for its own strafing, and never takes them back
        if (operation != Operation.STRAFE) mob.setXxa(0F);
        super.tick();
        // on its feet in a ladder's cell, its way on off it beside, not up: the game jumps a mob out of any block with a
        // shape it stands in, the ladder's too, and on the ladder the jump is a climb (it rose, slid back on to its
        // floor and again, in the shaft's column at its foot for good). It walks off as on the ground
        // (not in water: there the jump asked before is its float up, FloatGoal)
        if (operation == Operation.JUMPING && !jumps && mob.onGround() && mob.getInBlockState().is(BlockTags.CLIMBABLE) && wantedY - mob.getY() <= mob.maxUpStep()
                && !mob.isInWater() && mob.getJumpControl() instanceof AiJumpControl j) {
            j.cancel();
            operation = Operation.WAIT;
        }
        if (operation == Operation.JUMPING && !jumps) legs.jumped(mob.tickCount, mob.getX(), mob.getZ());
        // jumping, the game pushes it on the way its body faces: facing away from its path (stepping back up a block
        // while it fires ahead) that took it off the step, and it jumped again and again where it stood. On the way
        // to the wanted place instead, as a player jumps holding the keys
        if (jumps && !keep && AiLegs.steerJumps && operation == Operation.JUMPING) {
            steer(wx, wz, mob.getYRot());
            return;
        }
        if (!keep) return;
        mob.setYRot(legs.faceYaw());
        steer(wx, wz, legs.faceYaw());
    }

    /** in water its input is a player's (core's AiLegs.waterScale) */
    private void inWater() {
        if (!mob.isInWater()) return;
        double k = AiLegs.waterScale(mob.xxa, mob.zza, speedModifier);
        if (Double.isNaN(k)) return;
        mob.setXxa((float) (mob.xxa * k));
        mob.setZza((float) (mob.zza * k));
    }

    /** the step towards the wanted place, as forward and sideways from where it faces (core's AiLegs.steer) */
    private void steer(double wx, double wz, float yaw) {
        if (!legs.steer(mob.getX(), mob.getZ(), wx, wz, yaw, mob.getSpeed())) return;
        mob.setZza(legs.zza);
        mob.setXxa(legs.xxa);
    }
}
