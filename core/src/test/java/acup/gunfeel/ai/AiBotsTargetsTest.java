package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.EntityView;

// Whom the AI mobs of a level may fight (AiBotsBase.targets): the players in survival or adventure, the stands' tagged
// living, the AI mobs in a team not there yet, in that order; looked up again once a second (or asked to, or the clock
// back); one dead or untagged since kept till then, no body held past what was given.
class AiBotsTargetsTest {
    private final AiBotsBase.PerLevelBase<AiBotBase> l = new AiBotsBase.PerLevelBase<>();
    private final List<Body> players = new ArrayList<>(), tagged = new ArrayList<>();
    private final List<Body[]> outs = new ArrayList<>();
    private final List<String> asks = new ArrayList<>();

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



    private final Map<Integer, Map<String, Object>> answers = new HashMap<>();

    private Body body(int id, boolean player, @Nullable String team) {
        Map<String, Object> a = new HashMap<>();
        a.put("player", player);
        a.put("alive", true);
        a.put("spectator", false);
        a.put("creative", false);
        a.put("team", team);
        answers.put(id, a);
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

    private Bot bot(int id, @Nullable String team) {
        Bot b = new Bot(body(id, false, team));
        l.bots.put(id, b);
        return b;
    }

    private final EntityView view = new EntityView() {
        @Override public @Nullable Body byId(int id) { throw new AssertionError(); }
        @Override public int near(int kind, double x0, double y0, double z0, double x1, double y1, double z1, Body[] out) { throw new AssertionError(); }
        @Override public int players(Body[] out) { return give("players", players, out); }

        @Override
        public int tagged(String tag, Body[] out) {
            assertEquals(AiTeamsBase.TARGET_TAG, tag);
            return give("tagged", tagged, out);
        }

        private int give(String what, List<Body> all, Body[] out) {
            asks.add(what + " " + out.length);
            outs.add(out);
            // short: some put in, as the game's walk may have
            for (int i = 0; i < Math.min(all.size(), out.length); i++) out[i] = all.get(i);
            return all.size() > out.length ? -all.size() : all.size();
        }
    };

    private List<Integer> ids() {
        List<Integer> r = new ArrayList<>();
        for (int i = 0; i < l.targetCount; i++) r.add(l.targets[i].id());
        return r;
    }

    private boolean look(long tick) {
        if (!AiBotsBase.targetsDue(l, tick)) return false;
        AiBotsBase.targets(l, tick, view);
        return true;
    }

    @Test
    void playersThenTheTaggedThenTheAiMobsInATeamInThatOrder() {
        Body watching = body(1, true, null), creative = body(2, true, null), dead = body(3, true, null), plain = body(4, true, null);
        answers.get(1).put("spectator", true);
        answers.get(2).put("creative", true);
        answers.get(3).put("alive", false);
        players.addAll(List.of(watching, creative, dead, plain));
        Body tPlayer = body(10, true, null), tDead = body(11, false, null), t = body(12, false, null);
        answers.get(11).put("alive", false);
        Bot taggedBot = bot(21, "red");
        tagged.addAll(List.of(tPlayer, tDead, t, taggedBot.body));
        Bot noTeam = bot(20, null), red = bot(22, "red"), deadBlue = bot(23, "blue");
        answers.get(23).put("alive", false);
        assertTrue(look(100));
        List<Integer> want = new ArrayList<>(List.of(4, 12, 21));
        // the bots in the map's order: one tagged already in is not twice
        for (AiBotBase b : l.bots.values()) if (b == red) want.add(22);
        assertEquals(want, ids());
        assertNotNull(noTeam);
    }

    @Test
    void lookedUpOnceASecondOrWhenAskedOrTheClockBack() {
        Body p = body(1, true, null);
        players.add(p);
        assertTrue(AiBotsBase.targetsDue(l, Long.MIN_VALUE + 1));
        assertTrue(look(100));
        for (long t = 100; t < 120; t++) assertFalse(look(t), "within the second: " + t);
        assertTrue(look(120));
        assertFalse(look(139));
        // the clock went back: looked up again
        assertTrue(look(50));
        assertFalse(look(69));
        AiBotsBase.refreshTargets(l);
        assertEquals(Long.MIN_VALUE, l.targetsTick);
        assertTrue(look(69));
        assertEquals(4, asks.stream().filter(a -> a.startsWith("players")).count());
    }

    @Test
    void oneDeadOrUntaggedSinceIsKeptTillTheNextLook() {
        Body p = body(1, true, null), t = body(2, false, null);
        players.add(p);
        tagged.add(t);
        assertTrue(look(0));
        assertEquals(List.of(1, 2), ids());
        answers.get(1).put("alive", false);
        tagged.clear();
        assertFalse(look(19));
        assertEquals(List.of(1, 2), ids());
        assertFalse(l.targets[0].alive());
        assertTrue(look(20));
        assertEquals(List.of(), ids());
        // none of the old held past the count
        for (Body b : l.targets) assertNull(b);
    }

    @Test
    void theRoomsGrowNothingCutNothingHeldAfter() {
        for (int i = 0; i < 40; i++) players.add(body(100 + i, true, null));
        for (int i = 0; i < 37; i++) tagged.add(body(200 + i, false, null));
        assertTrue(look(0));
        assertEquals(77, l.targetCount);
        // grown to room for them at once: asked at most twice each
        assertTrue(asks.stream().filter(a -> a.startsWith("players")).count() <= 2, asks.toString());
        assertTrue(asks.stream().filter(a -> a.startsWith("tagged")).count() <= 2, asks.toString());
        for (int i = 0; i < 40; i++) assertEquals(100 + i, l.targets[i].id());
        for (int i = 0; i < 37; i++) assertEquals(200 + i, l.targets[40 + i].id());
        // asked again with room for all
        assertTrue(asks.get(asks.size() - 1).startsWith("tagged ") && Integer.parseInt(asks.get(asks.size() - 1).substring(7)) >= 37, asks.toString());
        // the rooms kept (the last given of each kind; the short ones are let go) hold none of them after
        for (String kind : new String[] {"players", "tagged"}) {
            Body[] kept = null;
            for (int i = 0; i < asks.size(); i++) if (asks.get(i).startsWith(kind)) kept = outs.get(i);
            for (Body b : kept) assertNull(b, "the " + kind + " room still holds " + b);
        }
        // the targets' own room: none past the count, after fewer
        players.subList(1, 40).clear();
        tagged.clear();
        assertTrue(look(20));
        assertEquals(1, l.targetCount);
        for (int i = 1; i < l.targets.length; i++) assertNull(l.targets[i]);
    }
}
