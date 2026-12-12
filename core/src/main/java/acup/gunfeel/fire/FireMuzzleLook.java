package acup.gunfeel.fire;

import acup.gunfeel.GameMath;
import acup.gunfeel.Vec3d;

/**
 * TEMPORARY, the owner's test jar (11-23, on X2233: at the nozzle the stream looked «как струя мочи»; he chose «бери 1,
 * 2 и 3, но чтобы в игре отключить можно было»): the stream's first blocks out of the nozzle, each look on and off and
 * its strength by fuel in F10 (FireTuneScreen), drawn from the drops' own cubes each frame (FireStreamClient.drop).
 * <ol>
 * <li>a fire shell round the jet: its core held white-yellow, and about it, {@link #SHELL_R} blocks out, ragged orange
 * and red fire moving with its drops;
 * <li>colour and brightness: white at the core through orange to dark red at the shell's edge, and its brightness
 * flickering tick by tick ({@link #FLICKER} how much), its tongues there too;
 * <li>ragged edges: cubes in lumps of different sizes (two and three cubes a side), the shell bulging out and pieces
 * of it and of its tongues tearing off ({@link #CHAOS} how much).
 * </ol>
 * (The tongues: most of what is seen there, each living half a second, a drop's cube a frame; on X2233's stand colour
 * and ragged only on the drops and the shell were not to be told from off.)
 * Each on its own: off, the stream is X2233's there. The drops' colour and ragged lumps and the tongues' reach {@link #FULL}
 * blocks out whole and fade to nothing at {@link #TO}; the shell (the owner 12-03: «го оболочку не только у дула, и
 * побольше к ней настроек») runs {@link #SHELL_LEN} blocks (by default the whole stream), fading over its last
 * {@link #SHELL_FADE} share and over each drop's own last share of its life, so it thins out with the stream, not cut.
 * <p>
 * Its cubes go to the {@link FireSpawn} given (26.2: VoxelFire.SIM), its chances from the {@link FireRng} given, its
 * flicker by the fire's clock given; where a tongue starts (the ground under it, a block in the way) the version's.
 */
final class FireMuzzleLook {
    /** On (1) or off (0), and how strong, by fuel. */
    // by fuel: diesel, gas, napalm, balefire; diesel's, gas's and napalm's as the owner tuned them on F10 (12-04, «запеки мои числа огня в код»)
    // (the gas has no shell)
    static final double[] SHELL = {1, 0, 1, 1}, SHELL_R = {0.17, 0.71, 0.1, 0.4}, COLOUR = {1, 1, 1, 1}, FLICKER = {0.5, 0.5, 0.5, 0.5},
            RAGGED = {1, 1, 1, 1}, CHAOS = {0.5, 0.5, 0.5, 0.5};
    /**
     * The shell's cubes' size, its ragged tongues' and the pieces torn off it, times a sixteenth (12-04, the owner at
     * shell_r 0.01: «нужно ещё меньше, всё равно толсто»).
     */
    static final double[] SHELL_SIZE = {0.57, 1, 0.4, 1};
    /** The shell's length (blocks; {@link #LEN_ALL}: the whole stream) and the share of it (and of a drop's life) it fades over. */
    static final double[] SHELL_LEN = {40, 40, 40, 40}, SHELL_FADE = {1, 0.4, 0.4, 0.4};
    static final double LEN_ALL = 40;
    /** The shell's growth past its first block (blocks wider a block out) and its cubes about each drop. */
    static final double[] SHELL_GROW = {0, 0.05, 0.02, 0.05}, SHELL_CUBES = {12, 12, 10, 12};
    /**
     * The code's own shell (as declared, before F10 or the tune file changes the arrays above): the stream's damage
     * edge (FireStreamWidth.shellEdgeOfCode) is by these, the look only by F10's
     */
    static final double[] CODE_SHELL = SHELL.clone(), CODE_SHELL_R = SHELL_R.clone(), CODE_RAGGED = RAGGED.clone(), CODE_CHAOS = CHAOS.clone(),
            CODE_SHELL_SIZE = SHELL_SIZE.clone(), CODE_SHELL_GROW = SHELL_GROW.clone();
    /** Pieces torn off the shell a second a cube (ragged). */
    static final double[] TEAR = {0.9, 0.9, 1, 0.9};
    /** The colour held (0 white, 0.3 orange, 0.7 dark red): the core's and the shell's edge's (colour on), by fuel. */
    static final double[] CORE = {0.06, 0.06, 0.06, 0.06}, EDGE = {0.68, 0.68, 0.68, 0.68};
    /** The drops' and tongues' looks whole this far out (blocks), fading to nothing at TO. */
    static final double FULL = 1.5, TO = 2.5;
    /** The shell's colour without the colour look (orange); with it its middle this far from the core to the edge. */
    static final float SHELL_HELD = 0.3F, MIDDLE = 0.39F;

    /** This frame's seconds (FireStreamClient): pieces torn off as often a second at any frame rate. */
    static float dt = 1 / 60F;

    /**
     * The shells' cubes a frame of all streams at most (12-03: ten bots' streams were 61 000 cubes, most of them their
     * shells, the frame half the Bob's): past it each drop's shell has as many fewer, a stream alone keeps all of its.
     */
    static final int SHELL_BUDGET = 6000;
    // the share of its shell's cubes a drop has this frame (by the last frame's) and the cubes the shells wanted so far
    private static float budget = 1F;
    private static double shellWant;

    /** A frame of the streams begins: the shells' share by the drops of the last. */
    static void frame() {
        budget = shellWant <= SHELL_BUDGET ? 1F : (float) (SHELL_BUDGET / shellWant);
        shellWant = 0;
    }

    private FireMuzzleLook() {
    }

    // a share 0..1 of the stream's looks this far out
    static float share(double out) {
        if (out >= TO) return 0F;
        return out <= FULL ? 1F : (float) ((TO - out) / (TO - FULL));
    }

    // the brightness flicker now for a gun (-1..1, a new one each tick)
    static float flicker(int owner, int fuel, float clock) {
        if (COLOUR[fuel] < 0.5) return 0F;
        long tick = (long) Math.floor(clock * 20F);
        return (float) (FLICKER[fuel] * (hash(owner, (int) tick, 7) * 2 - 1));
    }

    /**
     * A drop's own cube's colour held, its looks on it: the core white-yellow (shell), white at the line to dark red off
     * it, brighter or darker each tick (colour).
     */
    static float held(FireStreamDrops.Drop d, float held, float clock) {
        float f = share(d.out);
        if (f <= 0F) return held;
        int fuel = d.fuel;
        float h = held;
        if (SHELL[fuel] >= 0.5 || COLOUR[fuel] >= 0.5) h += ((float) CORE[fuel] - h) * f;
        if (COLOUR[fuel] >= 0.5) {
            double r = d.position.distanceTo(d.line) / Math.max(1e-3, SHELL_R[fuel]);
            h += (float) ((EDGE[fuel] - CORE[fuel]) * Math.min(1, r * r)) * f;
            h -= 0.08F * flicker(d.owner, fuel, clock) * f;
        }
        return Math.clamp(h, 0F, 0.95F);
    }

    /** The drop's own cube drawn in a lump of its size (ragged), or alone. */
    static void cube(FireSpawn cubes, FireStreamDrops.Drop d, int ramp, float day, float held) {
        Vec3d p = d.position;
        int size = RAGGED[d.fuel] >= 0.5 && share(d.out) > 0F ? lump(d.fuel, hash(d.id, 0, 11)) : 1;
        lump(cubes, p.x(), p.y(), p.z(), size, ramp, day, held);
    }

    /**
     * The shell's share 0..1 about a drop: whole to its length's last {@link #SHELL_FADE} share, then fading to none at
     * its length (the whole stream: no end), and as the drop nears its own end the same share of its life.
     */
    static float shellShare(FireStreamDrops.Drop d) {
        int fuel = d.fuel;
        double fade = SHELL_FADE[fuel], len = SHELL_LEN[fuel], s = 1;
        if (len < LEN_ALL) {
            if (d.out >= len) return 0F;
            double from = len * (1 - fade);
            if (d.out > from) s = (len - d.out) / (len - from);
        }
        if (fade > 0 && d.life > 0 && d.life < Double.MAX_VALUE) s = Math.min(s, (1 - d.age / d.life) / fade);
        return (float) Math.clamp(s, 0, 1);
    }

    /** The shell's cubes about a drop this frame (and pieces of it torn off). */
    static void shell(FireSpawn cubes, FireRng rng, float clock, FireStreamDrops.Drop d, int ramp, float day) {
        int fuel = d.fuel;
        if (d.id < 0 || SHELL[fuel] < 0.5) return;
        float f = shellShare(d);
        if (f <= 0F) return;
        float fl = flicker(d.owner, fuel, clock);
        boolean ragged = RAGGED[fuel] >= 0.5;
        double chaos = ragged ? CHAOS[fuel] : 0, tear = ragged ? TEAR[fuel] : 0;
        // fewer where it fades, more in a bright tick (and with many streams, the budget's share: the rest by chance)
        double want = SHELL_CUBES[fuel] * f * (1F + 0.5F * fl);
        shellWant += want;
        want *= budget;
        int n = budget < 1F ? (int) want + (rng.next() < want % 1 ? 1 : 0) : (int) Math.round(want);
        if (n <= 0) return;
        // across its way: two ways at right angles to it
        Vec3d a = d.axis.lengthSqr() < 1e-9 ? new Vec3d(1, 0, 0) : d.axis.normalize();
        Vec3d u = Math.abs(a.y()) > 0.9 ? new Vec3d(1, 0, 0).cross(a).normalize() : new Vec3d(0, 1, 0).cross(a).normalize(), w = a.cross(u);
        // the shell out from near the jet at the nozzle to its whole width a block out, and wider on by its growth
        double wide = SHELL_R[fuel] + SHELL_GROW[fuel] * Math.max(0, d.out - 1), r0 = wide - SHELL_R[fuel] * 0.7 * (1 - Math.min(1, d.out)), t = clock;
        float core = (float) CORE[fuel], edge = (float) EDGE[fuel], middle = core + (edge - core) * MIDDLE;
        // (far off one in lod² of its cubes kept, bigger, the rest shrunk away: FireLod)
        float lod = FireLod.size(FireLod.SHELL, d.position.x(), d.position.y(), d.position.z()), small = (float) SHELL_SIZE[fuel];
        for (int i = 0; i < n; i++) {
            float kept = FireLod.held(lod, hash(d.id, i, 5));
            if (kept <= 0F) continue;
            double turn = 2 * Math.PI * hash(d.id, i, 1), r = r0 * (0.7 + 0.3 * hash(d.id, i, 2));
            // bulges going round it (ragged)
            // (the game's sine table: four per cube, 6 000 cubes a frame under many streams)
            if (chaos > 0) r *= 1 + chaos * 0.7 * (0.5 * GameMath.sin((float) (5 * turn + t * 9 + d.owner)) + 0.5 * GameMath.sin((float) (3 * turn - t * 13 + i)));
            double along = (hash(d.id, i, 3) - 0.5) * 0.15, c = GameMath.cos((float) turn) * r, s = GameMath.sin((float) turn) * r;
            double x = d.line.x() + u.x() * c + w.x() * s + a.x() * along, y = d.line.y() + u.y() * c + w.y() * s + a.y() * along, z = d.line.z() + u.z() * c + w.z() * s + a.z() * along;
            float rr = (float) Math.min(1, r / Math.max(1e-3, wide));
            float held = COLOUR[fuel] >= 0.5 ? middle + (edge - middle) * rr * rr - 0.08F * fl : SHELL_HELD;
            int size = chaos > 0 ? lump(fuel, hash(d.id, i, 4)) : 1;
            lump(cubes, x, y, z, size * small * kept, ramp, day, Math.clamp(held, 0F, 0.95F));
            // a piece torn off: on its own, flying out from the jet, burning out
            if (tear > 0 && r > 1e-6 && rng.next() < tear * f * dt) {
                double out = 1.5 + rng.next();
                if (cubes.spawn(x, y, z, (float) ((u.x() * c + w.x() * s) / r * out + d.velocity.x() * 0.2), (float) ((u.y() * c + w.y() * s) / r * out + d.velocity.y() * 0.2),
                        (float) ((u.z() * c + w.z() * s) / r * out + d.velocity.z() * 0.2), rng.range(0.2F, 0.45F), y - 1, ramp, rng.next(), 1F, day))
                    cubes.sized(small * lod);
            }
        }
    }

    /** Whether a tongue this far out by the nozzle takes its looks (colour or ragged on): else the client's as before. */
    static boolean onTongues(int fuel, double out) {
        return share(out) > 0F && (COLOUR[fuel] >= 0.5 || RAGGED[fuel] >= 0.5);
    }

    /**
     * A tongue by the nozzle with its looks (FireStreamClient.puff's, one): colour, its colour from orange by the core to
     * dark red flying off aside (the drops' core white-yellow), whiter in a bright tick and redder in a dark one; ragged,
     * in a lump of its size, and torn off now and then, flung aside out of the jet. From {@code p} (the version's: jittered
     * about the drop, {@code calm} 0.05 blocks, not through a block), {@code floor} the ground under it; {@code r} the
     * stream's chances, on from the jitter's; {@code probe} the stand's, or null.
     */
    /** The stand's look at each tongue born (FireStreamProbe.tongue). */
    interface Probe {
        void tongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float timeScale);
    }

    static void tongue(FireSpawn cubes, FireRng r, float clock, Vec3d p, double floor, int fuel, int ramp, Vec3d v, float day, float calm, double out, int owner,
            Probe probe) {
        float f = share(out);
        float side = 0.6F * calm;
        float sx = r.range(-side, side), sz = r.range(-side, side);
        float vx = (float) v.x() * 0.2F + sx, vy = (float) v.y() * 0.2F + r.range(0, calm), vz = (float) v.z() * 0.2F + sz;
        float life = r.range(0.3F, 0.7F), seed = r.next() * 100;
        // (far off bigger and fewer: FireLod)
        float size = FireLod.thin(FireLod.STREAM, p.x(), p.y(), p.z(), r);
        if (size == 0F) return;
        if (RAGGED[fuel] >= 0.5) {
            double chaos = CHAOS[fuel];
            size *= lump(fuel, r.next() * (1F / Math.max(f, 1e-3F))) * (float) SHELL_SIZE[fuel];
            // torn off: flung aside out of the jet, burning out sooner
            if (r.next() < 0.5 * chaos * f) {
                double turn = r.next() * 2 * Math.PI, fling = 1.5 + 2 * r.next();
                vx += (float) (Math.cos(turn) * fling);
                vz += (float) (Math.sin(turn) * fling);
                vy += (float) (0.5 * fling * r.next());
                life *= 0.6F;
            }
        }
        // colour: its tongues from orange by the core to dark red drifting off aside, whiter in a bright tick
        float from = 0F;
        if (COLOUR[fuel] >= 0.5) {
            float fl = flicker(owner, fuel, clock), off = side > 0F ? (float) Math.min(1, Math.sqrt(sx * sx + sz * sz) / side) : 0F;
            from = Math.clamp(f * (0.25F + 0.35F * off - 0.3F * fl), 0F, 0.8F);
        }
        // the lump one cube that big (12-03: a 3-lump was 27 cubes moving as one)
        cubes.sized(cubes.spawnTongueFrom(p.x(), p.y(), p.z(), vx, vy, vz, life, floor, ramp, seed, day, from), size);
        if (probe != null) probe.tongue(p.x(), p.y(), p.z(), vx, vy, vz, life, floor, ramp, seed, 1F);
    }

    // a lump's size (cubes a side) for a share 0..1: one; two and three as the chaos grows
    private static int lump(int fuel, float h) {
        double chaos = CHAOS[fuel];
        if (h < 0.12 * chaos) return 3;
        if (h < 0.4 * chaos) return 2;
        return 1;
    }

    // a lump size cubes a side about a point (one cube that big, as bright as its size³: FireCubes.size), held at a
    // colour, drawn this frame
    private static void lump(FireSpawn cubes, double x, double y, double z, float size, int ramp, float day, float held) {
        cubes.sized(cubes.spawn(x, y, z, 0F, 0F, 0F, 1F, y - 1, ramp, 0F, 0F, day, Math.max(held, 1e-3F)), size);
    }

    // 0..1 from three numbers
    static float hash(long a, int b, int c) {
        long h = a * 0x9E3779B97F4A7C15L + b * 0xC2B2AE3D27D4EB4FL + c * 0x165667B19E3779F9L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 40) / (float) (1L << 24);
    }
}
