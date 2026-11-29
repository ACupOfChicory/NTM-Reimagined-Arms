package acup.gunfeel.ai;

/** The server's pose as read by the animator; times are the level's game ticks. */
public interface AiPoseView extends LeanPose {
    byte arms();
    byte action();
    int actionTick();
    short actionTicks();
    byte alert();
}
