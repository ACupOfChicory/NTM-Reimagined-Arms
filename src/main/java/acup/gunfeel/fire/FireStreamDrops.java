package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * The flamethrowers' stream: the first stream's look (X1741, the owner's demo: its core of nine drops a block held
 * bright, each drop off the stream's line by its fuel's spread times the way flown and its cone, the tongues it sheds,
 * diesel burning out in the air, napalm's pieces breaking off and falling, the pilot tongue, a puff where it ends),
 * laid not on NTM's bullets (each off the line by its own random spread: the stream zigzagged, jumped when the bullet
 * it ran to changed or came late, and was gone near a wall the bullets hit before they were drawn) but on the fuel's
 * own way: fuel let out of the muzzle at a moment flies the bullets' arc (their speed, fall, the gas's rise, their life:
 * FireBulletFlight, as NTM flies them) from where the muzzle was, the way it aimed then.
 * <p>
 * The stream is cut into slices, one a tick of firing; a drop is a slice and its number, let out at its own moment
 * between its slice's and the next one's (its muzzle and aim between theirs), so where it is, is where its fuel is now:
 * nothing is laid again from one frame to the next, and a bullet seen late changes nothing. A slice ends where its line
 * meets a block, a living thing or water (as the bullets do), or its life ends; its drops past there are not drawn.
 */
final class FireStreamDrops {
    static final int DIESEL = 0, GAS = 1, NAPALM = 2, BALEFIRE = 3;
    // the first stream's (the demo's AMMO): spread (rad), cone, die (/s past 2 blocks), flames (/s a drop), the colour
    // its core is held at; sticky fuels' pieces break off and fall
    static final float[] SPREAD = {0.02F, 0.05F, 0.004F, 0.004F}, CONE = {0.9F, 0.5F, 0.08F, 0.08F}, DIE = {1.2F, 0F, 0.25F, 0.25F},
            FLAMES = {26F, 34F, 7F, 7F}, HOLD = {0.2F, 0.05F, 0.2F, 0.2F};
    static final boolean[] STICK = {false, false, true, true};
    /** The demo's drops a block of stream (its 180 a second at 20 blocks a second). */
    static final int PER_BLOCK = 9;
    /** Drops a slice has at most (a fast fuel's tick is a long way). */
    static final int MOST = 40;
    /** A slice: a tick of firing, seconds. */
    static final double SLICE = 0.05;
    /** The pilot tongue at the muzzle while firing, a second. */
    static final float PILOT = 60F;

    record Hit(Vec3 position, Direction face) { }

    /** The world and the drawing (the client's; the tests' own). */
    interface World {
        Hit hit(Vec3 from, Vec3 to, int owner);
        boolean wet(Vec3 from, Vec3 to, int fuel);
        /** The sky's share in the light at a place (0 under a roof), times the day's. */
        default float day(Vec3 at) { return 0F; }
        /** A drop of the core this frame (one frame's cube; d is reused). */
        default void drop(Drop d) { }
        /** The demo's puff: tongues off a point, drifting a fifth of the way they were going (b/s). */
        void puff(int fuel, Vec3 at, int count, Vec3 velocity, float day);
        /** A burning piece breaking off and falling (b/s). */
        default void fall(int fuel, Vec3 at, Vec3 velocity, float day) { }
        /** The small tongue at the muzzle while it fires (b/s). */
        default void pilot(Vec3 at, Vec3 velocity, float day) { }
        default void ended(Drop front, Hit hit) { }
    }

    /** Who fires: where its muzzle is and where it aims (now), its fuel and its bullets' arc. */
    static final class Emitter {
        final int owner;
        Vec3 muzzle, direction;
        int fuel;
        boolean topaz;
        FireBulletFlight flight;
        boolean firing, remote;
        double lastPacket = -1e9, lastBullet = -1e9, keyedSince = -1;
        long emitted;
        Slice newest;
        double next = Double.NaN;
        Emitter(int owner) { this.owner = owner; }
        double speed() { return flight.speed(); }
    }

    /** A tick of firing: let out from its muzzle along its aim at its moment; its drops run to the next slice's. */
    static final class Slice {
        final long id, seed;
        final int owner, fuel, n;
        final boolean topaz;
        final FireBulletFlight flight;
        final double born;
        final Vec3 muzzle, direction;
        // the next slice's muzzle, aim and moment (the emitter's now while this is the newest), and when the emitter
        // stopped (none of its drops let out past that)
        Vec3 muzzle1, direction1;
        double born1, stop = Double.MAX_VALUE;
        boolean open = true;
        // its line swept up to this age; the age it ended at (met something, its life out, water)
        double checked, end = Double.MAX_VALUE;
        Hit hit;
        float carry;
        Slice(long id, int owner, int fuel, boolean topaz, FireBulletFlight flight, double born, Vec3 muzzle, Vec3 direction) {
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
            muzzle1 = muzzle;
            direction1 = direction;
            born1 = born + SLICE;
        }
    }

    /** A drop as it is this frame (the drawing and the stand's probe read it; one, reused). */
    static final class Drop {
        long id;
        int owner, fuel;
        Vec3 origin, axis, position, velocity, line;
        double age, previousSpeed;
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
    Emitter source(int owner, int fuel, boolean topaz, FireBulletFlight flight, Vec3 muzzle, Vec3 direction, boolean firing) {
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
        if (e.muzzle != null) s.muzzle1 = e.muzzle;
        if (e.direction != null) s.direction1 = e.direction;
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

    static Vec3 lerp(Vec3 a, Vec3 b, double u) {
        return u <= 0 ? a : u >= 1 ? b : new Vec3(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u, a.z + (b.z - a.z) * u);
    }

    // where in its slice a drop is let out (0..1): evenly, each a little off its place (the first stream's were anywhere
    // in their ninth: two could leave a gap of two at the muzzle)
    private static double share(Slice s, int j) {
        return (j + 0.25 + hash(s.seed, j, 0) * 0.5) / s.n;
    }

    // the moment fuel at u of a slice was let out, its aim then
    private static double moment(Slice s, double u) {
        return s.born + (s.born1 - s.born) * u;
    }

    private static Vec3 aim(Slice s, double u) {
        Vec3 d = lerp(s.direction, s.direction1, u);
        double l = d.length();
        return l < 1e-9 ? s.direction : d.scale(1 / l);
    }

    /** Where the fuel let out at u of a slice is, age seconds after: the bullets' arc, on its line (no spread). */
    static Vec3 line(Slice s, double u, double age) {
        return s.flight.at(lerp(s.muzzle, s.muzzle1, u), aim(s, u).scale(s.flight.speed()), age);
    }

    // the fuel at u of a slice now: its age, or -1 when it is not out yet, or past its slice's end
    private static double ageOf(Slice s, double u, double now) {
        double born = moment(s, u);
        if (born > s.stop || born > now) return -1;
        double age = now - born;
        return age >= s.end || age > s.flight.life() ? -1 : age;
    }

    // a drop's offset across the line (the first stream's): its fuel's spread times the way flown, and its cone
    private static float spread(Slice s, double age) {
        return SPREAD[s.fuel] * (float) (age * s.flight.speed());
    }

    private static float cone(Slice s, double age) {
        return CONE[s.fuel] * 0.86F * (float) Math.pow(Math.max(0.0, age - 0.15), 1.5) + (s.topaz ? 0.05F : 0F);
    }

    /**
     * A drop of a slice now (into d): false when it is not out yet, past its slice's end, or burnt out in the air (what
     * it leaves let out the frame it crosses its end there).
     */
    private boolean place(Slice s, int j, double now, double dt, World world, float day, Drop d) {
        double u = share(s, j), age = ageOf(s, u, now);
        if (age < 0) return false;
        Vec3 dir = aim(s, u), v0 = dir.scale(s.flight.speed());
        Vec3 origin = lerp(s.muzzle, s.muzzle1, u), base = s.flight.at(origin, v0, age);
        // across the stream: two ways at right angles to it
        double fx = dir.x, fy = dir.y, fz = dir.z;
        double ux = fz, uz = -fx, ul = Math.sqrt(ux * ux + uz * uz);
        if (ul < 1e-6) {
            ux = 1;
            uz = 0;
            ul = 1;
        }
        ux /= ul;
        uz /= ul;
        double wx = fy * uz, wy = fz * ux - fx * uz, wz = -fy * ux;
        float spread = spread(s, age), cone = cone(s, age);
        float a = (hash(s.seed, j, 1) * 2F - 1F) * spread + gauss(s.seed, j, 2) * cone;
        float b = (hash(s.seed, j, 3) * 2F - 1F) * spread + gauss(s.seed, j, 4) * cone * 0.5F;
        Vec3 at = new Vec3(base.x + ux * a + wx * b, base.y + wy * b, base.z + uz * a + wz * b);
        float die = DIE[s.fuel];
        if (die > 0F && age * s.flight.speed() > 2) {
            // the drop's end in the air: past 2 blocks it goes at the demo's rate
            double out = 0.1 + (-Math.log(1F - hash(s.seed, j, 5) * 0.999F) / die);
            if (age >= out) {
                if (age - dt < out) {
                    Vec3 v = s.flight.velocity(v0, age);
                    if (STICK[s.fuel]) {
                        puff(s.fuel, at, 2, v, day, world);
                        world.fall(s.fuel, at, v.scale(0.6), day);
                    } else puff(s.fuel, at, 4, v, day, world);
                }
                return false;
            }
        }
        d.id = s.id * 64 + j;
        d.owner = s.owner;
        d.fuel = s.fuel;
        d.origin = origin;
        d.axis = dir;
        d.position = at;
        d.line = base;
        d.velocity = s.flight.velocity(v0, age);
        d.previousSpeed = s.flight.velocity(v0, Math.max(0, age - dt)).length();
        d.age = age;
        d.day = day;
        return true;
    }

    private void puff(int fuel, Vec3 at, int count, Vec3 v, float day, World world) {
        if (count <= 0) return;
        tongues += count;
        world.puff(fuel, at, count, v, day);
    }

    // a slice's line swept on to its age now: where it meets something it ends (what the bullets do there)
    private void sweep(Slice s, double now, World world, float day) {
        if (s.end != Double.MAX_VALUE) return;
        double age = Math.min(now - s.born, s.flight.life());
        if (age <= s.checked) return;
        Vec3 v0 = s.direction.scale(s.flight.speed());
        Vec3 from = s.flight.at(s.muzzle, v0, s.checked), to = s.flight.at(s.muzzle, v0, age);
        Hit hit = world.hit(from, to, s.owner);
        Vec3 end = hit == null ? to : hit.position();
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
            finish(s, s.checked + (at - s.checked) * hi, null, world);
            return;
        }
        Vec3 v = s.flight.velocity(v0, at);
        if (hit != null) {
            // the first stream's ends: up a little on a floor, back off a wall, about a living thing
            Direction face = hit.face();
            Vec3 p = hit.position();
            if (face == Direction.UP) puff(s.fuel, p.add(0, 0.06, 0), STICK[s.fuel] ? 3 : 2, new Vec3(v.x * 0.3, 2, v.z * 0.3), day, world);
            else if (face == null || face == Direction.DOWN) puff(s.fuel, p, 3, v, day, world);
            else puff(s.fuel, p.add(face.getStepX() * 0.05, 0, face.getStepZ() * 0.05), 5, new Vec3(face.getStepX() * 2, 0, face.getStepZ() * 2), day, world);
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

    private void finish(Slice s, double age, Hit hit, World world) {
        s.end = age;
        s.hit = hit;
        Vec3 v0 = s.direction.scale(s.flight.speed());
        Drop d = drop;
        d.id = s.id * 64;
        d.owner = s.owner;
        d.fuel = s.fuel;
        d.origin = s.muzzle;
        d.axis = s.direction;
        d.position = hit != null ? hit.position() : s.flight.at(s.muzzle, v0, age);
        d.line = d.position;
        d.velocity = s.flight.velocity(v0, age);
        d.previousSpeed = d.velocity.length();
        d.age = age;
        endedLength += d.position.distanceTo(s.muzzle);
        endedCount++;
        world.ended(d, hit);
    }

    /** A frame: new slices let out, each slice's line swept, its drops and tongues drawn; the done ones dropped. */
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
            Slice last = e.newest != null && e.newest.open ? e.newest : null;
            if (last == null || Double.isNaN(e.next)) e.next = now - dt;
            while (e.next <= now) {
                // its muzzle and aim at its moment: now's (a frame is short)
                Slice s = new Slice(++nextId, e.owner, e.fuel, e.topaz, e.flight, e.next, e.muzzle, e.direction);
                if (last != null) {
                    last.muzzle1 = s.muzzle;
                    last.direction1 = s.direction;
                    last.born1 = s.born;
                    last.open = false;
                }
                slices.add(s);
                e.newest = last = s;
                emitted += s.n;
                e.emitted += s.n;
                e.next += SLICE;
            }
            // the newest runs to the muzzle and aim now
            last.muzzle1 = e.muzzle;
            last.direction1 = e.direction;
            last.born1 = last.born + SLICE;
        }
        Drop d = drop;
        for (int i = 0; i < slices.size(); i++) {
            Slice s = slices.get(i);
            float day = world.day(s.muzzle);
            sweep(s, now, world, day);
            for (int j = 0; j < s.n; j++) {
                if (!place(s, j, now, dt, world, day, d)) continue;
                drawn++;
                world.drop(d);
            }
            // tongues off the core: the demo's per drop, so per block of it (where the slice is out and not past its end)
            s.carry += (float) (FLAMES[s.fuel] * PER_BLOCK * s.flight.speed() * SLICE * dt * density);
            int k = (int) s.carry;
            s.carry -= k;
            for (int t = 0; t < k; t++) {
                double u = random.nextDouble(), age = ageOf(s, u, now);
                if (age < 0) continue;
                Vec3 dir = aim(s, u), v0 = dir.scale(s.flight.speed());
                Vec3 base = s.flight.at(lerp(s.muzzle, s.muzzle1, u), v0, age);
                double w = spread(s, age) + cone(s, age), side = w <= 0 ? 0 : random.nextDouble(-w, w);
                double ux = dir.z, uz = -dir.x, ul = Math.sqrt(ux * ux + uz * uz);
                if (ul > 1e-6) base = base.add(ux / ul * side, 0, uz / ul * side);
                puff(s.fuel, base, 1, s.flight.velocity(v0, age), day, world);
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
            d.day = world.day(e.muzzle);
            drawn++;
            world.drop(d);
            if (e.fuel == BALEFIRE) continue;
            double count = PILOT * dt;
            int m = (int) count + (random.nextDouble() < count % 1 ? 1 : 0);
            for (int i = 0; i < m; i++) world.pilot(e.muzzle, e.direction.scale(e.speed() * 0.1), world.day(e.muzzle));
        }
        // a slice is done once its last drop is past where it ended (or its life)
        slices.removeIf(s -> !s.open && now - Math.min(s.born1, s.stop) > Math.min(s.end, s.flight.life()) + 1e-9);
        emitters.values().removeIf(e -> !e.firing && time - e.lastPacket > 30 && (e.newest == null || !slices.contains(e.newest)));
    }

    /**
     * The stand's: a place against an owner's stream's line now (its slices' fronts, no spread), as {blocks out from
     * the muzzle along it, across it level, up}; null with no stream there.
     */
    double[] against(int owner, Vec3 p) {
        Vec3 best = null, bestDir = null, muzzle = null;
        double bestD = Double.MAX_VALUE;
        Slice prev = null;
        Vec3 prevAt = null;
        for (Slice s : slices) {
            if (s.owner != owner) continue;
            double age = time - s.born;
            if (age < 0 || age > s.flight.life()) continue;
            Vec3 at = s.flight.at(s.muzzle, s.direction.scale(s.flight.speed()), age);
            if (prev != null && prev.born < s.born && prevAt != null) {
                // the segment between this slice's front and the one let out before it
                Vec3 ab = prevAt.subtract(at);
                double l2 = ab.lengthSqr(), t = l2 < 1e-12 ? 0 : Math.max(0, Math.min(1, p.subtract(at).dot(ab) / l2));
                Vec3 q = at.add(ab.scale(t));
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
        Vec3 off = p.subtract(best);
        Vec3 side = new Vec3(bestDir.z, 0, -bestDir.x);
        side = side.lengthSqr() < 1e-9 ? new Vec3(1, 0, 0) : side.normalize();
        return new double[] {best.distanceTo(muzzle), off.dot(side), off.y};
    }

    void clear() {
        emitters.clear();
        slices.clear();
        time = 0;
        emitted = tongues = drawn = endedCount = 0;
        endedLength = 0;
    }
}
