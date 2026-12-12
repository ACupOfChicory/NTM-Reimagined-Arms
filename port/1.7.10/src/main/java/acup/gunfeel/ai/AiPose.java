package acup.gunfeel.ai;

import acup.gunfeel.Net;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * What an AI mob's body does, as the server decides it and every client that sees the mob draws it: its stance, its
 * lean round a corner, what its arms and hands do. The server sets it (the mob's brain), the client only reads it
 * (the pose layer in the model's setRotationAngles). Sent to those who see the mob each time it changes (kind "ai_pose"),
 * and to a player who starts to see it; not every tick, not saved;
 * times are the level's game ticks, so each side works out a transition itself (AiLeanBase.leanFrac). The fields
 * and their values are the agreement with the pose layer (notes: pose-contract), not to be changed one-sided.
 *
 * @param stance      {@link #STAND}, {@link #CROUCH}, {@link #PRONE}
 * @param lean        the lean it goes to, -100 (left) to 100 (right), as seen from the mob
 * @param prevLean    the lean it had got to when {@code lean} changed, the same scale
 * @param leanTick    the game tick {@code lean} changed
 * @param arms        {@link #HOLD}, {@link #AIM}, {@link #BLIND}, {@link #NO_GUN}, {@link #STACK}
 * @param action      {@link #NONE}, {@link #RELOAD}, {@link #THROW}, {@link #SIGNAL_POINT}, {@link #SIGNAL_HALT},
 *                    {@link #SIGNAL_COME}, {@link #SHOT}, {@link #SLIDE}, {@link #ROLL}, {@link #DOOR}
 * @param actionTick  the game tick the action began
 * @param actionTicks how long it lasts (a reload: till NTM's animation ends); 0: as long as its clip
 * @param alert       {@link #CALM} or {@link #FIGHT}: whether it is in a fight (its brain out of its idle mode); the
 *                    pose layer walks it with its gun ready, or strolls with it lowered (pose-contract §5)
 */
public record AiPose(byte stance, byte lean, byte prevLean, int leanTick, byte arms, byte action, int actionTick, short actionTicks,
        byte alert) implements AiPoseView {
    public static final byte CALM = AiPoseBase.CALM, FIGHT = AiPoseBase.FIGHT;

    /** calm */
    public AiPose(byte stance, byte lean, byte prevLean, int leanTick, byte arms, byte action, int actionTick, short actionTicks) {
        this(stance, lean, prevLean, leanTick, arms, action, actionTick, actionTicks, CALM);
    }

    public static final byte STAND = AiPoseBase.STAND, CROUCH = AiPoseBase.CROUCH, PRONE = AiPoseBase.PRONE;
    /** the gun at the chest, aimed where it looks, held up blind over cover, no gun (gestures) */
    public static final byte HOLD = AiPoseBase.HOLD, AIM = AiPoseBase.AIM, BLIND = AiPoseBase.BLIND, NO_GUN = AiPoseBase.NO_GUN;
    /** waiting beside a doorway to go in: the gun close at the chest, its muzzle up (pose-contract §6) */
    public static final byte STACK = AiPoseBase.STACK;
    public static final byte NONE = AiPoseBase.NONE, RELOAD = AiPoseBase.RELOAD, THROW = AiPoseBase.THROW, SIGNAL_POINT = AiPoseBase.SIGNAL_POINT,
            SIGNAL_HALT = AiPoseBase.SIGNAL_HALT, SIGNAL_COME = AiPoseBase.SIGNAL_COME, SHOT = AiPoseBase.SHOT;
    /**
     * a slide into cover, a forward roll under fire (AiDash): the whole body, crouched, no shot; only for these
     * actions' ticks the drawn head leaves the eye the server keeps (pose-contract §4)
     */
    public static final byte SLIDE = AiPoseBase.SLIDE, ROLL = AiPoseBase.ROLL;
    /** a door pushed open with the free hand (pose-contract §6) */
    public static final byte DOOR = AiPoseBase.DOOR;

    public static final AiPose IDLE = new AiPose(STAND, (byte) 0, (byte) 0, 0, HOLD, NONE, 0, (short) 0);

    /**
     * server -> client: the pose of a mob the player sees (26.2: a synced attachment; 1.7.10's DataWatcher has few free
     * ids and no types of a mod's own)
     */
    public static final Net.Kind<Sent> KIND = Net.toClient("ai_pose", (s, out) -> {
        AiPose p = s.pose;
        out.writeVarIntToBuffer(s.id);
        out.writeByte(p.stance);
        out.writeByte(p.lean);
        out.writeByte(p.prevLean);
        out.writeVarIntToBuffer(p.leanTick);
        out.writeByte(p.arms);
        out.writeByte(p.action);
        out.writeVarIntToBuffer(p.actionTick);
        out.writeShort(p.actionTicks);
        out.writeByte(p.alert);
    }, in -> new Sent(in.readVarIntFromBuffer(), new AiPose(in.readByte(), in.readByte(), in.readByte(), in.readVarIntFromBuffer(), in.readByte(),
            in.readByte(), in.readVarIntFromBuffer(), in.readShort(), in.readByte())), s -> Client.took(s));

    /** a mob's pose on the wire: the mob by its id */
    public record Sent(int id, AiPose pose) {
    }

    /** the mob's pose; standing with nothing on for any that has none (any mob not under the AI), either side */
    public static AiPose of(EntityLivingBase e) {
        AiPose p = e instanceof AiMob m ? m.gunfeel$pose() : null;
        return p == null ? IDLE : p;
    }

    /** the server: the pose, sent on only if it changed */
    static void set(EntityLivingBase e, AiPose p) {
        if (!(e instanceof AiMob m) || p.equals(of(e))) return;
        m.gunfeel$setPose(p);
        if (!e.worldObj.isRemote) KIND.tracking(e, new Sent(e.getEntityId(), p));
    }

    AiPose withStance(byte s) {
        return s == stance ? this : new AiPose(s, lean, prevLean, leanTick, arms, action, actionTick, actionTicks, alert);
    }

    AiPose withArms(byte a) {
        return a == arms ? this : new AiPose(stance, lean, prevLean, leanTick, a, action, actionTick, actionTicks, alert);
    }

    /**
     * A new lean to go to from this tick on: from where it has got to now (AiLeanBase.leanFrac), not from the old
     * target, so a change halfway does not jump; the same lean stays as it was.
     */
    AiPose withLean(byte l, long now) {
        if (l == lean) return this;
        byte at = (byte) Math.round(AiLeanBase.leanFrac(prevLean(), lean(), leanTick(), now, 0F) * 100F);
        return new AiPose(stance, l, at, (int) now, arms, action, actionTick, actionTicks, alert);
    }

    /** in a fight or calm (CALM, FIGHT) */
    public AiPose withAlert(byte a) {
        return a == alert ? this : new AiPose(stance, lean, prevLean, leanTick, arms, action, actionTick, actionTicks, a);
    }

    /** a new action from this tick on (the same one going on stays as it was) */
    AiPose withAction(byte a, int tick, short ticks) {
        return a == action ? this : new AiPose(stance, lean, prevLean, leanTick, arms, a, tick, ticks, alert);
    }

    public static final class Events {
        // after the packets that make the mob on the player's client
        @SubscribeEvent
        public void seen(PlayerEvent.StartTracking e) {
            if (!(e.target instanceof AiMob m) || !(e.entityPlayer instanceof EntityPlayerMP player)) return;
            AiPose p = m.gunfeel$pose();
            if (p != null) KIND.to(player, new Sent(e.target.getEntityId(), p));
        }
    }

    // the client's classes, loaded with its first packet
    private static final class Client {
        // a mob not there yet: dropped, its StartTracking sends it again. Known as a bot from now on: it turns and walks
        // by the newer AI's rules as on the server
        static void took(Sent s) {
            Minecraft mc = Minecraft.getMinecraft();
            Entity e = mc.theWorld == null ? null : mc.theWorld.getEntityByID(s.id);
            if (!(e instanceof AiMob m)) return;
            m.gunfeel$setPose(s.pose);
            m.gunfeel$setAi(true);
        }
    }
}
