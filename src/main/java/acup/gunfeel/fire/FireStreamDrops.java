package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** The demo's kind 1 particles. Packets control emitters, never particles already in flight. */
final class FireStreamDrops {
    static final double RATE = 180;
    // AMMO: diesel, gas, napalm, balefire. Units are blocks and seconds.
    static final double[] SPREAD = {0.02, 0.05, 0.004, 0.004}, CONE = {0.9, 0.5, 0.08, 0.08},
            DIE = {1.2, 0, 0.25, 0.25}, FLAMES = {26, 34, 7, 7}, LIFE = {5, 0.5, 10, 10};
    static final int GAS = 1;
    static final double DEMO_SPEED = 20;

    // Gas keeps NTM's speed; all of its demo timings are measured in distance travelled.
    static double timeScale(int fuel, double speed) { return fuel == GAS ? speed / DEMO_SPEED : 1; }
    static double rate(int fuel, double speed) { return RATE * timeScale(fuel, speed); }

    record Hit(Vec3 position, Direction face) { }
    interface World {
        Hit hit(Vec3 from, Vec3 to, int owner);
        boolean wet(Vec3 from, Vec3 to, int fuel);
        void puff(Drop drop, Vec3 at, int count, Vec3 velocity);
        default void ended(Drop drop, Hit hit) { }
    }

    static final class Emitter {
        final int owner;
        Vec3 muzzle, direction;
        int fuel;
        double speed, carry, lastPacket;
        boolean firing, remote;
        long emitted;
        Emitter(int owner) { this.owner = owner; }
    }

    static final class Drop {
        final long id;
        final int owner, fuel;
        final Vec3 origin, axis;
        final double life, timeScale;
        Vec3 position, velocity;
        double age, frameAge, path, previousSpeed;
        Drop(long id, int owner, int fuel, Vec3 at, Vec3 velocity) {
            this(id, owner, fuel, at, velocity, velocity.normalize());
        }
        Drop(long id, int owner, int fuel, Vec3 at, Vec3 velocity, Vec3 axis) {
            this(id, owner, fuel, at, velocity, axis, velocity.length());
        }
        Drop(long id, int owner, int fuel, Vec3 at, Vec3 velocity, Vec3 axis, double speed) {
            this.id = id; this.owner = owner; this.fuel = fuel;
            origin = position = at; this.velocity = velocity;
            this.axis = axis; timeScale = timeScale(fuel, speed); life = LIFE[fuel] / timeScale;
            previousSpeed = velocity.length();
        }
    }

    final Map<Integer, Emitter> emitters = new LinkedHashMap<>();
    final List<Drop> drops = new ArrayList<>();
    final SplittableRandom random;
    long nextId, emitted, tongues;
    double time, endedLength;
    long endedCount;
    boolean wander = true;

    FireStreamDrops(long seed) { random = new SplittableRandom(seed); }

    Emitter source(int owner, int fuel, Vec3 muzzle, Vec3 direction, double speed, boolean firing) {
        Emitter e = emitters.computeIfAbsent(owner, Emitter::new);
        e.fuel = fuel; e.muzzle = muzzle; e.direction = direction.normalize();
        e.speed = speed; e.firing = firing; e.remote = false;
        return e;
    }

    Emitter packet(int owner, int fuel, Vec3 muzzle, Vec3 direction, double speed) {
        Emitter e = source(owner, fuel, muzzle, direction, speed, true);
        e.remote = true; e.lastPacket = time;
        return e;
    }

    /** The demo's semi-implicit Euler step, including its gas curl threshold. */
    void integrate(Drop d, double dt) {
        d.previousSpeed = d.velocity.length();
        d.age += dt;
        double demoDt = dt * d.timeScale;
        Vec3 v = d.velocity.scale(1 / d.timeScale);
        if (wander && d.path + d.previousSpeed * dt > 3) {
            Vec3 right = new Vec3(d.axis.z, 0, -d.axis.x);
            if (right.lengthSqr() < 1e-9) right = new Vec3(1, 0, 0);
            v = v.add(right.normalize().scale(random.nextDouble(-1, 1) * CONE[d.fuel] * 20 * demoDt))
                    .add(0, random.nextDouble(-1, 1) * CONE[d.fuel] * 10 * demoDt, 0);
        }
        v = v.add(0, (d.fuel == GAS ? d.age * d.timeScale > 0.12 ? 9 : 0 : -8) * demoDt, 0);
        d.velocity = v.scale(d.timeScale);
        Vec3 move = v.scale(demoDt);
        d.position = d.position.add(move);
        d.path += move.length();
    }

    private void advance(Drop d, double dt, World world) {
        Vec3 from = d.position;
        integrate(d, dt);
        if (d.age >= d.life) {
            finish(d, null, world);
            return;
        }
        Hit hit = world.hit(from, d.position, d.owner);
        Vec3 end = hit == null ? d.position : hit.position;
        if (world.wet(from, end, d.fuel)) {
            d.position = end;
            finish(d, null, world);
            return;
        }
        if (hit != null) {
            d.position = hit.position;
            // Ground fuel and wallFuel are server-owned FireLumps / EntityFireLingering.
            int count = hit.face == Direction.UP ? d.fuel >= 2 ? 3 : 2 : hit.face == null ? 3 : 5;
            Vec3 v = hit.face == Direction.UP ? new Vec3(d.velocity.x * 0.3, 2, d.velocity.z * 0.3)
                    : hit.face == null ? d.velocity : new Vec3(hit.face.getStepX() * 2, 0, hit.face.getStepZ() * 2);
            Vec3 at = hit.face == null ? d.position : d.position.add(hit.face.getStepX() * 0.05, hit.face.getStepY() * 0.06, hit.face.getStepZ() * 0.05);
            puff(d, at, count, v, world);
            finish(d, hit, world);
            return;
        }
        double count = FLAMES[d.fuel] * d.timeScale * dt;
        int n = (int) count + (random.nextDouble() < count % 1 ? 1 : 0);
        puff(d, d.position, n, d.velocity, world);
        if (d.path > 2 && random.nextDouble() < DIE[d.fuel] * dt) {
            puff(d, d.position, 4, d.velocity, world);
            finish(d, null, world);
        }
    }

    private void puff(Drop d, Vec3 at, int count, Vec3 v, World world) {
        if (count == 0) return;
        tongues += count;
        world.puff(d, at, count, v);
    }

    private void finish(Drop d, Hit hit, World world) {
        endedLength += d.position.distanceTo(d.origin);
        endedCount++;
        d.frameAge = -1;
        world.ended(d, hit);
    }

    void frame(double dt, World world) {
        if (dt <= 0) return;
        time += dt;
        for (Drop d : drops) { d.frameAge = dt; advance(d, dt, world); }
        drops.removeIf(d -> d.frameAge < 0);
        for (Emitter e : emitters.values()) {
            if (e.remote) e.firing = time - e.lastPacket <= 0.15 + 1e-9;
            if (!e.firing) { e.carry = 0; continue; }
            double rate = rate(e.fuel, e.speed);
            double old = e.carry, total = old + rate * dt;
            int count = (int) Math.floor(total + 1e-9);
            e.carry = Math.max(0, total - count);
            Vec3 right = new Vec3(e.direction.z, 0, -e.direction.x);
            if (right.lengthSqr() < 1e-9) right = new Vec3(1, 0, 0);
            right = right.normalize();
            Vec3 up = right.cross(e.direction);
            for (int i = 0; i < count; i++) {
                double sx = random.nextDouble(-SPREAD[e.fuel], SPREAD[e.fuel]);
                double sy = random.nextDouble(-SPREAD[e.fuel], SPREAD[e.fuel]);
                Vec3 v = e.direction.scale(Math.cos(sy)).add(up.scale(Math.sin(sy))).add(right.scale(sx)).scale(e.speed);
                Drop d = new Drop(++nextId, e.owner, e.fuel, e.muzzle, v, e.direction, e.speed);
                // Births are spaced in time, including the fractional carry from the preceding frame.
                double age = Math.max(0, dt - (i + 1 - old) / rate);
                d.frameAge = age;
                if (world.wet(d.position, d.position, d.fuel)) finish(d, null, world);
                else if (age > 1e-10) advance(d, age, world);
                if (d.frameAge >= 0) drops.add(d);
                emitted++; e.emitted++;
            }
        }
        // Do not retain departed remote shooters for the lifetime of the level.
        emitters.values().removeIf(e -> !e.firing && time - e.lastPacket > 30);
    }

    void clear() {
        emitters.clear(); drops.clear(); time = 0;
        emitted = tongues = endedCount = 0; endedLength = 0;
    }
}
