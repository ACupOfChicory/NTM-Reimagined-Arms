package acup.ntmarms.fire;

/**
 * TEMPORARY, the owner's test jar (12-03: «пусть добавит разных партиклов амбиентных для этого а то всеравно чот не
 * то»): what flies off the stream along its way, each on and off and how much by fuel in F10 (FireTuneScreen's second
 * page), from each drop each frame (FireStreamClient.drop):
 * <ul>
 * <li>sparks: single cubes flung out and up fast, white-hot, gone in a few tenths of a second;
 * <li>embers: orange cubes drifting up and aside, darkening over a second or two;
 * <li>smoke: the game's smoke rising over the stream (sooty fuels' thick);
 * <li>burning drips: cubes of fuel falling off it and burning where they land.
 * </ul>
 * (A heat haze needs a shader of its own, and more lights flickered (FireLight's eight): neither is here.)
 * Its cubes go to the {@link FireSpawn} given, the game's smoke to the {@link Smoke} given (on 26.2 the fire's cubes and
 * the client's level), its chances from the {@link FireRng} given.
 */
final class FireAmbient {
    /** On (1) or off (0), and how much (times {@link #RATE}), by fuel. */
    static final double[] SPARKS = {1, 1, 1, 1}, SPARKS_N = {1, 0.6, 1, 1}, EMBERS = {1, 1, 1, 1}, EMBERS_N = {1, 0.5, 1.2, 1},
            SMOKE = {1, 1, 1, 1}, SMOKE_N = {1.5, 0.3, 1.2, 0.6}, DRIPS = {1, 1, 1, 1}, DRIPS_N = {0.6, 0, 1.5, 0.8};
    /** At ×1 each drop's sparks, embers, smoke, drips a second (about 9 drops a block of the jet). */
    static final double[] RATE = {0.5, 0.2, 0.15, 0.08};

    /** A fall's gravity (blocks a second²): the stream's falling drops' (FireStream.FALL). */
    static final float FALL = 8F;

    /** The game's smoke particle at a point: thick (sooty fuels') or thin. */
    interface Smoke {
        void smoke(boolean thick, double x, double y, double z, double vx, double vy, double vz);
    }

    private FireAmbient() {
    }

    /** What flies off a drop this frame ({@link FireMuzzleLook#dt} long); {@code minY} the world's bottom. */
    static void around(FireSpawn cubes, FireRng r, Smoke smoke, double minY, FireStreamDrops.Drop d, int ramp) {
        if (d.id < 0) return;
        int fuel = d.fuel;
        float dt = FireMuzzleLook.dt;
        double share = acup.ntmarms.QualityTable.FIRE_SPARKS.now();
        acup.ntmarms.Vec3d p = d.position, v = d.velocity;
        if (SPARKS[fuel] >= 0.5) for (int i = count(r, SPARKS_N[fuel] * RATE[0] * dt * share); i > 0; i--) {
            double turn = r.next() * 2 * Math.PI, out = r.range(2F, 5F);
            // (far off fewer, a little bigger: FireLod's sparks)
            float lod = FireLod.thin(FireLod.SPARK, p.x(), p.y(), p.z(), r);
            if (lod == 0F) continue;
            if (cubes.spawn(p.x(), p.y(), p.z(), (float) (v.x() * 0.3 + Math.cos(turn) * out), (float) (v.y() * 0.3 + r.range(1F, 3.5F)), (float) (v.z() * 0.3 + Math.sin(turn) * out),
                    r.range(0.15F, 0.4F), p.y() - 3, ramp, r.next() * 100F, 0.2F, d.day)) cubes.sized(true, lod);
        }
        if (EMBERS[fuel] >= 0.5) for (int i = count(r, EMBERS_N[fuel] * RATE[1] * dt * share); i > 0; i--) {
            float lod = FireLod.thin(FireLod.AMBIENT, p.x(), p.y(), p.z(), r);
            if (lod == 0F) continue;
            cubes.sized(cubes.spawnTongueFrom(p.x(), p.y(), p.z(), (float) v.x() * 0.1F + r.range(-0.6F, 0.6F), r.range(0.4F, 1.4F), (float) v.z() * 0.1F + r.range(-0.6F, 0.6F),
                    r.range(1F, 2.2F), p.y() - 3, ramp, r.next() * 100F, d.day, 0.3F), lod);
        }
        if (SMOKE[fuel] >= 0.5) for (int i = count(r, SMOKE_N[fuel] * RATE[2] * dt); i > 0; i--) {
            boolean thick = fuel == FireStreamDrops.DIESEL || fuel == FireStreamDrops.NAPALM;
            smoke.smoke(thick, p.x() + r.range(-0.2F, 0.2F), p.y() + r.range(0.2F, 0.5F), p.z() + r.range(-0.2F, 0.2F), v.x() * 0.01, r.range(0.03F, 0.08F), v.z() * 0.01);
        }
        if (DRIPS[fuel] >= 0.5) for (int i = count(r, DRIPS_N[fuel] * RATE[3] * dt); i > 0; i--) {
            float lod = FireLod.thin(FireLod.AMBIENT, p.x(), p.y(), p.z(), r);
            if (lod == 0F) continue;
            cubes.sized(cubes.spawn(p.x(), p.y(), p.z(), (float) v.x() * 0.3F, (float) v.y() * 0.3F - 1F, (float) v.z() * 0.3F, r.range(0.8F, 1.6F), minY, ramp, r.next() * 100F,
                    FALL, d.day, -FireStreamDrops.HOLD[fuel]), lod);
        }
    }

    // a whole number of them for this many on average (the rest by chance)
    private static int count(FireRng r, double n) {
        if (n <= 0) return 0;
        int k = (int) n;
        return k + (r.next() < n - k ? 1 : 0);
    }
}
