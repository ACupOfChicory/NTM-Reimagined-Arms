package acup.gunfeel.shock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.WeakHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.ServerSettings;

// P10c: 26.2's ShockServer before (Old) and after (Now, over core's ShockStates) word for word, but for hit() and zap()
// (the same text both sides: the game's bullet, hit and sound), on stand-ins of the game's entities, levels and
// attributes. Hits, ticks, turning the shock off and on, deaths and removals, and times right at a shock's end and its
// immunity's (the threshold - 1, at it, + 1); after each call the result, the log (attributes, packets, the world log,
// the level's time read) and every one's modifier the same, bit for bit.
@SuppressWarnings({"unused", "all"})
class ShockServerSameTest {
    // ---- the game's stand-ins (one world per side: the two sides share nothing)

    static final class Identifier {
        final String id;

        private Identifier(String id) {
            this.id = id;
        }

        static Identifier fromNamespaceAndPath(String ns, String path) {
            return new Identifier(ns + ":" + path);
        }

        @Override
        public String toString() {
            return id;
        }
    }

    static final class World {
        final List<String> log = new ArrayList<>();
        boolean worldLog;
    }

    static class Level {
        final World w;
        long time;

        Level(World w) {
            this.w = w;
        }

        boolean isClientSide() {
            return true;
        }

        long getGameTime() {
            w.log.add("time");
            return time;
        }
    }

    static final class ServerLevel extends Level {
        ServerLevel(World w) {
            super(w);
        }

        @Override
        boolean isClientSide() {
            return false;
        }
    }

    record AttributeModifier(Identifier id, double amount, Operation operation) {
        enum Operation {
            ADD_MULTIPLIED_TOTAL
        }
    }

    static final class Attributes {
        static final Object MOVEMENT_SPEED = new Object();
    }

    static final class AttributeInstance {
        final World w;
        final Map<String, AttributeModifier> mods = new TreeMap<>();

        AttributeInstance(World w) {
            this.w = w;
        }

        AttributeModifier getModifier(Identifier id) {
            w.log.add("get " + id);
            return mods.get(id.id);
        }

        void removeModifier(Identifier id) {
            w.log.add("remove " + id);
            mods.remove(id.id);
        }

        void addOrUpdateTransientModifier(AttributeModifier m) {
            w.log.add("set " + m.id() + " " + Double.doubleToRawLongBits(m.amount()) + " " + m.operation());
            mods.put(m.id().id, m);
        }
    }

    static class LivingEntity {
        final int id;
        Level level;
        boolean alive = true, removed;
        final AttributeInstance speed;

        LivingEntity(int id, Level level, boolean speed) {
            this.id = id;
            this.level = level;
            this.speed = speed ? new AttributeInstance(level.w) : null;
        }

        Level level() {
            return level;
        }

        boolean isAlive() {
            level.w.log.add("alive " + id);
            return alive;
        }

        boolean isRemoved() {
            level.w.log.add("removed " + id);
            return removed;
        }

        AttributeInstance getAttribute(Object a) {
            assertTrue(a == Attributes.MOVEMENT_SPEED);
            return speed;
        }

        int getId() {
            return id;
        }

        // the same on both sides: WeakHashMap's order (the old and the new walk their ones in it) by the id, not by
        // the object's identity
        @Override
        public int hashCode() {
            return id * 0x9E3779B1;
        }

        String getPlainTextName() {
            return "e" + id;
        }

        // the modifiers, bit for bit
        String mods() {
            if (speed == null) return id + ":-";
            StringBuilder b = new StringBuilder(id + ":");
            for (AttributeModifier m : speed.mods.values()) b.append(m.id()).append('=').append(Double.doubleToRawLongBits(m.amount()));
            return b.toString();
        }
    }

    static class Player extends LivingEntity {
        boolean spectator, creative;

        Player(int id, Level level) {
            super(id, level, true);
        }

        boolean isSpectator() {
            return spectator;
        }

        boolean isCreative() {
            return creative;
        }
    }

    static final class ServerPlayer extends Player {
        ServerPlayer(int id, Level level) {
            super(id, level);
        }
    }

    static final class ShockPayloads {
        record Shock(int ticks) {
        }
    }

    static final class PacketDistributor {
        static void sendToPlayer(ServerPlayer p, ShockPayloads.Shock s) {
            p.level.w.log.add("packet " + p.id + " " + s.ticks());
        }
    }

    static final class WorldLog {
        static boolean on(ServerLevel level) {
            return level.w.worldLog;
        }

        static void at(ServerLevel level, String what, Object... kv) {
            level.w.log.add("log " + what + " " + java.util.Arrays.toString(kv));
        }
    }

    static final class BulletConfig {
        enum ProjectileType {
            BULLET, BEAM
        }

        final ProjectileType pType;

        BulletConfig(ProjectileType t) {
            pType = t;
        }
    }

    // ---- the server's settings: as a server's sent ones (ReaimTimes reads them)

    static void settings(boolean on, float seconds, float immunity, float spread) {
        Map<String, String> v = new TreeMap<>();
        v.put("shock", String.valueOf(on));
        v.put("shockSeconds", String.valueOf(seconds));
        v.put("shockImmunity", String.valueOf(immunity));
        v.put("shockSpread", String.valueOf(spread));
        ServerSettings.useRemote(new ServerSettings.Snapshot("", v, Map.of(), ""));
    }

    @AfterEach
    void plain() {
        ServerSettings.useRemote(null);
    }

    // ---- the classes

    static final class Old extends ShockServerBase {
        private Old() {
        }

        public static final Identifier SLOW_ID = Identifier.fromNamespaceAndPath("ntmgunfeel", "shock_slow");

        // ---- who is shocked

        /** game ticks: when the shock started, how long at full, until when it lasts (faded out), until when it does not take again */
        private record State(long start, int full, long until, long immuneUntil) {
        }

        private static final Map<LivingEntity, State> STATE = new WeakHashMap<>();
        // the ones whose speed the shock holds down now
        private static final Set<LivingEntity> SLOWED = Collections.newSetFromMap(new WeakHashMap<>());

        /** whether a shock holds {@code e} now (on the server) */
        public static synchronized boolean shocked(LivingEntity e) {
            if (e == null || e.level().isClientSide()) return false;
            State s = STATE.get(e);
            return s != null && e.level().getGameTime() < s.until;
        }

        /** whether a hit on {@code e} now finds it shocked or immune (and shocks it no more): a repeated hit */
        public static synchronized boolean repeat(LivingEntity e) {
            if (!on() || e == null || e.level().isClientSide()) return false;
            State s = STATE.get(e);
            return s != null && e.level().getGameTime() < s.immuneUntil;
        }

        /** the shock's strength on {@code e} now (on the server), 0 to 1: envelope */
        public static synchronized float strength(LivingEntity e) {
            if (e == null || e.level().isClientSide()) return 0F;
            State s = STATE.get(e);
            return s == null ? 0F : envelope(e.level().getGameTime() - s.start, s.full);
        }

        /** the spread a shot of {@code shooter}'s gets on top of its own (0 when not shocked; less as the shock wears off) */
        public static float spread(LivingEntity shooter, BulletConfig config) {
            if (!on()) return 0F;
            float k = strength(shooter);
            if (k <= 0F) return 0F;
            float s = spread() * k;
            // a beam's spread is in degrees (EntityBulletBeamBase), a bullet's in NTM's heading units
            return config != null && config.pType == BulletConfig.ProjectileType.BEAM ? (float) Math.toDegrees(s) : s;
        }


        /**
         * Shocks {@code target} if it may be: on, alive, not a spectator or a creative player, not shocked already and not
         * in its immunity. Whether it was.
         */
        public static synchronized boolean shock(LivingEntity target) {
            if (!on() || !target.isAlive() || !(target.level() instanceof ServerLevel level)) return false;
            if (target instanceof Player p && (p.isSpectator() || p.isCreative())) return false;
            long now = level.getGameTime();
            State s = STATE.get(target);
            // during a shock and in the immunity after it a hit adds nothing
            if (s != null && now < s.immuneUntil) {
                log(level, target, "immune", s.until - now, s.immuneUntil - now);
                return false;
            }
            int ticks = Math.round(seconds() * 20F);
            long until = now + ticks + FADE_TICKS;
            s = new State(now, ticks, until, until + Math.round(immunitySeconds() * 20F));
            STATE.put(target, s);
            SLOWED.add(target);
            slow(target, 1F);
            if (target instanceof ServerPlayer sp) PacketDistributor.sendToPlayer(sp, new ShockPayloads.Shock(ticks));
            log(level, target, "shock", ticks, s.immuneUntil - now);
            return true;
        }

        /** the stand: {until, immuneUntil} in game ticks, or null */
        public static synchronized long[] state(LivingEntity e) {
            State s = STATE.get(e);
            return s == null ? null : new long[] {s.until, s.immuneUntil};
        }

        /** the stand: no shock nor immunity left on anyone */
        public static synchronized void clear() {
            for (LivingEntity e : SLOWED) slow(e, 0F);
            SLOWED.clear();
            STATE.clear();
        }

        /** each server tick: the slowing follows the shock's strength, and goes when it ends (or the shock is turned off) */
        public static synchronized void tick() {
            if (SLOWED.isEmpty()) return;
            boolean on = on();
            for (Iterator<LivingEntity> it = SLOWED.iterator(); it.hasNext();) {
                LivingEntity e = it.next();
                float k = e.isAlive() && !e.isRemoved() ? strength(e) : 0F;
                // shock = false meanwhile: no slowing, but it comes back if turned on again within the shock
                slow(e, on ? k : 0F);
                if (k <= 0F) it.remove();
            }
        }

        /** a player made anew (a respawn, back from the End): the old one's slowing may have been copied, and is not its own */
        public static void cloned(Player p) {
            slow(p, 0F);
        }

        // SLOW times k off the speed (a modifier the game does not save: a shock never outlives the entity's load)
        private static void slow(LivingEntity e, float k) {
            AttributeInstance speed = e.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed == null) return;
            AttributeModifier now = speed.getModifier(SLOW_ID);
            if (k <= 0F) {
                if (now != null) speed.removeModifier(SLOW_ID);
                return;
            }
            double v = -SLOW * k;
            if (now == null || Math.abs(now.amount() - v) > 1e-4) speed.addOrUpdateTransientModifier(new AttributeModifier(SLOW_ID, v, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }

        private static void log(ServerLevel level, LivingEntity target, String what, long left, long immune) {
            if (WorldLog.on(level)) WorldLog.at(level, "shock", "what", what, "id", target.getId(), "who", target.getPlainTextName(), "left", left, "immune", immune);
        }

    }

    static final class Now extends ShockServerBase {
        private Now() {
        }

        public static final Identifier SLOW_ID = Identifier.fromNamespaceAndPath("ntmgunfeel", "shock_slow");

        // ---- who is shocked

        // core's rules (ShockStates); every call under this class's lock, as before
        private static final ShockStates<LivingEntity> S = new ShockStates<>() {
            @Override
            protected boolean client(LivingEntity e) {
                return e == null || e.level().isClientSide();
            }

            @Override
            protected long time(LivingEntity e) {
                return e.level().getGameTime();
            }

            @Override
            protected boolean live(LivingEntity e) {
                return e.isAlive() && !e.isRemoved();
            }

            @Override
            protected void slow(LivingEntity e, float k) {
                Now.slow(e, k);
            }
        };

        /** whether a shock holds {@code e} now (on the server) */
        public static synchronized boolean shocked(LivingEntity e) {
            return S.shocked(e);
        }

        /** whether a hit on {@code e} now finds it shocked or immune (and shocks it no more): a repeated hit */
        public static synchronized boolean repeat(LivingEntity e) {
            return S.repeat(e);
        }

        /** the shock's strength on {@code e} now (on the server), 0 to 1: envelope */
        public static synchronized float strength(LivingEntity e) {
            return S.strength(e);
        }

        /** the spread a shot of {@code shooter}'s gets on top of its own (0 when not shocked; less as the shock wears off) */
        public static float spread(LivingEntity shooter, BulletConfig config) {
            if (!on()) return 0F;
            float k = strength(shooter);
            if (k <= 0F) return 0F;
            float s = spread() * k;
            // a beam's spread is in degrees (EntityBulletBeamBase), a bullet's in NTM's heading units
            return config != null && config.pType == BulletConfig.ProjectileType.BEAM ? (float) Math.toDegrees(s) : s;
        }


        /**
         * Shocks {@code target} if it may be: on, alive, not a spectator or a creative player, not shocked already and not
         * in its immunity. Whether it was.
         */
        public static synchronized boolean shock(LivingEntity target) {
            if (!on() || !target.isAlive() || !(target.level() instanceof ServerLevel level)) return false;
            if (target instanceof Player p && (p.isSpectator() || p.isCreative())) return false;
            long now = level.getGameTime();
            // during a shock and in the immunity after it a hit adds nothing
            ShockStates.State s = S.immune(target, now);
            if (s != null) {
                log(level, target, "immune", s.until() - now, s.immuneUntil() - now);
                return false;
            }
            s = S.start(target, now);
            int ticks = s.full();
            slow(target, 1F);
            if (target instanceof ServerPlayer sp) PacketDistributor.sendToPlayer(sp, new ShockPayloads.Shock(ticks));
            log(level, target, "shock", ticks, s.immuneUntil() - now);
            return true;
        }

        /** the stand: {until, immuneUntil} in game ticks, or null */
        public static synchronized long[] state(LivingEntity e) {
            return S.state(e);
        }

        /** the stand: no shock nor immunity left on anyone */
        public static synchronized void clear() {
            S.clear();
        }

        /** each server tick: the slowing follows the shock's strength, and goes when it ends (or the shock is turned off) */
        public static synchronized void tick() {
            S.tick();
        }

        /** a player made anew (a respawn, back from the End): the old one's slowing may have been copied, and is not its own */
        public static void cloned(Player p) {
            slow(p, 0F);
        }

        // SLOW times k off the speed (a modifier the game does not save: a shock never outlives the entity's load)
        private static void slow(LivingEntity e, float k) {
            AttributeInstance speed = e.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed == null) return;
            AttributeModifier now = speed.getModifier(SLOW_ID);
            if (k <= 0F) {
                if (now != null) speed.removeModifier(SLOW_ID);
                return;
            }
            double v = ShockStates.slowBy(k);
            if (now == null || ShockStates.resets(now.amount(), v)) speed.addOrUpdateTransientModifier(new AttributeModifier(SLOW_ID, v, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }

        private static void log(ServerLevel level, LivingEntity target, String what, long left, long immune) {
            if (WorldLog.on(level)) WorldLog.at(level, "shock", "what", what, "id", target.getId(), "who", target.getPlainTextName(), "left", left, "immune", immune);
        }

    }

    // ---- the run

    interface Side {
        boolean shocked(LivingEntity e);

        boolean repeat(LivingEntity e);

        float strength(LivingEntity e);

        float spread(LivingEntity e, BulletConfig c);

        boolean shock(LivingEntity e);

        long[] state(LivingEntity e);

        void clear();

        void tick();

        void cloned(Player p);
    }

    static final Side OLD = new Side() {
        public boolean shocked(LivingEntity e) { return Old.shocked(e); }
        public boolean repeat(LivingEntity e) { return Old.repeat(e); }
        public float strength(LivingEntity e) { return Old.strength(e); }
        public float spread(LivingEntity e, BulletConfig c) { return Old.spread(e, c); }
        public boolean shock(LivingEntity e) { return Old.shock(e); }
        public long[] state(LivingEntity e) { return Old.state(e); }
        public void clear() { Old.clear(); }
        public void tick() { Old.tick(); }
        public void cloned(Player p) { Old.cloned(p); }
    };
    static final Side NOW = new Side() {
        public boolean shocked(LivingEntity e) { return Now.shocked(e); }
        public boolean repeat(LivingEntity e) { return Now.repeat(e); }
        public float strength(LivingEntity e) { return Now.strength(e); }
        public float spread(LivingEntity e, BulletConfig c) { return Now.spread(e, c); }
        public boolean shock(LivingEntity e) { return Now.shock(e); }
        public long[] state(LivingEntity e) { return Now.state(e); }
        public void clear() { Now.clear(); }
        public void tick() { Now.tick(); }
        public void cloned(Player p) { Now.cloned(p); }
    };

    // one side's world: a server level, a client one, and the ones in them
    static final class Ones {
        final World w = new World();
        final ServerLevel level = new ServerLevel(w);
        final Level client = new Level(w);
        final List<LivingEntity> all = new ArrayList<>();

        Ones(int seed) {
            Random r = new Random(seed);
            for (int i = 0; i < 9; i++) {
                LivingEntity e = switch (i % 6) {
                    case 0 -> new ServerPlayer(i, level);
                    case 1 -> new LivingEntity(i, level, true);
                    case 2 -> new Player(i, level);
                    case 3 -> new LivingEntity(i, level, r.nextBoolean());
                    case 4 -> new LivingEntity(i, client, true);
                    default -> new ServerPlayer(i, level);
                };
                all.add(e);
            }
        }
    }

    static final float[] SECONDS = {0.1F, 0.25F, 0.33F, 0.8F, 1.27F, 2F, 3.3F, 12F};
    static final float[] IMMUNITY = {0F, 0.05F, 0.33F, 1F, 2.47F, 3F, 61F};
    static final BulletConfig BULLET = new BulletConfig(BulletConfig.ProjectileType.BULLET), BEAM = new BulletConfig(BulletConfig.ProjectileType.BEAM);

    final Map<String, Integer> seen = new TreeMap<>();


    void count(String what) {
        seen.merge(what, 1, Integer::sum);
    }

    @Test
    void serverAsBefore() {
        for (int run = 0; run < 60; run++) {
            Random r = new Random(1000 + run);
            Ones a = new Ones(run), b = new Ones(run);
            a.level.time = b.level.time = 5000 + run;
            a.client.time = b.client.time = 5000 + run;
            a.w.worldLog = b.w.worldLog = run % 2 == 0;
            settings(true, SECONDS[run % SECONDS.length], IMMUNITY[run % IMMUNITY.length], 0.12F);
            for (int step = 0; step < 400; step++) {
                int pick = r.nextInt(a.all.size() + 1);
                LivingEntity ea = pick < a.all.size() ? a.all.get(pick) : null, eb = pick < b.all.size() ? b.all.get(pick) : null;
                int op = r.nextInt(100);
                String what;
                Object ra, rb;
                if (op < 20) {
                    what = "shock";
                    if (ea == null) continue;
                    ra = OLD.shock(ea);
                    rb = NOW.shock(eb);
                    count((Boolean) ra ? "shocked anew" : "shock refused");
                } else if (op < 30) {
                    what = "shocked";
                    ra = OLD.shocked(ea);
                    rb = NOW.shocked(eb);
                    if ((Boolean) ra) count("held");
                } else if (op < 40) {
                    what = "repeat";
                    ra = OLD.repeat(ea);
                    rb = NOW.repeat(eb);
                    if ((Boolean) ra) count("a repeat");
                } else if (op < 50) {
                    what = "strength";
                    float k = OLD.strength(ea);
                    ra = Float.floatToRawIntBits(k);
                    rb = Float.floatToRawIntBits(NOW.strength(eb));
                    if (k > 0F && k < 1F) count("fading");
                } else if (op < 55) {
                    what = "spread";
                    if (ea == null) continue;
                    BulletConfig c = r.nextBoolean() ? BULLET : r.nextBoolean() ? BEAM : null;
                    ra = Float.floatToRawIntBits(OLD.spread(ea, c));
                    rb = Float.floatToRawIntBits(NOW.spread(eb, c));
                } else if (op < 75) {
                    what = "tick";
                    OLD.tick();
                    NOW.tick();
                    ra = rb = null;
                } else if (op < 80) {
                    what = "state";
                    if (ea == null) continue;
                    ra = java.util.Arrays.toString(OLD.state(ea));
                    rb = java.util.Arrays.toString(NOW.state(eb));
                } else if (op < 81) {
                    what = "clear";
                    OLD.clear();
                    NOW.clear();
                    ra = rb = null;
                } else if (op < 83) {
                    what = "cloned";
                    if (!(ea instanceof Player pa)) continue;
                    OLD.cloned(pa);
                    NOW.cloned((Player) eb);
                    ra = rb = null;
                } else if (op < 86) {
                    what = "life";
                    if (ea == null) continue;
                    int k = r.nextInt(4);
                    ea.alive = eb.alive = k != 0;
                    ea.removed = eb.removed = k == 1;
                    if (ea instanceof Player pa && k == 2) {
                        pa.creative = ((Player) eb).creative = r.nextBoolean();
                        pa.spectator = ((Player) eb).spectator = r.nextInt(4) == 0;
                    }
                    ra = rb = null;
                } else if (op < 88) {
                    what = "settings";
                    boolean on = r.nextInt(5) != 0;
                    float sec = SECONDS[r.nextInt(SECONDS.length)], imm = IMMUNITY[r.nextInt(IMMUNITY.length)], sp = r.nextBoolean() ? 0.12F : 0F;
                    settings(on, sec, imm, sp);
                    if (!on) count("off");
                    ra = rb = null;
                } else if (op < 89 && ea != null && r.nextBoolean()) {
                    // one moved to the client's level or back (the client's answer: no shock there)
                    what = "moved";
                    Level to = ea.level == a.client ? a.level : a.client;
                    ea.level = to;
                    eb.level = to == a.client ? b.client : b.level;
                    count("moved");
                    ra = rb = null;
                } else if (op < 90) {
                    // a modifier set near the shock's (within and past 1e-4 of it)
                    what = "nudge";
                    if (ea == null || ea.speed == null) continue;
                    double v = -ShockServerBase.SLOW * r.nextFloat() + (r.nextBoolean() ? 5e-5 : 2e-4) * (r.nextBoolean() ? 1 : -1);
                    ea.speed.mods.put(Old.SLOW_ID.id, new AttributeModifier(Old.SLOW_ID, v, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                    eb.speed.mods.put(Now.SLOW_ID.id, new AttributeModifier(Now.SLOW_ID, v, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                    ra = rb = null;
                } else {
                    // time: a step, or right at someone's end or immunity's end (- 1, at it, + 1)
                    what = "time";
                    long to = a.level.time + 1 + r.nextInt(r.nextBoolean() ? 3 : 40);
                    if (ea != null && r.nextBoolean()) {
                        long[] st = Old.state(ea);
                        if (st != null) {
                            long at = st[r.nextInt(2)] + r.nextInt(3) - 1;
                            if (at > a.level.time) {
                                to = at;
                                count("at an edge");
                            }
                        }
                    }
                    a.level.time = b.level.time = to;
                    a.client.time = b.client.time = to;
                    ra = rb = null;
                }
                String where = "run " + run + " step " + step + " " + what + " " + (ea == null ? "null" : ea.getPlainTextName());
                assertEquals(ra, rb, where);
                assertEquals(a.w.log, b.w.log, where);
                for (int i = 0; i < a.all.size(); i++) assertEquals(a.all.get(i).mods(), b.all.get(i).mods(), where);
                a.w.log.clear();
                b.w.log.clear();
            }
            OLD.clear();
            NOW.clear();
            assertEquals(a.w.log, b.w.log);
        }
        System.out.println("ShockServerSameTest: " + seen);
        for (String k : new String[] {"shocked anew", "shock refused", "held", "a repeat", "fading", "off", "at an edge", "moved"})
            assertTrue(seen.getOrDefault(k, 0) > 50, k + " " + seen);
    }

    // a shock's end and its immunity's tick by tick (each threshold - 1, at it, + 1 among them): shocked, repeat,
    // strength, a tick and a hit at each, the same both sides
    @Test
    void edgesAsBefore() {
        int held = 0, immune = 0;
        for (float imm : IMMUNITY) {
            settings(true, 2F, imm, 0.12F);
            Ones a = new Ones(7), b = new Ones(7);
            a.level.time = b.level.time = 100;
            LivingEntity ea = a.all.get(1), eb = b.all.get(1);
            assertEquals(OLD.shock(ea), NOW.shock(eb));
            long[] st = Old.state(ea);
            for (long t = 100; t <= st[1] + 2; t++) {
                a.level.time = b.level.time = t;
                boolean h = OLD.shocked(ea), rep = OLD.repeat(ea);
                assertEquals(h, NOW.shocked(eb), "t " + t);
                assertEquals(rep, NOW.repeat(eb), "t " + t);
                if (h) held++;
                if (rep && !h) immune++;
                assertEquals(Float.floatToRawIntBits(OLD.strength(ea)), Float.floatToRawIntBits(NOW.strength(eb)), "t " + t);
                OLD.tick();
                NOW.tick();
                assertEquals(a.w.log, b.w.log, "t " + t);
                assertEquals(ea.mods(), eb.mods(), "t " + t);
            }
            // a hit at the immunity's last tick is refused, at the first after it shocks anew
            a.level.time = b.level.time = st[1] - 1;
            assertEquals(false, OLD.shock(ea));
            assertEquals(false, NOW.shock(eb));
            a.level.time = b.level.time = st[1];
            assertEquals(true, OLD.shock(ea));
            assertEquals(true, NOW.shock(eb));
            OLD.clear();
            NOW.clear();
            assertEquals(a.w.log, b.w.log);
            assertEquals(ea.mods(), eb.mods());
        }
        assertTrue(held > 100 && immune > 50, held + " " + immune);
    }

    // bytes interpreted by call over the same run on each side (shock, tick, the questions shocked/repeat/strength,
    // clear; the stand-ins' logs alike on both): new nowhere more
    @Test
    void allocatesNoMore() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\\n");
        String[] old = line[line.length - 2].split(" "), now = line[line.length - 1].split(" ");
        System.out.println("ShockServerSameTest: bytes interpreted (shock, tick, questions, clear): old " + String.join(" ", old) + ", new " + String.join(" ", now));
        for (int i = 0; i < old.length; i++) assertTrue(Long.parseLong(now[i]) <= Long.parseLong(old[i]), "stage " + i + ": " + old[i] + " -> " + now[i]);
    }

    static final class Alloc {
        public static void main(String[] args) {
            settings(true, 2F, 3F, 0.12F);
            run(OLD);
            run(NOW);
            System.out.println(run(OLD));
            System.out.println(run(NOW));
        }

        static String run(Side side) {
            var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
            long tid = Thread.currentThread().getId();
            Random r = new Random(5);
            Ones o = new Ones(3);
            o.level.time = 5000;
            long[] bytes = new long[4];
            for (int step = 0; step < 2000; step++) {
                o.w.log.clear();
                LivingEntity e = o.all.get(r.nextInt(o.all.size()));
                int what = r.nextInt(100);
                long b0 = bean.getThreadAllocatedBytes(tid);
                int stage;
                if (what < 15) {
                    side.shock(e);
                    stage = 0;
                } else if (what < 50) {
                    side.tick();
                    stage = 1;
                } else if (what < 99) {
                    side.shocked(e);
                    side.repeat(e);
                    side.strength(e);
                    stage = 2;
                } else {
                    side.clear();
                    stage = 3;
                }
                bytes[stage] += bean.getThreadAllocatedBytes(tid) - b0;
                o.level.time += 1 + r.nextInt(4);
            }
            side.clear();
            return bytes[0] + " " + bytes[1] + " " + bytes[2] + " " + bytes[3];
        }
    }
}
