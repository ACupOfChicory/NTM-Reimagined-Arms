package acup.ntmarms.ammo;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import acup.ntmarms.host.RubberActors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// What a rubber slug's hit does to whom and for how long, off the game: the actors are this test's, and write down
// what is done to them.
class RubberServerBaseTest {
    static final class Actor {
        final String name;
        Object position = "here", level = "world", target, away = "there";
        boolean server = true, alive = true, player, spectator, creative, bot, serverPlayer, undead, mob, removed, dazes, leg, canFall = true, running;
        Actor(String name) { this.name = name; }
        @Override public String toString() { return name; }
    }

    /** what was done, without the reads */
    static final class Reads implements RubberActors {
        final List<String> journal = new ArrayList<>();
        final Actor actor = new Actor("target"), shooter = new Actor("shooter");
        Object thrower = shooter;
        boolean harm = true;
        long now = 100;
        void did(String what, Object who) { journal.add(what + ":" + who); }
        @Override public Object level(Object a) { return ((Actor) a).level; }
        @Override public boolean serverLevel(Object l) { return actor.server; }
        @Override public boolean alive(Object a) { return ((Actor) a).alive; }
        @Override public boolean player(Object a) { return a != null && ((Actor) a).player; }
        @Override public boolean spectator(Object a) { return ((Actor) a).spectator; }
        @Override public boolean creative(Object a) { return ((Actor) a).creative; }
        @Override public Object thrower(Object b) { return thrower; }
        @Override public boolean mayHarm(Object s, Object t) { return harm; }
        @Override public long gameTime(Object l) { return now; }
        @Override public void push(Object b, Object t, Object s) { did("push", t); }
        @Override public boolean bot(Object a) { return ((Actor) a).bot; }
        @Override public float nextFloat(Object l) { return 0.5F; }
        @Override public boolean serverPlayer(Object a) { return ((Actor) a).serverPlayer; }
        @Override public void slow(Object a, boolean on) {
            // taken off everyone each tick, a mob that never had it too
            if (!((Actor) a).mob || ((Actor) a).bot || !((Actor) a).alive || ((Actor) a).removed) did("slow " + on, a);
        }
        @Override public void send(Object a, int ticks) { did("confuse " + ticks, a); }
        @Override public void log(Object l, Object a, String what) { }
        @Override public boolean undead(Object a) { return ((Actor) a).undead; }
        @Override public Object position(Object a) { return ((Actor) a).position; }
        @Override public boolean mob(Object a) { return ((Actor) a).mob; }
        @Override public void clearTarget(Object a) { ((Actor) a).target = null; did("no target", a); }
        @Override public void run(Object a, Object from) { did("run from " + from, a); }
        @Override public boolean removed(Object a) { return ((Actor) a).removed; }
        @Override public Object target(Object a) { return ((Actor) a).target; }
        @Override public boolean leg(Object b, Object t) { return ((Actor) t).leg; }
        @Override public boolean fall(Object a, int ticks) {
            if (!((Actor) a).canFall) return false;
            did("fall " + ticks, a);
            return true;
        }
        @Override public void interrupt(Object a) { did("interrupt", a); }
        @Override public boolean dazes(Object a) { return ((Actor) a).dazes; }
        @Override public void daze(Object a) { did("daze", a); }
        @Override public boolean running(Object a, Object from) { return ((Actor) a).running && from.equals(((Actor) a).away); }
        @Override public void forget(Object a) { did("forget", a); }

        /** hit now; what it did */
        List<String> hit() {
            journal.clear();
            RubberServerBase.hit("bullet", actor, this);
            return List.copyOf(journal);
        }

        /** a tick at {@code time}; what it did */
        List<String> tick(long time) {
            now = time;
            journal.clear();
            RubberServerBase.tick(this);
            return List.copyOf(journal);
        }
    }

    private final Reads game = new Reads();
    private final Actor it = game.actor;

    @BeforeEach @AfterEach void clean() throws Exception { RubberServerBase.clear(new Reads()); states().clear(); }

    static Map<?, ?> states() throws Exception {
        Field field = RubberServerBase.class.getDeclaredField("STATE");
        field.setAccessible(true);
        return (Map<?, ?>) field.get(null);
    }

    private void aPlayer() { it.player = it.serverPlayer = true; }
    private void aZombie() { it.mob = it.undead = true; }
    private void aCow() { it.mob = it.dazes = true; }

    @Test void nothingAtAllOnTheClientTheDeadAndThoseOutOfHarmsWay() throws Exception {
        it.server = false;
        assertEquals(List.of(), game.hit());
        it.server = true;
        it.alive = false;
        assertEquals(List.of(), game.hit());
        it.alive = true;
        aPlayer();
        it.spectator = true;
        assertEquals(List.of(), game.hit());
        it.spectator = false;
        it.creative = true;
        assertEquals(List.of(), game.hit());
        it.creative = false;
        game.shooter.player = true;
        game.harm = false;
        assertEquals(List.of(), game.hit());
        assertTrue(states().isEmpty());
    }

    @Test void aPlayerIsSlowedConfusedAndBrokenOffButStandsWhenNotHitInTheLeg() {
        aPlayer();
        assertEquals(List.of("push:target", "slow true:target", "confuse 80:target", "interrupt:target"), game.hit());
        assertEquals(List.of(), game.tick(149));
        assertEquals(List.of("slow false:target"), game.tick(150));
    }

    @Test void aBotFaresAsAPlayerWithNoWordToAClientAndAnUndeadBotIsNoUndead() {
        it.bot = it.mob = it.undead = it.leg = true;
        assertEquals(List.of("push:target", "slow true:target", "interrupt:target", "fall 20:target"), game.hit());
        assertFalse(RubberServerBase.afraid(it, game));
    }

    @Test void aLegThrowsDownOnceAndAgainOnlyFourSecondsAfterItIsUp() {
        aPlayer();
        it.leg = true;
        int falls = 0;
        // a gun that hits every fourth tick
        for (long t = 100; t < 400; t += 4) {
            game.now = t;
            if (game.hit().contains("fall 20:target")) {
                falls++;
                assertEquals(0, (t - 100) % 100, "at " + t);
            }
        }
        assertEquals(3, falls);
    }

    @Test void aFallThatCannotBeSpendsNoTime() {
        aPlayer();
        it.leg = true;
        it.canFall = false;
        assertFalse(game.hit().contains("fall 20:target"));
        it.canFall = true;
        game.now++;
        assertTrue(game.hit().contains("fall 20:target"));
    }

    @Test void anUndeadRunsHalfAMinuteFromWhereTheShooterIsThenForgets() throws Exception {
        aZombie();
        it.target = "enemy";
        assertEquals(List.of("push:target", "no target:target", "forget:target", "run from here:target"), game.hit());
        assertTrue(RubberServerBase.afraid(it, game));
        assertEquals(List.of(), game.tick(101));
        game.shooter.position = "there";
        assertEquals(List.of("run from there:target"), game.tick(110));
        it.running = true;
        assertEquals(List.of(), game.tick(120), "on its way yet");
        game.shooter.position = "ahead";
        assertEquals(List.of("run from ahead:target"), game.tick(130), "its way leads to the shooter now");
        game.shooter.position = "there";
        assertEquals(List.of("run from there:target"), game.tick(140), "its way looked for again all the same");
        it.target = "enemy";
        assertEquals(List.of("no target:target"), game.tick(141));
        game.tick(699);
        assertTrue(RubberServerBase.afraid(it, game));
        assertEquals(List.of("no target:target", "forget:target"), game.tick(700));
        assertFalse(RubberServerBase.afraid(it, game));
        assertTrue(states().isEmpty(), "nothing is kept: it may notice them anew");
    }

    @Test void theShooterGoneItRunsFromWhereTheyWereLast() {
        aZombie();
        game.hit();
        game.shooter.position = "far";
        game.shooter.level = "nether";
        assertEquals(List.of("run from here:target"), game.tick(110));
        game.shooter.level = "world";
        game.shooter.alive = false;
        assertEquals(List.of("run from here:target"), game.tick(120));
    }

    @Test void anotherHitStartsTheFearOver() {
        aZombie();
        game.hit();
        game.now = 500;
        assertTrue(game.hit().contains("run from here:target"));
        game.tick(1099);
        assertTrue(RubberServerBase.afraid(it, game));
        assertTrue(game.tick(1100).contains("forget:target"));
    }

    @Test void withNoShooterThereIsNothingToFear() {
        aZombie();
        game.thrower = null;
        assertEquals(List.of("push:target"), game.hit());
        assertFalse(RubberServerBase.afraid(it, game));
    }

    @Test void anyOtherMobStandsDazedForASecondAndAHalf() throws Exception {
        aCow();
        assertFalse(RubberServerBase.dazed(it, game));
        assertEquals(List.of("push:target", "daze:target"), game.hit());
        assertTrue(RubberServerBase.dazed(it, game));
        game.tick(129);
        assertTrue(RubberServerBase.dazed(it, game));
        assertTrue(dazing());
        game.tick(130);
        assertFalse(RubberServerBase.dazed(it, game));
        assertFalse(dazing(), "no one is asked about for nothing");
    }

    private static boolean dazing() throws Exception {
        Field f = RubberServerBase.class.getDeclaredField("dazing");
        f.setAccessible(true);
        return f.getBoolean(null);
    }

    @Test void aBossIsOnlyPushed() {
        it.mob = true;
        assertEquals(List.of("push:target"), game.hit());
        assertFalse(RubberServerBase.dazed(it, game));
        assertFalse(RubberServerBase.afraid(it, game));
    }

    @Test void theDeadAndTheRemovedAreForgottenAtOnce() throws Exception {
        for (boolean dead : new boolean[] {true, false}) {
            it.alive = it.removed = false;
            it.alive = true;
            aZombie();
            game.now = 100;
            game.hit();
            if (dead) it.alive = false;
            else it.removed = true;
            assertEquals(List.of("slow false:target"), game.tick(101));
            assertTrue(states().isEmpty());
        }
    }

    @Test void aVersionThatHasNoneOfTheNewLeavesThemOut() {
        RubberActors bare = (RubberActors) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {RubberActors.class},
                (p, m, a) -> java.lang.reflect.InvocationHandler.invokeDefault(p, m, a));
        assertFalse(bare.leg("bullet", it));
        assertFalse(bare.fall(it, 20));
        assertFalse(bare.dazes(it));
        assertFalse(bare.running(it, "here"));
        bare.interrupt(it);
        bare.daze(it);
        bare.forget(it);
    }

    @Test void theAimSwingsForTheConfusionAlone() {
        assertArrayEquals(new float[] {0F, 0F}, RubberServerBase.drift(it, game));
        it.bot = true;
        game.hit();
        game.now = 140;
        assertArrayEquals(RubberRule.drift(40, 0.5F * 6.2832F), RubberServerBase.drift(it, game));
        game.now = 180;
        assertArrayEquals(new float[] {0F, 0F}, RubberServerBase.drift(it, game));
    }

    @Test void theActorsAreHeldWeakly() throws Exception {
        aZombie();
        game.hit();
        assertInstanceOf(WeakHashMap.class, states());
        Object s = states().get(it);
        for (Field f : s.getClass().getDeclaredFields()) {
            f.setAccessible(true);
            assertNotSame(it, f.get(s));
            assertNotSame(game.shooter, f.get(s), f.getName());
        }
    }

    @Test void clearDisablesEveryActorOnceInMapOrderAndDropsAllEntries() throws Exception {
        Reads live = new Reads();
        RubberServerBase.hit("bullet", live.actor, live);
        RubberServerBase.hit("bullet", live.shooter, live);
        List<String> expected = new ArrayList<>();
        for (Object actor : states().keySet()) expected.add("slow false:" + actor);
        live.journal.clear();
        RubberServerBase.clear(live);
        assertEquals(expected, live.journal);
        assertTrue(states().isEmpty());
        live.journal.clear();
        RubberServerBase.clear(live);
        assertTrue(live.journal.isEmpty());
    }

    @Test void pathsHaveStaticSynchronizedOnBaseOnly() {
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
