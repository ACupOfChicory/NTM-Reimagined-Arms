package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.ShotLines;

// The line of fire kept clear of its own (AiBotsBase.friendInLine): the mobs of the level asked in their order, the
// shooter, the gone, the dead and the foes left out; the players only when the shooter is in a team, those watching
// only left out; the line begun once from the shot's start to past its end (a block stops it, PAST at most); the lead
// the shooter's gunner; one close beside the eye anywhere but behind; the near margin.
class AiBotsLinesTest {
    private final Object level = new Object();
    private final AiBotsBase.PerLevelBase<AiBotBase> l = new AiBotsBase.PerLevelBase<>();

    private static final class Gunner extends AiGunnerBase {
        Gunner(Body body) {
            super(body, new AiAmmo(0));
        }

        @Override boolean swims() { throw new AssertionError(); }
        @Override boolean lobsOnly() { throw new AssertionError(); }
        @Override boolean friendInLine() { throw new AssertionError(); }
        @Override void traceLine(boolean shoot, boolean friend) { throw new AssertionError(); }
        @Override void countSuppressHold() { throw new AssertionError(); }
        @Override boolean ownCover() { throw new AssertionError(); }
        @Override boolean recoilLying() { throw new AssertionError(); }
        @Override void leanEye(double[] out) { throw new AssertionError(); }
        @Override float @Nullable [] rubberDrift() { throw new AssertionError(); }
        @Override boolean proneBlocks() { throw new AssertionError(); }
    }

    private static final class Bot extends AiBotBase {
        private final Gunner gunner;

        Bot(Body body) {
            super(body, SensesTest.P);
            gunner = new Gunner(body);
        }

        @Override public @Nullable Object serverLevel() { return body.level(); }
        @Override public AiGunnerBase gunner() { return gunner; }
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

    /** a body's answers by name; box as min x y z, max x y z */
    private Body body(int id, Map<String, Object> a) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, args) -> switch (m.getName()) {
            case "id" -> id;
            case "level" -> level;
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == args[0];
            case "toString" -> "body " + id;
            case "random" -> Proxy.newProxyInstance(acup.gunfeel.GameRandom.class.getClassLoader(), new Class<?>[] {acup.gunfeel.GameRandom.class},
                    (q, n, b) -> { throw new AssertionError("no draw"); });
            case "view" -> {
                double[] v = (double[]) a.getOrDefault("view", new double[] {0, 0, 1});
                System.arraycopy(v, 0, (double[]) args[1], 0, 3);
                yield null;
            }
            case "box" -> {
                double[] v = (double[]) a.get("box");
                System.arraycopy(v, 0, (double[]) args[0], 0, 6);
                yield null;
            }
            default -> {
                if (!a.containsKey(m.getName())) throw new AssertionError(m.getName() + " of " + id);
                yield a.get(m.getName());
            }
        });
    }

    private Map<String, Object> mob(String team, double x, double z) {
        Map<String, Object> a = new HashMap<>();
        a.put("player", false);
        a.put("team", team);
        a.put("tagged", false);
        a.put("removed", false);
        a.put("alive", true);
        a.put("box", new double[] {x - 0.3, 0, z - 0.3, x + 0.3, 1.8, z + 0.3});
        return a;
    }

    private Bot bot(int id, Map<String, Object> a) {
        Bot b = new Bot(body(id, a));
        l.bots.put(id, b);
        return b;
    }

    /** the version's side: who was asked of, the line begun, the voxels (a wall across z = 10 when walled) */
    private final class Lines implements ShotLines {
        final List<Body> asked = new ArrayList<>();
        final List<@Nullable AiGunnerBase> leads = new ArrayList<>();
        double[] begun = new double[0];
        int begins;
        boolean walled;
        Body[] players = new Body[0];
        final List<Body> crossing = new ArrayList<>();

        @Override public VoxelRay.Source voxels(Object lv) {
            assertSame(level, lv);
            return (x, y, z) -> walled && z == 10 ? AiBotsBase.STOPS : 0;
        }

        int playerAsks;
        Body @Nullable [][] out;

        @Override public int players(Object lv, Body[][] out) {
            assertSame(level, lv);
            playerAsks++;
            this.out = out;
            if (out[0].length < players.length) out[0] = new Body[players.length];
            System.arraycopy(players, 0, out[0], 0, players.length);
            return players.length;
        }

        @Override public void begin(double fx, double fy, double fz, double ex, double ey, double ez) {
            begins++;
            begun = new double[] {fx, fy, fz, ex, ey, ez};
        }

        @Override public boolean crosses(Body m, double ux, double uy, double uz, double len, double tan, boolean wide, boolean leadLine, @Nullable AiGunnerBase lead) {
            asked.add(m);
            leads.add(lead);
            return crossing.contains(m);
        }
    }

    @AfterEach
    void forget() {
        AiBotsBase.LEVELS.remove(level);
        AiBotsBase.wideLine = true;
        AiBotsBase.leadLine = true;
    }

    private boolean ask(Lines lines, Body shooter, double toZ, boolean wide, boolean lead) {
        AiBotsBase.wideLine = wide;
        AiBotsBase.leadLine = lead;
        return AiBotsBase.friendInLine(lines, level, shooter, 0.5, 1.5, 0.5, 0.5, 1.5, toZ, 3);
    }

    @Test
    void theLevelsMobsAskedInOrderTheShooterTheGoneAndTheFoesLeftOut() {
        AiBotsBase.LEVELS.put(level, l);
        Bot shooter = bot(1, mob("red", 0.5, 0.5));
        Map<String, Object> gone = mob("red", 0.5, 5);
        gone.put("removed", true);
        Map<String, Object> dead = mob("red", 0.5, 6);
        dead.put("alive", false);
        Bot a = bot(2, mob("red", 0.5, 4)), g = bot(3, gone), d = bot(4, dead), foe = bot(5, mob("blue", 0.5, 7)), b = bot(6, mob("red", 0.5, 8));
        Lines lines = new Lines();
        assertFalse(ask(lines, shooter.body, 20, false, true));
        assertEquals(List.of(a.body, b.body), lines.asked);
        assertSame(shooter.gunner, lines.leads.get(0), "its own gunner's lead");
        assertEquals(1, lines.begins);
        // nothing stops it: on to PAST and a block past it
        assertEquals(0.5 + 1.0 * (AiBotsBase.PAST + 1), lines.begun[5]);
        lines.asked.clear();
        lines.leads.clear();
        assertFalse(ask(lines, shooter.body, 20, false, false));
        assertNull(lines.leads.get(0), "no lead with the lead line off");
        // the first that crosses holds the shot: none after it asked
        lines.asked.clear();
        lines.crossing.add(a.body);
        assertTrue(ask(lines, shooter.body, 20, false, true));
        assertEquals(List.of(a.body), lines.asked);
        assertTrue(g.body.removed() && !d.body.alive() && foe.body.team().equals("blue"));
    }

    @Test
    void aBlockThatStopsBulletsEndsTheLineButNotShortOfTheAim() {
        AiBotsBase.LEVELS.put(level, l);
        Bot shooter = bot(1, mob("red", 0.5, 0.5));
        Lines lines = new Lines();
        lines.walled = true;
        ask(lines, shooter.body, 3, false, true);
        double past = AiBotsBase.past(lines, level, 0.5, 1.5, 0.5, 0, 0, 1);
        assertEquals(9.5, past, 1e-9, "to the wall's face");
        assertEquals(0.5 + (past + 1), lines.begun[5]);
        ask(lines, shooter.body, 30, false, true);
        assertEquals(0.5 + (29.5 + 1), lines.begun[5], 1e-12, "the aim past the wall: the line to the aim");
    }

    @Test
    void playersOnlyWhenTheShooterIsInATeamThoseWatchingLeftOut() {
        AiBotsBase.LEVELS.put(level, l);
        Map<String, Object> s = mob("red", 0.5, 0.5);
        Bot shooter = bot(1, s);
        Map<String, Object> mate = mob("red", 0.5, 4), watcher = mob("red", 0.5, 5), other = mob("blue", 0.5, 6);
        for (Map<String, Object> p : List.of(mate, watcher, other)) {
            p.put("player", true);
            p.put("spectator", false);
        }
        watcher.put("spectator", true);
        Lines lines = new Lines();
        Body m = body(10, mate), w = body(11, watcher), o = body(12, other);
        lines.players = new Body[] {w, o, m};
        assertFalse(ask(lines, shooter.body, 20, false, true));
        assertEquals(List.of(m), lines.asked);
        lines.crossing.add(m);
        assertTrue(ask(lines, shooter.body, 20, false, true));
        lines.crossing.clear();
        assertTrue(lines.out != null && java.util.Arrays.stream(lines.out[0]).allMatch(java.util.Objects::isNull), "no player kept after the question");
        lines.asked.clear();
        s.put("team", null);
        assertFalse(ask(lines, shooter.body, 20, false, true));
        assertEquals(List.of(), lines.asked, "no team: no player asked of");
        assertEquals(2, lines.playerAsks, "no team: the players not even looked up");
    }

    @Test
    void noLevelOrTooShortNothingAsked() {
        Lines lines = new Lines();
        Body s = body(1, mob("red", 0.5, 0.5));
        assertFalse(ask(lines, s, 20, true, true));
        AiBotsBase.LEVELS.put(level, l);
        bot(2, mob("red", 0.5, 4));
        assertFalse(AiBotsBase.friendInLine(lines, level, s, 0.5, 1.5, 0.5, 0.5, 1.5, 0.5005, 3));
        assertEquals(0, lines.begins);
    }

    @Test
    void oneCloseBesideTheEyeAnywhereButBehind() {
        AiBotsBase.LEVELS.put(level, l);
        Bot shooter = bot(1, mob("red", 0.5, 0.5));
        Lines lines = new Lines();
        // the look along +z; one 1.4 off to the side: hit with the wide line only
        Bot side = bot(2, mob("red", 1.9, 0.5));
        assertFalse(ask(lines, shooter.body, 20, false, true));
        lines.asked.clear();
        assertTrue(ask(lines, shooter.body, 20, true, true));
        assertEquals(List.of(side.body), lines.asked, "the line asked of before beside");
        l.bots.remove(2);
        // behind, 170 degrees off the look, 1.4 off: not
        bot(7, mob("red", 0.5 + 1.4 * Math.sin(Math.toRadians(10)), 0.5 - 1.4 * Math.cos(Math.toRadians(10))));
        assertFalse(ask(lines, shooter.body, 20, true, true));
        l.bots.remove(7);
        // right behind, 1.4 off: not; behind but closer than a block: hit
        bot(3, mob("red", 0.5, -0.9));
        assertFalse(ask(lines, shooter.body, 20, true, true));
        bot(4, mob("red", 0.5, -0.3));
        assertTrue(ask(lines, shooter.body, 20, true, true));
        l.bots.remove(4);
        // too far off, or too high
        bot(5, mob("red", 2.4, 0.5));
        Map<String, Object> high = mob("red", 1.2, 0.5);
        high.put("box", new double[] {0.9, 3.2, 0.2, 1.5, 5.0, 0.8});
        bot(6, high);
        assertFalse(ask(lines, shooter.body, 20, true, true));
        assertTrue(side.body.alive());
    }

    @Test
    void besideFromTheBoxsCentreAsTheGameTakesIt() {
        // Mth.lerp(0.5, min, max): min + 0.5 * (max - min), not (min + max) / 2
        Map<String, Object> a = mob("red", 0, 0);
        // a box where the two differ by a bit: the lerp's centre is BESIDE off exactly (not beside), the mean's just in
        double min = -0.00025308091303670097, max = 0.250602642777562, from = -1.6748252190677373;
        assertTrue(min + 0.5 * (max - min) != (min + max) / 2);
        a.put("box", new double[] {min, 0, 0, max, 1.8, 0});
        Body m = body(2, a);
        assertFalse(AiBotsBase.beside(m, from, 0.9, 0, 1, 0));
        assertTrue(AiBotsBase.beside(m, from + 1e-9, 0.9, 0, 1, 0));
    }

    @Test
    void theNearMarginFadesOutPastNearLineWithTheLeadOnly() {
        assertEquals(AiBotsBase.NEAR_MARGIN, AiBotsBase.near(3.9, true));
        assertEquals(AiBotsBase.NEAR_MARGIN, AiBotsBase.near(3.9, false));
        assertEquals(AiBotsBase.NEAR_MARGIN / 2, AiBotsBase.near(5, true), 1e-12);
        assertEquals(0, AiBotsBase.near(5, false));
        assertEquals(0, AiBotsBase.near(6, true));
    }
}
