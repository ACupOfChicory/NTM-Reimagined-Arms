package acup.ntmarms.gas;

import static acup.ntmarms.smoke.SmokeGrid.OX;
import static acup.ntmarms.smoke.SmokeGrid.OY;
import static acup.ntmarms.smoke.SmokeGrid.OZ;
import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.ntmarms.GameRandom;
import acup.ntmarms.host.Body;
import acup.ntmarms.host.GasBodies;
import acup.ntmarms.host.GasGround;
import acup.ntmarms.host.WorldView;
import acup.ntmarms.smoke.SmokeCloud;
import acup.ntmarms.smoke.SmokeCloudSet;
import acup.ntmarms.smoke.SmokeGrid;
import acup.ntmarms.smoke.SmokeKind;

// GasServerBase against the tick 26.2's GasServer had before it (badf67f), copied as it was: each game call it made
// is one call of a fake game here, logged with its arguments, in the same order; the GasPayloads, the effects, the
// damage and every GasState come out the same, over clouds of core's own on a field (open air above the cloud's own
// y = OY), the clouds' cell (0, 0, 0) at the world's block (BX, BY, BZ). The fake living are the same objects in the
// old run and the new (only their game side is made afresh), so the sets and maps by identity go round in one order.
class GasServerBaseTest {
    private static final SmokeGrid.Mask FIELD = (x, y, z) -> y < OY;
    static final int BX = 1000, BY = 64, BZ = -2000;

    static final class Cloud extends SmokeCloud {
        Cloud(int id, SmokeKind kind, long seed) {
            super(id, new SmokeGrid(kind, seed, 1F, 0.2F, 1F, 0F, 0F), BX + OX, BY + OY, BZ + OZ, 0, 1F, 0.2F, 1F);
        }
    }

    static final class Clouds extends SmokeCloudSet<Cloud> {
        Clouds() {
            super(c -> FIELD);
        }

        Cloud born(int id, GasKind gas, int steps) {
            Cloud c = new Cloud(id, gas.smoke(), 7L * id);
            c.grid.scan(masks.apply(c));
            c.grid.place();
            for (int i = 0; i < steps; i++) c.grid.step();
            insert(c, null);
            return c;
        }

        void step() {
            for (Cloud c : clouds()) c.grid.step();
        }
    }

    // ---- one living thing's game side, made afresh for each run

    static final class Fake {
        final int id;
        final UUID uuid;
        double x, y, z;
        // the level it is in now
        Object level;
        float eyeHeight = 1.62F;
        boolean onGround = true, sprinting, removed, alive = true, spectator, serverPlayer, wet, hasSpeed = true;
        // the head's stack: null empty
        @Nullable String head;
        boolean lung, blistering, hazmat;
        float filter = 1F;
        int bare = 4, age;
        @Nullable GasState state;
        @Nullable Float slow;
        final int[] effectLeft = new int[2];
        int blackLung, invulnerable = 7;

        Fake(int id) {
            this.id = id;
            this.uuid = new UUID(42L, id);
        }

        int bx() { return (int) Math.floor(x); }
        int by() { return (int) Math.floor(y); }
        int bz() { return (int) Math.floor(z); }
    }

    /** A living thing: its Body (the same object in every run) and its game side now. */
    static final class Mob {
        Fake f;
        final Body body;
        final List<String>[] log;

        @SuppressWarnings("unchecked")
        Mob(int id) {
            f = new Fake(id);
            log = new List[1];
            body = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (proxy, m, a) -> {
                switch (m.getName()) {
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == a[0];
                    case "toString": return "mob" + f.id;
                    default:
                }
                String name = m.getName();
                // (its uuid, age, level and height: reads the old tick had none of or that change nothing)
                if (!Set.of("uuid", "age", "level", "y").contains(name)) log[0].add(name + " " + f.id);
                switch (name) {
                    case "id": return f.id;
                    case "uuid": return f.uuid;
                    case "age": return f.age;
                    case "level": return f.level;
                    case "y": return f.y;
                    case "onGround": return f.onGround;
                    case "sprinting": return f.sprinting;
                    case "removed": return f.removed;
                    case "alive": return f.alive;
                    case "spectator": return f.spectator;
                    case "eye": {
                        double[] out = (double[]) a[0];
                        out[0] = f.x;
                        out[1] = f.y + f.eyeHeight;
                        out[2] = f.z;
                        return null;
                    }
                    default: throw new UnsupportedOperationException(name);
                }
            });
        }
    }

    // ---- the game: the level's entities, its random, and each call the old tick made, logged

    static final class Game implements GasGround {
        final List<String> log = new ArrayList<>();
        final List<Mob> mobs = new ArrayList<>();
        final Map<Integer, Integer> spares = new HashMap<>();
        final Random rnd = new Random(5);
        long time = 4000;
        boolean client;
        @Nullable Clouds clouds;
        BooleanSupplier gasNow = () -> false;
        final GameRandom random = new GameRandom() {
            @Override public int nextInt(int bound) { log.add("nextInt " + bound); return rnd.nextInt(bound); }
            @Override public float nextFloat() { log.add("nextFloat"); return rnd.nextFloat(); }
            @Override public double nextDouble() { throw new UnsupportedOperationException(); }
            @Override public double nextGaussian() { throw new UnsupportedOperationException(); }
            @Override public boolean nextBoolean() { throw new UnsupportedOperationException(); }
            @Override public long nextLong() { throw new UnsupportedOperationException(); }
        };
        final WorldView world = (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(), new Class<?>[] {WorldView.class}, (proxy, m, a) -> {
            switch (m.getName()) {
                case "gameTime": log.add("time " + time); return time;
                case "random": return random;
                case "client": return client;
                default: throw new UnsupportedOperationException(m.getName());
            }
        });

        Fake f(Body b) {
            for (Mob m : mobs) if (m.body == b) return m.f;
            throw new IllegalArgumentException();
        }

        @Override public @Nullable SmokeCloudSet<?> clouds(Object level) {
            log.add("clouds");
            return clouds;
        }

        @Override public boolean dry(Object level, int x, int y, int z) { throw new UnsupportedOperationException(); }
        @Override public boolean paint(Object level, long cell, int floorY) { throw new UnsupportedOperationException(); }
        @Override public int stir(Object level, boolean gas, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b) { throw new UnsupportedOperationException(); }
        @Override public int spawn(Object level, double x, double y, double z, double dx, double dy, double dz, SmokeKind kind, float scale) { throw new UnsupportedOperationException(); }

        // getEntitiesOfClass(LivingEntity, box, isAlive && !isSpectator): the eyes in the box, in the level's order
        List<Body> entities(double x0, double y0, double z0, double x1, double y1, double z1) {
            log.add("entities " + x0 + " " + y0 + " " + z0 + " " + x1 + " " + y1 + " " + z1);
            List<Body> out = new ArrayList<>();
            for (Mob m : mobs) {
                Fake f = m.f;
                if (f.removed || f.x < x0 || f.x > x1 || f.y + f.eyeHeight < y0 || f.y > y1 || f.z < z0 || f.z > z1) continue;
                log.add("isAlive " + f.id);
                if (!f.alive) continue;
                log.add("isSpectator " + f.id);
                if (!f.spectator) out.add(m.body);
            }
            return out;
        }

        int spares(SmokeCloud c) { log.add("spares " + c.id); return spares.getOrDefault(c.id, -1); }
        long blockPosition(Body b) { Fake f = f(b); log.add("blockPosition " + f.id); return GasFloor.key(f.bx(), f.by(), f.bz()); }
        boolean isInWaterOrRain(Body b) { log.add("isInWaterOrRain " + f(b).id); return f(b).wet; }

        GasState getData(Body b) {
            Fake f = f(b);
            log.add("getData " + f.id);
            if (f.state == null) f.state = new GasState();
            return f.state;
        }

        @Nullable GasState getExistingData(Body b) { log.add("getExistingData " + f(b).id); return f(b).state; }
        void removeData(Body b) { log.add("removeData " + f(b).id); f(b).state = null; }
        boolean speed(Body b) { log.add("getAttribute " + f(b).id); return f(b).hasSpeed; }
        void removeModifier(Body b) { log.add("removeModifier " + f(b).id); f(b).slow = null; }
        boolean getModifier(Body b) { log.add("getModifier " + f(b).id); return f(b).slow != null; }
        void addOrUpdate(Body b, float v) { log.add("addOrUpdate " + f(b).id + " " + v); f(b).slow = v; }

        Object head(Body b) { Fake f = f(b); log.add("getItemBySlot " + f.id); return f.head == null ? "" : f.head; }
        boolean isEmpty(Object stack) { log.add("isEmpty " + stack); return "".equals(stack); }

        boolean hasProtection(Body b, GasProtection p) {
            Fake f = f(b);
            log.add("hasProtection " + f.id + " " + p);
            return p == GasProtection.GAS_LUNG ? f.lung : f.blistering;
        }

        boolean checkForHazmat(Body b) { log.add("checkForHazmat " + f(b).id); return f(b).hazmat; }

        float filterLeft(Object stack) {
            log.add("filterLeft " + stack);
            for (Mob m : mobs) if (stack.equals(m.f.head)) return m.f.filter;
            return 1F;
        }

        int bareSlots(Body b) { log.add("bareSlots " + f(b).id); return f(b).bare; }

        void damageGasMaskFilter(Body b, int n) {
            Fake f = f(b);
            log.add("damageGasMaskFilter " + f.id + " " + n);
            f.filter = Math.max(0F, f.filter - n / 1000F);
        }

        void setSprinting(Body b) { log.add("setSprinting " + f(b).id); f(b).sprinting = false; }

        boolean effectShort(Body b, int which) {
            Fake f = f(b);
            log.add("getEffect " + f.id + " " + which);
            return f.effectLeft[which] < 60;
        }

        void addEffect(Body b, int which) { log.add("addEffect " + f(b).id + " " + which); f(b).effectLeft[which] = 100; }
        void blackLung(Body b, int n) { log.add("incrementBlackLung " + f(b).id + " " + n); f(b).blackLung += n; }

        void cough(Body b) {
            log.add("Cough " + f(b).id);
            log.add("playSound " + f(b).id + " " + (0.6F + random.nextFloat() * 0.2F));
        }

        void smell(Body b) { log.add("sendSystemMessage " + f(b).id); }
        void damageType() { log.add("damageType"); }
        int invulnerable(Body b) { log.add("invulnerableTime " + f(b).id); return f(b).invulnerable; }
        void invulnerable(Body b, int v) { log.add("invulnerableTime= " + f(b).id + " " + v); f(b).invulnerable = v; }
        void hurtServer(Body b, float hp) { log.add("hurtServer " + f(b).id + " " + hp + " gas " + gasNow.getAsBoolean()); }
        // the arrays sent, kept: a packet holds its array, so the one sent must not change after
        final List<float[]> sent = new ArrayList<>();
        final List<String> sentAs = new ArrayList<>();

        void sendState(Body b, float[] dose, float k, boolean noSprint) {
            log.add("State " + f(b).id + " " + Arrays.toString(dose) + " " + k + " " + noSprint);
            sent.add(dose);
            sentAs.add(Arrays.toString(dose));
        }

        void tickMobs() {
            for (Mob m : mobs) {
                m.f.age++;
                for (int i = 0; i < 2; i++) if (m.f.effectLeft[i] > 0) m.f.effectLeft[i]--;
            }
        }
    }

    // GasServer.Reads as it is on 26.2: each method the old game calls in its place
    static final class Port implements GasBodies {
        final Game g;

        Port(Game g) {
            this.g = g;
        }

        @Override public void near(Object level, double x0, double y0, double z0, double x1, double y1, double z1, List<Body> out) { out.addAll(g.entities(x0, y0, z0, x1, y1, z1)); }
        @Override public int spared(Object level, SmokeCloud cloud) { return g.spares(cloud); }
        @Override public long floorKey(Body b) { return g.blockPosition(b); }
        @Override public boolean wetOrRain(Body b) { return g.isInWaterOrRain(b); }
        @Override public GasState state(Body b) { return g.getData(b); }
        @Override public @Nullable GasState existing(Body b) { return g.getExistingData(b); }

        @Override public void drop(Body b) {
            if (g.speed(b)) g.removeModifier(b);
            g.removeData(b);
        }

        @Override public Object head(Body b) { return g.head(b); }
        @Override public boolean empty(Object stack) { return g.isEmpty(stack); }
        @Override public boolean protects(Body b, GasProtection p) { return g.hasProtection(b, p); }
        @Override public boolean hazmat(Body b) { return g.checkForHazmat(b); }
        @Override public float filterLeft(Object stack) { return g.filterLeft(stack); }
        @Override public int bareSlots(Body b) { return g.bareSlots(b); }
        @Override public void wearFilter(Body b, int n) { g.damageGasMaskFilter(b, n); }
        @Override public void slow(Body b, float by) { if (g.speed(b)) g.addOrUpdate(b, -by); }
        @Override public void unslow(Body b) { if (g.speed(b) && g.getModifier(b)) g.removeModifier(b); }
        @Override public void stopSprint(Body b) { g.setSprinting(b); }
        @Override public void refresh(Body b, int effect) { if (g.effectShort(b, effect)) g.addEffect(b, effect); }
        @Override public void blackLung(Body b, int n) { g.blackLung(b, n); }
        @Override public boolean serverPlayer(Body b) { return g.f(b).serverPlayer; }
        @Override public void cough(Object level, Body b) { g.cough(b); }
        @Override public void smell(Body b) { g.smell(b); }

        @Override public void hurt(Object level, Body b, float hp) {
            g.damageType();
            int cooldown = g.invulnerable(b);
            g.invulnerable(b, 0);
            try {
                g.hurtServer(b, hp);
            } finally {
                g.invulnerable(b, cooldown);
            }
        }

        @Override public void send(Body b, float[] dose, float k, boolean noSprint) { g.sendState(b, dose, k, noSprint); }
    }

    // ---- 26.2's GasServer at badf67f, copied as it was but for what is marked since (the floor's); each game call is the fake game's of that name (getEyePosition
    // and BlockPos.containing: the Body's eye and the floor of each coordinate, as Mth.floor; BlockPos.asLong: GasFloor.key,
    // held against BlockPos in GasServerReads26Test)
    static final class Old {
        private final Map<Object, Set<Body>> AFFLICTED = new ConcurrentHashMap<>();
        private final Map<Object, GasFloor> FLOORS = new ConcurrentHashMap<>();
        private final Map<UUID, int[]> SENT = new ConcurrentHashMap<>();
        private static final float WEAR_LUMP = 25F;
        private final ThreadLocal<Boolean> GAS_NOW = ThreadLocal.withInitial(() -> false);
        final Game g;
        // a floor was marked in this run
        boolean marked;

        Old(Game g) {
            this.g = g;
            g.gasNow = GAS_NOW::get;
        }

        GasFloor floor(Object level) {
            return FLOORS.computeIfAbsent(level, l -> new GasFloor());
        }

        void joined(Object level, Body e) {
            if (g.getExistingData(e) != null) afflicted(level).add(e);
        }

        private Set<Body> afflicted(Object level) {
            return AFFLICTED.computeIfAbsent(level, l -> Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>()));
        }

        void tick(Object level) {
            Set<Body> held = AFFLICTED.get(level);
            SmokeCloudSet<?> all = g.clouds(level);
            boolean clouds = all != null && !all.isEmpty();
            // (since: a floor dries with no cloud left too)
            boolean floor = FLOORS.containsKey(level) && floor(level).size() > 0;
            if (!clouds && !floor && (held == null || held.isEmpty())) return;
            Map<Body, float[]> in = new IdentityHashMap<>();
            if (clouds) {
                long time = g.world.gameTime();
                for (SmokeCloud c : all.clouds()) {
                    GasKind gas = GasKind.of(c.kind());
                    if (gas == null || !c.grid.occupied()) continue;
                    if (gas == GasKind.MUSTARD && time % GasRules.FLOOR_EVERY == 0) markFloor(level, c);
                    int[] b = c.grid.box();
                    double x0 = c.baseX() + b[0], y0 = c.baseY() + b[1], z0 = c.baseZ() + b[2], x1 = c.baseX() + b[3] + 1, y1 = c.baseY() + b[4] + 1, z1 = c.baseZ() + b[5] + 1;
                    int spared = g.spares(c);
                    for (Body e : g.entities(x0, y0, z0, x1, y1, z1)) {
                        if (e.id() == spared) continue;
                        double[] eye = new double[3];
                        e.eye(eye);
                        float v = Math.min(1F, c.cell((int) Math.floor(eye[0]), (int) Math.floor(eye[1]), (int) Math.floor(eye[2])));
                        if (v <= 0F) continue;
                        float[] conc = in.computeIfAbsent(e, k -> new float[GasState.N]);
                        conc[gas.ordinal()] = Math.max(conc[gas.ordinal()], v);
                    }
                }
                if (time % GasRules.FLOOR_EVERY == 0) floor(level).dry(GasRules.FLOOR_EVERY);
            } else if (floor && g.time % GasRules.FLOOR_EVERY == 0) floor(level).dry(GasRules.FLOOR_EVERY);
            marked |= floor(level).size() > 0;
            Set<Body> set = afflicted(level);
            // (since: the clean ones on the floor are looked at too, here by going through everyone there is)
            for (Mob m : g.mobs) {
                Fake f = m.f;
                if (f.removed || !f.alive || f.spectator || !f.onGround || set.contains(m.body)) continue;
                if (floor(level).at(GasFloor.key(f.bx(), f.by(), f.bz())) > 0F) in.putIfAbsent(m.body, new float[GasState.N]);
            }
            List<Body> todo = new ArrayList<>(set);
            for (Body e : in.keySet()) if (!set.contains(e)) todo.add(e);
            float[] none = new float[GasState.N];
            for (Body e : todo) {
                if (e.removed() || !e.alive()) {
                    set.remove(e);
                    continue;
                }
                if (e.spectator()) continue;
                float[] c = in.getOrDefault(e, none);
                GasState s = g.getData(e);
                set.add(e);
                step(level, e, s, c);
                if (!s.active()) {
                    clear(e);
                    set.remove(e);
                }
            }
        }

        private void clear(Body e) {
            if (g.speed(e)) g.removeModifier(e);
            g.removeData(e);
            if (g.f(e).serverPlayer) sendState(e, new GasState(), true);
        }

        void step(Object level, Body e, GasState s, float[] c) {
            float[] p = new float[GasState.N];
            float floorG = e.onGround() ? floor(level).at(g.blockPosition(e)) : 0F;
            protection(e, s, c, p, floorG > 0F);
            GasModel.tick(s, c, p, floorG, g.bareSlots(e), g.isInWaterOrRain(e), g.random::nextInt);
            wearFilters(e, s);
            if (g.speed(e)) {
                if (s.slow > 0F) g.addOrUpdate(e, -s.slow);
                else if (g.getModifier(e)) g.removeModifier(e);
            }
            if (s.noSprint && e.sprinting()) g.setSprinting(e);
            if (s.nausea) refresh(e, GasBodies.NAUSEA);
            if (s.darkness) refresh(e, GasBodies.DARKNESS);
            if (s.blackLung > 0) g.blackLung(e, s.blackLung);
            if (s.coughNow && g.f(e).serverPlayer) g.cough(e);
            if (s.smellNow && g.f(e).serverPlayer) g.smell(e);
            float hp = GasModel.takeDamage(s);
            if (hp > 0F) {
                g.damageType();
                hurt(e, hp);
            }
            if (g.f(e).serverPlayer) sendState(e, s, false);
        }

        private void hurt(Body e, float hp) {
            int cooldown = g.invulnerable(e);
            g.invulnerable(e, 0);
            boolean was = GAS_NOW.get();
            GAS_NOW.set(true);
            try {
                g.hurtServer(e, hp);
            } finally {
                GAS_NOW.set(was);
                g.invulnerable(e, cooldown);
            }
        }

        void standStep(Object level, Body e, GasKind gas, float conc) {
            float[] c = new float[GasState.N];
            if (gas != null) c[gas.ordinal()] = conc;
            step(level, e, g.getData(e), c);
        }

        private void refresh(Body e, int effect) {
            if (g.effectShort(e, effect)) g.addEffect(e, effect);
        }

        private void protection(Body e, GasState s, float[] c, float[] p, boolean floor) {
            Object head = g.head(e);
            for (GasKind gk : GasKind.values()) {
                int i = gk.ordinal();
                boolean about = c[i] > 0F || floor && gk == GasKind.MUSTARD;
                if (!about || g.isEmpty(head) && gk != GasKind.MUSTARD) continue;
                if (gk == GasKind.MUSTARD) {
                    boolean helmet = !g.isEmpty(head) && g.hasProtection(e, GasProtection.GAS_BLISTERING);
                    boolean suit = g.checkForHazmat(e);
                    p[i] = GasModel.mustardProtection(helmet, suit, helmet ? g.filterLeft(head) : 1F);
                    if (helmet && c[i] > 0F) s.wear[i] += GasModel.filterWear(gk, c[i]);
                } else if (g.hasProtection(e, gk.protection)) {
                    p[i] = GasModel.coefficient(g.filterLeft(head));
                    s.wear[i] += GasModel.filterWear(gk, c[i]);
                }
            }
        }

        private void wearFilters(Body e, GasState s) {
            float sum = 0F;
            for (float w : s.wear) sum += w;
            if (sum < WEAR_LUMP) return;
            int n = (int) sum;
            for (int i = 0; i < s.wear.length; i++) s.wear[i] = 0F;
            g.damageGasMaskFilter(e, n);
            s.worn += n;
        }

        private void markFloor(Object level, SmokeCloud c) {
            GasFloor floor = floor(level);
            int[] b = c.grid.box();
            SmokeGrid gr = c.grid;
            for (int y = Math.max(1, b[1]); y <= b[4]; y++) for (int z = b[2]; z <= b[5]; z++) for (int x = b[0]; x <= b[3]; x++) {
                if (gr.density(x, y, z) < GasRules.FLOOR_MARK_C || gr.closed(x, y, z) || !gr.closed(x, y - 1, z)) continue;
                floor.mark(GasFloor.key(c.baseX() + x, c.baseY() + y, c.baseZ() + z), GasRules.MUSTARD_FLOOR_G);
            }
        }

        void sendState(Body p, GasState s, boolean gone) {
            int[] before = SENT.get(p.uuid());
            if (gone) {
                if (before != null) {
                    SENT.remove(p.uuid());
                    g.sendState(p, new float[GasState.N], 0F, false);
                }
                return;
            }
            int[] now = {Math.round(s.dose[GasState.CHLORINE] * 10F), Math.round(s.dose[GasState.MUSTARD] * 10F), Math.round(s.dose[GasState.ACID] * 10F),
                    Math.round(s.k * 100F), s.noSprint ? 1 : 0};
            if (before != null && (Arrays.equals(before, now) || p.age() % 5 != 0)) return;
            SENT.put(p.uuid(), now);
            g.sendState(p, s.dose.clone(), s.k, s.noSprint);
        }

        boolean noRegen(Body e) {
            GasState s = g.getExistingData(e);
            return s != null && s.dose[GasState.MUSTARD] >= GasRules.MUSTARD_L1;
        }

        void milk(Body e) {
            GasState s = g.getExistingData(e);
            if (s != null) GasModel.milk(s);
        }

        float corrosion(Body e) {
            GasState s = g.getExistingData(e);
            return s == null ? 0F : s.k;
        }
    }

    // ---- runs

    /** One run of a scene: the game made afresh around the same living, and what each tick does to the world. */
    interface Scene {
        void set(Game g, List<Mob> mobs);
    }

    interface Driver {
        void tick(Object level);
    }

    static String state(@Nullable GasState s) throws IllegalAccessException {
        if (s == null) return "none";
        StringBuilder b = new StringBuilder();
        for (Field f : GasState.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            Object v = f.get(s);
            b.append(f.getName()).append('=').append(v instanceof float[] a ? Arrays.toString(a) : String.valueOf(v)).append(' ');
        }
        return b.toString();
    }

    // whether the last old run marked a floor
    static boolean floor;

    // the log of a run: the game's calls, and each living's state, slowing, effects, mask and black lung after each tick
    static Game last;

    static List<String> run(List<Mob> mobs, Scene scene, int ticks, Consumer<Game> each, boolean old, Object level) throws Exception {
        Game g = last = new Game();
        for (Mob m : mobs) {
            m.f = new Fake(m.f.id);
            m.f.level = level;
            m.log[0] = g.log;
            g.mobs.add(m);
        }
        scene.set(g, mobs);
        Old o = old ? new Old(g) : null;
        Port port = new Port(g);
        if (!old) g.gasNow = GasServerBase::gasNow;
        for (int t = 0; t < ticks; t++) {
            each.accept(g);
            if (o != null) o.tick(level);
            else GasServerBase.tick(level, g.world, g, port);
            for (Mob m : mobs) g.log.add("after " + m.f.id + " " + state(m.f.state) + " slow " + m.f.slow + " fx " + Arrays.toString(m.f.effectLeft)
                    + " filter " + m.f.filter + " lung " + m.f.blackLung + " inv " + m.f.invulnerable + " sprint " + m.f.sprinting);
            g.time++;
            g.tickMobs();
            if (g.clouds != null) g.clouds.step();
        }
        if (old) floor = o.marked;
        return g.log;
    }

    /**
     * A run's calls without the reads that find whom to look at, each tick's by the living they are about: where there is
     * a floor under the gas the tick looks for the ones on it its own way, and in an order of its own.
     */
    static List<String> done(List<String> log) {
        Set<String> finding = Set.of("time", "clouds", "entities", "isAlive", "isSpectator", "spares", "blockPosition", "id", "eye", "onGround", "removed", "alive", "spectator");
        List<String> out = new ArrayList<>();
        List<List<String>> steps = new ArrayList<>();
        for (String s : log) {
            if (finding.contains(s.split(" ")[0])) continue;
            if (s.startsWith("after ")) {
                steps.sort(java.util.Comparator.comparing(x -> x.get(0)));
                for (List<String> x : steps) out.addAll(x);
                steps.clear();
                out.add(s);
            } else if (s.startsWith("getData ") || steps.isEmpty()) steps.add(new ArrayList<>(List.of(s)));
            else steps.getLast().add(s);
        }
        return out;
    }

    // ---- for the tests of what the tick does and the old one did not

    /** A game around these living in {@code level}, no cloud in it. */
    static Game game(Object level, Mob... mobs) {
        Game g = new Game();
        g.gasNow = GasServerBase::gasNow;
        for (Mob m : mobs) enter(g, level, m);
        return g;
    }

    static void enter(Game g, Object level, Mob m) {
        m.f = new Fake(m.f.id);
        m.f.level = level;
        m.log[0] = g.log;
        g.mobs.add(m);
        at(m.f, 500, 500);
    }

    static void ticks(Game g, Port p, int n, Object... levels) {
        for (int t = 0; t < n; t++) {
            for (Object level : levels) GasServerBase.tick(level, g.world, g, p);
            g.time++;
            g.tickMobs();
            if (g.clouds != null) g.clouds.step();
        }
    }

    static List<Mob> mobs(int n) {
        List<Mob> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new Mob(100 + i));
        return out;
    }

    // the middle of the cloud's floor: the burst cell over the ground
    static void at(Fake f, double dx, double dz) {
        f.x = BX + OX + 0.5 + dx;
        f.y = BY + OY;
        f.z = BZ + OZ + 0.5 + dz;
    }

    // standing on the cloud's floor (the mask's y < OY: the ground's top at the cloud's local OY, BY in the world), where
    // the mustard marks it
    static void onFloor(Fake f, double dx, double dz) {
        at(f, dx, dz);
        f.y = BY;
    }

    static void same(List<Mob> mobs, Scene scene, int ticks, Consumer<Game> each, String what) throws Exception {
        Object la = new Object(), lb = new Object();
        List<String> old = run(mobs, scene, ticks, each, true, la);
        List<String> now = run(mobs, scene, ticks, each, false, lb);
        assertTrue(old.size() > ticks * mobs.size(), what + ": a run that did nothing");
        if (floor) {
            old = done(old);
            now = done(now);
        }
        assertEquals(old.size(), now.size(), what + ": as many calls");
        for (int i = 0; i < old.size(); i++) assertEquals(old.get(i), now.get(i), what + ": call " + i);
        GasServerBase.forget(lb);
        for (Mob m : mobs) GasServerBase.forgetPlayer(m.f.uuid);
    }

    static int count(List<String> log, String start) {
        int n = 0;
        for (String s : log) if (s.startsWith(start)) n++;
        return n;
    }

    @Test
    void bareMobsInEachGasThenOutOfIt() throws Exception {
        for (GasKind gas : GasKind.values()) {
            List<Mob> mobs = mobs(3);
            same(mobs, (g, m) -> {
                g.clouds = new Clouds();
                g.clouds.born(1, gas, 40);
                at(m.get(0).f, 0, 0);
                at(m.get(1).f, 2, -1);
                at(m.get(2).f, -1, 3);
                m.get(2).f.sprinting = true;
                m.get(1).f.hasSpeed = false;
            }, 900, g -> {
                // the cloud is gone at 250: the doses wear off in the air, then the states go
                if (g.time == 4250) g.clouds = null;
            }, "bare in " + gas);
        }
    }

    @Test
    void masksSuitsAndWetInAllGasesAtOnce() throws Exception {
        List<Mob> mobs = mobs(5);
        same(mobs, (g, m) -> {
            g.clouds = new Clouds();
            int id = 1;
            for (GasKind gas : GasKind.values()) g.clouds.born(id++, gas, 30);
            for (int i = 0; i < 5; i++) at(m.get(i).f, i - 2, (i * 7) % 3 - 1);
            m.get(0).f.head = "mask0";
            m.get(0).f.lung = true;
            m.get(0).f.filter = 0.9F;
            m.get(1).f.head = "mask1";
            m.get(1).f.lung = true;
            m.get(1).f.blistering = true;
            m.get(1).f.filter = 0.4F;
            m.get(2).f.head = "hat";
            m.get(2).f.hazmat = true;
            m.get(2).f.bare = 0;
            m.get(3).f.wet = true;
            m.get(3).f.bare = 2;
            m.get(4).f.onGround = false;
            m.get(4).f.head = "mask4";
            m.get(4).f.blistering = true;
        }, 700, g -> {
            if (g.time == 4400) g.clouds = null;
        }, "masks");
    }

    @Test
    void playersCoughSmellAndGetTheirNumbers() throws Exception {
        List<Mob> mobs = mobs(3);
        same(mobs, (g, m) -> {
            g.clouds = new Clouds();
            g.clouds.born(1, GasKind.PHOSGENE, 20);
            g.clouds.born(2, GasKind.CHLORINE, 20);
            g.clouds.born(3, GasKind.MUSTARD, 20);
            for (int i = 0; i < 3; i++) {
                at(m.get(i).f, i, -i);
                m.get(i).f.serverPlayer = true;
            }
            m.get(2).f.head = "mask2";
            m.get(2).f.lung = true;
        }, 1500, g -> {
            if (g.time == 4300) g.clouds = null;
        }, "players");
        // the run does what it is for: the packets, the cough, the smell, the damage, the floor
        Object level = new Object();
        List<String> now = run(mobs, (g, m) -> {
            g.clouds = new Clouds();
            g.clouds.born(1, GasKind.PHOSGENE, 20);
            g.clouds.born(2, GasKind.CHLORINE, 20);
            g.clouds.born(3, GasKind.MUSTARD, 20);
            for (int i = 0; i < 3; i++) {
                at(m.get(i).f, i, -i);
                m.get(i).f.serverPlayer = true;
            }
        }, 1500, g -> {
            if (g.time == 4300) g.clouds = null;
        }, false, level);
        for (String s : List.of("State ", "Cough ", "sendSystemMessage ", "hurtServer ", "blockPosition ", "addOrUpdate ", "removeData ", "incrementBlackLung "))
            assertTrue(count(now, s) > 0, s);
        assertTrue(now.stream().filter(s -> s.startsWith("hurtServer ")).allMatch(s -> s.endsWith("gas true")), "the hurt is the gas's");
        assertFalse(GasServerBase.gasNow());
        // gone: one last packet of zeros to each player
        assertTrue(now.stream().filter(s -> s.startsWith("State ") && s.endsWith("[0.0, 0.0, 0.0, 0.0] 0.0 false")).count() >= 3, "the last packets");
        assertTrue(GasServerBase.afflictedNow(level).isEmpty(), "all gone by the end");
        // each array sent is as it was sent (the state's own dose goes on changing)
        for (int i = 0; i < last.sent.size(); i++) assertEquals(last.sentAs.get(i), Arrays.toString(last.sent.get(i)), "packet " + i);
        GasServerBase.forget(level);
        for (Mob m : mobs) GasServerBase.forgetPlayer(m.f.uuid);
    }

    @Test
    void theSparedTheWatchingTheDeadAndTheRemoved() throws Exception {
        List<Mob> mobs = mobs(5);
        same(mobs, (g, m) -> {
            g.clouds = new Clouds();
            g.clouds.born(1, GasKind.CHLORINE, 30);
            g.clouds.born(2, GasKind.ACID, 30);
            for (int i = 0; i < 5; i++) at(m.get(i).f, i - 2, 1);
            g.spares.put(1, 100);
            m.get(1).f.spectator = true;
        }, 400, g -> {
            if (g.time == 4060) g.mobs.get(2).f.spectator = true;
            if (g.time == 4100) g.mobs.get(2).f.spectator = false;
            if (g.time == 4120) g.mobs.get(3).f.alive = false;
            if (g.time == 4150) g.mobs.get(4).f.removed = true;
            if (g.time == 4200) g.clouds = null;
        }, "spared");
    }

    @Test
    void aMobAwayFromTheGasWithADoseIsLookedAtAfterJoining() throws Exception {
        List<Mob> mobs = mobs(2);
        List<String> old = joinRun(mobs, true), now = joinRun(mobs, false);
        for (int i = 0; i < Math.min(old.size(), now.size()); i++) assertEquals(old.get(i), now.get(i), "call " + i);
        assertEquals(old.size(), now.size());
        assertTrue(count(now, "getData 100") > 0 && count(now, "getData 101") == 0, "the one with a dose only");
        assertTrue(now.contains("noRegen false corrosion 0.2 0.0"), "the reads of the state");
        assertTrue(count(now, "removeData 100") == 1, "its dose wore off");
    }

    // one comes in with a dose, one without, away from any cloud; its reads, then the ticks
    private static List<String> joinRun(List<Mob> mobs, boolean old) throws Exception {
        Object level = new Object();
        Game g = new Game();
        for (Mob m : mobs) {
            m.f = new Fake(m.f.id);
            m.f.level = level;
            m.log[0] = g.log;
            g.mobs.add(m);
        }
        at(mobs.get(0).f, 50, 50);
        at(mobs.get(1).f, 60, 60);
        mobs.get(0).f.state = new GasState();
        mobs.get(0).f.state.dose[GasState.CHLORINE] = 3F;
        mobs.get(0).f.state.dose[GasState.PHOSGENE] = 2F;
        mobs.get(0).f.state.k = 0.2F;
        Body a = mobs.get(0).body, b = mobs.get(1).body;
        Old o = old ? new Old(g) : null;
        if (o == null) g.gasNow = GasServerBase::gasNow;
        Port p = new Port(g);
        if (o != null) {
            o.joined(level, a);
            o.joined(level, b);
            g.log.add("noRegen " + o.noRegen(a) + " corrosion " + o.corrosion(a) + " " + o.corrosion(b));
            o.milk(a);
            o.milk(b);
        } else {
            GasServerBase.joined(level, a, p);
            GasServerBase.joined(level, b, p);
            g.log.add("noRegen " + GasServerBase.noRegen(a, p) + " corrosion " + GasServerBase.corrosion(a, p) + " " + GasServerBase.corrosion(b, p));
            GasServerBase.milk(a, p);
            GasServerBase.milk(b, p);
        }
        for (int t = 0; t < 3000; t++) {
            if (o != null) o.tick(level);
            else GasServerBase.tick(level, g.world, g, p);
            for (Mob m : mobs) g.log.add("after " + m.f.id + " " + state(m.f.state));
            g.time++;
            g.tickMobs();
        }
        if (o == null) GasServerBase.forget(level);
        return g.log;
    }

    @Test
    void theStandStepIsTheOldOne() throws Exception {
        List<Mob> mobs = mobs(1);
        List<List<String>> logs = new ArrayList<>();
        for (boolean old : new boolean[] {true, false}) {
            Object level = new Object();
            Game g = new Game();
            Mob m = mobs.get(0);
            m.f = new Fake(m.f.id);
            m.log[0] = g.log;
            g.mobs.add(m);
            at(m.f, 0, 0);
            m.f.serverPlayer = true;
            m.f.head = "mask";
            m.f.blistering = true;
            Old o = old ? new Old(g) : null;
            if (!old) g.gasNow = GasServerBase::gasNow;
            Port port = new Port(g);
            for (int t = 0; t < 600; t++) {
                GasKind gas = t < 300 ? GasKind.MUSTARD : t < 400 ? null : GasKind.ACID;
                float conc = t < 300 ? 1F : 0.5F;
                if (o != null) o.standStep(level, m.body, gas, conc);
                else GasServerBase.standStep(level, g.world, port, m.body, gas, conc);
                g.log.add("after " + state(m.f.state));
                g.time++;
                g.tickMobs();
            }
            logs.add(g.log);
            GasServerBase.forget(level);
            GasServerBase.forgetPlayer(m.f.uuid);
        }
        assertEquals(logs.get(0), logs.get(1));
    }

    // the floor's key is the game's packing (BlockPos.asLong); here its round trip on the three fields, the board
    // against the game itself is GasServerReads26Test
    @Test
    void theFloorKeyKeepsTheThreeApart() {
        int[] xs = {0, 1, -1, 33554431, -33554432, 1000, -2000};
        int[] ys = {0, 1, -1, 2047, -2048, 64, -64};
        for (int x : xs) for (int y : ys) for (int z : xs) {
            long k = GasFloor.key(x, y, z);
            assertEquals(x, (int) (k >> 38), "x");
            assertEquals(y, (int) (k << 52 >> 52), "y");
            assertEquals(z, (int) (k << 26 >> 38), "z");
        }
    }

    @Test
    void theMissingPortThrowsForEachMethod() throws Exception {
        for (Method m : GasBodies.class.getDeclaredMethods()) {
            if (m.isDefault() || Modifier.isStatic(m.getModifiers())) continue;
            Class<?>[] types = m.getParameterTypes();
            Object[] args = new Object[types.length];
            for (int i = 0; i < args.length; i++) args[i] = types[i] == int.class ? 0 : types[i] == float.class ? 0F : types[i] == double.class ? 0D
                    : types[i] == boolean.class ? false : null;
            var e = assertThrows(java.lang.reflect.InvocationTargetException.class, () -> m.invoke(GasBodies.MISSING, args), m.getName());
            assertInstanceOf(UnsupportedOperationException.class, e.getCause(), m.getName());
        }
    }
    @Test
    void theMustardFloorUnderfoot() throws Exception {
        List<Mob> mobs = mobs(5);
        same(mobs, (g, m) -> {
            g.clouds = new Clouds();
            g.clouds.born(1, GasKind.MUSTARD, 40);
            for (int i = 0; i < 5; i++) onFloor(m.get(i).f, i - 2, (i * 3) % 5 - 2);
            m.get(1).f.head = "mask1";
            m.get(1).f.blistering = true;
            m.get(1).f.filter = 0.8F;
            m.get(2).f.head = "hat";
            m.get(2).f.hazmat = true;
            m.get(3).f.head = "mask3";
            m.get(3).f.blistering = true;
            m.get(3).f.hazmat = true;
            m.get(4).f.eyeHeight = 0.3F;
        }, 900, g -> {
            // up and down off the floor, and the cloud gone while they stand on it
            if (g.time % 40 == 0) for (Mob m : g.mobs) m.f.onGround = !m.f.onGround;
            if (g.time == 4500) g.clouds = null;
        }, "the floor");
        // the floor is there and stood on: the run is about it
        Object level = new Object();
        run(mobs, (g, m) -> {
            g.clouds = new Clouds();
            g.clouds.born(1, GasKind.MUSTARD, 40);
            onFloor(m.get(0).f, 0, 0);
        }, 50, g -> {
        }, false, level);
        Fake f = mobs.get(0).f;
        assertTrue(GasServerBase.floor(level).at(GasFloor.key(f.bx(), f.by(), f.bz())) > 0F, "marked under it");
        GasServerBase.forget(level);
    }

    @Test
    void twoCloudsOfOneGasTheThickerCounts() throws Exception {
        for (GasKind gas : List.of(GasKind.CHLORINE, GasKind.MUSTARD)) {
            List<Mob> mobs = mobs(4);
            same(mobs, (g, m) -> {
                g.clouds = new Clouds();
                g.clouds.born(1, gas, 60);
                g.clouds.born(2, gas, 8);
                for (int i = 0; i < 4; i++) at(m.get(i).f, 2 * i - 3, i - 1);
            }, 300, g -> {
            }, "two of " + gas);
        }
    }

    @Test
    void noRegenFromTheBoundUp() throws Exception {
        Mob m = mobs(1).get(0);
        for (float d : new float[] {Math.nextDown(GasRules.MUSTARD_L1), GasRules.MUSTARD_L1, Math.nextUp(GasRules.MUSTARD_L1)}) {
            Game g = new Game();
            m.f = new Fake(m.f.id);
            m.log[0] = g.log;
            g.mobs.add(m);
            m.f.state = new GasState();
            m.f.state.dose[GasState.MUSTARD] = d;
            boolean old = new Old(g).noRegen(m.body), now = GasServerBase.noRegen(m.body, new Port(g));
            assertEquals(old, now, "at " + d);
            assertEquals(d >= GasRules.MUSTARD_L1, now, "at " + d);
        }
    }
}
