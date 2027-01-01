package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.ntmarms.BulletRuleText;
import acup.ntmarms.GameRandom;
import acup.ntmarms.ServerSettings;
import acup.ntmarms.host.Body;
import acup.ntmarms.host.BulletBlocks;
import acup.ntmarms.host.Gl54World;
import acup.ntmarms.host.RayHit;
import acup.ntmarms.host.WorldView;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// G4b: f94badb's flight, fuse and measure on the game's Vec3, AABB and betweenClosed, versus core on the same ports.
// Immutable point field reads (px/py/pz) are compared as a multiset: old Java evaluates the offset before reading the
// points inside distance(), core reads them before the offset. All other calls and map operations stay in order.
class Gl54GrenadesSameTest {
    static final long FLIGHT_SEED = 0x54B26F94BADBL, RANGE_SEED = 0x54B64F94BADBL;
    static final Object LEVEL = "level", SHOOTER = "shooter";
    // the shooter's body: what the rangefinder's rays must be told by (the blast's rays are told by none)
    static final Body BODY = (Body) Proxy.newProxyInstance(Gl54GrenadesSameTest.class.getClassLoader(), new Class<?>[] {Body.class},
            (o, m, a) -> switch (m.getName()) {
                case "toString" -> "body";
                case "hashCode" -> 54;
                case "equals" -> o == a[0];
                default -> throw new AssertionError(m.getName());
            });

    record Hit(Vec3 at, boolean entity) { }
    record Gun(Vec3 target, float range, int offset) { }
    record Mob(int id, AABB box, float radius) { }

    static final class Bullet {
        final int id;
        Vec3 old, pos;
        Gun gun;
        boolean client, bullet = true, server = true, removed, gas, frag;
        float damage = 45;

        Bullet(int id, Vec3 old, Vec3 pos) { this.id = id; this.old = old; this.pos = pos; }
        @Override public String toString() { return "bullet" + id; }
    }

    // This is the old control flow copied from f94badb. Game accesses alone go through the fake world.
    static final class Old {
        static void update(Bullet e, World w) {
            if (w.p.clientSide(e)) return;
            Vec3 start = (Vec3) w.starts.get(e);
            if (start == null) {
                start = (Vec3) w.p.oldPos(e);
                w.starts.put(e, start);
                if (w.p.bullet(e)) light(e, start, w);
            }
            if (w.p.bullet(e)) step(e, start, w);
        }

        static void light(Bullet bullet, Vec3 start, World w) {
            if (!Gl54Server.enabled()) return;
            Object stack = w.p.hand(bullet);
            if (stack == null) return;
            Vec3 target = (Vec3) w.p.target(stack);
            double f = target != null ? distance(target, start, w.p.offset(stack), w) : distance(w.p.range(stack), w.p.offset(stack));
            if (!Double.isNaN(f)) w.fuses.put(bullet, f);
        }

        static double distance(Vec3 target, Vec3 start, int offset, World w) {
            if (target == null) return Double.NaN;
            return Gl54Flight.fuse(w.p.px(target), w.p.pz(target), w.p.px(start), w.p.pz(start), offset);
        }

        static double distance(float range, int offset) { return Gl54Flight.fuse(range, offset); }

        static void step(Bullet bullet, Vec3 start, World w) {
            Double f = w.fuses.get(bullet);
            if (f == null || w.p.removed(bullet)) return;
            double d0 = Math.hypot(w.p.xo(bullet) - w.p.px(start), w.p.zo(bullet) - w.p.pz(start)),
                    d1 = Math.hypot(w.p.x(bullet) - w.p.px(start), w.p.z(bullet) - w.p.pz(start));
            double t = Gl54Flight.crossing(d0, d1, f);
            if (Double.isNaN(t)) return;
            Vec3 at = new Vec3(w.p.xo(bullet), w.p.yo(bullet), w.p.zo(bullet))
                    .lerp(new Vec3(w.p.x(bullet), w.p.y(bullet), w.p.z(bullet)), t);
            w.fuses.remove(bullet);
            impact(bullet, (Hit) w.p.fuseHit(at.x, at.y, at.z), w);
        }

        static double flown(Bullet bullet, Vec3 at, World w) {
            Vec3 start = (Vec3) w.starts.get(bullet);
            return start == null ? 0.0 : new Vec3(w.p.px(start), w.p.py(start), w.p.pz(start)).distanceTo(at);
        }

        static Vec3 location(Hit hit, World w) {
            double[] at = new double[3];
            w.p.location(hit, at);
            return new Vec3(at[0], at[1], at[2]);
        }

        static void impact(Bullet bullet, Hit hit, World w) {
            Object level = w.p.serverLevel(bullet);
            if (level == null) return;
            double flown = flown(bullet, location(hit, w), w);
            Vec3 start = (Vec3) w.starts.remove(bullet);
            if (w.p.watching()) w.p.watch(hit, flown, Gl54Server.enabled() && Gl54Flight.armed(flown), start);
            if (!Gl54Server.enabled() || !Gl54Flight.armed(flown)) {
                if (w.p.entityHit(hit)) w.p.dud(bullet, 4F);
                else w.p.discard(bullet);
                return;
            }
            if (w.p.gas(level, bullet, hit)) {
                w.p.discard(bullet);
                return;
            }
            if (w.frag(bullet, hit)) return;
            w.p.explode(bullet, hit, 3F / 2F);
            breakGlass(level, bullet, location(hit, w), w);
            w.p.discard(bullet);
        }

        static void breakGlass(Object level, Bullet bullet, Vec3 centre, World w) {
            int r = (int) Math.ceil(3F);
            BlockPos middle = BlockPos.containing(centre);
            for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-r, -r, -r), middle.offset(r, r, r))) {
                int state = w.view.state(pos.getX(), pos.getY(), pos.getZ());
                if (w.view.air(state) || !glass(state, w)) continue;
                Vec3 target = Vec3.atCenterOf(pos);
                double d = Gl54Flight.distanceToBlock(centre.x, centre.y, centre.z, pos.getX(), pos.getY(), pos.getZ());
                float damage = Gl54Flight.damageAt(d);
                if (damage <= 0F || !reaches(centre, pos, target, w)) continue;
                w.p.glassHit(bullet, pos.getX(), pos.getY(), pos.getZ(), damage);
            }
        }

        static boolean reaches(Vec3 centre, BlockPos pos, Vec3 target, World w) {
            RayHit first = new RayHit();
            w.view.clip(centre.x, centre.y, centre.z, target.x, target.y, target.z, WorldView.COLLIDER, WorldView.FLUID_NONE, null, first);
            return !first.block || new BlockPos(first.bx, first.by, first.bz).equals(pos);
        }

        static boolean glass(int state, World w) {
            BulletRuleText.Break rule = w.blocks.rule(state);
            if (rule == null || rule.mode() == 0) return false;
            return w.p.glassNamed(state);
        }

        static Hit measure(World w) {
            double[] v = new double[3];
            w.p.eye(SHOOTER, v);
            Vec3 eye = new Vec3(v[0], v[1], v[2]);
            w.p.look(SHOOTER, v);
            Vec3 look = new Vec3(v[0], v[1], v[2]);
            Vec3 end = eye.add(look.scale(200.0));
            Vec3 blockAt = null;
            Vec3 from = eye;
            for (int i = 0; i < 64; i++) {
                RayHit hit = new RayHit();
                w.view.clip(from.x, from.y, from.z, end.x, end.y, end.z, WorldView.COLLIDER, WorldView.FLUID_NONE, w.p.body(SHOOTER), hit);
                if (!hit.block) break;
                BlockPos pos = new BlockPos(hit.bx, hit.by, hit.bz);
                if (w.p.through(w.view.state(pos.getX(), pos.getY(), pos.getZ()))) {
                    from = new Vec3(hit.x, hit.y, hit.z).add(look.scale(0.01));
                    continue;
                }
                blockAt = new Vec3(hit.x, hit.y, hit.z);
                break;
            }
            double limit = blockAt == null ? 200.0 : blockAt.distanceTo(eye);
            Vec3 stop = eye.add(look.scale(limit));
            AABB box = new AABB(eye, stop).inflate(1.0);
            double best = Double.MAX_VALUE;
            Vec3 where = blockAt;
            boolean entity = false;
            for (Object e : w.p.pickable(LEVEL, SHOOTER, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ)) {
                double[] at = new double[3];
                if (!w.p.pick(e, eye.x, eye.y, eye.z, stop.x, stop.y, stop.z, at)) continue;
                Vec3 hit = new Vec3(at[0], at[1], at[2]);
                double d = hit.distanceTo(eye);
                if (d < best) {
                    best = d;
                    where = hit;
                    entity = true;
                }
            }
            if (where == null) return null;
            return new Hit(where, entity);
        }
    }

    static String bits(Object value) {
        if (value instanceof Double d) return "d" + Long.toHexString(Double.doubleToRawLongBits(d));
        if (value instanceof Float f) return "f" + Integer.toHexString(Float.floatToRawIntBits(f));
        if (value instanceof Vec3 v) return "v[" + bits(v.x) + "," + bits(v.y) + "," + bits(v.z) + "]";
        if (value instanceof Hit h) return "hit[" + bits(h.at) + "," + h.entity + "]";
        if (value instanceof Gun g) return "gun[" + bits(g.target) + "," + bits(g.range) + "," + g.offset + "]";
        if (value instanceof Mob m) return "mob" + m.id;
        if (value instanceof Object[] a) return Arrays.stream(a).map(Gl54GrenadesSameTest::bits).toList().toString();
        return String.valueOf(value);
    }

    static final class TraceMap<V> extends HashMap<Object, V> {
        final World world;
        final String name;
        TraceMap(World world, String name) { this.world = world; this.name = name; }
        @Override public V get(Object key) { world.log(name + ".get", key); return super.get(key); }
        @Override public V put(Object key, V value) { world.log(name + ".put", key, value); return super.put(key, value); }
        @Override public V remove(Object key) { world.log(name + ".remove", key); return super.remove(key); }
    }

    static final class World {
        final List<String> log = new ArrayList<>();
        final List<String> fields = new ArrayList<>();
        final Map<Object, Object> starts = new TraceMap<>(this, "STARTS");
        final Map<Object, Double> fuses = new TraceMap<>(this, "FUSES");
        Random dice;
        int salt;
        boolean watching, measuring, miss;
        int throughCount, clipIndex;
        Vec3 eye = Vec3.ZERO, look = new Vec3(1, 0, 0);
        final List<Mob> mobs = new ArrayList<>();
        final Map<Integer, Vec3> picks = new HashMap<>();
        final Map<String, Integer> coverage = new HashMap<>();

        World(long seed) { dice = new Random(seed); salt = (int) seed; }
        void log(String name, Object... args) { log.add(name + " " + bits(args)); }
        void cover(String name) { coverage.merge(name, 1, Integer::sum); }
        boolean frag(Object bullet, Object hit) { log("frag", bullet, hit); cover("frag:" + ((Bullet) bullet).frag); return ((Bullet) bullet).frag; }

        final GameRandom random = (GameRandom) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {GameRandom.class}, (o, m, a) -> {
            assertEquals("nextLong", m.getName());
            long next = this.dice.nextLong();
            log("nextLong", next);
            return next;
        });

        final Gl54World p = (Gl54World) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Gl54World.class}, (o, m, a) -> {
            String n = m.getName();
            // newer than the old body: no kind that goes off by itself near an enemy, and the blow on the one struck (Gl54FuseStepTest's)
            if (n.equals("kind") || n.equals("strike")) return null;
            // newer too: the rangefinder could not be switched off
            if (n.equals("smart")) return true;
            // Keep the count, identity, component and result bits, independent of evaluation order.
            if (List.of("px", "py", "pz").contains(n)) {
                Vec3 v = (Vec3) a[0];
                double value = n.equals("px") ? v.x : n.equals("py") ? v.y : v.z;
                fields.add(n + " " + bits(v) + " -> " + bits(value));
                return value;
            }
            if (List.of("x", "y", "z", "xo", "yo", "zo").contains(n)) {
                log(n, a);
                Bullet b = (Bullet) a[0];
                Vec3 v = n.endsWith("o") ? b.old : b.pos;
                return n.startsWith("x") ? v.x : n.startsWith("y") ? v.y : v.z;
            }
            // Output arrays are not arguments of the game call.
            Object[] args = a == null ? new Object[0] : a;
            if (List.of("location", "eye", "look", "pick").contains(n)) args = Arrays.copyOf(args, args.length - 1);
            log(n, args);
            switch (n) {
                case "clientSide": cover("client:" + ((Bullet) a[0]).client); return ((Bullet) a[0]).client;
                case "oldPos": return ((Bullet) a[0]).old;
                case "bullet": cover("bullet:" + ((Bullet) a[0]).bullet); return ((Bullet) a[0]).bullet;
                case "removed": cover("removed:" + ((Bullet) a[0]).removed); return ((Bullet) a[0]).removed;
                case "hand": cover("hand:" + (((Bullet) a[0]).gun != null)); return ((Bullet) a[0]).gun;
                case "target": cover("target:" + (((Gun) a[0]).target != null)); return ((Gun) a[0]).target;
                case "range": cover("rangeNaN:" + Float.isNaN(((Gun) a[0]).range)); return ((Gun) a[0]).range;
                case "offset": return ((Gun) a[0]).offset;
                case "fuseHit": return new Hit(new Vec3((double) a[0], (double) a[1], (double) a[2]), false);
                case "serverLevel": cover("server:" + ((Bullet) a[0]).server); return ((Bullet) a[0]).server ? LEVEL : null;
                case "location": fill(((Hit) a[0]).at, (double[]) a[1]); return null;
                case "watching": cover("watch:" + watching); return watching;
                case "watch": return null;
                case "entityHit": cover("entityHit:" + ((Hit) a[0]).entity); return ((Hit) a[0]).entity;
                case "dud": ((Bullet) a[0]).damage = (float) a[1]; return null;
                case "discard": ((Bullet) a[0]).removed = true; return null;
                case "gas": cover("gas:" + ((Bullet) a[1]).gas); return ((Bullet) a[1]).gas;
                case "explode": cover("explode"); return null;
                case "glassNamed": cover("glass:" + a[0]); return (int) a[0] == 1 || (int) a[0] == 2 || (int) a[0] == 3;
                case "glassHit": cover("glassHit"); return null;
                case "eye": fill(eye, (double[]) a[1]); return null;
                case "look": fill(look, (double[]) a[1]); return null;
                case "body": return BODY;
                case "through": return (int) a[0] == 8;
                case "pickable": return mobs;
                case "pick": {
                    Mob mob = (Mob) a[0];
                    if (picks.containsKey(mob.id)) {
                        fill(picks.get(mob.id), (double[]) a[7]);
                        return true;
                    }
                    var at = mob.box.inflate(mob.radius).clip(new Vec3((double) a[1], (double) a[2], (double) a[3]), new Vec3((double) a[4], (double) a[5], (double) a[6]));
                    if (at.isEmpty()) return false;
                    fill(at.get(), (double[]) a[7]);
                    return true;
                }
                default: throw new AssertionError(n);
            }
        });

        final WorldView view = (WorldView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {WorldView.class}, (o, m, a) -> {
            String n = m.getName();
            if (n.equals("random")) { log("random"); return random; }
            // every chunk is there: the ray as before (cut short where one is not: core's RangeFinderChunksTest)
            if (n.equals("chunkReady")) return true;
            log(n, n.equals("clip") ? Arrays.copyOf(a, 9) : a);
            switch (n) {
                case "state":
                    if (measuring) return clipIndex <= throughCount ? 8 : 9;
                    return Math.floorMod((int) a[0] * 31 + (int) a[1] * 17 + (int) a[2] * 7 + this.salt, 8);
                case "air": cover("air:" + a[0]); return (int) a[0] == 0;
                case "clip": {
                    RayHit hit = (RayHit) a[9];
                    if (measuring) {
                        int i = clipIndex++;
                        hit.block = i < throughCount || !miss;
                        // Successive hits follow the ray, independent of the incoming origin: the 0.01 shift is observable.
                        double t = Math.min(0.9, (i + 1) / 100.0);
                        hit.x = eye.x + look.x * 200 * t;
                        hit.y = eye.y + look.y * 200 * t;
                        hit.z = eye.z + look.z * 200 * t;
                        BlockPos pos = BlockPos.containing(hit.x, hit.y, hit.z);
                        hit.bx = pos.getX(); hit.by = pos.getY(); hit.bz = pos.getZ();
                    } else {
                        int x = (int) Math.floor((double) a[3]), y = (int) Math.floor((double) a[4]), z = (int) Math.floor((double) a[5]);
                        int kind = Math.floorMod(x + y * 3 + z * 5 + this.salt, 3);
                        cover("occlusion:" + kind);
                        hit.block = kind != 0;
                        // a miss tells another block too: what it says then must not matter
                        hit.bx = x + (kind == 1 ? 0 : 1); hit.by = y; hit.bz = z;
                        hit.x = (double) a[3]; hit.y = (double) a[4]; hit.z = (double) a[5];
                    }
                    return hit.block;
                }
                default: throw new AssertionError(n);
            }
        });

        final BulletBlocks blocks = (BulletBlocks) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {BulletBlocks.class}, (o, m, a) -> {
            assertEquals("rule", m.getName());
            log("rule", a);
            int state = (int) a[0];
            cover("rule:" + state);
            if (state == 4) return null;
            return new BulletRuleText.Break(state == 5 ? 0 : 1, 10F, false, false, false, null, 0F, 1F, 0F);
        });

        static void fill(Vec3 v, double[] out) { out[0] = v.x; out[1] = v.y; out[2] = v.z; }
        void update(Bullet b) { Gl54Grenades.update(b, p, blocks, l -> view, (x, h, ahead) -> frag(x, h), starts, fuses); }
        void impact(Bullet b, Hit hit) { Gl54Grenades.impact(b, hit, false, p, blocks, l -> view, (x, h, ahead) -> frag(x, h), starts); }
    }

    static void same(World old, World now, String where) {
        assertEquals(old.log, now.log, where + " calls");
        assertEquals(old.fields.stream().sorted().toList(), now.fields.stream().sorted().toList(), where + " point reads");
        assertEquals(map(old.starts), map(now.starts), where + " STARTS");
        assertEquals(map(old.fuses), map(now.fuses), where + " FUSES");
        // Test the next draw after EVERY operation, including early returns and pure range measurement.
        assertEquals(old.view.random().nextLong(), now.view.random().nextLong(), where + " dice");
        assertEquals(old.log, now.log, where + " dice calls");
        old.log.clear(); now.log.clear(); old.fields.clear(); now.fields.clear();
    }

    static Map<String, String> map(Map<?, ?> values) {
        Map<String, String> out = new java.util.TreeMap<>();
        values.forEach((k, v) -> out.put(bits(k), bits(v)));
        return out;
    }

    static Bullet copy(Bullet b) {
        Bullet c = new Bullet(b.id, b.old, b.pos);
        c.gun = b.gun; c.client = b.client; c.bullet = b.bullet; c.server = b.server;
        c.removed = b.removed; c.gas = b.gas; c.frag = b.frag;
        return c;
    }

    @Test
    void twoThousandInterleavedFlights() {
        assertTrue(Gl54Server.enabled());
        Random scenes = new Random(FLIGHT_SEED);
        Map<String, Integer> coverage = new HashMap<>();
        for (int scene = 0; scene < 2048; scene++) {
            long seed = scenes.nextLong();
            Random r = new Random(seed);
            World old = new World(seed), now = new World(seed);
            old.watching = now.watching = r.nextBoolean();
            int count = 3 + r.nextInt(4);
            Bullet[] a = new Bullet[count], b = new Bullet[count];
            for (int i = 0; i < count; i++) {
                Vec3 start = new Vec3(r.nextDouble() * 60 - 30, r.nextDouble() * 100 - 50, r.nextDouble() * 60 - 30);
                Bullet e = new Bullet(i, start, start);
                e.client = r.nextInt(12) == 0; e.server = !e.client && r.nextInt(12) != 0;
                e.bullet = r.nextInt(10) != 0;
                e.gas = r.nextInt(4) == 0; e.frag = r.nextInt(3) == 0;
                int mode = r.nextInt(4);
                if (mode != 0) e.gun = new Gun(mode == 1 ? start.add(r.nextDouble() * 20, 0, r.nextDouble() * 5) : null,
                        mode == 3 ? Float.NaN : 3 + r.nextFloat() * 16, r.nextInt(7) - 3);
                a[i] = e; b[i] = copy(e);
            }
            for (int tick = 0; tick < 9; tick++) {
                int first = r.nextInt(count);
                for (int j = 0; j < count; j++) {
                    int i = (first + j) % count;
                    Bullet e = a[i], f = b[i];
                    e.old = f.old = e.pos;
                    e.pos = f.pos = e.pos.add(r.nextDouble() * 5, r.nextDouble() - 0.5, r.nextDouble() * 2 - 1);
                    if (r.nextInt(35) == 0) e.removed = f.removed = true;
                    Old.update(e, old); now.update(f);
                    String at = "seed=" + seed + " scene=" + scene + " tick=" + tick + " entity=" + i;
                    same(old, now, at);
                    assertEquals(e.removed, f.removed, at); assertEquals(bits(e.damage), bits(f.damage), at);
                    if (e.bullet && r.nextInt(7) == 0) {
                        Hit hit = new Hit(e.pos, r.nextBoolean());
                        Old.impact(e, hit, old); now.impact(f, hit);
                        same(old, now, at + " impact");
                        assertEquals(e.removed, f.removed, at); assertEquals(bits(e.damage), bits(f.damage), at);
                    }
                }
            }
            old.coverage.forEach((k, v) -> coverage.merge(k, v, Integer::sum));
        }
        for (String key : List.of("client:true", "bullet:false", "server:false", "removed:true", "hand:false", "target:true", "target:false",
                "rangeNaN:true", "watch:true", "watch:false", "entityHit:true", "entityHit:false", "gas:true", "gas:false", "frag:true", "frag:false",
                "explode", "glass:1", "glass:2", "glass:3", "rule:4", "rule:5", "air:0", "occlusion:0", "occlusion:1", "occlusion:2", "glassHit"))
            assertTrue(coverage.getOrDefault(key, 0) > 0, key);
    }

    static Hit measureSame(World old, World now, String where) {
        old.measuring = now.measuring = true;
        old.clipIndex = now.clipIndex = 0;
        Hit a = Old.measure(old);
        RangeFinder.Found f = RangeFinder.measure(LEVEL, SHOOTER, now.p, l -> now.view);
        Hit b = f == null ? null : new Hit(new Vec3(f.x(), f.y(), f.z()), f.entity());
        assertEquals(bits(a), bits(b), where);
        same(old, now, where);
        return b;
    }

    @Test
    void twoThousandRangeScenesIncludingAllThroughCounts() {
        Random r = new Random(RANGE_SEED);
        for (int scene = 0; scene < 2130; scene++) {
            long seed = r.nextLong();
            World old = new World(seed), now = new World(seed);
            old.throughCount = now.throughCount = scene % 71;
            old.miss = now.miss = r.nextBoolean();
            old.eye = now.eye = new Vec3(r.nextDouble() * 200 - 100, r.nextDouble() * 100 - 50, r.nextDouble() * 200 - 100);
            old.look = now.look = new Vec3(r.nextDouble() * 2 - 1, r.nextDouble() * 2 - 1, r.nextDouble() * 2 - 1).normalize();
            for (int i = 0, count = r.nextInt(8); i < count; i++) {
                Vec3 point = old.eye.add(old.look.scale(r.nextDouble() * 240));
                if (i % 3 == 0) point = point.add(4, 4, 4);
                Mob mob = new Mob(i, new AABB(point.x - .4, point.y - .8, point.z - .4, point.x + .4, point.y + .8, point.z + .4), .1F);
                old.mobs.add(mob); now.mobs.add(mob);
            }
            measureSame(old, now, "range seed=" + seed + " through=" + old.throughCount);
            assertTrue(old.clipIndex <= 64);
            assertEquals(old.throughCount >= 64 ? 64 : old.throughCount + 1, old.clipIndex);
        }
    }

    @Test
    void equalDistanceKeepsTheFirstMobAndNearerMobWins() {
        World old = new World(54), now = new World(54);
        // Synthetic port answers with exactly equal lengths and different bits make the tie observable.
        old.miss = now.miss = true;
        Mob first = new Mob(0, new AABB(3, 0, -1, 5, 10, 1), 0);
        Mob second = new Mob(1, new AABB(0, 3, -1, 10, 5, 1), 0);
        old.mobs.add(first); old.mobs.add(second); now.mobs.addAll(old.mobs);
        old.picks.put(0, new Vec3(3, 4, 0)); old.picks.put(1, new Vec3(4, 3, 0)); now.picks.putAll(old.picks);
        measureSame(old, now, "equal mobs");
    }

    @Test
    void exactArmingDistanceAndStepEndpoints() {
        for (double distance : new double[] {Math.nextDown(3.0), 3.0, Math.nextUp(3.0)}) {
            for (boolean entity : new boolean[] {false, true}) {
                World old = new World(54), now = new World(54);
                Bullet a = new Bullet(0, Vec3.ZERO, new Vec3(distance, 0, 0)), b = copy(a);
                old.starts.put(a, Vec3.ZERO); now.starts.put(b, Vec3.ZERO);
                Hit hit = new Hit(a.pos, entity);
                Old.impact(a, hit, old); now.impact(b, hit);
                same(old, now, "arming " + distance + " entity=" + entity);
                assertEquals(a.damage, b.damage); assertEquals(a.removed, b.removed);
            }
        }
        // t=0 (already exactly at the fuse) is rejected; t=1 bursts at the end of this step.
        for (boolean atStart : new boolean[] {true, false}) {
            World old = new World(54), now = new World(54);
            Bullet a = new Bullet(0, new Vec3(atStart ? 3 : 2, 0, 0), new Vec3(atStart ? 4 : 3, 0, 0)), b = copy(a);
            old.starts.put(a, Vec3.ZERO); now.starts.put(b, Vec3.ZERO);
            old.fuses.put(a, 3.0); now.fuses.put(b, 3.0);
            Old.step(a, Vec3.ZERO, old);
            Gl54Grenades.step(b, Vec3.ZERO, now.p, now.blocks, l -> now.view, (x, h, ahead) -> now.frag(x, h), now.starts, now.fuses);
            same(old, now, atStart ? "t=0 rejected" : "t=1 bursts");
            assertEquals(atStart, now.fuses.containsKey(b));
        }
    }

    @Test
    void disabledServerLeavesNoFuseAndEveryImpactIsADud() throws Exception {
        // Change only the in-memory snapshot and restore it even on an assertion failure; no config file is written.
        var remote = ServerSettings.class.getDeclaredField("remote");
        remote.setAccessible(true);
        Object saved = remote.get(null);
        try {
            remote.set(null, new ServerSettings.Snapshot("", Map.of("gl54", "false"), Map.of(), ""));
            assertFalse(Gl54Server.enabled());
            for (boolean entity : new boolean[] {false, true}) {
                World old = new World(54), now = new World(54);
                old.watching = now.watching = true;
                Bullet a = new Bullet(0, Vec3.ZERO, new Vec3(10, 0, 0));
                a.gun = new Gun(null, 5, 0);
                Bullet b = copy(a);
                Old.update(a, old); now.update(b);
                same(old, now, "disabled update");
                assertTrue(now.fuses.isEmpty());
                Hit hit = new Hit(a.pos, entity);
                Old.impact(a, hit, old); now.impact(b, hit);
                same(old, now, "disabled impact entity=" + entity);
                assertEquals(a.removed, b.removed); assertEquals(a.damage, b.damage);
                assertEquals(0, now.coverage.getOrDefault("explode", 0));
            }
        } finally {
            remote.set(null, saved);
        }
    }

    @Test
    void nearerAndFartherMobsAndMissFromNegativeCoordinates() {
        for (boolean miss : new boolean[] {false, true}) {
            World old = new World(54), now = new World(54);
            old.eye = now.eye = new Vec3(-20, -10, -30);
            old.miss = now.miss = miss;
            measureSame(old, now, "no mobs miss=" + miss);
            // The first blocking point is x=-18; the nearer mob is in front, the farther one behind it.
            Mob near = new Mob(0, new AABB(-19.5, -11, -31, -19, -9, -29), 0);
            Mob far = new Mob(1, new AABB(-16, -11, -31, -15, -9, -29), 0);
            old.mobs.add(far); old.mobs.add(near); now.mobs.addAll(old.mobs);
            Hit found = measureSame(old, now, "near/far miss=" + miss);
            assertNotNull(found); assertTrue(found.entity()); assertEquals(-19.5, found.at.x);
        }
    }

    @Test
    void coreWalkIsTheGamesBetweenClosedOrder() {
        World w = new World(54);
        Vec3 centre = new Vec3(-12.7, 8.5, -0.01);
        Gl54Grenades.breakGlass(LEVEL, new Bullet(0, Vec3.ZERO, centre), centre.x, centre.y, centre.z, w.p, w.blocks, l -> w.view);
        List<String> actual = w.log.stream().filter(s -> s.startsWith("state ")).toList();
        List<String> expected = new ArrayList<>();
        BlockPos middle = BlockPos.containing(centre);
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-3, -3, -3), middle.offset(3, 3, 3)))
            expected.add("state " + bits(new Object[] {pos.getX(), pos.getY(), pos.getZ()}));
        assertEquals(343, actual.size());
        assertEquals(expected, actual);
    }

    // The real maps: synchronized and weak by the grenade itself, so a grenade that is gone takes its entries along.
    @Test
    void theMapsAreSynchronizedAndWeakByTheEntity() throws Exception {
        for (String name : List.of("STARTS", "FUSES")) {
            var f = Gl54Grenades.class.getDeclaredField(name);
            f.setAccessible(true);
            Object map = f.get(null);
            assertEquals("java.util.Collections$SynchronizedMap", map.getClass().getName(), name);
            @SuppressWarnings("unchecked")
            Map<Object, Object> m = (Map<Object, Object>) map;
            Object key = new Object();
            java.lang.ref.WeakReference<Object> gone = new java.lang.ref.WeakReference<>(key);
            m.put(key, 1.0);
            assertTrue(m.containsKey(key), name);
            int before = m.size();
            key = null;
            for (int i = 0; i < 50 && (gone.get() != null || m.size() >= before); i++) {
                System.gc();
                Thread.sleep(10);
            }
            assertNull(gone.get(), name);
            assertEquals(before - 1, m.size(), name);
        }
    }
}
