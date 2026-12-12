package acup.gunfeel.ai.client;

import acup.gunfeel.ProneRender;
import acup.gunfeel.ai.AiPose;
import net.minecraft.entity.EntityLivingBase;

/**
 * The entity's reads for the shared animator (26.2: BotAnimator). 1.7.10 keeps no render state: the bot is read as it
 * is drawn (BotRender).
 */
public final class BotAnimator extends BotAnimatorBase {
    static {
        clips(BotClips::get);
        BotGaitOverride.source(BotGaits::own);
    }

    /** the yaw the server sent last, and the ticks left to turn to it (MixinBotYaw) */
    public interface Yaw {
        double gunfeel$newYaw();

        int gunfeel$newSteps();
    }

    /** filled anew by every frame, read only inside it (bots are drawn on the render thread alone) */
    private static final Seen SEEN = new Seen();

    private BotAnimator() {}

    /** Loads the clip reader before a poser asks for a gait; repeated calls do nothing. */
    public static void initialize() {}

    public static Frame frame(EntityLivingBase e, AiPose pose, long gameTime, float partial, boolean crouching) {
        Seen s = SEEN;
        s.tickCount = e.ticksExisted;
        Yaw y = (Yaw) e;
        // the target of the client's turn: the last yaw sent (EntityTracker sends it on a change only)
        s.yRot = y.gunfeel$newSteps() > 0 ? (float) y.gunfeel$newYaw() : e.rotationYaw;
        // 1.7.10 puts the head's yaw on at once when it comes (S19PacketEntityHeadLook): no turn to wait for
        s.headSent = e.rotationYawHead;
        s.yBodyRotO = e.prevRenderYawOffset;
        s.yBodyRot = e.renderYawOffset;
        s.yHeadRotO = e.prevRotationYawHead;
        s.yHeadRot = e.rotationYawHead;
        s.x = e.posX;
        s.xo = e.prevPosX;
        s.z = e.posZ;
        s.zo = e.prevPosZ;
        s.y = e.posY;
        s.yo = e.prevPosY;
        s.id = e.getEntityId();
        s.deltaX = e.motionX;
        s.deltaZ = e.motionZ;
        s.onGround = e.onGround;
        s.inWater = e.isInWater();
        s.inLava = e.handleLavaMovement();
        s.passenger = e.ridingEntity != null;
        // no elytra on 1.7.10
        s.fallFlying = false;
        s.climbing = !s.onGround && !s.inWater && !s.inLava && !s.passenger && e.isOnLadder();
        s.hurtTime = e.hurtTime;
        s.deathTime = e.deathTime;
        s.swimAmount = e instanceof ProneRender.Swim w ? w.gunfeel$swim(partial) : 0F;
        s.positionX = e.prevPosX + (e.posX - e.prevPosX) * partial;
        s.positionY = e.prevPosY + (e.posY - e.prevPosY) * partial;
        s.positionZ = e.prevPosZ + (e.posZ - e.prevPosZ) * partial;
        s.health = e.getHealth();
        s.maxHealth = e.getMaxHealth();
        return frame(e, s, pose, gameTime, partial, crouching);
    }
}
