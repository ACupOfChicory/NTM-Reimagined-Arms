package acup.ntmarms.gl54.frag;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.ntmarms.GameRandom;
import acup.ntmarms.gl54.GrenadeKind;
import acup.ntmarms.host.ExplosiveShots;
import acup.ntmarms.host.FragWorld;
import acup.ntmarms.host.RayHit;
import acup.ntmarms.host.WorldView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// FragBursts (core) against the code it came from: FragBurst and Frag of main 1a8289c, copied below with each game call
// put through the same port method (FragWorld, the level's WorldView, ExplosiveShots), the game's own Vec3, AABB,
// BlockPos and Direction kept. Two worlds from one seed, the old code on one and core on the other: after each call
// the journals of every port call (numbers by their bits) are the same, and so are the level's dice (nextLong drawn
// from both after each call).
class FragBurstSameTest {
    // ---- the old code (main 1a8289c), game calls through the ports

    static final class Old {
        static boolean onImpact(Object bullet, Object hit, FragWorld p, ExplosiveShots s, Function<Object, WorldView> worlds) {
            FragSpec spec = FragSpec.of(p.kind(bullet));
            Object level;
            if (spec == null || (level = p.serverLevel(bullet)) == null) return false;
            Vec3 dir = vec(p::motion, bullet);
            if (dir.lengthSqr() < 1e-8) dir = vec(p::look, bullet);
            dir = dir.normalize();
            Vec3 point = vec(p::location, hit).subtract(dir.scale(p.entityHit(hit) ? 0.0 : 0.05));
            burst(spec, level, p.owner(bullet), bullet, point, dir, worlds.apply(level).random().nextLong(), p, s, worlds);
            p.discard(bullet);
            return true;
        }

        static boolean burst(@Nullable GrenadeKind kind, Object grenade, Vec3 point, Vec3 dir, FragWorld p, ExplosiveShots s, Function<Object, WorldView> worlds) {
            FragSpec spec = FragSpec.of(kind);
            Object level;
            if (spec == null || (level = p.serverLevel(grenade)) == null) return false;
            Object owner = p.owner(grenade);
            burst(spec, level, owner, grenade, point, dir, worlds.apply(level).random().nextLong(), p, s, worlds);
            return true;
        }

        static void burst(FragSpec spec, Object level, @Nullable Object owner, @Nullable Object projectile, Vec3 point, Vec3 dir, long seed,
                FragWorld p, ExplosiveShots s, Function<Object, WorldView> worlds) {
            long t0 = System.nanoTime();
            int rays = Math.min(spec.rays(), FragSpec.MAX_RAYS);
            double len = dir.length();
            if (len < 1e-9) dir = new Vec3(0, -1, 0);
            else dir = new Vec3((float) (dir.x / len), (float) (dir.y / len), (float) (dir.z / len));
            AABB area = new AABB(point, point).inflate(FragSpec.RANGE + 0.5);
            List<?> near = p.near(level, area.minX, area.minY, area.minZ, area.maxX, area.maxY, area.maxZ);
            int n = near.size();
            double[] box = new double[n * 6];
            for (int i = 0; i < n; i++) p.box(near.get(i), box, i * 6);
            int[] hits = new int[n];
            Object source = p.source(level, projectile, owner);
            int id = projectile != null ? p.id(projectile) : -1;
            double[] d = new double[3];
            for (int r = 0; r < rays; r++) {
                FragPattern.direction(spec, seed, r, dir.x, dir.y, dir.z, d);
                double reach = reach(level, owner, spec, id, point, d, p);
                for (int i = 0; i < n; i++) {
                    if (!crosses(point.x, point.y, point.z, d[0], d[1], d[2], box, i * 6, reach)) continue;
                    Object target = near.get(i);
                    if (!s.alive(target)) continue;
                    hits[i]++;
                    s.attack(target, source, spec.damage(), true, true, 0.0, spec.threshold(), spec.piercing());
                    if (spec.igniteTicks() > 0 && s.alive(target)) p.ignite(target, spec.igniteTicks() / 20F);
                }
            }
            if (spec.igniteTicks() > 0) ground(level, owner, point, p, worlds);
            p.sound(level, point.x, point.y, point.z);
            p.send(level, spec.kind(), point.x, point.y, point.z, dir.x, dir.y, dir.z, seed);
            p.watch(spec.kind(), point.x, point.y, point.z, t0, near, hits, rays);
        }

        static double reach(Object level, @Nullable Object owner, FragSpec spec, int id, Vec3 point, double[] d, FragWorld p) {
            Vec3 from = point;
            for (int step = 0; step < 4; step++) {
                double left = FragSpec.RANGE - from.distanceTo(point);
                if (left <= 1e-3) return FragSpec.RANGE;
                Vec3 to = from.add(d[0] * left, d[1] * left, d[2] * left);
                Object hit = p.clip(level, from.x, from.y, from.z, to.x, to.y, to.z);
                if (p.miss(hit)) return FragSpec.RANGE;
                int got = p.blockHit(level, id, owner, spec.damage(), hit);
                if (got != 2) return vec(p::location, hit).distanceTo(point);
                from = vec(p::location, hit).add(d[0] * 1e-3, d[1] * 1e-3, d[2] * 1e-3);
            }
            return from.distanceTo(point);
        }

        static boolean crosses(double ox, double oy, double oz, double dx, double dy, double dz, double[] box, int o, double max) {
            double tmin = 0, tmax = max;
            for (int a = 0; a < 3; a++) {
                double origin = a == 0 ? ox : a == 1 ? oy : oz, dir = a == 0 ? dx : a == 1 ? dy : dz;
                double lo = box[o + a], hi = box[o + 3 + a];
                if (Math.abs(dir) < 1e-12) {
                    if (origin < lo || origin > hi) return false;
                } else {
                    double t1 = (lo - origin) / dir, t2 = (hi - origin) / dir;
                    if (t1 > t2) {
                        double t = t1;
                        t1 = t2;
                        t2 = t;
                    }
                    if (t1 > tmin) tmin = t1;
                    if (t2 < tmax) tmax = t2;
                    if (tmin > tmax) return false;
                }
            }
            return true;
        }

        static void ground(Object level, @Nullable Object owner, Vec3 point, FragWorld p, Function<Object, WorldView> worlds) {
            WorldView w = worlds.apply(level);
            Vec3 to = point.add(0, -FragFireRules.FLOOR_REACH, 0);
            RayHit floor = new RayHit();
            if (!w.clip(point.x, point.y, point.z, to.x, to.y, to.z, WorldView.COLLIDER, WorldView.FLUID_NONE, null, floor)) return;
            // since then: no fire under liquid (core's FragWaterFireTest)
            RayHit top = new RayHit();
            if (w.clip(point.x, point.y, point.z, to.x, to.y, to.z, WorldView.COLLIDER, WorldView.FLUID_ANY, null, top) && top.y > floor.y) return;
            double y = floor.y;
            p.lingering(level, point.x, y, point.z, FragFireRules.WIDTH, FragFireRules.HEIGHT, FragFireRules.TICKS);
            if (!p.serverPlayer(owner) && !p.mobGriefing(level)) return;
            BlockPos middle = BlockPos.containing(point.x, y + 0.01, point.z);
            int c = FragFireRules.CUBE;
            for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-c, -c, -c), middle.offset(c, c, c))) {
                if (!w.air(w.state(pos.getX(), pos.getY(), pos.getZ()))) continue;
                int flammable = 0;
                for (Direction dir : Direction.values()) {
                    BlockPos neighbour = pos.relative(dir);
                    if (p.flammable(level, neighbour.getX(), neighbour.getY(), neighbour.getZ(), dir.getOpposite().ordinal())) flammable++;
                }
                if (FragFireRules.ignites(true, flammable)) p.fire(level, pos.getX(), pos.getY(), pos.getZ());
            }
        }

        static Vec3 vec(BiConsumer<Object, double[]> read, Object o) {
            double[] v = new double[3];
            read.accept(o, v);
            return new Vec3(v[0], v[1], v[2]);
        }
    }

    // ---- a made-up world with a journal

    record Mob(int id, double[] box, float[] hp) {
    }

    record Bullet(int id, @Nullable GrenadeKind kind, boolean server, double[] motion, double[] look, @Nullable Object owner) {
    }

    record Hit(boolean entity, double x, double y, double z) {
    }

    // a block hit: where, and whether it is a miss
    record Ray(boolean miss, double x, double y, double z, long h) {
    }

    static final Object LEVEL = "level", PLAYER = "player", MOB_OWNER = "mob";

    static final class World implements FragWorld {
        final StringBuilder log = new StringBuilder();
        final List<Mob> mobs = new ArrayList<>();
        Random dice; // set by the constructor, after the proxies below are made
        final boolean griefing;
        final int salt;
        boolean open; // every ray misses (the hand cases)
        // which paths the calls went
        static long clips, misses, stops, through, fires, lingers, ignites, attacks, looks, client, notFrag, floorMiss, liquid, noGrief;

        World(long seed) {
            Random r = new Random(seed);
            dice = new Random(r.nextLong());
            griefing = r.nextBoolean();
            salt = r.nextInt();
        }

        void w(String s) {
            log.append(s).append('\n');
        }

        static String b(double v) {
            return Long.toHexString(Double.doubleToRawLongBits(v));
        }

        static String b(float v) {
            return Integer.toHexString(Float.floatToRawIntBits(v));
        }

        long hash(long... xs) {
            long h = salt * 0x9E3779B97F4A7C15L;
            for (long x : xs) {
                h ^= x;
                h *= 0xBF58476D1CE4E5B9L;
                h ^= h >>> 31;
            }
            return h;
        }

        @Override
        public List<?> near(Object level, double x0, double y0, double z0, double x1, double y1, double z1) {
            w("near " + level + " " + b(x0) + " " + b(y0) + " " + b(z0) + " " + b(x1) + " " + b(y1) + " " + b(z1));
            return new ArrayList<>(mobs);
        }

        @Override
        public void box(Object entity, double[] out, int o) {
            w("box " + ((Mob) entity).id + " @" + o);
            System.arraycopy(((Mob) entity).box, 0, out, o, 6);
        }

        @Override
        public Object source(Object level, @Nullable Object projectile, @Nullable Object owner) {
            w("source " + name(projectile) + " " + owner);
            return "source";
        }

        static String name(@Nullable Object e) {
            return e == null ? "null" : e instanceof Bullet bb ? "b" + bb.id : String.valueOf(e);
        }

        @Override
        public int id(Object projectile) {
            w("id " + name(projectile));
            return ((Bullet) projectile).id;
        }

        @Override
        public Object clip(Object level, double fx, double fy, double fz, double tx, double ty, double tz) {
            w("clip " + b(fx) + " " + b(fy) + " " + b(fz) + " " + b(tx) + " " + b(ty) + " " + b(tz));
            clips++;
            long h = hash(Double.doubleToRawLongBits(fx), Double.doubleToRawLongBits(ty), Double.doubleToRawLongBits(tz));
            double t = ((h >>> 11) % 1000) / 1000.0;
            return new Ray(open || Math.floorMod(h, 3) == 0, fx + (tx - fx) * t, fy + (ty - fy) * t, fz + (tz - fz) * t, h);
        }

        @Override
        public boolean miss(Object hit) {
            w("miss " + ((Ray) hit).miss);
            if (((Ray) hit).miss) misses++;
            return ((Ray) hit).miss;
        }

        @Override
        public void location(Object hit, double[] out) {
            if (hit instanceof Ray r) {
                w("location ray " + b(r.x));
                out[0] = r.x;
                out[1] = r.y;
                out[2] = r.z;
            } else {
                Hit e = (Hit) hit;
                w("location hit " + b(e.x));
                out[0] = e.x;
                out[1] = e.y;
                out[2] = e.z;
            }
        }

        @Override
        public int blockHit(Object level, int id, @Nullable Object owner, float damage, Object hit) {
            int got = (int) Math.floorMod(((Ray) hit).h >>> 23, 5) % 3;
            if (Math.floorMod(((Ray) hit).h >>> 40, 5) < 2) got = 2;
            w("blockHit " + id + " " + owner + " " + b(damage) + " -> " + got);
            if (got == 2) through++;
            else stops++;
            return got;
        }

        @Override
        public void ignite(Object entity, float seconds) {
            w("ignite " + ((Mob) entity).id + " " + b(seconds));
            ignites++;
        }

        @Override
        public void sound(Object level, double x, double y, double z) {
            w("sound " + b(x) + " " + b(y) + " " + b(z));
        }

        @Override
        public void send(Object level, GrenadeKind kind, double x, double y, double z, double dx, double dy, double dz, long seed) {
            w("send " + kind + " " + b(x) + " " + b(y) + " " + b(z) + " " + b(dx) + " " + b(dy) + " " + b(dz) + " " + seed);
        }

        @Override
        public void watch(GrenadeKind kind, double x, double y, double z, long t0, List<?> near, int[] hits, int rays) {
            StringBuilder s = new StringBuilder("watch " + kind + " " + b(x) + " " + b(y) + " " + b(z) + " rays " + rays + " near");
            for (Object m : near) s.append(' ').append(((Mob) m).id);
            s.append(" hits");
            for (int h : hits) s.append(' ').append(h);
            w(s.toString());
        }

        @Override
        public void lingering(Object level, double x, double y, double z, float width, float height, int ticks) {
            w("lingering " + b(x) + " " + b(y) + " " + b(z) + " " + b(width) + " " + b(height) + " " + ticks);
            lingers++;
        }

        @Override
        public boolean serverPlayer(@Nullable Object owner) {
            w("serverPlayer " + owner);
            return owner == PLAYER;
        }

        @Override
        public boolean mobGriefing(Object level) {
            w("mobGriefing " + griefing);
            if (!griefing) noGrief++;
            return griefing;
        }

        @Override
        public boolean flammable(Object level, int x, int y, int z, int face) {
            boolean f = Math.floorMod(hash(x, y, z, face, 7), 3) == 0;
            w("flammable " + x + " " + y + " " + z + " " + face + " " + f);
            return f;
        }

        @Override
        public void fire(Object level, int x, int y, int z) {
            w("fire " + x + " " + y + " " + z);
            fires++;
        }

        @Override
        public @Nullable GrenadeKind kind(Object bullet) {
            w("kind " + name(bullet));
            return ((Bullet) bullet).kind;
        }

        @Override
        public @Nullable Object serverLevel(Object entity) {
            w("serverLevel " + name(entity));
            if (!((Bullet) entity).server) client++;
            return ((Bullet) entity).server ? LEVEL : null;
        }

        @Override
        public void motion(Object entity, double[] out) {
            w("motion " + name(entity));
            System.arraycopy(((Bullet) entity).motion, 0, out, 0, 3);
        }

        @Override
        public void look(Object entity, double[] out) {
            w("look " + name(entity));
            looks++;
            System.arraycopy(((Bullet) entity).look, 0, out, 0, 3);
        }

        @Override
        public boolean entityHit(Object hit) {
            w("entityHit " + ((Hit) hit).entity);
            return ((Hit) hit).entity;
        }

        @Override
        public @Nullable Object owner(Object entity) {
            w("owner " + name(entity));
            return ((Bullet) entity).owner;
        }

        @Override
        public void discard(Object entity) {
            w("discard " + name(entity));
        }

        // the level's blocks and dice (WorldView: clip, state, air, random) and the hurt (ExplosiveShots: alive, attack)
        final GameRandom random = (GameRandom) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {GameRandom.class}, (o, m, a) -> {
            if (!m.getName().equals("nextLong")) throw new AssertionError("dice: " + m.getName());
            long v = this.dice.nextLong();
            w("nextLong " + v);
            return v;
        });

        final WorldView view = (WorldView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {WorldView.class}, (o, m, a) -> {
            switch (m.getName()) {
                case "random":
                    return random;
                case "state": {
                    int n = (int) Math.floorMod(hash((int) a[0], (int) a[1], (int) a[2], 3), 5);
                    w("state " + a[0] + " " + a[1] + " " + a[2] + " -> " + n);
                    return n;
                }
                case "air":
                    w("air " + a[0]);
                    return (int) a[0] < 3;
                case "clip": {
                    w("floor " + b((double) a[0]) + " " + b((double) a[1]) + " " + b((double) a[2]) + " " + b((double) a[3]) + " " + b((double) a[4]) + " "
                            + b((double) a[5]) + " " + a[6] + " " + a[7] + " " + a[8]);
                    long h = hash(Double.doubleToRawLongBits((double) a[0]), Double.doubleToRawLongBits((double) a[4]), 11);
                    RayHit out = (RayHit) a[9];
                    out.block = Math.floorMod(h, 4) != 0;
                    out.x = (double) a[0];
                    out.y = (double) a[1] - ((h >>> 9) % 6000) / 1000.0;
                    out.z = (double) a[2];
                    // liquid over some floors, for the ray that sees it
                    if ((int) a[7] == WorldView.FLUID_ANY && Math.floorMod(h >>> 20, 4) == 0) {
                        out.y = ((double) a[1] + out.y) / 2;
                        liquid++;
                    }
                    if (!out.block) floorMiss++;
                    return out.block;
                }
                default:
                    throw new AssertionError("world: " + m.getName());
            }
        });

        final ExplosiveShots shots = (ExplosiveShots) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ExplosiveShots.class}, (o, m, a) -> {
            Mob mob = (Mob) a[0];
            switch (m.getName()) {
                case "alive":
                    w("alive " + mob.id + " " + (mob.hp[0] > 0));
                    return mob.hp[0] > 0;
                case "attack":
                    w("attack " + mob.id + " " + a[1] + " " + b((float) a[2]) + " " + a[3] + " " + a[4] + " " + b((double) a[5]) + " " + b((float) a[6]) + " "
                            + b((float) a[7]));
                    attacks++;
                    mob.hp[0] -= (float) a[2];
                    return true;
                default:
                    throw new AssertionError("shots: " + m.getName());
            }
        });

        Function<Object, WorldView> worlds() {
            return level -> {
                w("world " + level);
                return view;
            };
        }
    }

    // ---- the cases

    static final FragSpec[] SPECS = {FragSpec.AIRBURST, FragSpec.AP, FragSpec.INCENDIARY, new FragSpec(GrenadeKind.INCENDIARY, 40.0, 6, 10, 0.75F, 0F, 0F, 80),
            new FragSpec(GrenadeKind.AP, 20.0, 4, 8, 2.5F, 3F, 0.4F, 0), new FragSpec(GrenadeKind.AIRBURST, 90.0, 150, 60, 1F, 0F, 0F, 0),
            new FragSpec(GrenadeKind.INCENDIARY, 65.0, 3, 0, 0.75F, 0F, 0F, 1)};

    static double coord(Random r) {
        return switch (r.nextInt(6)) {
            case 0 -> -0.0;
            case 1 -> r.nextInt(40) - 20;
            case 2 -> -(r.nextInt(2000) + r.nextDouble());
            default -> (r.nextDouble() - 0.5) * 2000;
        };
    }

    static double[] vector(Random r) {
        return switch (r.nextInt(7)) {
            case 0 -> new double[] {0, 0, 0};
            case 1 -> new double[] {1e-5 * r.nextGaussian(), 1e-5 * r.nextGaussian(), 1e-5 * r.nextGaussian()};
            case 2 -> new double[] {1e-11, -1e-11, 0};
            case 3 -> new double[] {0, -r.nextDouble() * 3, 0};
            default -> new double[] {r.nextGaussian() * 2, r.nextGaussian() * 2, r.nextGaussian() * 2};
        };
    }

    static @Nullable GrenadeKind kind(Random r) {
        int k = r.nextInt(GrenadeKind.values().length + 1);
        return k == GrenadeKind.values().length ? null : GrenadeKind.values()[k];
    }

    // what each world gets for one step, made twice from one seed
    static void step(World w, long seed, boolean old) {
        Random r = new Random(seed);
        double px = coord(r), py = r.nextInt(200) - 64 + r.nextDouble(), pz = coord(r);
        w.mobs.clear();
        int n = r.nextInt(5);
        for (int i = 0; i < n; i++) {
            double x = px + r.nextGaussian() * 3, y = py + r.nextGaussian() * 2, z = pz + r.nextGaussian() * 3, s = 0.3 + r.nextDouble();
            w.mobs.add(new Mob(i, new double[] {x - s, y, z - s, x + s, y + 2 * s, z + s}, new float[] {r.nextInt(4) == 0 ? 0F : 1F + r.nextInt(20)}));
        }
        Object owner = switch (r.nextInt(3)) {
            case 0 -> PLAYER;
            case 1 -> MOB_OWNER;
            default -> null;
        };
        Bullet bullet = new Bullet(100 + r.nextInt(100), kind(r), r.nextInt(8) != 0, vector(r), vector(r), owner);
        double[] dir = vector(r);
        int what = r.nextInt(3);
        ExplosiveShots s = w.shots;
        Function<Object, WorldView> worlds = w.worlds();
        if (what == 0) {
            Hit hit = new Hit(r.nextBoolean(), px, py, pz);
            boolean went = old ? Old.onImpact(bullet, hit, w, s, worlds) : FragBursts.onImpact(bullet, hit, w, s, worlds);
            w.w("onImpact -> " + went);
            if (!went && FragSpec.of(bullet.kind()) == null) World.notFrag++;
        } else if (what == 1) {
            boolean went = old ? Old.burst(bullet.kind(), bullet, new Vec3(px, py, pz), new Vec3(dir[0], dir[1], dir[2]), w, s, worlds)
                    : FragBursts.burst(bullet.kind(), bullet, px, py, pz, dir[0], dir[1], dir[2], w, s, worlds);
            w.w("burst -> " + went);
        } else {
            FragSpec spec = SPECS[r.nextInt(SPECS.length)];
            Object projectile = r.nextBoolean() ? bullet : null;
            long seedRays = r.nextLong();
            if (old) Old.burst(spec, LEVEL, owner, projectile, new Vec3(px, py, pz), new Vec3(dir[0], dir[1], dir[2]), seedRays, w, s, worlds);
            else FragBursts.burst(spec, LEVEL, owner, projectile, px, py, pz, dir[0], dir[1], dir[2], seedRays, w, s, worlds);
        }
    }

    @Test
    void theBurstsAreTheOldOnes() {
        Random seeds = new Random(0xF4A6_0001L);
        int calls = 0;
        for (int world = 0; world < 2000; world++) {
            long ws = seeds.nextLong();
            World a = new World(ws), b = new World(ws);
            for (int i = 0; i < 12; i++) {
                long seed = seeds.nextLong();
                step(a, seed, true);
                step(b, seed, false);
                calls++;
                String why = "world " + world + " step " + i;
                assertEquals(a.log.toString(), b.log.toString(), why);
                // the level's dice: where the old left them, the new left them
                assertEquals(a.dice.nextLong(), b.dice.nextLong(), why + ": the dice");
                for (int m = 0; m < a.mobs.size(); m++) assertEquals(a.mobs.get(m).hp()[0], b.mobs.get(m).hp()[0], why + ": hp");
                a.log.setLength(0);
                b.log.setLength(0);
            }
        }
        // each way taken, counted on both sides together
        System.out.println("frag same: calls " + calls + ", clips " + World.clips + ", misses " + World.misses + ", stops " + World.stops + ", through "
                + World.through + ", attacks " + World.attacks + ", ignites " + World.ignites + ", lingering " + World.lingers + ", floor misses "
                + World.floorMiss + ", no griefing " + World.noGrief + ", fires " + World.fires + ", looks " + World.looks + ", client " + World.client
                + ", not a frag kind " + World.notFrag);
        for (long c : new long[] {World.misses, World.stops, World.through, World.attacks, World.ignites, World.lingers, World.floorMiss, World.liquid, World.noGrief,
                World.fires, World.looks, World.client, World.notFrag})
            assertTrue(c > 0, "a way never taken");
    }

    // by hand: a direction of nothing points down; the direction is carried as floats; a frag kind off a client level does nothing
    @Test
    void theCasesByHand() {
        World w = new World(1);
        FragBursts.burst(new FragSpec(GrenadeKind.AP, 20.0, 1, 0, 1F, 0F, 0F, 0), LEVEL, null, null, 0.5, 64.5, 0.5, 0, 0, 0, 5L, w, w.shots, w.worlds());
        assertTrue(w.log.toString().contains("send AP 3fe0000000000000 4050200000000000 3fe0000000000000 0 bff0000000000000 0 5"), w.log.toString());
        w.log.setLength(0);
        FragBursts.burst(new FragSpec(GrenadeKind.AP, 20.0, 1, 0, 1F, 0F, 0F, 0), LEVEL, null, null, 0, 0, 0, 1, 1, 0, 5L, w, w.shots, w.worlds());
        String half = World.b((double) (float) (1 / Math.sqrt(2)));
        assertTrue(w.log.toString().contains(" " + half + " " + half + " 0 5"), w.log.toString());
        w.log.setLength(0);
        Bullet client = new Bullet(1, GrenadeKind.AIRBURST, false, new double[] {1, 0, 0}, new double[] {1, 0, 0}, null);
        assertFalse(FragBursts.onImpact(client, new Hit(false, 0, 0, 0), w, w.shots, w.worlds()));
        assertEquals("kind b1\nserverLevel b1\n", w.log.toString());
        w.log.setLength(0);
        Bullet he = new Bullet(2, GrenadeKind.HE, true, new double[] {1, 0, 0}, new double[] {1, 0, 0}, null);
        assertFalse(FragBursts.burst(he.kind(), he, 0, 0, 0, 1, 0, 0, w, w.shots, w.worlds()));
        assertEquals("", w.log.toString());
    }

    // by hand, the edges the random cases do not reach: a look just over Vec3.normalize's float bound; a ray that misses
    // reaches the whole range (a creature that starts just short of it is hit); a direction tiny but not zero still bounds
    @Test
    void theEdgesByHand() {
        // 9.9999999e-6 is over 1.0E-5F (9.99999974e-6) and under 1.0E-5: normalized, not zero
        for (boolean old : new boolean[] {true, false}) {
            World w = new World(2);
            Bullet b = new Bullet(3, GrenadeKind.AP, true, new double[] {0, 0, 0}, new double[] {9.9999999e-6, 0, 0}, null);
            boolean went = old ? Old.onImpact(b, new Hit(true, 0.5, 64.5, 0.5), w, w.shots, w.worlds())
                    : FragBursts.onImpact(b, new Hit(true, 0.5, 64.5, 0.5), w, w.shots, w.worlds());
            assertTrue(went);
            assertTrue(w.log.toString().contains(" 3ff0000000000000 0 0 "), (old ? "old " : "new ") + w.log);
        }
        // the one ray misses; the creature's box starts 5e-10 short of the range along it
        FragSpec one = new FragSpec(GrenadeKind.AP, 20.0, 1, 0, 1F, 0F, 0F, 0);
        double[] d = new double[3];
        double[] n = dNorm(0.3, -0.2, 0.9);
        FragPattern.direction(one, 7L, 0, n[0], n[1], n[2], d);
        double t = FragSpec.RANGE - 5e-10;
        double[] box = new double[6];
        for (int a = 0; a < 3; a++) {
            double e = d[a] * t;
            box[a] = d[a] > 0 ? e : e - 1;
            box[3 + a] = d[a] > 0 ? e + 1 : e;
        }
        for (boolean old : new boolean[] {true, false}) {
            World w = new World(3);
            w.open = true;
            w.mobs.add(new Mob(0, box.clone(), new float[] {50F}));
            if (old) Old.burst(one, LEVEL, null, null, new Vec3(0, 0, 0), new Vec3(n[0], n[1], n[2]), 7L, w, w.shots, w.worlds());
            else FragBursts.burst(one, LEVEL, null, null, 0, 0, 0, n[0], n[1], n[2], 7L, w, w.shots, w.worlds());
            assertTrue(w.mobs.get(0).hp()[0] < 50F, (old ? "old " : "new ") + w.log);
        }
        // a direction of 1e-13 along x with the origin 1e-14 short of the box: no hit (as bounded by 1e-12), both old and new
        double[] slab = {1e-14, 0, -1, 1, 10, 1};
        assertFalse(Old.crosses(0, 0, 0, 1e-13, 1, 0, slab, 0, 100));
        assertFalse(FragBursts.crosses(0, 0, 0, 1e-13, 1, 0, slab, 0, 100));
    }

    static double[] dNorm(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        return new double[] {(float) (x / l), (float) (y / l), (float) (z / l)};
    }
}
