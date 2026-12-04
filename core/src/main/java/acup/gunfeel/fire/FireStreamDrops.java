package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import acup.gunfeel.Vec3d;

/**
 * The flamethrowers' stream: the first stream's look (X1741, the owner's demo: its core of nine drops a block held
 * bright, each drop off the stream's line by its fuel's spread times the way flown and its cone, the tongues it sheds,
 * diesel burning out in the air, napalm's pieces breaking off and falling, the pilot tongue, a puff where it ends),
 * laid not on NTM's bullets (each off the line by its own random spread: the stream zigzagged, jumped when the bullet
 * it ran to changed or came late, and was gone near a wall the bullets hit before they were drawn) but on the fuel's
 * own way: fuel let out of the muzzle at a moment flies the bullets' arc (their speed, fall, the gas's rise, their life:
 * FireFlight, as NTM flies them) from where the muzzle was, the way it aimed then.
 * <p>
 * The stream is cut into slices, one a tick of firing; a drop is a slice and its number, let out at its own moment
 * between its slice's and the next one's (the muzzle and aim the gun had then, kept whatever it does after), so where
 * it is, is where its fuel is now: nothing is laid again from one frame to the next, and a bullet seen late changes
 * nothing. It leaves the muzzle and joins the bullets' line within two blocks (NTM lets them out near the eye). Each
 * drop ends where its own way (its line and its place off it, as a bullet's spread) meets a block or a living thing, so
 * some pass a fence's or bars' gaps as some bullets do; all end in water, and at their life's end.
 */
final class FireStreamDrops {
    static final int DIESEL = 0, GAS = 1, NAPALM = 2, BALEFIRE = 3;
    // the first stream's (the demo's AMMO): spread (rad), cone, die (/s past 2 blocks), flames (/s a drop), the colour
    // its core is held at; sticky fuels' pieces break off and fall
    static final float[] SPREAD = {0.02F, 0.05F, 0.004F, 0.004F}, CONE = {0.9F, 0.5F, 0.08F, 0.08F}, DIE = {1.2F, 0F, 0.25F, 0.25F},
            FLAMES = {26F, 34F, 7F, 7F}, HOLD = {0.2F, 0.05F, 0.2F, 0.2F};
    static final boolean[] STICK = {false, false, true, true};
    /** The demo's drops a block of stream (its 180 a second at 20 blocks a second): its tongues go by these. */
    static final int PER_BLOCK = 9;
    // the cone wider than the first stream's (the owner on X2205, 11-20: «слишком тонкая, у всех. У газа особенно»,
    // then «я говорил о конусе, а не об общей ширине»): narrow at the muzzle as it was, opening wider with the way;
    // napalm's and balefire's opening at a steady angle from 3 blocks out (they fly on long after diesel burnt out:
    // the first stream's way of widening would outrun their drops), to about diesel's width 6 to 10 blocks out, a
    // sticky fuel a little narrower (on X2217: «напалмом и balefire как будто ссу тонкой струйкой»)
    static final float[] WIDER = {1.75F, 2F, 9F, 9F};
    /** The cone's height to its width: the gas round (a hot gas's torch, not a sheet), the others the first stream's. */
    static final float[] ROUND = {0.5F, 1F, 0.5F, 0.5F};
    /** Drops a slice has at most (a fast fuel's tick is a long way). */
    static final int MOST = 63;
    /** A slice: a tick of firing, seconds. */
    static final double SLICE = 0.05;
    /** The pilot tongue at the muzzle while firing, a second. */
    static final float PILOT = 60F;
    /**
     * Tongues off the core from the nozzle on, in a cone (the owner 11-21, X2221: «с самого начала, но так же конусом: у
     * начала они почти в струе, а дальше уже норм»): born off the line {@link #NEAR} of the stream's width at the nozzle,
     * growing to all of it at {@link #CALM_TO} blocks, and drifting aside and up {@link #CALM} of the demo's there (the
     * drift it is that took a tongue off a jet that narrow), growing alike. (Born from 1.5 blocks on, across the whole width at once, they looked flames jumping about round the jet;
     * born at the nozzle across its width, in X2218, they made it judder.)
     */
    static final double CALM_TO = 3.0, NEAR = 0.15;
    /** A tongue's drift aside at the nozzle, of the demo's. */
    static final float CALM = 0.2F;

    /** X2223's cone start, blocks out (0.15 s of the first stream at 20 b/s). */
    static final double CONE_FROM = 3.0;

    // TEMPORARY, the owner's test jar (11-21): «чтобы я сам мог в игре настроить как лучше, для каждого топлива отдельно»;
    // set from FireTuneScreen (F10), by fuel; the X2223 values first. Goes once he has his numbers (then constants again).
    // (The tongues' three are off the screen since 11-23 (at their least and most nothing seen changed): X2223's.)
    /** Tongues: their whole width and drift this far out, blocks. */
    static final double[] TUNE_TONGUE_FULL = {CALM_TO, CALM_TO, CALM_TO, CALM_TO};
    /** Tongues: born off the line this share of the stream's width at the nozzle. */
    static final double[] TUNE_TONGUE_NEAR = {NEAR, NEAR, NEAR, NEAR};
    /** Tongues: their drift aside and up at the nozzle, of the demo's (CALM, as a double: as read back from the file). */
    static final double[] TUNE_TONGUE_DRIFT = {0.2, 0.2, 0.2, 0.2};
    // the stream itself (the owner on X2227, 11-23: «все эти слайдеры ничего не изменяют»: the cone's start was scaled to
    // keep its width 6 blocks out, and the tongues' are rare), each on its own, nothing held to another:
    /** The stream: its width at the nozzle and on all its way (twice the drops' spread across it), blocks. */
    static final double[] TUNE_WIDTH = {0, 0, 0, 0};
    /** The stream: begins opening this far out, blocks. */
    static final double[] TUNE_OPEN_FROM = {CONE_FROM, CONE_FROM, CONE_FROM, CONE_FROM};
    /** The stream: how wide it opens, of X2223's opening (0: not at all). */
    static final double[] TUNE_OPEN = {1, 1, 1, 1};

    /**
     * What a drop met: where, and the block's face it met (Minecraft's Direction's 3D value: {@link #DOWN}, {@link #UP},
     * north, south, west, east) or {@link #LIVING}.
     */
    record Hit(Vec3d position, int face) { }

    /** A {@link Hit}'s face: a living thing's box, a block's bottom or top (the sides 2..5: north, south, west, east). */
    static final int LIVING = -1, DOWN = 0, UP = 1;
    // a side face's step out of its block, by its 3D value
    private static final int[] FACE_X = {0, 0, 0, 0, -1, 1}, FACE_Z = {0, 0, -1, 1, 0, 0};

    /** The world and the drawing (the client's; the tests' own). */
    interface World {
        Hit hit(Vec3d from, Vec3d to, int owner);
        boolean wet(Vec3d from, Vec3d to, int fuel);
        /** The sky's share in the light at a place (0 under a roof), times the day's. */
        default float day(Vec3d at) { return 0F; }
        /** A drop of the core this frame (one frame's cube; d is reused). */
        default void drop(Drop d) { }
        /** The demo's puff: tongues off a point, drifting a fifth of the way they were going (b/s). */
        void puff(int fuel, Vec3d at, int count, Vec3d velocity, float day);
        /** The same, their own drift aside and up {@code calm} (0..1) of the demo's: by the nozzle. */
        default void puff(int fuel, Vec3d at, int count, Vec3d velocity, float day, float calm) { puff(fuel, at, count, velocity, day); }
        /** A tongue by the nozzle ({@code out} blocks out, its gun's {@code owner}): the client's with its looks there (FireMuzzleLook). */
        default void tongue(int fuel, Vec3d at, Vec3d velocity, float day, float calm, double out, int owner) { puff(fuel, at, 1, velocity, day, calm); }
        /** A burning piece breaking off and falling (b/s). */
        default void fall(int fuel, Vec3d at, Vec3d velocity, float day) { }
        /** The small tongue at the muzzle while it fires (b/s). */
        default void pilot(Vec3d at, Vec3d velocity, float day) { }
        default void ended(Drop front, Hit hit) { }
    }

    /** Who fires: where its muzzle is and where it aims (now), where its bullets are let out, its fuel and their arc. */
    static final class Emitter {
        final int owner;
        Vec3d muzzle, direction;
        /** Where NTM lets its bullets out (null: the muzzle). */
        Vec3d spawn;
        // the muzzle, aim and bullets' start at the last frame (a slice born between two frames takes what was between)
        Vec3d lastMuzzle, lastDirection, lastSpawn;
        int fuel;
        boolean topaz;
        FireFlight flight;
        boolean firing, remote;
        double lastPacket = -1e9, lastBullet = -1e9, keyedSince = -1;
        long emitted;
        Slice newest;
        double next = Double.NaN;
        Emitter(int owner) { this.owner = owner; }
        double speed() { return flight.speed(); }
        Vec3d spawnOrMuzzle() { return spawn != null ? spawn : muzzle; }
    }

    static final int MUZZLE = 0, AIM = 1, SPAWN = 2;

    /** A tick of firing: let out from its muzzle along its aim at its moment; its drops run to the next slice's. */
    static final class Slice {
        final long id, seed;
        final int owner, fuel, n;
        final boolean topaz;
        final FireFlight flight;
        final double born;
        final Vec3d muzzle, direction;
        // the next slice's moment, and when the emitter stopped (none of its drops let out past that)
        double born1, stop = Double.MAX_VALUE;
        boolean open = true;
        // the gun's muzzle, aim and bullets' start at moments in it: its birth, each frame while it is the newest, its
        // end (the next slice's birth, the stop); a drop let out between two keeps what they were then, whatever the
        // gun does after
        double[] kt = new double[4];
        Vec3d[][] k = new Vec3d[3][4];
        int keys;
        // its line (no spread): swept for water (where all its drops go out) and for the bullets' end (the puff there)
        double checked, end = Double.MAX_VALUE, wet = Double.MAX_VALUE;
        Hit hit;
        // each drop's own way swept up to an age, and the age it met something at
        final double[] dropChecked, dropEnd;
        float carry;
        Slice(long id, int owner, int fuel, boolean topaz, FireFlight flight, double born, Vec3d muzzle, Vec3d direction) {
            this(id, owner, fuel, topaz, flight, born, muzzle, direction, muzzle);
        }
        Slice(long id, int owner, int fuel, boolean topaz, FireFlight flight, double born, Vec3d muzzle, Vec3d direction, Vec3d spawn) {
            this.id = id;
            this.owner = owner;
            this.fuel = fuel;
            this.topaz = topaz;
            this.flight = flight;
            this.born = born;
            this.muzzle = muzzle;
            this.direction = direction;
            seed = id * 0x9E3779B97F4A7C15L + 1;
            n = Math.min(MOST, Math.max(1, (int) Math.round(flight.speed() * SLICE * PER_BLOCK)));
            born1 = born + SLICE;
            dropChecked = new double[n];
            dropEnd = new double[n];
            java.util.Arrays.fill(dropEnd, Double.MAX_VALUE);
            key(born, muzzle, direction, spawn);
        }

        // the gun at a moment of it (later than the last's, or the last's own again)
        void key(double t, Vec3d m, Vec3d d, Vec3d sp) {
            if (keys > 0 && t <= kt[keys - 1]) {
                if (t < kt[keys - 1]) return;
                keys--;
            }
            if (keys == kt.length) {
                kt = java.util.Arrays.copyOf(kt, keys * 2);
                for (int i = 0; i < 3; i++) k[i] = java.util.Arrays.copyOf(k[i], keys * 2);
            }
            kt[keys] = t;
            k[MUZZLE][keys] = m;
            k[AIM][keys] = d;
            k[SPAWN][keys] = sp;
            keys++;
        }

        // once it is closed (its keys and moments fixed: 12-03, each drop's were worked out again two or three times a
        // frame): each drop's share, moment, aim, muzzle and bullets' start
        private double[] cu, cborn;
        private Vec3d[] caim, cmuzzle, cspawn;

        boolean cached() {
            if (open) return false;
            if (cu == null) {
                double[] u = new double[n], b = new double[n];
                Vec3d[] a = new Vec3d[n], m = new Vec3d[n], sp = new Vec3d[n];
                for (int j = 0; j < n; j++) {
                    u[j] = share(this, j);
                    b[j] = moment(this, u[j]);
                    a[j] = aim(this, u[j]);
                    m[j] = pose(b[j], MUZZLE);
                    sp[j] = pose(b[j], SPAWN);
                }
                cborn = b;
                caim = a;
                cmuzzle = m;
                cspawn = sp;
                cu = u;
            }
            return true;
        }

        // the muzzle, aim or bullets' start at a moment of it: between its two keys about it, the last past them
        Vec3d pose(double t, int which) {
            Vec3d[] v = k[which];
            if (t <= kt[0]) return v[0];
            for (int i = 1; i < keys; i++) {
                if (t > kt[i]) continue;
                double w = kt[i] - kt[i - 1];
                return lerp(v[i - 1], v[i], w <= 1e-12 ? 1 : (t - kt[i - 1]) / w);
            }
            return v[keys - 1];
        }

        // the age its drop j goes out at: what it met, or water
        double endOf(int j) {
            return Math.min(dropEnd[j], wet);
        }

        // the age its last drop goes out at
        double ended() {
            double most = 0;
            for (int j = 0; j < n; j++) most = Math.max(most, endOf(j));
            return most;
        }
    }

    /** A drop as it is this frame (the drawing and the stand's probe read it; one, reused). */
    static final class Drop {
        long id;
        int owner, fuel;
        Vec3d origin, axis, position, velocity, line;
        /** Its age (seconds) and the way it has flown from the gun (blocks). */
        double age, out, previousSpeed;
        /** The age it burns out at in the air or its flight ends (seconds; what it meets not counted). */
        double life = Double.MAX_VALUE;
        float day;
    }

    final Map<Integer, Emitter> emitters = new LinkedHashMap<>();
    final List<Slice> slices = new ArrayList<>();
    final SplittableRandom random;
    private final Drop drop = new Drop();
    /** Tongues' share (the client's fire density option). */
    double density = 1;
    long nextId, emitted, tongues, drawn;
    double time, endedLength;
    long endedCount;

    FireStreamDrops(long seed) { random = new SplittableRandom(seed); }

    Emitter emitter(int owner) { return emitters.computeIfAbsent(owner, Emitter::new); }

    /** Fires or holds: its muzzle and aim now, its fuel and arc. */
    Emitter source(int owner, int fuel, boolean topaz, FireFlight flight, Vec3d muzzle, Vec3d direction, boolean firing) {
        Emitter e = emitter(owner);
        if (e.newest != null && (e.fuel != fuel || !flight.equals(e.flight))) {
            // another fuel: what is in the air flies on; the next slice starts a new stream
            stop(e);
            e.newest = null;
        }
        e.fuel = fuel;
        e.topaz = topaz;
        e.flight = flight;
        e.muzzle = muzzle;
        e.direction = direction.normalize();
        e.firing = firing;
        return e;
    }

    // the emitter stopped: its newest slice's drops keep the muzzle and aim they had then
    private void stop(Emitter e) {
        Slice s = e.newest;
        if (s == null || !s.open) return;
        s.open = false;
        s.stop = Math.min(time, s.born + SLICE);
        s.born1 = s.born + SLICE;
        if (e.muzzle != null && e.direction != null) s.key(s.stop, e.muzzle, e.direction, e.spawnOrMuzzle());
    }

    // a fixed random of a drop (0..1): its slice's seed, the drop, the use (the first stream's)
    static float hash(long seed, int drop, int use) {
        long h = seed ^ (drop * 0xBF58476D1CE4E5B9L) ^ (use * 0x94D049BB133111EBL);
        h ^= h >>> 31;
        h *= 0x7FB5D5A4F2B2DCB1L;
        h ^= h >>> 29;
        return (h >>> 40) * 0x1.0p-24F;
    }

    // about a normal spread (-2..2): three fixed randoms of a drop summed
    static float gauss(long seed, int drop, int use) {
        return (hash(seed, drop, use) + hash(seed, drop, use + 10) + hash(seed, drop, use + 20)) * 2F - 3F;
    }

    static Vec3d lerp(Vec3d a, Vec3d b, double u) {
        return u <= 0 ? a : u >= 1 ? b : new Vec3d(a.x() + (b.x() - a.x()) * u, a.y() + (b.y() - a.y()) * u, a.z() + (b.z() - a.z()) * u);
    }

    // where in its slice a drop is let out (0..1): evenly, each a little off its place (the first stream's were anywhere
    // in their ninth: two could leave a gap of two at the muzzle)
    private static double share(Slice s, int j) {
        return (j + 0.25 + hash(s.seed, j, 0) * 0.5) / s.n;
    }

    // the moment fuel at u of a slice was let out
    private static double moment(Slice s, double u) {
        return s.born + (s.born1 - s.born) * u;
    }

    private static Vec3d aim(Slice s, double u) {
        Vec3d d = s.pose(moment(s, u), AIM);
        double l = d.length();
        return l < 1e-9 ? s.direction : d.scale(1 / l);
    }

    private static Vec3d origin(Slice s, double u) {
        return s.pose(moment(s, u), MUZZLE);
    }

    /** The stream leaves the muzzle and is on the bullets' line this far out (blocks). */
    static final double JOIN = 2;
    /**
     * The gas's (the owner 11-23 on X2231: «первые пару метров она идёт с подъёмом, потом уходит вниз, потом идёт
     * вверх»): its muzzle under the bullets' start drawn up onto their line in 2 blocks, then their rise only from 2.4
     * blocks out and slowly (0.03 a block to 5), the two bends one over the other: a knee, a shelf, a rise again, a dip
     * aimed a little down (0.09 blocks at 3 degrees, 0.33 at 6). Drawn up over 6 blocks it rises evenly at any aim; 5
     * blocks out it is 0.007 off their line. The others' bends are both down (their fall): 2.
     */
    static final double JOIN_GAS = 6;

    /**
     * Where the fuel let out at u of a slice is, age seconds after (no spread): the bullets' arc from where they are let
     * out, its first blocks drawn from the muzzle onto it.
     */
    static Vec3d line(Slice s, double u, double age) {
        double when = moment(s, u);
        return line(s, s.pose(when, MUZZLE), s.pose(when, SPAWN), aim(s, u), age);
    }

    // drop j's line (its slice's own numbers once it is closed)
    private static Vec3d lineOf(Slice s, int j, double age) {
        return s.cached() ? line(s, s.cmuzzle[j], s.cspawn[j], s.caim[j], age) : line(s, share(s, j), age);
    }

    private static Vec3d aimOf(Slice s, int j) {
        return s.cached() ? s.caim[j] : aim(s, share(s, j));
    }

    private static double bornOf(Slice s, int j) {
        return s.cached() ? s.cborn[j] : moment(s, share(s, j));
    }

    private static Vec3d line(Slice s, Vec3d muzzle, Vec3d spawn, Vec3d aim, double age) {
        // along the aim it leaves from the muzzle's (the bullets' start brought level with it: drawn back onto theirs,
        // its first drops would crawl and bunch), across it it is drawn onto their line
        double ox = muzzle.x() - spawn.x(), oy = muzzle.y() - spawn.y(), oz = muzzle.z() - spawn.z(), along = ox * aim.x() + oy * aim.y() + oz * aim.z();
        Vec3d arc = s.flight.at(spawn.add(aim.x() * along, aim.y() * along, aim.z() * along), aim.scale(s.flight.speed()), age);
        double left = 1 - age * s.flight.speed() / (s.fuel == GAS ? JOIN_GAS : JOIN);
        if (left <= 0) return arc;
        left *= left;
        return arc.add((ox - aim.x() * along) * left, (oy - aim.y() * along) * left, (oz - aim.z() * along) * left);
    }

    // a drop's offset across the line (the first stream's): its fuel's spread times the way flown, and its cone
    // (the owner's F10: the spread too opens TUNE_OPEN times as fast, and from as much later or earlier as the cone
    // does: the gas's width is mostly its spread, and it alone did not answer the sliders; by default X2223's; earlier
    // than X2223's it starts at the nozzle as X2223's did, not already opened there)
    private static float spread(Slice s, double age) {
        double out = Math.max(0.0, age * s.flight.speed() - Math.max(0.0, TUNE_OPEN_FROM[s.fuel] - CONE_FROM));
        return SPREAD[s.fuel] * (float) (out * TUNE_OPEN[s.fuel]);
    }

    // the first stream's age of fuel this far out (it flew 20 b/s): its cone and burning out go by the way flown, so a
    // faster fuel (our gas) has the first stream's shape along its way
    private static double shapeAge(Slice s, double age) {
        return age * s.flight.speed() / FireFlight.SHAPE_SPEED;
    }

    private static float cone(Slice s, double age) {
        // (from the owner's F10: opening from TUNE_OPEN_FROM blocks out TUNE_OPEN times as fast as X2223's; by default
        // 3 blocks and 1, as X2223)
        double out = Math.max(0.0, shapeAge(s, age) - TUNE_OPEN_FROM[s.fuel] / FireFlight.SHAPE_SPEED);
        return WIDER[s.fuel] * CONE[s.fuel] * 0.86F * (float) (coneOf(s.fuel, out) * TUNE_OPEN[s.fuel]) + (s.topaz ? 0.05F : 0F);
    }

    // the stream's own width from the nozzle on (the owner's F10, by default 0: X2223's), half of it: round about its
    // way for every fuel and the tongues' too, all of it at the nozzle (the owner on X2233, 11-23: at 1.5 «не вижу
    // разницы» but for the gas: the others' halved up and down, a flat sheet in their tongues, and the tongues, most
    // of what is seen there, born at the nozzle at NEAR of it, 0.2 blocks off the line at 1.5)
    private static float width(Slice s) {
        return (float) (TUNE_WIDTH[s.fuel] / 2);
    }

    /** The cone's growth past its start (in the first stream's seconds): straight for the thick fuels, faster for the rest. */
    private static double coneOf(int fuel, double out) {
        return STICK[fuel] ? out : Math.pow(out, 1.5);
    }


    // drop j of a slice, age seconds after it was let out, off its line base going v: its fuel's spread and cone across
    // its way (two ways at right angles to it, the first stream's from its bullet's motion)
    private static Vec3d place(Slice s, int j, double age, Vec3d base, Vec3d v, Vec3d dir) {
        double vl = v.length();
        double fx = vl < 1e-9 ? dir.x() : v.x() / vl, fy = vl < 1e-9 ? dir.y() : v.y() / vl, fz = vl < 1e-9 ? dir.z() : v.z() / vl;
        double ux = fz, uz = -fx, ul = Math.sqrt(ux * ux + uz * uz);
        if (ul < 1e-6) {
            ux = 1;
            uz = 0;
            ul = 1;
        }
        ux /= ul;
        uz /= ul;
        double wx = fy * uz, wy = fz * ux - fx * uz, wz = -fy * ux;
        float spread = spread(s, age), cone = cone(s, age), width = width(s);
        float a = (hash(s.seed, j, 1) * 2F - 1F) * spread + gauss(s.seed, j, 2) * (cone + width);
        float b = (hash(s.seed, j, 3) * 2F - 1F) * spread + gauss(s.seed, j, 4) * (cone * ROUND[s.fuel] + width);
        return new Vec3d(base.x() + ux * a + wx * b, base.y() + wy * b, base.z() + uz * a + wz * b);
    }

    // where drop j of a slice is, age seconds after it was let out
    private static Vec3d dropAt(Slice s, int j, double age) {
        Vec3d dir = aimOf(s, j);
        return place(s, j, age, lineOf(s, j, age), s.flight.velocity(dir.scale(s.flight.speed()), age), dir);
    }

    // the first stream's age (shapeAge) a drop burns out at in the air, past 2 blocks at the demo's rate (MAX: never)
    private static double burnsOut(Slice s, int j) {
        float die = DIE[s.fuel];
        return die <= 0F ? Double.MAX_VALUE : 0.1 + (-Math.log(1F - hash(s.seed, j, 5) * 0.999F) / die);
    }

    // the age (seconds) burnt() first holds at: past 2 blocks and its first stream's age to burn out
    private static double burnAge(Slice s, int j) {
        double b = burnsOut(s, j);
        return b == Double.MAX_VALUE ? b : Math.max(2, b * FireFlight.SHAPE_SPEED) / s.flight.speed();
    }

    private static boolean burnt(Slice s, int j, double age) {
        return age * s.flight.speed() > 2 && shapeAge(s, age) >= burnsOut(s, j);
    }

    /**
     * A drop of a slice now (into d): false when it is not out yet, past its end, or burnt out in the air (what it leaves
     * let out the frame it burns out).
     */
    private boolean draw(Slice s, int j, double now, double dt, World world, float day, Drop d) {
        double born = bornOf(s, j);
        if (born > s.stop || born > now) return false;
        double age = now - born;
        if (age >= s.endOf(j) || age > s.flight.life()) return false;
        Vec3d dir = aimOf(s, j), v0 = dir.scale(s.flight.speed());
        Vec3d base = lineOf(s, j, age), v = s.flight.velocity(v0, age), at = place(s, j, age, base, v, dir);
        if (burnt(s, j, age)) {
            if (!burnt(s, j, age - dt)) {
                if (STICK[s.fuel]) {
                    puff(s.fuel, at, 2, v, day, world);
                    world.fall(s.fuel, at, v.scale(0.6), day);
                } else puff(s.fuel, at, 4, v, day, world);
            }
            return false;
        }
        d.id = s.id * 64 + j;
        d.owner = s.owner;
        d.fuel = s.fuel;
        d.origin = s.cached() ? s.cmuzzle[j] : origin(s, share(s, j));
        d.axis = dir;
        d.position = at;
        d.line = base;
        d.velocity = v;
        d.previousSpeed = s.flight.velocity(v0, Math.max(0, age - dt)).length();
        d.age = age;
        d.out = age * s.flight.speed();
        d.life = Math.min(s.flight.life(), burnAge(s, j));
        d.day = day;
        return true;
    }

    private void puff(int fuel, Vec3d at, int count, Vec3d v, float day, World world) {
        if (count <= 0) return;
        tongues += count;
        world.puff(fuel, at, count, v, day);
    }

    // a slice's line swept on to its age now: water puts all of it out; where it meets something the bullets end (the
    // first stream's puff there)
    private void sweep(Slice s, double now, World world, float day) {
        if (s.end != Double.MAX_VALUE) return;
        double age = Math.min(now - s.born, s.flight.life());
        if (age <= s.checked) return;
        Vec3d from = line(s, 0, s.checked), to = line(s, 0, age);
        Vec3d v0 = aim(s, 0).scale(s.flight.speed());
        Hit hit = world.hit(from, to, s.owner);
        Vec3d end = hit == null ? to : hit.position();
        double span = to.distanceTo(from);
        double at = span < 1e-9 ? age : s.checked + (age - s.checked) * end.distanceTo(from) / span;
        if (world.wet(from, end, s.fuel)) {
            // where it went in: halved down to a hundredth of the way
            double lo = 0, hi = 1;
            for (int i = 0; i < 7; i++) {
                double mid = (lo + hi) / 2;
                if (world.wet(from, lerp(from, end, mid), s.fuel)) hi = mid;
                else lo = mid;
            }
            s.wet = s.checked + (at - s.checked) * hi;
            finish(s, s.wet, null, world);
            return;
        }
        Vec3d v = s.flight.velocity(v0, at);
        if (hit != null) {
            // the first stream's ends: up a little on a floor, back off a wall, about a living thing
            int face = hit.face();
            Vec3d p = hit.position();
            if (face == UP) puff(s.fuel, p.add(0, 0.06, 0), STICK[s.fuel] ? 3 : 2, new Vec3d(v.x() * 0.3, 2, v.z() * 0.3), day, world);
            else if (face == LIVING || face == DOWN) puff(s.fuel, p, 3, v, day, world);
            else puff(s.fuel, p.add(FACE_X[face] * 0.05, 0, FACE_Z[face] * 0.05), 5, new Vec3d(FACE_X[face] * 2, 0, FACE_Z[face] * 2), day, world);
            finish(s, at, hit, world);
            return;
        }
        s.checked = age;
        if (age >= s.flight.life()) {
            // its life out in the air
            puff(s.fuel, to, 3, v, day, world);
            finish(s, age, null, world);
        }
    }

    // each drop's own way swept on to its age now (once it is out, till it burns out): where it meets something it ends
    private void sweepDrops(Slice s, double now, World world) {
        for (int j = 0; j < s.n; j++) {
            if (s.dropEnd[j] != Double.MAX_VALUE) continue;
            double born = bornOf(s, j);
            if (born > s.stop || born > now) continue;
            double checked = s.dropChecked[j], age = Math.min(now - born, Math.min(s.flight.life(), s.wet));
            if (age <= checked || burnt(s, j, checked)) continue;
            // its first way: out from the line at the muzzle to where it is let out (through a pane or bars beside the
            // muzzle else), then on
            if (checked == 0 && world.hit(lineOf(s, j, 0), dropAt(s, j, 0), s.owner) != null) {
                s.dropEnd[j] = 0;
                continue;
            }
            Vec3d from = dropAt(s, j, checked), to = dropAt(s, j, age);
            Hit hit = world.hit(from, to, s.owner);
            if (hit != null) {
                double span = to.distanceTo(from);
                s.dropEnd[j] = span < 1e-9 ? age : checked + (age - checked) * hit.position().distanceTo(from) / span;
            } else s.dropChecked[j] = age;
        }
    }

    // the slice's line ended (met something, its life out, water): the world told (the bullets' end there)
    private void finish(Slice s, double age, Hit hit, World world) {
        s.end = age;
        s.hit = hit;
        Vec3d v0 = aim(s, 0).scale(s.flight.speed());
        Drop d = drop;
        d.id = s.id * 64;
        d.owner = s.owner;
        d.fuel = s.fuel;
        d.origin = origin(s, 0);
        d.axis = aim(s, 0);
        d.position = hit != null ? hit.position() : line(s, 0, age);
        d.line = d.position;
        d.velocity = s.flight.velocity(v0, age);
        d.previousSpeed = d.velocity.length();
        d.age = age;
        d.out = age * s.flight.speed();
        d.life = age;
        endedLength += d.position.distanceTo(d.origin);
        endedCount++;
        world.ended(d, hit);
    }

    /** A frame: new slices let out, each slice's line and drops swept, its drops and tongues drawn; the done ones dropped. */
    void frame(double dt, World world) {
        if (dt <= 0) return;
        time += dt;
        double now = time;
        for (Emitter e : emitters.values()) {
            if (!e.firing || e.flight == null || e.direction == null || e.muzzle == null) {
                stop(e);
                e.next = Double.NaN;
                continue;
            }
            Vec3d spawn = e.spawnOrMuzzle();
            Slice last = e.newest != null && e.newest.open ? e.newest : null;
            if (last == null || Double.isNaN(e.next)) {
                e.next = now - dt;
                e.lastMuzzle = e.muzzle;
                e.lastDirection = e.direction;
                e.lastSpawn = spawn;
            }
            while (e.next <= now) {
                // its muzzle, aim and bullets' start at its moment: between the last frame's and now's
                double w = Math.max(0, Math.min(1, (e.next - (now - dt)) / dt));
                Vec3d m = lerp(e.lastMuzzle, e.muzzle, w), sp = lerp(e.lastSpawn, spawn, w), a = lerp(e.lastDirection, e.direction, w).normalize();
                if (a.lengthSqr() < 1e-12) a = e.direction;
                Slice s = new Slice(++nextId, e.owner, e.fuel, e.topaz, e.flight, e.next, m, a, sp);
                if (last != null) {
                    last.key(s.born, m, a, sp);
                    last.born1 = s.born;
                    last.open = false;
                }
                slices.add(s);
                e.newest = last = s;
                emitted += s.n;
                e.emitted += s.n;
                e.next += SLICE;
            }
            // the newest's gun now: its drops let out before keep theirs
            last.key(now, e.muzzle, e.direction, spawn);
            e.lastMuzzle = e.muzzle;
            e.lastDirection = e.direction;
            e.lastSpawn = spawn;
        }
        Drop d = drop;
        for (int i = 0; i < slices.size(); i++) {
            Slice s = slices.get(i);
            float day = world.day(s.muzzle);
            sweep(s, now, world, day);
            sweepDrops(s, now, world);
            for (int j = 0; j < s.n; j++) {
                if (!draw(s, j, now, dt, world, day, d)) continue;
                drawn++;
                world.drop(d);
            }
            // tongues off the core: the demo's per drop, so per block of it (where the slice is out and not past its end)
            s.carry += (float) (FLAMES[s.fuel] * PER_BLOCK * s.flight.speed() * SLICE * dt * density);
            int k = (int) s.carry;
            s.carry -= k;
            for (int t = 0; t < k; t++) {
                double u = random.nextDouble(), born = moment(s, u), age = now - born;
                int j = Math.min(s.n - 1, (int) (u * s.n));
                if (born > s.stop || age < 0 || age >= s.endOf(j) || age > s.flight.life() || burnt(s, j, age)) continue;
                double out = age * s.flight.speed(), full = TUNE_TONGUE_FULL[s.fuel], nearAt = TUNE_TONGUE_NEAR[s.fuel];
                double near = out < full ? nearAt + (1 - nearAt) * out / full : 1;
                Vec3d dir = aim(s, u);
                Vec3d base = line(s, u, age), v = s.flight.velocity(dir.scale(s.flight.speed()), age);
                // the first stream's: across its way level, each of x and z its own random within spread and cone; the
                // gas's all round its way (round, not a sheet)
                // (narrower near the nozzle: the cone)
                double w = (spread(s, age) + cone(s, age)) * near, wide = width(s) * 2;
                double ux = v.z(), uz = -v.x(), ul = Math.sqrt(ux * ux + uz * uz);
                if ((w > 0 || wide > 0) && ul > 1e-6) {
                    Vec3d on = base;
                    double vl = v.length(), fy = v.y() / vl, ex = ux / ul, ez = uz / ul;
                    double wx = fy * ez, wy = (v.z() * ex - v.x() * ez) / vl, wz = -fy * ex;
                    if (w > 0) {
                        if (ROUND[s.fuel] >= 1F) {
                            // a point in the disc across its way: level across it and up across it
                            double r = w * Math.sqrt(random.nextDouble()), turn = random.nextDouble(2 * Math.PI);
                            base = base.add(ex * r * Math.cos(turn) + wx * r * Math.sin(turn), wy * r * Math.sin(turn), ez * r * Math.cos(turn) + wz * r * Math.sin(turn));
                        } else base = base.add(ux / ul * random.nextDouble(-w, w), 0, uz / ul * random.nextDouble(-w, w));
                    }
                    if (wide > 0) {
                        // the stream's own width: in its disc, as far out as its drops (each way's rms the drops')
                        double r = wide * Math.sqrt(random.nextDouble()), turn = random.nextDouble(2 * Math.PI);
                        base = base.add(ex * r * Math.cos(turn) + wx * r * Math.sin(turn), wy * r * Math.sin(turn), ez * r * Math.cos(turn) + wz * r * Math.sin(turn));
                    }
                    // none off the line through a wall or past a block's edge
                    if (world.hit(on, base, s.owner) != null) continue;
                }
                if (out < full) {
                    tongues++;
                    double calm = TUNE_TONGUE_DRIFT[s.fuel];
                    world.tongue(s.fuel, base, v, day, (float) (calm + (1 - calm) * out / full), out, s.owner);
                } else puff(s.fuel, base, 1, v, day, world);
            }
        }
        // the stream's root at each muzzle firing (the first stream's youngest piece reached the nozzle: a drop's way
        // between two drops would leave the muzzle bare as often as not), and the pilot tongue (but balefire's)
        for (Emitter e : emitters.values()) {
            if (!e.firing || e.muzzle == null || e.flight == null) continue;
            d.id = -1 - e.owner;
            d.owner = e.owner;
            d.fuel = e.fuel;
            d.origin = e.muzzle;
            d.axis = e.direction;
            d.position = e.muzzle;
            d.line = e.muzzle;
            d.velocity = e.direction.scale(e.speed());
            d.previousSpeed = e.speed();
            d.age = 0;
            d.out = 0;
            d.life = e.flight.life();
            d.day = world.day(e.muzzle);
            drawn++;
            world.drop(d);
            if (e.fuel == BALEFIRE) continue;
            double count = PILOT * dt;
            int m = (int) count + (random.nextDouble() < count % 1 ? 1 : 0);
            for (int i = 0; i < m; i++) world.pilot(e.muzzle, e.direction.scale(e.speed() * 0.1), world.day(e.muzzle));
        }
        // a slice is done once its last drop is past where it ended (or its life)
        slices.removeIf(s -> !s.open && now - Math.min(s.born1, s.stop) > Math.min(s.ended(), s.flight.life()) + 1e-9);
        emitters.values().removeIf(e -> !e.firing && time - e.lastPacket > 30 && (e.newest == null || !slices.contains(e.newest)));
    }

    /**
     * The stand's: a place against an owner's stream's line now (its slices' fronts, no spread), as {blocks out from
     * the muzzle along it, across it level, up}; null with no stream there.
     */
    double[] against(int owner, Vec3d p) {
        Vec3d best = null, bestDir = null, muzzle = null;
        double bestD = Double.MAX_VALUE;
        Slice prev = null;
        Vec3d prevAt = null;
        for (Slice s : slices) {
            if (s.owner != owner) continue;
            double age = time - s.born;
            if (age < 0 || age > s.flight.life()) continue;
            Vec3d at = line(s, 0, age);
            if (prev != null && prev.born < s.born && prevAt != null) {
                // the segment between this slice's front and the one let out before it
                Vec3d ab = prevAt.subtract(at);
                double l2 = ab.lengthSqr(), t = l2 < 1e-12 ? 0 : Math.max(0, Math.min(1, p.subtract(at).dot(ab) / l2));
                Vec3d q = at.add(ab.scale(t));
                double dd = q.distanceToSqr(p);
                if (dd < bestD) {
                    bestD = dd;
                    best = q;
                    bestDir = ab.lengthSqr() < 1e-12 ? s.direction : ab.normalize().scale(-1);
                    muzzle = s.muzzle;
                }
            }
            prev = s;
            prevAt = at;
        }
        if (best == null) return null;
        Vec3d off = p.subtract(best);
        Vec3d side = new Vec3d(bestDir.z(), 0, -bestDir.x());
        side = side.lengthSqr() < 1e-9 ? new Vec3d(1, 0, 0) : side.normalize();
        return new double[] {best.distanceTo(muzzle), off.dot(side), off.y()};
    }

    void clear() {
        emitters.clear();
        slices.clear();
        time = 0;
        emitted = tongues = drawn = endedCount = 0;
        endedLength = 0;
    }
}
