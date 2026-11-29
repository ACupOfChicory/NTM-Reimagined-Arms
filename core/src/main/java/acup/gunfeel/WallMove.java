package acup.gunfeel;

public final class WallMove {
    // the gun at a wall (GunAtWall): how far in, eased toward the rays' share, and its muzzle lowered by a fire key or aiming
    float wall, wallLow, wallPitch;

    public void reset(long now, long last) {
        // the gun out of the hands (no apply for a while): the wall's pose starts over
        if (last != 0 && now - last > 200_000_000L) wall = wallPitch = wallLow = 0F;
    }
    public void step(float wallTo, float dt, boolean firing, float aiming, float in, float out, float lower) {
        wall = WalkSprintBase.toward(wall, wallTo, dt / in, dt / out);
        wallLow = WalkSprintBase.approach(wallLow, firing || aiming >= 0.05F, dt, lower, out);
    }
    public void rest() { wall = wallPitch = 0F; }
    public float wallBack(float back, float aiming) {
        return back * (1F - Math.clamp(aiming, 0F, 1F));
    }
    public void pitch(float pitchTo, float maxPitch, float dt, float in, float out) {
        float rate = maxPitch * dt;
        wallPitch = WalkSprintBase.toward(wallPitch, pitchTo, rate / in, rate / out);
    }
}
