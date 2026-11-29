package acup.gunfeel.ai;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import acup.gunfeel.PosLong;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.EntityView;
import acup.gunfeel.host.WorldView;

// Both implementations use this same live, journalling staff, with independent state.
final class HatchSmokeFixture implements AiHatchPhasesBase.Phases<HatchSmokeFixture.Bot, HatchSmokeFixture.Soldier, HatchSmokeFixture.Vector, Long>,
        AiSmokeBase.Staff<HatchSmokeFixture.Bot, HatchSmokeFixture.Soldier, HatchSmokeFixture.Vector> {
    record Vector(double x, double y, double z) {}
    static final class Soldier {
        final int id;
        long lastSmoke = Long.MIN_VALUE / 2, throwUntil = Long.MIN_VALUE;
        int smoked;
        Soldier(int id) { this.id = id; }
    }

    final Object level = new Object();
    final List<String> journal = new ArrayList<>();
    final List<Bot> bots = new ArrayList<>();
    final AiBotsBase.PerLevelBase<Bot> registry = new AiBotsBase.PerLevelBase<>();
    final AiHatchBase.PerLevel<Bot, Long> state = new AiHatchBase.PerLevel<>();
    final List<AiHatchBase.Op<Bot, Long>> operations = new ArrayList<>();
    boolean recording = true, smokeOn = true, smokeReady = true, clouds = true, allowed = true, planned = true;
    boolean hatchOpen, unlock = true, grenades = true, entry = true, shield, crossing, wayIn, noSquad, failMove;
    boolean removedGrenade;
    int mapMode, budget, smokeThrown, tossed;
    final int[] noSmoke = new int[6];
    Vector lastLook, lastMade;
    final Object throwToken = new Object();

    final class Pawn {
        final int id;
        double x = 12.5, y = 9, z = 10.5;
        boolean alive = true, removed, ground, climbing, water;
        float yaw;
        Pawn(int id) { this.id = id; body = makeBody(); }
        final Body body;
        private Body makeBody() {
            return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> {
            log("body", id, m.getName());
            return switch (m.getName()) {
                case "id", "hashCode" -> id;
                case "equals" -> p == a[0];
                case "x" -> x;
                case "y" -> y;
                case "z" -> z;
                case "blockX" -> (int) Math.floor(x);
                case "blockY" -> (int) Math.floor(y);
                case "blockZ" -> (int) Math.floor(z);
                case "yRot" -> yaw;
                case "bbHeight" -> 1.8F;
                case "alive" -> alive;
                case "removed" -> removed;
                case "onGround" -> ground;
                case "climbing" -> climbing;
                case "inWater", "eyeInWater" -> water;
                case "team" -> "a";
                case "level" -> level;
                case "player", "spectator", "tagged" -> false;
                default -> throw new AssertionError(m.getName());
            };
            });
        }
    }

    final class Bot extends AiBotBase {
        final Pawn p;
        final Soldier s;
        boolean soldier = true, reload, base;
        Bot(int id) { this(new Pawn(id)); }
        private Bot(Pawn p) {
            super(p.body, SensesTest.P);
            this.p = p;
            s = new Soldier(p.id);
            smokes = grenades = 2;
            var c = new TargetMemory.Contact(99);
            c.state = TargetMemory.State.LOST;
            c.x = c.lostX = 13.5;
            c.y = c.lostY = 0;
            c.z = c.lostZ = 13.5;
            memory.contacts().add(c);
        }
        @Override public int hashCode() { return p.id; }
        @Override public Object serverLevel() { return level; }
        @Override public AiRole role() { return base ? AiRole.BASE : AiRole.RIFLE; }
        @Override public boolean soldier() { return soldier; }
        @Override public boolean onTheMove() { return false; }
        @Override public boolean inCover() { return false; }
        @Override public boolean searching() { return true; }
        @Override public boolean fightsFallen(int target) { return false; }
        @Override public boolean fallingBack() { return false; }
        @Override public boolean marksman() { return false; }
        @Override public boolean perched() { return false; }
        @Override public boolean atPerch() { return false; }
        @Override public boolean grenadier() { return false; }
        @Override public WorldView world() { return world; }
        @Override public AiMoverBase mover() { throw new AssertionError(); }
        @Override public AiGunnerBase gunner() { throw new AssertionError(); }
        @Override public AiProneBase prone() { throw new AssertionError(); }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }

    static long cell(int x, int y, int z) { return PosLong.block(x, y, z); }
    static final AiEntryBaseTest.Grid SHAFT = AiHatchRunTest.shaft(true, true);
    static final AiEntryBaseTest.Grid FLAT = new AiEntryBaseTest.Grid(2).build();
    static final AiEntryBaseTest.Grid SEALED = AiHatchRunTest.shaft(true, false);
    static final AiEntryBaseTest.Grid STAIRS = stairs();
    static AiEntryBaseTest.Grid stairs() {
        var g = new AiEntryBaseTest.Grid(2);
        for (int x = 0; x <= 8; x++) for (int z = 0; z < 32; z++)
            for (int y = 0; y <= 8 - x; y++) g.set(x, y, z, AiEntryBaseTest.STONE);
        return g.build();
    }
    static final SectionCells EMPTY = new SectionCells(0, 1, new short[0], new int[0], new short[0], new short[257], 0);
    final TacticalMapBase map = new TacticalMapBase(-4, 8) {
        @Override public SectionSnapshot copy(long k, int x, int y, int z, int v) { throw new AssertionError(); }
        @Override public SectionCells cells(long k) {
            log("cells", k);
            if (mapMode == 2) return null;
            SectionCells c = (mapMode == 1 ? FLAT : mapMode == 3 || mapMode == 5 ? SEALED : mapMode == 4 ? STAIRS : SHAFT).cells(k);
            return c == null && mapMode == 3 ? EMPTY : c;
        }
        @Override public byte voxel(int x, int y, int z) {
            log("voxel", x, y, z);
            return (mapMode == 1 ? FLAT : mapMode == 3 || mapMode == 5 ? SEALED : mapMode == 4 ? STAIRS : SHAFT).voxel(x, y, z);
        }
        @Override public void want(int x, int y, int z, int rx, int ry) { log("want", x, y, z, rx, ry); }
    };
    final WorldView world = (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(), new Class<?>[] {WorldView.class}, (p, m, a) -> {
        log("world", m.getName(), a == null ? List.of() : List.of(a));
        return switch (m.getName()) {
            case "state" -> {
                int x = (Integer) a[0], y = (Integer) a[1], z = (Integer) a[2];
                yield x == 10 && z == 10 && y == 8 ? 2 : x == 10 && z == 10 && y >= 0 && y < 8 ? 1 : 0;
            }
            case "doorState" -> (Integer) a[0] == 2 ? BlockTable.HATCH | BlockTable.BY_HAND | (hatchOpen ? BlockTable.OPEN : 0) : 0;
            case "climbable" -> (Integer) a[0] == 1;
            case "minY" -> -64;
            default -> throw new AssertionError(m.getName());
        };
    });
    final EntityView entities = (EntityView) Proxy.newProxyInstance(EntityView.class.getClassLoader(), new Class<?>[] {EntityView.class}, (p, m, a) -> {
        log("entities", m.getName());
        if (!m.getName().equals("players")) throw new AssertionError(m.getName());
        return 0;
    });
    final Pawn projectile = new Pawn(1000);

    HatchSmokeFixture(int size) {
        for (int i = 0; i < size; i++) {
            Bot b = new Bot(i + 1);
            bots.add(b);
            registry.bots.put(i + 1, b);
        }
        for (Field f : AiHatchBase.PerLevel.class.getDeclaredFields()) {
            try { f.setAccessible(true); f.set(state, new WriteMap<>(f.getName())); }
            catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        }
        activate();
        journal.clear();
    }

    void activate() {
        AiHatchBase.LEVELS.put(level, state);
        AiBotsBase.LEVELS.put(level, registry);
    }

    void close() {
        AiHatchBase.forget(level);
        AiBotsBase.LEVELS.remove(level);
    }

    final class WriteMap<K, T> extends HashMap<K, T> {
        final String name;
        WriteMap(String name) { this.name = name; }
        @SuppressWarnings("unchecked")
        @Override public T put(K k, T v) {
            log("put", name, k, v);
            if (name.equals("ops") && v instanceof AiHatchBase.Op<?, ?> op && !operations.contains(op)) operations.add((AiHatchBase.Op<Bot, Long>) op);
            return super.put(k, v);
        }
        @Override public T remove(Object k) { log("remove", name, k); return super.remove(k); }
        @Override public void clear() { log("clear", name); super.clear(); }
    }

    final class WriteSet<T> extends HashSet<T> {
        final String name;
        WriteSet(String name) { this.name = name; }
        @Override public boolean add(T v) { log("add", name, v); return super.add(v); }
        @Override public boolean remove(Object v) { log("remove", name, v); return super.remove(v); }
        @Override public void clear() { log("clear", name); super.clear(); }
    }

    String value(Object v) {
        if (v == null) return "null";
        if (v == level) return "level";
        if (v == throwToken) return "throw";
        if (v instanceof Double d) return "d" + Long.toHexString(Double.doubleToRawLongBits(d));
        if (v instanceof Float f) return "f" + Integer.toHexString(Float.floatToRawIntBits(f));
        if (v instanceof int[] a) return java.util.Arrays.toString(a);
        if (v instanceof Vector a) return "v(" + value(a.x) + "," + value(a.y) + "," + value(a.z) + ")";
        if (v instanceof HatchSmokeFixture.Bot b) return "bot" + b.p.id;
        if (v instanceof Soldier s) return "soldier" + s.id;
        if (v instanceof AiHatchBase.Op<?, ?> op) return "op:" + op.team;
        if (v instanceof AiHatchBase.Shaft sh) return sh.rim + ":" + sh.top + ":" + sh.foot + ":" + sh.out + ":" + sh.hatch + ":" + sh.rungs + ":" + sh.back;
        if (v instanceof Body) return "projectile";
        if (v instanceof Map<?, ?> m) {
            Map<String, String> values = new TreeMap<>();
            m.forEach((k, x) -> values.put(value(k), value(x)));
            return values.toString();
        }
        if (v instanceof Collection<?> c) {
            List<String> values = new ArrayList<>();
            for (Object x : c) values.add(value(x));
            if (v instanceof Set<?>) values.sort(String::compareTo);
            return values.toString();
        }
        return v.toString();
    }

    void log(Object... args) {
        if (!recording) return;
        StringBuilder b = new StringBuilder();
        for (Object a : args) b.append(value(a)).append('|');
        journal.add(b.toString());
    }

    void track(AiHatchBase.Op<Bot, Long> op) {
        if (op == null || op.sent instanceof WriteMap) return;
        try {
            Field f = AiHatchBase.Op.class.getDeclaredField("sent");
            f.setAccessible(true);
            Map<Bot, Long> sent = new WriteMap<>("sent");
            sent.putAll(op.sent);
            f.set(op, sent);
            for (String name : new String[] {"downs", "backing"}) {
                f = AiHatchBase.Op.class.getDeclaredField(name);
                f.setAccessible(true);
                Set<Bot> values = new WriteSet<>(name);
                @SuppressWarnings("unchecked") Set<Bot> previous = (Set<Bot>) f.get(op);
                values.addAll(previous);
                f.set(op, values);
            }
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    AiHatchBase.Op<Bot, Long> op() { return state.ops.get("a"); }
    TargetMemory.Contact contact(int i) { return bots.get(i).memory.contacts().iterator().next(); }

    void seedOp(int phase, boolean deep, int hatch, long tick) {
        int y = deep ? 60 : 7;
        var sh = new AiHatchBase.Shaft(cell(12, y + 2, 10), cell(10, y, 10), cell(10, 0, 10), cell(11, 0, 10),
                hatch == 0 ? AiHatchBase.NONE : cell(10, y + 1, 10), y + 1, cell(14, y + 2, 10));
        var op = new AiHatchBase.Op<>("a", sh, hatch == 0 ? null : Long.valueOf(sh.hatch), new ArrayList<>(bots), bots.size() > 1 ? bots.get(bots.size() - 1) : null, tick);
        op.phase = phase;
        op.goal = cell(13, 0, 13);
        op.through = 30;
        op.thrower = bots.get(0);
        op.smoker = bots.get(0);
        state.ops.put("a", op);
        track(op);
    }

    void perturb(long seed, int t) {
        Random r = new Random(seed * 1009 + t * 7919L);
        hatchOpen = r.nextBoolean();
        unlock = r.nextInt(4) != 0;
        removedGrenade = r.nextInt(3) == 0;
        projectile.removed = removedGrenade;
        crossing = r.nextInt(6) == 0;
        wayIn = r.nextBoolean();
        shield = r.nextBoolean();
        grenades = r.nextInt(8) != 0;
        entry = r.nextInt(8) != 0;
        smokeOn = r.nextInt(8) != 0;
        smokeReady = r.nextInt(7) != 0;
        clouds = r.nextInt(7) != 0;
        allowed = r.nextInt(4) != 0;
        planned = r.nextInt(4) != 0;
        noSquad = r.nextInt(4) == 0;
        mapMode = r.nextInt(3);
        for (Bot b : bots) {
            b.p.alive = r.nextInt(15) != 0;
            b.p.removed = r.nextInt(40) == 0;
            b.p.ground = r.nextBoolean();
            b.p.climbing = r.nextBoolean();
            b.p.water = r.nextInt(12) == 0;
            b.p.yaw = r.nextFloat() * 360F;
            b.soldier = r.nextInt(8) != 0;
            b.base = r.nextBoolean();
            b.reload = r.nextInt(4) == 0;
            b.smokes = r.nextInt(4);
            b.grenades = r.nextInt(4);
            var op = op();
            long at = op == null ? cell(20, 9, 20) : switch (r.nextInt(5)) {
                case 0 -> op.shaft.rim;
                case 1 -> op.shaft.back;
                case 2 -> op.shaft.top;
                case 3 -> op.shaft.out;
                default -> op.goal;
            };
            b.p.x = PosLong.blockX(at) + 0.5;
            b.p.y = PosLong.blockY(at);
            b.p.z = PosLong.blockZ(at) + 0.5;
            var c = b.memory.contacts().iterator().next();
            c.state = r.nextInt(7) == 0 ? TargetMemory.State.VISIBLE : TargetMemory.State.LOST;
            c.lostY = r.nextInt(10) == 0 ? 80 : 0;
            c.lostX = r.nextInt(10) == 0 ? 100 : 13.5;
            if (r.nextInt(4) == 0) {
                b.memory.shot(t + 500);
                b.memory.heard(10.5, r.nextBoolean() ? 0 : b.p.y - 1, 10.5, t + 500, r.nextBoolean(), true);
            }
        }
        if (t % 40 == 0 && op() != null) {
            var op = op();
            op.first = r.nextBoolean();
            op.smoked = r.nextBoolean();
            op.bypassTried = r.nextBoolean();
            op.smokeAt = r.nextBoolean() ? Long.MIN_VALUE : t + 470;
            op.lastSign = t - 800;
            if (r.nextBoolean()) op.sent.put(bots.get(0), (long) t + 480);
            if (r.nextBoolean()) { op.downs.add(bots.get(0)); op.holder = bots.get(0); }
            if (r.nextBoolean()) op.backing.add(bots.get(0));
            if (r.nextBoolean()) op.fragId = 1000;
            if (r.nextBoolean()) state.bypass.put("a", new AiHatchBase.Bypass(op.shaft.top, 10, 10, 1, 59, t + 1000, t + 450));
            else state.bypass.remove("a");
        }
        journal.clear();
        lastLook = lastMade = null;
    }

    String snapshot() {
        StringBuilder s = new StringBuilder();
        for (Field f : AiHatchBase.PerLevel.class.getDeclaredFields()) {
            try { s.append(f.getName()).append('=').append(value(f.get(state))).append(';'); }
            catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        }
        for (var op : operations) {
            s.append(op.team);
            for (Field f : AiHatchBase.Op.class.getDeclaredFields()) {
                try { s.append(f.getName()).append('=').append(value(f.get(op))).append(';'); }
                catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
            }
        }
        for (Bot b : bots) {
            s.append(b.p.id).append(':').append(b.smokes).append(':').append(b.grenades).append(':').append(b.s.lastSmoke).append(':').append(b.s.throwUntil).append(':').append(b.s.smoked);
            for (var c : b.memory.contacts()) s.append(':').append(c.id).append(':').append(c.lostTick);
        }
        return s.append(':').append(budget).append(':').append(smokeThrown).append(':').append(tossed).append(':').append(java.util.Arrays.toString(noSmoke)).toString();
    }

    static Map<String, Object> counters(Class<?> type) {
        Map<String, Object> values = new TreeMap<>();
        for (Field f : type.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers())) continue;
            try {
                if (f.getType() == int.class && !Modifier.isFinal(f.getModifiers()) || f.getName().equals("bypassLast")) values.put(f.getName(), f.get(null));
                else if (f.getType() == int[].class) values.put(f.getName(), ((int[]) f.get(null)).clone());
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        }
        return values;
    }

    static void counters(Class<?> type, Map<String, Object> values) {
        values.forEach((name, v) -> {
            try {
                Field f = type.getDeclaredField(name);
                if (v instanceof int[] a) System.arraycopy(a, 0, f.get(null), 0, a.length);
                else f.set(null, v);
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
    }

    @Override public void moveFiring(Soldier s, Bot b, long cell, double speed, Vector look, long tick, String what, double near) {
        log("moveFiring", s, b, cell, speed, look, tick, what, near);
        lastLook = look;
        if (failMove) throw new IllegalStateException("move");
    }
    @Override public Body threwInto(Soldier s, Bot b, Object l, float yaw, float pitch, Vector burst, double share, long tick) {
        log("threwInto", s, b, l, yaw, pitch, burst, share, tick);
        return projectile.body;
    }
    @Override public void note(Soldier s, Bot b, long tick, String what) { log("note", s, b, tick, what); }
    @Override public Soldier soldier(Bot b) { log("soldier", b); return b.soldier ? b.s : null; }
    @Override public double run() { log("run"); return 1.2; }
    @Override public double walk() { log("walk"); return 1.0; }
    @Override public void open(Object l, Bot b, Long h) { log("open", l, b, h); if (unlock) hatchOpen = true; }
    @Override public boolean open(Object l, Long h) { log("isOpen", l, h); return hatchOpen; }
    @Override public Long hatch(long c) { log("hatch", c); return c; }
    @Override public boolean wayIn(Bot b, Object l, TargetMemory.Contact c, long t) { log("wayIn", b, l, c.id, t); return wayIn; }
    @Override public boolean noCrossing(Bot b) { log("noCrossing", b); return !crossing; }
    @Override public boolean base(Bot b) { log("base", b); return b.base; }
    @Override public Collection<Bot> bots(Object l) { log("bots", l); return bots; }
    @Override public Body entity(Object l, int id) { log("entity", l, id); return id == 1000 ? projectile.body : null; }
    @Override public Body smoke(Object l, Bot b, float yaw, float pitch, Vector burst, double share, double force) {
        log("launchSmoke", l, b, yaw, pitch, burst, share, force);
        b.body.yRot();
        return projectile.body;
    }
    @Override public void place(Object b, Vector v) { log("place", b, v, Math.max(v.y, ((Body) b).y())); }
    @Override public boolean removed(Object e) { log("removed", e); return ((Body) e).removed(); }
    @Override public int id(Object e) { log("id", e); return ((Body) e).id(); }
    @Override public void smokeThrown() { log("smokeThrown"); smokeThrown++; }
    @Override public void keepSmokes(Bot b) { log("keepSmokes", b, b.smokes); }
    @Override public void wantMissing(TacticalMapBase m, PathSearch.Result r) { log("wantMissing", r.missing.length); AiMoverBase.wantMissing(m, r); }
    @Override public Vector vector(double x, double y, double z) { log("vector", x, y, z); return lastMade = new Vector(x, y, z); }
    @Override public double distance(Bot b, Vector v) { log("distanceVector", b, v); double x = b.body.x() - v.x, y = b.body.y() - v.y, z = b.body.z() - v.z; return x*x + y*y + z*z; }
    @Override public double distance(Bot b, Bot o) { log("distanceBot", b, o); double x = b.body.x() - o.body.x(), y = b.body.y() - o.body.y(), z = b.body.z() - o.body.z(); return x*x + y*y + z*z; }
    @Override public boolean trace() { log("trace"); return true; }
    @Override public void noWay(String text) { log("noWay", text); }
    @Override public WorldView view(Object l) { log("view", l); return world; }
    @Override public TacticalMapBase map(Object l) { log("map", l); return map; }
    @Override public VoxelRay.Source voxels(Object l) { log("voxels", l); return ray; }
    final VoxelRay.Source ray = (x, y, z) -> { log("ray", x, y, z); return shield ? AiEntryBaseTest.STONE : Voxel.AIR; };
    @Override public EntityView entities(Object l) { log("entities", l); return entities; }
    @Override public boolean grenadesOn() { log("grenadesOn"); return grenades; }
    @Override public boolean entryFrag() { log("entryFrag"); return entry; }
    @Override public boolean smokeReady() { log("smokeReady"); return smokeOn && smokeReady && clouds; }
    @Override public boolean on() { log("smokeOn"); return smokeOn; }
    @Override public boolean ready() { log("ready"); return smokeReady; }
    @Override public boolean enabled() { log("clouds"); return clouds; }
    @Override public boolean swims(Bot b) { log("swims", b); return b.body.inWater(); }
    @Override public boolean noSmoke(int why) { log("noSmoke", why); noSmoke[why]++; return false; }
    @Override public long lastSmoke(Soldier s) { log("lastSmoke", s); return s.lastSmoke; }
    @Override public void lastSmoke(Soldier s, long t) { log("lastSmoke=", s, t); s.lastSmoke = t; }
    @Override public long throwUntil(Soldier s) { log("throwUntil", s); return s.throwUntil; }
    @Override public void throwUntil(Soldier s, long t) { log("throwUntil=", s, t); s.throwUntil = t; }
    @Override public int throwTicks() { log("throwTicks"); return 12; }
    @Override public Collection<Bot> squad(Bot b) { log("squad", b); return noSquad ? null : bots; }
    @Override public boolean mayPlan(Object l, long t) { log("mayPlan", l, t, budget); budget++; return allowed; }
    @Override public Object plan(Object l, Bot b, Vector at) { log("plan", l, b, at); return planned ? throwToken : null; }
    @Override public Object plan(Object l, Bot b, Vector at, double f) { log("planForce", l, b, at, f); return planned ? throwToken : null; }
    @Override public void toss(Object l, Bot b, Object th) { log("toss", l, b, th); tossed++; }
    @Override public void toss(Object l, Bot b, Object th, double f) { log("tossForce", l, b, th, f); tossed++; }
    @Override public double force(double d) { log("force", d); return Math.max(0.55, Math.min(1, 0.55 * Math.sqrt(d / 10))); }
    @Override public void smoked(Soldier s) { log("smoked", s); s.smoked++; }
    @Override public boolean reloading(Bot b) { log("reloading", b); return b.reload; }
    @Override public void ceaseFire(Bot b) { log("fire", b, false); }
    @Override public void say(Object l, Bot b, long t) { log("say", l, b, t); }
    @Override public void event(Soldier s, Bot b, long t, String text) { log("event", s, b, t, text); }
    @Override public double x(Vector v) { log("x", v); return v.x; }
    @Override public double z(Vector v) { log("z", v); return v.z; }
}
