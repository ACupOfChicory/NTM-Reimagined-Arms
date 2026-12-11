package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Proxy;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;

// A look around (AiBotBase.perceive): itself, the dead and those it does not fight are no look; of the foes it knows
// nothing of, those out of its sight's reach take no place, and at most twelve a look are looked at, the next look
// going on after the last one taken; those it knows of it looks at every time; one looked for is asked only when there
// are targets.
class AiBotPerceiveTest {
    static final Object LEVEL = new Object();

    /** a body for SensesBaseTest's look, with an id, alive or not, in a team or none */
    static Body body(SensesBaseTest.Fake f, int id, boolean alive, @Nullable String team) {
        Body inner = f.body();
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "id" -> id;
            case "alive" -> alive;
            case "team" -> team;
            case "player" -> team == null;
            case "tagged" -> false;
            case "level" -> LEVEL;
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            default -> m.invoke(inner, a);
        });
    }

    static final class Bot extends AiBotBase {
        int primedAsked;

        Bot(Body body) {
            super(body, SensesTest.P);
        }

        @Override protected AiEntryBase.@Nullable Primed primed(long tick) {
            primedAsked++;
            return null;
        }

        @Override public AiRole role() { throw new AssertionError(); }
        @Override public boolean soldier() { throw new AssertionError(); }
        @Override public boolean onTheMove() { throw new AssertionError(); }
        @Override public boolean inCover() { throw new AssertionError(); }
        @Override public boolean searching() { throw new AssertionError(); }
        @Override public boolean fightsFallen(int id) { throw new AssertionError(); }
        @Override public boolean fallingBack() { throw new AssertionError(); }
        @Override public boolean marksman() { throw new AssertionError(); }
        @Override public boolean perched() { throw new AssertionError(); }
        @Override public boolean atPerch() { throw new AssertionError(); }
        @Override public boolean grenadier() { throw new AssertionError(); }
        @Override public @Nullable Object serverLevel() { throw new AssertionError(); }
        @Override public acup.gunfeel.host.@Nullable WorldView world() { throw new AssertionError(); }
        @Override public AiMoverBase mover() { throw new AssertionError(); }
        @Override public AiGunnerBase gunner() { throw new AssertionError(); }
        @Override public AiProneBase prone() { throw new AssertionError(); }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }

    @Test
    void twelveNewOnesALookInTurn() {
        SensesTest.Blocks blocks = new SensesTest.Blocks();
        Body self = body(new SensesBaseTest.Fake(0, 64, 0), 1, true, "own");
        Bot bot = new Bot(self);
        Body[] targets = new Body[17];
        targets[0] = self;
        targets[1] = body(new SensesBaseTest.Fake(10, 64, 0), 2, false, null);
        targets[2] = body(new SensesBaseTest.Fake(200, 64, 0), 3, true, null);
        for (int i = 3; i < 17; i++) targets[i] = body(new SensesBaseTest.Fake(10, 64, i - 10), 1 + i, true, null);
        Body friend = body(new SensesBaseTest.Fake(10, 64, 9), 40, true, "own");

        assertEquals(0, bot.perceive(blocks, null, SensesBaseTest.UPRIGHT, targets, 0, 4));
        assertEquals(0, bot.primedAsked, "no targets: none looked for asked");

        long looks = SensesBase.looks;
        bot.perceive(blocks, null, SensesBaseTest.UPRIGHT, targets, 17, 4);
        assertEquals(1, bot.primedAsked);
        assertEquals(12, SensesBase.looks - looks, "twelve new ones; itself, the dead and the far one no look");
        assertEquals(15, bot.scanFrom, "the next look after the twelfth (targets[14])");
        assertNull(bot.memory.contact(3), "out of reach: not seen");
        assertNull(bot.memory.contact(2), "dead: not seen");
        int known = 0;
        for (int i = 3; i < 17; i++) if (bot.memory.contact(1 + i) != null) known++;
        assertEquals(TargetMemory.MAX_CONTACTS, known);

        // look after look as 26.2's AiBot.perceive had it (a twin from the same first look)
        Bot twin = new Bot(self);
        twin.perceive(blocks, null, SensesBaseTest.UPRIGHT, targets, 17, 4);
        for (long tick = 8; tick <= 40; tick += 4) {
            looks = SensesBase.looks;
            bot.perceive(blocks, null, SensesBaseTest.UPRIGHT, targets, 17, tick);
            long now = SensesBase.looks - looks;
            looks = SensesBase.looks;
            former(twin, blocks, targets, tick);
            assertEquals(SensesBase.looks - looks, now, "looks at " + tick);
            assertEquals(twin.scanFrom, bot.scanFrom, "next start at " + tick);
            assertEquals(contacts(twin), contacts(bot), "what it knows at " + tick);
        }

        Body[] friends = { friend };
        looks = SensesBase.looks;
        bot.perceive(blocks, null, SensesBaseTest.UPRIGHT, friends, 1, 12);
        assertEquals(0, SensesBase.looks - looks, "one of its side: no look");
    }

    static String contacts(AiBotBase b) {
        StringBuilder o = new StringBuilder();
        for (TargetMemory.Contact c : b.memory.contacts()) o.append(c.id).append(' ').append(c.state).append(' ').append(c.sightTicks).append(' ').append(c.parts).append("; ");
        return o.toString();
    }

    /** 26.2's AiBot.perceive before core had it, over bodies (no one looked for) */
    static void former(Bot bot, SensesTest.Blocks voxels, Body[] targets, long tick) {
        bot.memory.look();
        int n = targets.length, start = n == 0 ? 0 : Math.floorMod(bot.scanFrom, n), scanned = 0;
        double range = bot.eyes().viewRange();
        for (int k = 0; k < n; k++) {
            Body t = targets[(start + k) % n];
            if (t == bot.body || !t.alive() || !AiTeamsBase.enemy(bot.body, t)) continue;
            if (bot.memory.contact(t.id()) == null) {
                double dx = t.x() - bot.body.x(), dy = t.y() - bot.body.y(), dz = t.z() - bot.body.z();
                if (scanned == AiBotBase.SCAN || dx * dx + dy * dy + dz * dz > range * range) continue;
                if (++scanned == AiBotBase.SCAN) bot.scanFrom = start + k + 1;
            }
            boolean focus = t.id() == bot.memory.focusId;
            int notice = SensesBase.look(voxels, null, SensesBaseTest.UPRIGHT, bot.body, t, bot.eyes(), focus, false);
            if (notice >= 0) {
                TargetMemory.Contact c = bot.memory.seen(t.id(), t.x(), t.y(), t.z(), tick, notice);
                c.parts = focus ? SensesBase.parts : SensesBase.WHOLE;
            }
        }
        bot.memory.endLook(tick);
    }
}
