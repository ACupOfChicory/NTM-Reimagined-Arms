package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.EntityView;

// Which AI mobs think (AiBotsBase.wake), as 26.2's AiBots.tick had it: a player not spectating within the radius
// across, or a target that is no AI mob, or the stands' all awake; one thinking with no one near rests, once.
class AiBotsWakeTest {
    private final Object level = new Object();
    private final AiBotsBase.PerLevelBase<AiBotBase> l = new AiBotsBase.PerLevelBase<>();
    private final List<Body> players = new ArrayList<>(), tagged = new ArrayList<>();
    private final List<String> done = new ArrayList<>();
    private int playerAsks;

    private static final class Bot extends AiBotBase {
        Bot(Body body) {
            super(body, SensesTest.P);
        }

        @Override public @Nullable Object serverLevel() { return body.level(); }
        @Override public AiGunnerBase gunner() { throw new AssertionError(); }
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
        @Override public AiProneBase prone() { throw new AssertionError(); }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }

    private Body body(int id, boolean player, double x, double z) {
        Map<String, Object> a = new HashMap<>();
        a.put("player", player);
        a.put("alive", true);
        a.put("spectator", false);
        a.put("creative", false);
        a.put("team", null);
        a.put("x", x);
        a.put("z", z);
        a.put("level", level);
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, args) -> switch (m.getName()) {
            case "id" -> id;
            case "hashCode" -> id;
            case "equals" -> p == args[0];
            case "toString" -> "body " + id;
            default -> {
                if (!a.containsKey(m.getName())) throw new AssertionError(m.getName() + " of " + id);
                yield a.get(m.getName());
            }
        });
    }

    private Bot bot(int id, double x, double z) {
        Bot b = new Bot(body(id, false, x, z));
        l.bots.put(id, b);
        return b;
    }

    private final EntityView view = new EntityView() {
        @Override public @Nullable Body byId(int id) { throw new AssertionError(); }
        @Override public int near(int kind, double x0, double y0, double z0, double x1, double y1, double z1, Body[] out) { throw new AssertionError(); }

        @Override
        public int players(Body[] out) {
            playerAsks++;
            return give(players, out);
        }

        @Override
        public int tagged(String tag, Body[] out) {
            return give(tagged, out);
        }

        private int give(List<Body> all, Body[] out) {
            for (int i = 0; i < Math.min(all.size(), out.length); i++) out[i] = all.get(i);
            return all.size() > out.length ? -all.size() : all.size();
        }
    };

    private final AiBotsBase.Rest<AiBotBase> rest = new AiBotsBase.Rest<>() {
        @Override public void strip(AiBotBase b) { done.add("strip " + b.body.id()); }
        @Override public void sleep(AiBotBase b, long tick) { done.add("sleep " + b.body.id() + " " + tick); }
    };

    @AfterEach
    void forget() {
        AiBotsBase.LEVELS.remove(level);
    }

    private void wake(long tick, double r, boolean awake) {
        AiBotsBase.LEVELS.put(level, l);
        done.clear();
        AiBotsBase.wake(l, level, view, tick, r, awake, rest);
    }

    @Test
    void aPlayerWithinTheRadiusAcrossNotSpectating() {
        Bot a = bot(1, 0, 0), b = bot(2, 100, 0);
        players.add(body(50, true, 0, 30));
        // the spectator by b counts for none
        players.add(spectator(51, 100, 0));
        wake(20, 30, false);
        assertTrue(a.active, "on the radius");
        assertFalse(b.active);
        assertTrue(done.contains("sleep 2 20"));
        assertFalse(done.contains("sleep 1 20"));
        // once by the wake, once by the targets looked up for b (no player near it)
        assertEquals(2, playerAsks, "the players asked once a wake");
        // asleep already: not again
        wake(40, 30, false);
        assertFalse(done.contains("sleep 2 40"));
    }

    private Body spectator(int id, double x, double z) {
        Body s = body(id, true, x, z);
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class},
                (p, m, args) -> m.getName().equals("spectator") ? Boolean.TRUE : m.invoke(s, args));
    }

    @Test
    void aTargetThatIsNoAiMobWakesIt() {
        Bot a = bot(1, 0, 0), b = bot(2, 200, 0);
        tagged.add(body(60, false, 205, 3));
        // an AI mob in a team is a target, but wakes none
        Bot c = bot(3, 400, 0);
        tagged.add(c.body);
        wake(20, 32, false);
        assertFalse(a.active);
        assertTrue(b.active);
        assertFalse(c.active);
    }

    @Test
    void allAwakeForTheStandsAndEachStrippedFirstInTheMapsOrder() {
        Bot a = bot(1, 0, 0), b = bot(2, 500, 500);
        wake(20, 32, true);
        assertTrue(a.active && b.active);
        List<String> want = new ArrayList<>();
        for (AiBotBase x : l.bots.values()) want.add("strip " + x.body.id());
        assertEquals(want, done);
    }

    @Test
    void theTargetsAreLookedUpOnlyWhenNoPlayerIsNear() {
        bot(1, 0, 0);
        players.add(body(50, true, 1, 1));
        wake(20, 32, false);
        assertEquals(Long.MIN_VALUE, l.targetsTick, "no player far: no lookup");
        l.bots.clear();
        bot(2, 900, 0);
        wake(40, 32, false);
        assertEquals(40, l.targetsTick);
    }
}
