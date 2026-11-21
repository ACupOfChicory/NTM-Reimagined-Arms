package acup.gunfeel.ammo;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import acup.gunfeel.host.RubberActors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

class RubberServerBaseTest {
    static final class Actor {
        final String name;
        final Object position = new Object();
        boolean server = true, alive = true, player, spectator, creative, bot, serverPlayer, undead, mob, removed;
        Object target;
        Actor(String name) { this.name = name; }
        @Override public String toString() { return name; }
    }

    static final class Reads implements RubberActors {
        final List<String> journal = new ArrayList<>();
        final Actor actor = new Actor("target"), shooter = new Actor("shooter");
        Object thrower = shooter;
        boolean harm = true;
        long now = 100;
        int randoms;
        float sample = 0.73123455F;
        <T> T read(String name, Object arg, T value) { journal.add(name + ":" + arg); return value; }
        @Override public Object level(Object a) { return read("level", a, a); }
        @Override public boolean serverLevel(Object l) { return read("serverLevel", l, ((Actor) l).server); }
        @Override public boolean alive(Object a) { return read("alive", a, ((Actor) a).alive); }
        @Override public boolean player(Object a) { return read("player", a, a != null && ((Actor) a).player); }
        @Override public boolean spectator(Object a) { return read("spectator", a, ((Actor) a).spectator); }
        @Override public boolean creative(Object a) { return read("creative", a, ((Actor) a).creative); }
        @Override public Object thrower(Object b) { return read("thrower", b, thrower); }
        @Override public boolean mayHarm(Object s, Object t) { return read("mayHarm", s + ":" + t, harm); }
        @Override public long gameTime(Object l) { return read("time", l, now); }
        @Override public void push(Object b, Object t, Object s) { read("push", b + ":" + t + ":" + s, null); }
        @Override public boolean bot(Object a) { return read("bot", a, ((Actor) a).bot); }
        @Override public float nextFloat(Object l) { randoms++; return read("random", l, sample); }
        @Override public boolean serverPlayer(Object a) { return read("serverPlayer", a, ((Actor) a).serverPlayer); }
        @Override public void slow(Object a, boolean on) { read("slow:" + on, a, null); }
        @Override public void send(Object a, int ticks) { read("send:" + ticks, a, null); }
        @Override public void log(Object l, Object a, String what) { read("log:" + what, l + ":" + a, null); }
        @Override public boolean undead(Object a) { return read("undead", a, ((Actor) a).undead); }
        @Override public Object position(Object a) { return read("position", a, ((Actor) a).position); }
        @Override public boolean mob(Object a) { return read("mob", a, ((Actor) a).mob); }
        @Override public void clearTarget(Object a) { read("clearTarget", a, null); ((Actor) a).target = null; }
        @Override public void run(Object a, Object from) {
            assertSame(shooter.position, from);
            read("run", a, null);
        }
        @Override public boolean removed(Object a) { return read("removed", a, ((Actor) a).removed); }
        @Override public Object target(Object a) { return read("getTarget", a, ((Actor) a).target); }
    }

    @AfterEach void clean() throws Exception { states(RubberServerBase.class).clear(); states(RubberServerOld.class).clear(); }

    static Map<?, ?> states(Class<?> type) throws Exception {
        Field field = type.getDeclaredField("STATE");
        field.setAccessible(true);
        return (Map<?, ?>) field.get(null);
    }

    static Object state(Class<?> type, Object actor) throws Exception { return states(type).get(actor); }

    static Object field(Object state, String name) throws Exception {
        Field f = state.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(state);
    }

    static void sameStates(Reads old, Reads live) throws Exception {
        Object a = state(RubberServerOld.class, old.actor), b = state(RubberServerBase.class, live.actor);
        assertEquals(a == null, b == null);
        if (a == null) return;
        for (String name : List.of("slowUntil", "confused", "fearUntil", "fearImmune")) assertEquals(field(a, name), field(b, name), name);
        assertEquals(Float.floatToRawIntBits((Float) field(a, "phase")), Float.floatToRawIntBits((Float) field(b, "phase")));
        assertEquals(field(a, "from") == null, field(b, "from") == null);
        if (field(b, "from") != null) assertSame(live.shooter.position, field(b, "from"));
    }

    static void same(Reads old, Reads live) throws Exception {
        assertEquals(old.journal, live.journal);
        assertEquals(old.randoms, live.randoms);
        sameStates(old, live);
        old.journal.clear(); live.journal.clear();
    }

    static void hit(Reads old, Reads live) throws Exception {
        RubberServerOld.hit("bullet", old.actor, old);
        RubberServerBase.hit("bullet", live.actor, live);
        same(old, live);
    }

    static void configure(Reads p, String branch) {
        switch (branch) {
            case "client" -> p.actor.server = false;
            case "dead" -> p.actor.alive = false;
            case "spectator" -> { p.actor.player = true; p.actor.spectator = true; }
            case "creative" -> { p.actor.player = true; p.actor.creative = true; }
            case "pvp" -> { p.actor.player = true; p.shooter.player = true; p.harm = false; }
            case "self" -> { p.actor.player = true; p.actor.serverPlayer = true; p.thrower = p.actor; p.harm = false; }
            case "player", "repeat" -> { p.actor.player = true; p.actor.serverPlayer = true; }
            case "allowedPvp" -> { p.actor.player = true; p.actor.serverPlayer = true; p.shooter.player = true; }
            case "localPlayer" -> p.actor.player = true;
            case "bot" -> { p.actor.bot = true; p.actor.undead = true; }
            case "playerBot" -> { p.actor.player = true; p.actor.serverPlayer = true; p.actor.bot = true; }
            case "undead", "immune", "boundary", "nonMobUndead" -> { p.actor.undead = true; p.actor.mob = !branch.equals("nonMobUndead"); }
            case "nullShooter" -> { p.thrower = null; p.actor.undead = true; }
            case "ordinary" -> { }
            default -> fail(branch);
        }
    }

    @TestFactory Stream<DynamicTest> everyHitBranchMatchesFrozenCodeAndRandomCounts() {
        return Stream.of("client", "dead", "spectator", "creative", "pvp", "self", "player", "allowedPvp", "localPlayer",
                "bot", "playerBot", "undead", "immune", "boundary", "nonMobUndead", "ordinary", "nullShooter", "repeat")
                .map(branch -> DynamicTest.dynamicTest(branch, () -> {
                    clean();
                    Reads old = new Reads(), live = new Reads();
                    configure(old, branch); configure(live, branch);
                    hit(old, live);
                    int expected = Set.of("client", "dead", "spectator", "creative", "pvp").contains(branch) ? 0 : 1;
                    assertEquals(expected, live.randoms);
                    if (Set.of("immune", "boundary", "repeat").contains(branch)) {
                        if (branch.equals("boundary")) old.now = live.now = (Long) field(state(RubberServerBase.class, live.actor), "fearImmune");
                        else if (branch.equals("immune")) old.now = live.now = 100 + RubberRule.FEAR_TICKS;
                        else old.now = ++live.now;
                        hit(old, live);
                        assertEquals(1, live.randoms);
                    }
                }));
    }

    @Test void driftAndAfraidMatchRawBitsIncludingUnconfusedAndPhase() throws Exception {
        Reads old = new Reads(), live = new Reads();
        assertArrayEquals(RubberServerOld.drift(old.actor, old), RubberServerBase.drift(live.actor, live));
        assertEquals(RubberServerOld.afraid(old.actor, old), RubberServerBase.afraid(live.actor, live));
        same(old, live);
        hit(old, live);
        assertArrayEquals(RubberServerOld.drift(old.actor, old), RubberServerBase.drift(live.actor, live));
        same(old, live);
        live.actor.bot = old.actor.bot = true;
        for (float sample : new float[] {0F, -0F, Float.MIN_VALUE, 0.73123455F, Math.nextDown(1F)}) {
            clean(); old.sample = live.sample = sample;
            old.now = live.now = 100;
            hit(old, live);
            assertEquals(Float.floatToRawIntBits(sample * 6.2832F), Float.floatToRawIntBits((Float) field(state(RubberServerBase.class, live.actor), "phase")));
            for (long elapsed : new long[] {-1, 0, 1, 7, 49, RubberRule.CONFUSE_TICKS - 1, RubberRule.CONFUSE_TICKS, 900}) {
                old.now = live.now = 100 + elapsed;
                float[] a = RubberServerOld.drift(old.actor, old), b = RubberServerBase.drift(live.actor, live);
                for (int i = 0; i < 2; i++) assertEquals(Float.floatToRawIntBits(a[i]), Float.floatToRawIntBits(b[i]));
                assertEquals(RubberServerOld.afraid(old.actor, old), RubberServerBase.afraid(live.actor, live));
                same(old, live);
            }
        }
    }

    @TestFactory Stream<DynamicTest> tickDeathRemovalSlowFearCadenceImmunityAndClear() {
        return Stream.of("dead", "removed", "slow", "fear", "noTarget", "nonMob", "over", "immunity", "empty", "clear")
                .map(branch -> DynamicTest.dynamicTest(branch, () -> {
                    clean();
                    Reads old = new Reads(), live = new Reads();
                    if (!branch.equals("empty")) {
                        if (branch.equals("slow")) old.actor.bot = live.actor.bot = true;
                        else { old.actor.undead = live.actor.undead = true; old.actor.mob = live.actor.mob = true; }
                        hit(old, live);
                    }
                    if (branch.equals("dead")) old.actor.alive = live.actor.alive = false;
                    if (branch.equals("removed")) old.actor.removed = live.actor.removed = true;
                    if (branch.equals("nonMob")) old.actor.mob = live.actor.mob = false;
                    if (branch.equals("clear")) {
                        RubberServerOld.clear(old); RubberServerBase.clear(live); same(old, live);
                        assertTrue(states(RubberServerBase.class).isEmpty());
                        return;
                    }
                    long[] times = switch (branch) {
                        case "slow" -> new long[] {101, 100 + RubberRule.SLOW_TICKS - 1, 100 + RubberRule.SLOW_TICKS, 100 + RubberRule.CONFUSE_TICKS};
                        case "over" -> new long[] {100 + RubberRule.FEAR_TICKS + RubberRule.FEAR_IMMUNE_TICKS - 1, 100 + RubberRule.FEAR_TICKS + RubberRule.FEAR_IMMUNE_TICKS};
                        case "immunity" -> new long[] {100 + RubberRule.FEAR_TICKS, 101 + RubberRule.FEAR_TICKS};
                        default -> new long[] {100, 101, 105, 109, 110, 111, 100 + RubberRule.FEAR_TICKS - 1, 100 + RubberRule.FEAR_TICKS};
                    };
                    for (long time : times) {
                        old.now = live.now = time;
                        if (branch.equals("fear")) old.actor.target = live.actor.target = "enemy";
                        assertEquals(RubberServerOld.afraid(old.actor, old), RubberServerBase.afraid(live.actor, live));
                        same(old, live);
                        RubberServerOld.tick(old); RubberServerBase.tick(live); same(old, live);
                    }
                    RubberServerOld.clear(old); RubberServerBase.clear(live); same(old, live);
                }));
    }

    @Test void stateHasOnlyDeadlinesPhaseAndOpaquePositionNeverKeyOrLevel() throws Exception {
        Reads live = new Reads(); live.actor.undead = true; live.actor.mob = true;
        RubberServerBase.hit("bullet", live.actor, live);
        assertInstanceOf(WeakHashMap.class, states(RubberServerBase.class));
        Object s = state(RubberServerBase.class, live.actor);
        assertEquals(Set.of("slowUntil", "confused", "fearUntil", "fearImmune", "from", "phase"),
                Stream.of(s.getClass().getDeclaredFields()).map(Field::getName).collect(java.util.stream.Collectors.toSet()));
        for (Field f : s.getClass().getDeclaredFields()) {
            f.setAccessible(true);
            if (!f.getType().isPrimitive()) {
                assertEquals("from", f.getName()); assertEquals(Object.class, f.getType());
                assertSame(live.shooter.position, f.get(s));
                assertNotSame(live.actor, f.get(s)); assertNotSame(live.shooter, f.get(s));
            }
        }
    }

    @Test void clearDisablesEveryActorOnceInMapOrderAndDropsAllEntries() throws Exception {
        Reads live = new Reads();
        RubberServerBase.hit("bullet", live.actor, live);
        RubberServerBase.hit("bullet", live.shooter, live);
        List<String> expected = new ArrayList<>();
        for (Object actor : states(RubberServerBase.class).keySet()) expected.add("slow:false:" + actor);
        live.journal.clear();
        RubberServerBase.clear(live);
        assertEquals(expected, live.journal);
        assertTrue(states(RubberServerBase.class).isEmpty());
        live.journal.clear();
        RubberServerBase.clear(live);
        assertTrue(live.journal.isEmpty());
    }

    @Test void fivePathsHaveStaticSynchronizedOnBaseOnly() {
        for (String name : List.of("hit", "drift", "afraid", "tick", "clear")) {
            var methods = Stream.of(RubberServerBase.class.getDeclaredMethods()).filter(m -> m.getName().equals(name)).toList();
            assertEquals(2, methods.size(), name);
            for (var m : methods) {
                assertTrue(Modifier.isStatic(m.getModifiers()), m.toString());
                assertTrue(Modifier.isSynchronized(m.getModifiers()), m.toString());
            }
        }
    }

    @Test void holdingBaseMonitorBlocksHitAndTick() throws Exception {
        for (boolean tick : new boolean[] {false, true}) {
            Reads reads = new Reads();
            CountDownLatch ready = new CountDownLatch(1), done = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            Thread thread = new Thread(() -> {
                ready.countDown();
                try { if (tick) RubberServerBase.tick(reads); else RubberServerBase.hit("bullet", reads.actor, reads); }
                catch (Throwable t) { failure.set(t); }
                finally { done.countDown(); }
            });
            try {
                synchronized (RubberServerBase.class) {
                    thread.start(); assertTrue(ready.await(2, TimeUnit.SECONDS));
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
                    while (thread.getState() != Thread.State.BLOCKED && done.getCount() != 0 && System.nanoTime() < deadline) Thread.yield();
                    assertEquals(Thread.State.BLOCKED, thread.getState());
                    assertTrue(reads.journal.isEmpty());
                }
            } finally { thread.join(3000); }
            assertFalse(thread.isAlive()); assertNull(failure.get()); assertEquals(0, done.getCount());
        }
    }

    @Test void missingThrowsForEveryOperation() throws Exception {
        for (var m : RubberActors.class.getDeclaredMethods()) {
            Object[] args = Stream.of(m.getParameterTypes()).map(t -> {
                if (t == boolean.class) return Boolean.FALSE;
                if (t == int.class) return Integer.valueOf(0);
                return null;
            }).toArray();
            var ex = assertThrows(java.lang.reflect.InvocationTargetException.class, () -> m.invoke(RubberActors.MISSING, args));
            assertInstanceOf(UnsupportedOperationException.class, ex.getCause());
        }
    }
}
