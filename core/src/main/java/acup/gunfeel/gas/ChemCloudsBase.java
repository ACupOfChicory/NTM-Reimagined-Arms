package acup.gunfeel.gas;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.CoreServices;
import acup.gunfeel.GameMath;
import acup.gunfeel.compat.Feature;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.ChemShots;
import acup.gunfeel.host.GasBodies;
import acup.gunfeel.host.GasGround;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;
import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeCloudSet;
import acup.gunfeel.smoke.SmokeKind;

/**
 * NTM's gas weapons letting this mod's clouds out, on the server: the phosgene creeper's blast, and the chemical
 * thrower's stream gathered into clouds; the NTM gases' clouds doing what NTM's mist of the fluid does. What it is and
 * why: 26.2's {@code ChemClouds}. Here the streams, the shares taken and whom a cloud spares, and every decision;
 * the clouds let out and the mist's rule are {@link ChemShots} (26.2: {@code ChemClouds.Reads}), the living in a
 * cloud {@link GasBodies#near}, the clouds {@link GasGround#clouds}, the time the level's {@link WorldView}.
 */
public class ChemCloudsBase {
    /** The phosgene creeper's cloud: NTM's mist is 10 by 10 by 5 blocks; the gas sinks into a sheet half as high. */
    public static final float CREEPER_SCALE = 1.25F;
    /** A grenade's worth of gas a blob: half a grenade a second at one blob a tick (NTM: 3 mB a tick). */
    public static final float PER_BLOB = 0.5F / 20F;
    /** Ticks a stream's blobs are gathered before they go out as one. */
    public static final int GATHER = 10;
    /** A stream nothing came from for this long is forgotten (its cloud is not fed any more). */
    static final int FORGET = 200;
    /** Least density at a head that counts. */
    public static final float LEAST = 0.02F;
    /** Ticks between two of a radioactive cloud's contaminations of the ground (NTM's mist: every tick). */
    static final int RAD_EVERY = 20;

    private record Key(int thrower, SmokeKind kind) {
    }

    private static final class Stream {
        long first = -1, last;
        int blobs;
        double x, y, z, dx, dy, dz;
        // where the last blob ended
        double lx, ly, lz;
        int cloud = -1;
    }

    // all on the server's thread; the values hold their level, so a level's are dropped on its unload (forget), not by
    // the weak keys
    private static final Map<Object, Map<Key, Stream>> STREAMS = new WeakHashMap<>();
    // what each one has taken of a cloud's NTM rule, by gas: a whole one is one tick of NTM's mist
    private static final Map<Object, Map<Body, float[]>> TAKEN = new WeakHashMap<>();
    private static final Map<Object, ChemSpare> SPARES = new WeakHashMap<>();
    // the living in a cloud's box and the eyes of one, for affect: one buffer for all levels (the server's thread), the
    // living let go of at the end of each tick
    private static final List<Body> NEAR = new ArrayList<>();
    private static final double[] EYE = new double[3];

    private static final class Ports {
        static final ChemShots SHOTS = CoreServices.load(ChemShots.class, ChemShots.MISSING);
        static final GasGround GROUND = CoreServices.load(GasGround.class, GasGround.MISSING);
        static final GasBodies BODIES = CoreServices.load(GasBodies.class, GasBodies.MISSING);
    }

    protected ChemCloudsBase() {
    }

    /**
     * The phosgene creeper went off at x, y, z: its cloud is let out. False (nothing let out, NTM's mist goes as it
     * was) with smoke off or the spot shut in.
     */
    public static boolean creeper(Object level, double x, double y, double z) {
        return creeper(level, x, y, z, Ports.SHOTS, Ports.GROUND);
    }

    static boolean creeper(Object level, double x, double y, double z, ChemShots port, GasGround ground) {
        // NTM's gas, then this mod's smoke: the order the version read them in
        if (!(Feature.NTM_GAS.on() && port.on())) return false;
        return ground.spawn(level, x, y + 0.5, z, 0, -1, 0, GasKind.PHOSGENE.smoke(), CREEPER_SCALE) >= 0;
    }

    /** NTM's gas and smoke on (the thrower's blobs count only then). */
    public static boolean on() {
        return Feature.NTM_GAS.on() && Ports.SHOTS.on();
    }

    /**
     * A chemical thrower's blob of gas {@code kind} ended at x, y, z going dx, dy, dz; {@code thrower} the id of whoever
     * threw it, -1 for none. The caller has seen to {@link #on()} and the kind.
     */
    public static void blob(Object level, int thrower, SmokeKind kind, double x, double y, double z, double dx, double dy, double dz) {
        blob(level, Worlds.of(level), thrower, kind, x, y, z, dx, dy, dz);
    }

    static void blob(Object level, WorldView world, int thrower, SmokeKind kind, double x, double y, double z, double dx, double dy, double dz) {
        Key key = new Key(thrower, kind);
        Stream s = STREAMS.computeIfAbsent(level, l -> new HashMap<>()).computeIfAbsent(key, k -> new Stream());
        long now = world.gameTime();
        if (s.blobs == 0) s.first = now;
        s.last = now;
        s.blobs++;
        s.lx = x;
        s.ly = y;
        s.lz = z;
        s.x += x;
        s.y += y;
        s.z += z;
        s.dx += dx;
        s.dy += dy;
        s.dz += dz;
    }

    /** Once a level tick: the gathered blobs go out, and the NTM gases' clouds do their work. */
    public static void tick(Object level) {
        tick(level, Worlds.of(level), Ports.SHOTS, Ports.GROUND, Ports.BODIES);
    }

    static void tick(Object level, WorldView world, ChemShots port, GasGround ground, GasBodies bodies) {
        Map<Key, Stream> streams = STREAMS.get(level);
        long now = world.gameTime();
        ChemSpare spare = SPARES.get(level);
        if (spare != null) spare.expire(now);
        if (streams != null && !streams.isEmpty()) {
            for (Iterator<Map.Entry<Key, Stream>> it = streams.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<Key, Stream> e = it.next();
                Stream s = e.getValue();
                if (s.blobs > 0 && now - s.first >= GATHER) let(level, world, port, ground, e.getKey(), s);
                else if (s.blobs == 0 && now - s.last > FORGET) it.remove();
            }
        }
        affect(level, world, port, ground, bodies);
    }

    // a stream's gathered blobs go out where they ended on average: feeding its cloud, or as a new one
    private static void let(Object level, WorldView world, ChemShots port, GasGround ground, Key key, Stream s) {
        SmokeKind kind = key.kind();
        int n = s.blobs;
        double ax = s.x / n, ay = s.y / n, az = s.z / n, dx = s.dx, dy = s.dy, dz = s.dz;
        float scale = n * PER_BLOB;
        s.blobs = 0;
        s.x = s.y = s.z = s.dx = s.dy = s.dz = 0;
        if (!(s.cloud >= 0 && port.feed(level, s.cloud, ax, ay, az, dx, dy, dz, scale))) {
            s.cloud = ground.spawn(level, ax, ay, az, dx, dy, dz, kind, scale);
            // the middle of blobs that ended in two places can be in a wall: then where the last one ended
            if (s.cloud < 0) s.cloud = ground.spawn(level, s.lx, s.ly, s.lz, dx, dy, dz, kind, scale);
        }
        // the gas comes out STIR_AHEAD ticks on, over the kind's release
        if (s.cloud >= 0 && key.thrower() >= 0)
            SPARES.computeIfAbsent(level, l -> new ChemSpare()).let(s.cloud, key.thrower(), world.gameTime(), SmokeCloudSet.STIR_AHEAD + kind.release());
    }

    /** The one a cloud spares now (its own thrower, for a while: {@link ChemSpare}), by its id, or -1; none with NTM's gas off. */
    public static int spares(Object level, SmokeCloud c) {
        return Feature.NTM_GAS.on() ? spares(level, Worlds.of(level), c) : -1;
    }

    static int spares(Object level, WorldView world, SmokeCloud c) {
        ChemSpare s = SPARES.get(level);
        return s == null ? -1 : s.spares(c.id, world.gameTime());
    }

    /** Forgets a level's streams and doses (it unloads). */
    public static void forget(Object level) {
        forget(level, Ports.SHOTS);
    }

    static void forget(Object level, ChemShots port) {
        STREAMS.remove(level);
        TAKEN.remove(level);
        port.forget(level);
        SPARES.remove(level);
    }

    /**
     * The NTM gases' clouds on the living: NTM's mist of the fluid, one of its ticks for every whole of the density at
     * the head taken over the ticks (a cloud at density 1 is the mist itself; at 0.25, one of its ticks in four), and the
     * radioactive ones contaminate the ground under their middle as the mist does.
     */
    static void affect(Object level, WorldView world, ChemShots port, GasGround ground, GasBodies bodies) {
        SmokeCloudSet<?> all = ground.clouds(level);
        Map<Body, float[]> was = TAKEN.get(level);
        if (all == null || all.isEmpty()) {
            if (was != null) TAKEN.remove(level);
            return;
        }
        // made at the first one in an NTM gas: a level with only smoke and this mod's gases makes nothing a tick
        Map<Body, float[]> taken = null;
        List<Body> near = NEAR;
        double[] eye = EYE;
        long time = world.gameTime();
        try {
            taken = affectClouds(level, world, port, bodies, all, was, time, near, eye);
        } finally {
            near.clear();
        }
        if (taken != null) TAKEN.put(level, taken);
        else if (was != null) TAKEN.remove(level);
    }

    private static @Nullable Map<Body, float[]> affectClouds(Object level, WorldView world, ChemShots port, GasBodies bodies, SmokeCloudSet<?> all,
            @Nullable Map<Body, float[]> was, long time, List<Body> near, double[] eye) {
        Map<Body, float[]> taken = null;
        for (SmokeCloud c : all.clouds()) {
            NtmGas gas = NtmGas.of(c.kind());
            if (gas == null || !c.grid.occupied()) continue;
            Object props = port.ready(level, gas);
            if (props == null) continue;
            int[] b = c.grid.box();
            if (time % RAD_EVERY == 0) {
                float perMB = port.radPerMB(props);
                if (!Float.isNaN(perMB)) {
                    float share = Math.min(1F, c.grid.total() / (gas.smoke().fill() * NtmGas.VOLUME * Math.max(0.05F, c.scale)));
                    port.contaminate(level, c.baseX() + (b[0] + b[3]) / 2, c.baseY() + b[1], c.baseZ() + (b[2] + b[5]) / 2, perMB * 2F * RAD_EVERY * share);
                }
            }
            near.clear();
            int spared = spares(level, world, c);
            bodies.near(level, c.baseX() + b[0], c.baseY() + b[1], c.baseZ() + b[2], c.baseX() + b[3] + 1, c.baseY() + b[4] + 1, c.baseZ() + b[5] + 1, near);
            for (Body e : near) {
                if (e.id() == spared) continue;
                e.eye(eye);
                float v = Math.min(1F, c.cell(GameMath.floor(eye[0]), GameMath.floor(eye[1]), GameMath.floor(eye[2])));
                if (v < LEAST) continue;
                if (taken == null) taken = new IdentityHashMap<>();
                float[] t = taken.computeIfAbsent(e, k -> {
                    float[] before = was != null ? was.get(k) : null;
                    return before != null ? before : new float[NtmGas.values().length];
                });
                t[gas.ordinal()] += v;
                if (t[gas.ordinal()] < 1F) continue;
                t[gas.ordinal()] -= 1F;
                port.mistAffect(level, gas, props, e, v);
            }
        }
        return taken;
    }

    /** For the stand: how many streams gather now. */
    public static int streams(Object level) {
        Map<Key, Stream> s = STREAMS.get(level);
        return s == null ? 0 : s.size();
    }

    // for the tests: the living still held in the buffer (none between ticks)
    static int nearHeld() {
        return NEAR.size();
    }

    // for the tests: how many clouds of a level spare someone (or did, till the next tick's expire)
    static int sparing(Object level) {
        ChemSpare s = SPARES.get(level);
        return s == null ? 0 : s.size();
    }

    // for the tests: the shares a level's living have taken
    static Map<Body, float[]> takenNow(Object level) {
        Map<Body, float[]> t = TAKEN.get(level);
        return t == null ? Map.of() : t;
    }
}
