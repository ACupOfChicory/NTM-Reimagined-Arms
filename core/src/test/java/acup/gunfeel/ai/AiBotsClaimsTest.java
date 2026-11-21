package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.function.LongPredicate;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;

// The cover the AI mobs hold off the game (AiBotsBase): a cell and its peek a mob at a time, freed when it takes
// another or goes; its side's cells and peeks, not its own; a cell another holds; the bot by its body; the radius.
class AiBotsClaimsTest {
    private final Object level = new Object();
    private final AiBotsBase.PerLevelBase<AiBotBase> l = new AiBotsBase.PerLevelBase<>();

    private static final class Bot extends AiBotBase {
        private final @Nullable Object level;

        Bot(Body body, @Nullable Object level) {
            super(body, SensesTest.P);
            this.level = level;
        }

        @Override public @Nullable Object serverLevel() { return level; }
        @Override public AiRole role() { throw new AssertionError(); }
        @Override public boolean soldier() { throw new AssertionError(); }
        @Override public boolean onTheMove() { throw new AssertionError(); }
        @Override public boolean inCover() { throw new AssertionError(); }
        @Override public boolean searching() { throw new AssertionError(); }
        @Override public boolean fightsFallen(int target) { throw new AssertionError(); }
        @Override public boolean fallingBack() { throw new AssertionError(); }
        @Override public boolean marksman() { throw new AssertionError(); }
        @Override public boolean perched() { throw new AssertionError(); }
        @Override public boolean atPerch() { throw new AssertionError(); }
        @Override public boolean grenadier() { throw new AssertionError(); }
        @Override public acup.gunfeel.host.WorldView world() { throw new AssertionError(); }
        @Override public AiMoverBase mover() { throw new AssertionError(); }
        @Override public AiGunnerBase gunner() { throw new AssertionError(); }
        @Override public AiProneBase prone() { throw new AssertionError(); }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }

    private Body body(int id, String team) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "id" -> id;
            case "level" -> level;
            case "player" -> false;
            case "team" -> team;
            case "tagged" -> false;
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            default -> throw new AssertionError(m.getName());
        });
    }

    private Bot bot(int id, String team) {
        Bot b = new Bot(body(id, team), level);
        l.bots.put(id, b);
        return b;
    }

    @AfterEach
    void forget() {
        AiBotsBase.LEVELS.remove(level);
    }

    @Test
    void aMobHoldsOneCellAndItsPeekTheOldOneFreed() {
        AiBotsBase.LEVELS.put(level, l);
        Bot a = bot(1, "red"), b = bot(2, "red"), foe = bot(3, "blue");
        AiBotsBase.claim(a, 100, 101);
        AiBotsBase.claim(b, 200, 200);
        AiBotsBase.claim(foe, 300, 301);
        assertEquals(101, l.peekOf.get(1));
        assertFalse(l.peekOf.containsKey(2), "a peek on its own cell is none");
        // b's side: a's cell and peek, not its own, not the foe's
        long[][] f = AiBotsBase.friendsSpots(b);
        assertArrayEquals(new long[] {100}, f[0]);
        assertArrayEquals(new long[] {101}, f[1]);
        LongPredicate held = AiBotsBase.heldByOthers(b);
        assertTrue(held.test(100));
        assertTrue(held.test(300));
        assertFalse(held.test(200), "its own");
        assertFalse(held.test(999));
        // a moves on: its old cell is free, the predicate sees it at once
        AiBotsBase.claim(a, 110, Long.MIN_VALUE);
        assertFalse(held.test(100));
        assertTrue(held.test(110));
        assertFalse(l.peekOf.containsKey(1));
        // b takes the foe's cell, then the foe moves on: the cell stays b's
        AiBotsBase.claim(b, 300, Long.MIN_VALUE);
        AiBotsBase.claim(foe, Long.MIN_VALUE, 5);
        assertEquals(2, l.claims.get(300));
        assertFalse(l.claimOf.containsKey(3));
        assertFalse(l.peekOf.containsKey(3));
        // a goes: its cell is free; b's taken cell stays when a gone mob held it once
        AiBotsBase.claim(foe, 110, 111);
        AiBotsBase.claimGone(l, 1);
        assertEquals(3, l.claims.get(110), "the cell another took since stays its");
        AiBotsBase.claimGone(l, 3);
        assertFalse(l.claims.containsKey(110));
        assertFalse(l.peekOf.containsKey(3));
    }

    @Test
    void noLevelNothing() {
        Bot a = new Bot(body(1, "red"), level);
        AiBotsBase.claim(a, 100, 101);
        long[][] f = AiBotsBase.friendsSpots(a);
        assertEquals(0, f[0].length);
        assertEquals(0, f[1].length);
        assertFalse(AiBotsBase.heldByOthers(a).test(100));
        assertEquals(0, AiBotsBase.count(level));
    }

    @Test
    void theBotByItsBodyOnItsLevelAndTheCount() {
        AiBotsBase.LEVELS.put(level, l);
        Bot a = bot(1, "red");
        assertSame(a, AiBotsBase.of(level, a.body));
        assertNull(AiBotsBase.of(level, body(1, "red")), "the same id, another body: one gone and its id taken");
        assertNull(AiBotsBase.of(new Object(), a.body));
        assertEquals(1, AiBotsBase.count(level));
    }

    @Test
    void theRadiusIsKeptWithinItsBounds() {
        double r = AiBotsBase.radius();
        assertTrue(r >= 32 && r <= 256);
        assertEquals(128, r, "the default");
        assertEquals(32, AiBotsBase.radius(10F));
        assertEquals(256, AiBotsBase.radius(500F));
        assertEquals(64.5, AiBotsBase.radius(64.5F));
    }
}
