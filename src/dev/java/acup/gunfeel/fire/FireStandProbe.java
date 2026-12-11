package acup.gunfeel.fire;

/** The fire as the particle stand meets it (FireStand): on to its probes, FireStreamProbe and FireDripProbe. */
public final class FireStandProbe implements FireStand {
    @Override public void drip(int state, int emitted) { FireDripProbe.sample(state, emitted); }
    @Override public void streamBegin(double dt, float clock) { FireStreamProbe.begin(dt, clock); }
    @Override public boolean streamTaken() { return FireStreamProbe.capture != null; }
    @Override public void streamWalls(FireCubes.Walls walls) {
        var c = FireStreamProbe.capture;
        if (c != null) c.obstacles(walls);
    }
    @Override public void streamBullet(long id) { FireStreamProbe.bullet(id); }
    @Override public void streamDrop(FireStreamDrops.Drop d) { FireStreamProbe.drop(d); }
    @Override public void streamEnded(FireStreamDrops.Drop d) { FireStreamProbe.ended(d); }
    @Override public void streamTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp,
            float seed, float timeScale) {
        FireStreamProbe.tongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, timeScale);
    }
    @Override public void streamRates(long drops, long tongues) { FireStreamProbe.rates(drops, tongues); }
    @Override public void streamFollow(double along, double side, double up) { FireStreamProbe.follow(along, side, up); }
    @Override public void streamEnd() { FireStreamProbe.end(); }
}
