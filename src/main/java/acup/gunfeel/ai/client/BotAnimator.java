package acup.gunfeel.ai.client;

import acup.gunfeel.ai.AiPose;
import net.minecraft.world.entity.LivingEntity;

/** The entity reads for the shared animator; inherited frame types keep the model layer's existing names. */
public final class BotAnimator extends BotAnimatorBase {
    static {
        clips(BotClips::get);
        BotGaitOverride.source(BotGaits::own);
    }

    /** filled anew by every frame, read only inside it: one for each thread that draws bots */
    private static final ThreadLocal<Seen> SEEN = ThreadLocal.withInitial(Seen::new);

    /** Loads the game's sources before a poser or a stand asks for a gait; repeated calls do nothing. */
    public static void initialize() {
    }

    public static Frame frame(LivingEntity e, AiPose pose, long gameTime, float partial, boolean crouching) {
        Seen s = SEEN.get();
        s.tickCount = e.tickCount;
        //? if >=26 {
        s.yRot = e.getInterpolation().yRot();
        //?} else {
        /*s.yRot = e.lerpTargetYRot();
        *///?}
        s.headSent = headSent(e);
        s.yBodyRotO = e.yBodyRotO;
        s.yBodyRot = e.yBodyRot;
        s.yHeadRotO = e.yHeadRotO;
        s.yHeadRot = e.yHeadRot;
        s.x = e.getX();
        s.xo = e.xo;
        s.z = e.getZ();
        s.zo = e.zo;
        s.y = e.getY();
        s.yo = e.yo;
        s.id = e.getId();
        var motion = e.getDeltaMovement();
        s.deltaX = motion.x;
        s.deltaZ = motion.z;
        s.onGround = e.onGround();
        s.inWater = e.isInWater();
        s.inLava = e.isInLava();
        s.passenger = e.isPassenger();
        s.climbing = false;
        s.fallFlying = false;
        if (!s.onGround && !s.inWater && !s.inLava && !s.passenger) {
            s.climbing = e.onClimbable();
            if (!s.climbing) s.fallFlying = e.isFallFlying();
        }
        s.hurtTime = e.hurtTime;
        s.deathTime = e.deathTime;
        s.swimAmount = e.getSwimAmount(partial);
        var at = e.getPosition(partial);
        s.positionX = at.x;
        s.positionY = at.y;
        s.positionZ = at.z;
        s.health = e.getHealth();
        s.maxHealth = e.getMaxHealth();
        return frame(e, s, pose, gameTime, partial, crouching);
    }

    /** the head's yaw the server sent last (the client turns the head to it over three ticks), or the head's own */
    static float headSent(LivingEntity e) {
        var head = (acup.gunfeel.mixin.mc.LivingEntityAccess) e;
        return head.gunfeel$lerpHeadSteps() > 0 ? (float) head.gunfeel$lerpYHeadRot() : e.getYHeadRot();
    }

}
