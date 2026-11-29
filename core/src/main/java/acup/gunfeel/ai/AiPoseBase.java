package acup.gunfeel.ai;

/** The pose values shared with the client's animator; the synced pose keeps these names too. */
public final class AiPoseBase {
    private AiPoseBase() {
    }

    public static final byte CALM = 0, FIGHT = 1;

    public static final byte STAND = Stance.STAND, CROUCH = Stance.CROUCH, PRONE = Stance.PRONE;
    /** the gun at the chest, aimed where it looks, held up blind over cover, no gun (gestures) */
    public static final byte HOLD = 0, AIM = 1, BLIND = 2, NO_GUN = 3;
    /** waiting beside a doorway to go in: the gun close at the chest, its muzzle up (pose-contract §6) */
    public static final byte STACK = 4;
    public static final byte NONE = PoseAction.NONE, RELOAD = PoseAction.RELOAD, THROW = PoseAction.THROW, SIGNAL_POINT = PoseAction.SIGNAL_POINT,
            SIGNAL_HALT = PoseAction.SIGNAL_HALT, SIGNAL_COME = PoseAction.SIGNAL_COME, SHOT = PoseAction.SHOT;
    /**
     * a slide into cover, a forward roll under fire (AiDash): the whole body, crouched, no shot; only for these
     * actions' ticks the drawn head leaves the eye the server keeps (pose-contract §4)
     */
    public static final byte SLIDE = PoseAction.SLIDE, ROLL = PoseAction.ROLL;
    /** a door pushed open with the free hand (pose-contract §6) */
    public static final byte DOOR = PoseAction.DOOR;

}
