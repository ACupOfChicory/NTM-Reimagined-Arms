package acup.gunfeel;
final class WallMoveOld {
    float wall, wallLow, wallPitch;
    static final class GunAtWall { static float IN, OUT, LOWER, MAX_PITCH; }
    void reset(long now,long last) {
        // the gun out of the hands (no apply for a while): the wall's pose starts over
        if (last != 0 && now - last > 200_000_000L) wall = wallPitch = wallLow = 0F;
    }
    void step(float wallTo,float dt,boolean firing,float aiming) {
        wall = WalkSprintBase.toward(wall, wallTo, dt / GunAtWall.IN, dt / GunAtWall.OUT);
        wallLow = WalkSprintBase.approach(wallLow, firing || aiming >= 0.05F, dt, GunAtWall.LOWER, GunAtWall.OUT);
    }
    void pitch(float pitchTo,float dt) {
        float rate = GunAtWall.MAX_PITCH * dt;
        wallPitch = WalkSprintBase.toward(wallPitch, pitchTo, rate / GunAtWall.IN, rate / GunAtWall.OUT);
    }
}
