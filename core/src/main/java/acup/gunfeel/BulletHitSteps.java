package acup.gunfeel;

/** Block hit decisions. One scratch and staff are reused on the render thread. */
public final class BulletHitSteps<L, H> {
    public interface Staff<L, H> {
        boolean window(H hit);
        Object glass();
        Object state(L level, H hit);
        boolean enabled();
        boolean air(Object state);
        Object ruleState(L level, H hit, Object state);
        BulletRuleText.Effect effect(Object state);
        void logRule(L level, H hit, Object state, Object rule, BulletRuleText.Effect fx, boolean explosive);
        Object location(H hit);
        double x(Object point);
        double y(Object point);
        double z(Object point);
        int face(H hit);
        int nearest(double x, double y, double z);
        int nx(int face);
        int ny(int face);
        int nz(int face);
        boolean inside(L level, double x, double y, double z);
        Object random(L level);
        GameRandom gameRandom(Object random);
        /** Prepare the version's two points once; emit and spawn reuse them for every particle. */
        void place(H hit, boolean walked, double ax, double ay, double az, double x, double y, double z);
        boolean noTexture(Object state);
        boolean model(Object state);
        Object block(Object state);
        void noteHit(Object state, BulletRuleText.Effect fx);
        boolean full(L level, H hit, Object state);
        Object crumbs(L level, H hit, Object at, double dx, double dy, double dz);
        Object iron();
        Object particle(String id, Object state, H hit);
        void emit(L level, H hit, Object particle, double x, double y, double z, double vx, double vy, double vz);
        void spawn(L level, Object drawn, double x, double y, double z, double vx, double vy, double vz);
        void logParticles(L level, H hit, Object state, int emitted, boolean full, double x, double y, double z, Object at, Object drawn);
        String family(String id, Object random);
        Object blockSound(Object state);
        Object event(String id);
        void play(L level, double x, double y, double z, Object sound, float volume, float pitch, float range);
    }

    private final Staff<L, H> s;
    // the render thread's scratch: where a hit's bits fly (read by every bit), one bit's velocity;
    // each its own, so none overwrites another before its last read
    private final double[] normal = new double[3], out = new double[3], velocity = new double[3];
    public BulletHitSteps(Staff<L, H> staff) { s = staff; }

    public void blockHit(L level, H hit, double dx, double dy, double dz, boolean explosive) {
        // a machine's window (MachineGlass): the sound and crumbs of glass
        // State is read even with effects disabled.
        boolean window = s.window(hit);
        Object state = window ? s.glass() : s.state(level, hit);
        if (!s.enabled()) return;
        if (s.air(state)) return;
        // a cell of an NTM multiblock (the shared multiblock_cell_* blocks): the rules of its machine
        Object rule = window ? state : s.ruleState(level, hit, state);
        BulletRuleText.Effect fx = s.effect(rule);
        s.logRule(level, hit, state, rule, fx, explosive);
        if (fx.empty()) return;
        Object hitAt = s.location(hit);
        double ax = s.x(hitAt), ay = s.y(hitAt), az = s.z(hitAt);
        int face = s.face(hit);
        // a hit inside the block's collision box (a bar of a grate or scaffold, inside its full cube): the crumbs start
        // where the bullet came into the box, else they are stuck inside it
        // (or of the grate in front of it the bullet came through): back along its line until out of every one
        BulletFxBase.normalize(dx, dy, dz, normal);
        double bx = normal[0] * -0.04, by = normal[1] * -0.04, bz = normal[2] * -0.04;
        double px = ax + s.nx(face) * 0.02, py = ay + s.ny(face) * 0.02, pz = az + s.nz(face) * 0.02;
        boolean walked = false;
        for (int i = 0; i < 80 && !window && s.inside(level, px, py, pz); i++) {
            px = px + bx; py = py + by; pz = pz + bz;
            walked = true;
        }
        if (walked) {
            ax = px; ay = py; az = pz;
            face = s.nearest(-dx, -dy, -dz);
        }
        double nx = s.nx(face), ny = s.ny(face), nz = s.nz(face);
        // the bullet's direction bounced off the face, so the bits fly back towards the shooter
        BulletFxBase.out(dx, dy, dz, nx, ny, nz, out);
        Object random = s.random(level);
        GameRandom r = s.gameRandom(random);
        double x = ax + nx * 0.02, y = ay + ny * 0.02, z = az + nz * 0.02;
        s.place(hit, walked, ax, ay, az, x, y, z);
        Object drawn = null;
        boolean looked = false;
        // a block drawn by its renderer (NTM's machines) has no texture for crumbs (the purple and black "missing"
        // squares) or an odd one (its item's icon): crumbs of the colours its model has where the bullet hit
        boolean byRenderer = s.noTexture(state) || !s.model(state);
        if (DustCrumbs.noteHit(s.block(state))) s.noteHit(state, fx);
        // only full blocks give off particles: on grates, scaffold, slabs and the like they got stuck inside the
        // model; the sound stays
        boolean full = window || s.full(level, hit, state);
        int emitted = 0;
        for (BulletRuleText.Particle part : full ? fx.particles() : java.util.Collections.<BulletRuleText.Particle>emptyList()) {
            int count = Config.scaledCount(part.count(), Config.particleScale, r.nextDouble());
            if (part.id().equalsIgnoreCase("block") && byRenderer) {
                if (!looked) {
                    looked = true;
                    drawn = s.crumbs(level, hit, hitAt, dx, dy, dz);
                }
                if (drawn == null) {
                    // no drawn model there: the block's own crumbs after all (no texture for them: steel-grey ones)
                    Object particle = s.particle("block", s.noTexture(state) ? s.iron() : state, hit);
                    for (int i = 0; particle != null && i < count; i++) {
                        BulletFxBase.scatter(out, r, velocity);
                        emitted++;
                        s.emit(level, hit, particle, x, y, z, velocity[0], velocity[1], velocity[2]);
                    }
                }
                if (drawn != null) {
                    for (int i = 0; i < count; i++) {
                        BulletFxBase.scatter(out, r, velocity);
                        emitted++;
                        s.spawn(level, drawn, x, y, z, velocity[0], velocity[1], velocity[2]);
                    }
                }
                continue;
            }
            Object particle = s.particle(part.id(), state, hit);
            if (particle == null) continue;
            for (int i = 0; i < count; i++) {
                emitted++;
                BulletFxBase.scatter(out, r, velocity);
                s.emit(level, hit, particle, x, y, z, velocity[0], velocity[1], velocity[2]);
            }
        }
        s.logParticles(level, hit, state, emitted, full, x, y, z, hitAt, drawn);
        BulletRuleText.Sound sound = fx.sound();
        if (sound == null) return;
        String id = sound.id().equalsIgnoreCase("block") ? "block" : s.family(sound.id(), random);
        Object event = id.equals("block") ? s.blockSound(state) : s.event(id);
        if (event == null) return;
        float volume = BulletFxBase.hitVolume(sound.volume(), explosive);
        if (volume <= 0F) return;
        s.play(level, ax, ay, az, event, volume, BulletFxBase.pitch(sound.pitch(), r), fx.range());
    }
}
