package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.GameRandom;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BodyControl;
import acup.gunfeel.host.GrenadeWorlds;

// What follows a hit and a fall (AiBotsBase.hurt, landed, died: told, mateDown): one's own hit is no threat; a foe's
// is heard where it stands, a blast's where it went off, and makes it less sure; one that hits a fighter not of its
// side is surer; one down: its side near it loses heart, its foes take it, the nearest of its side calls it out, the
// version's own after it in order, a foe seen to fall forgotten (its building gone through by those near), the foe
// that shot one down known to those of its side that saw or heard it fall. The game's float distance.
class AiBotsEventsTest {
    private final Object level = new Object(), none = new Object();
    private final long[] time = {500};
    private final AiBotsBase.PerLevelBase<AiBotBase> l = new AiBotsBase.PerLevelBase<>();
    private final List<String> events = new ArrayList<>(), sights = new ArrayList<>();
    private final Map<String, Boolean> sees = new HashMap<>();
    private double gauss = 1;
    private int draws;
    private TargetMemory.@Nullable Contact place;

    /** a gunner no more than its keys, how often they were dropped */
    private static final class Gunner extends AiGunnerBase {
        int dropped;

        Gunner(Body body) {
            super(body, new AiAmmo(0));
        }

        @Override public void dropKeys() { dropped++; }
        @Override boolean swims() { throw new AssertionError(); }
        @Override boolean lobsOnly() { throw new AssertionError(); }
        @Override void traceLine(boolean shoot, boolean friend) { throw new AssertionError(); }
        @Override void countSuppressHold() { throw new AssertionError(); }
        @Override boolean recoilLying() { throw new AssertionError(); }
        @Override void leanEye(double[] out) { throw new AssertionError(); }
        @Override float @Nullable [] rubberDrift() { throw new AssertionError(); }
        @Override boolean proneBlocks() { throw new AssertionError(); }
    }

    private static final class Bot extends AiBotBase {
        final Gunner gunner;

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


    private Body body(int id, Map<String, Object> a) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, args) -> switch (m.getName()) {
            case "id" -> id;
            case "level" -> a.getOrDefault("level", level);
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == args[0];
            case "toString" -> "body " + id;
            case "uuid" -> new UUID(0, id);
            case "random" -> new GameRandom() {
                @Override public long nextLong() { throw new AssertionError(); }
                @Override public int nextInt(int bound) { throw new AssertionError(); }
                @Override public double nextDouble() { throw new AssertionError(); }
                @Override public boolean nextBoolean() { throw new AssertionError(); }
                @Override public float nextFloat() { throw new AssertionError(); }
                @Override public double nextGaussian() { draws++; return gauss; }
            };
            case "tagged" -> a.getOrDefault("tagged", false);
            default -> {
                if (!a.containsKey(m.getName())) throw new AssertionError(m.getName() + " of " + id);
                yield a.get(m.getName());
            }
        });
    }

    private static Map<String, Object> at(double x, double y, double z) {
        Map<String, Object> a = new HashMap<>();
        a.put("x", x);
        a.put("y", y);
        a.put("z", z);
        a.put("player", false);
        a.put("living", true);
        a.put("team", null);
        a.put("alive", true);
        a.put("maxHealth", 20F);
        a.put("lastHurtBy", null);
        a.put("killCredit", null);
        return a;
    }

    private final Map<Integer, Map<String, Object>> answers = new HashMap<>();

    private Bot bot(int id, @Nullable String team, double x, double y, double z) {
        Map<String, Object> a = at(x, y, z);
        a.put("team", team);
        answers.put(id, a);
        Bot b = new Bot(body(id, a));
        l.bots.put(id, b);
        return b;
    }

    private Body thing(int id, @Nullable String team, double x, double y, double z, boolean player) {
        Map<String, Object> a = at(x, y, z);
        a.put("team", team);
        a.put("player", player);
        answers.put(id, a);
        return body(id, a);
    }

    private final AiBotsBase.Events ev = new AiBotsBase.Events() {
        @Override public void supplyFell(Object lv, AiBotBase f, long tick) { assertSame(level, lv); events.add("supply " + f.body.id() + " " + tick); }
        @Override public void medicFell(AiBotBase f) { events.add("medic " + f.body.id()); }
        @Override public void commanderDied(Object lv, AiBotBase f, long tick) { assertSame(level, lv); events.add("commander " + f.body.id() + " " + tick); }
        @Override public TargetMemory.@Nullable Contact fought(Object lv, Body victim, long tick) {
            events.add("fought " + victim.id() + " " + tick);
            return place;
        }
    };

    private final BodyControl control = (BodyControl) Proxy.newProxyInstance(BodyControl.class.getClassLoader(), new Class<?>[] {BodyControl.class},
            (p, m, a) -> {
                assertEquals("sees", m.getName());
                String k = ((Body) a[0]).id() + ">" + ((Body) a[1]).id();
                sights.add(k);
                return sees.getOrDefault(k, false);
            });

    @BeforeEach
    void on() {
        AiBotsBase.LEVELS.put(level, l);
        GrenadeWorlds.put(level, 0, time);
        GrenadeWorlds.put(none, 0, time);
    }

    @AfterEach
    void off() {
        AiBotsBase.LEVELS.remove(level);
        acup.gunfeel.host.Worlds.forget(level);
        acup.gunfeel.host.Worlds.forget(none);
        AiBotsBase.mateDown = AiBotsBase.downTold = true;
    }

    private static float fresh(long tick) {
        return new AiConfidence().value(tick);
    }

    // ---------------------------------------------------------------- hurt

    @Test
    void oneOfItsOwnIsNoThreat() {
        Bot b = bot(1, "red", 0, 64, 0);
        Bot friend = bot(2, "red", 5, 64, 0);
        Body redPlayer = thing(50, "red", 6, 64, 0, true);
        assertTrue(AiBotsBase.hurt(b, friend.body, true, true, 5, 64, 0, 10F));
        assertTrue(AiBotsBase.hurt(b, redPlayer, true, true, 6, 64, 0, 10F));
        assertEquals(fresh(500), b.confidence.value(500));
        assertNull(b.memory.noise());
        assertEquals(Long.MIN_VALUE, b.memory.shotTick());
        // itself, or a thing not living of its side (a shot): no friend's
        assertFalse(AiBotsBase.hurt(b, b.body, false, false, 0, 0, 0, 1F));
        Map<String, Object> shot = at(9, 64, 0);
        shot.put("team", "red");
        shot.put("living", false);
        assertFalse(AiBotsBase.hurt(b, body(60, shot), true, true, 9, 64, 0, 1F));
        assertEquals(9 + 2, b.memory.noise().x, 1e-12);
        // one not living is no friend's even were it of its side as a player is (the living asked first)
        time[0] = 3000;
        Map<String, Object> odd = at(20, 64, 0);
        odd.put("team", "red");
        odd.put("living", false);
        odd.put("player", true);
        assertFalse(AiBotsBase.hurt(b, body(61, odd), true, true, 20, 64, 0, 1F));
        assertEquals(3000, b.memory.noise().tick);
    }

    @Test
    void aFoesHitHeardWhereItStandsTheEarsErrorAndLessSure() {
        Bot b = bot(1, "red", 0, 64, 0);
        Body foe = thing(50, "blue", 30, 64, 0, true);
        // a share of its health (no less than 1 for health): the game's
        answers.get(1).put("maxHealth", 0.5F);
        assertFalse(AiBotsBase.hurt(b, foe, true, true, 0, 0, 0, 0.4F));
        AiConfidence ref = new AiConfidence();
        ref.hurt(0.4F / 1F, 500);
        assertEquals(ref.value(500), b.confidence.value(500));
        // 30 off: its error 0.15 of it, 4.5 (up 2 at most); loud, a hurt
        var n = b.memory.noise();
        assertEquals(34.5, n.x, 1e-12);
        assertEquals(66, n.y, 1e-12);
        assertEquals(4.5, n.z, 1e-12);
        assertTrue(n.loud && n.hurt);
        assertEquals(500, n.tick);
        assertEquals(3, draws);
        assertEquals(500, b.memory.shotTick());
        // near: the error 2 at least
        time[0] = 2000;
        AiBotsBase.hurt(b, thing(51, "blue", 3, 64, 0, false), false, false, 0, 0, 0, 1F);
        assertEquals(5, b.memory.noise().x, 1e-12);
    }

    @Test
    void aBlastNoOneSetOffHeardWhereItWentOffNotAShot() {
        Bot b = bot(1, null, 0, 64, 0);
        assertFalse(AiBotsBase.hurt(b, null, false, true, 10, 64, 0, 4F));
        AiConfidence ref = new AiConfidence();
        ref.hurt(4F / 20F, 500);
        assertEquals(ref.value(500), b.confidence.value(500));
        assertEquals(12, b.memory.noise().x, 1e-12);
        assertEquals(Long.MIN_VALUE, b.memory.shotTick());
    }

    @Test
    void fireOrAFallNothingHeardNoLessSure() {
        Bot b = bot(1, null, 0, 64, 0);
        assertFalse(AiBotsBase.hurt(b, null, false, false, 10, 64, 0, 4F));
        assertEquals(fresh(500), b.confidence.value(500));
        assertNull(b.memory.noise());
        // a thing that flew, from nowhere known: less sure, nothing heard
        assertFalse(AiBotsBase.hurt(b, null, true, false, 10, 64, 0, 4F));
        assertNotEquals(fresh(500), b.confidence.value(500));
        assertNull(b.memory.noise());
        assertEquals(0, draws);
    }

    // ---------------------------------------------------------------- landed

    @Test
    void aHitOnAFighterNotOfItsSideMakesItSurer() {
        Bot b = bot(1, "red", 0, 64, 0);
        Bot friend = bot(2, "red", 3, 64, 0);
        Bot foe = bot(3, "blue", 6, 64, 0);
        Body player = thing(50, "blue", 9, 64, 0, true);
        Body cow = thing(60, null, 12, 64, 0, false);
        Map<String, Object> ta = at(15, 64, 0);
        ta.put("tagged", true);
        Body target = body(61, ta);
        Body plain = thing(62, null, 18, 64, 0, false);
        AiConfidence ref = new AiConfidence();
        // nothing, none, itself, a cow, its own, by a mob not of the AI: nothing
        AiBotsBase.landed(foe.body, b.body, 0F);
        AiBotsBase.landed(foe.body, null, 1F);
        AiBotsBase.landed(b.body, b.body, 1F);
        AiBotsBase.landed(cow, b.body, 1F);
        AiBotsBase.landed(friend.body, b.body, 1F);
        AiBotsBase.landed(player, plain, 1F);
        assertEquals(ref.value(500), b.confidence.value(500));
        assertEquals(fresh(500), foe.confidence.value(500));
        // a foe mob, a player, a stand's target: surer each
        AiBotsBase.landed(foe.body, b.body, 1F);
        ref.hit(500);
        assertEquals(ref.value(500), b.confidence.value(500));
        time[0] = 900;
        AiBotsBase.landed(player, b.body, 1F);
        ref.hit(900);
        assertEquals(ref.value(900), b.confidence.value(900));
        time[0] = 1300;
        AiBotsBase.landed(target, b.body, 1F);
        ref.hit(1300);
        assertEquals(ref.value(1300), b.confidence.value(1300));
    }

    // ---------------------------------------------------------------- died

    @Test
    void noRegistryOrNoFighterNothing() {
        Bot b = bot(1, "red", 0, 64, 0);
        Map<String, Object> elsewhere = at(1, 64, 0);
        elsewhere.put("level", none);
        AiBotsBase.died(body(70, elsewhere), ev, control);
        // a player down on a level with no AI mob: nothing (an empty registry would do no more: none to tell)
        Map<String, Object> elsewhereP = at(1, 64, 0);
        elsewhereP.put("level", none);
        elsewhereP.put("player", true);
        AiBotsBase.died(body(71, elsewhereP), ev, control);
        AiBotsBase.died(thing(60, null, 1, 64, 0, false), ev, control);
        assertEquals(List.of(), events);
        assertEquals(fresh(500), b.confidence.value(500));
    }

    @Test
    void itsSideNearLosesHeartItsFoesTakeItTheNearestCallsOut() {
        Bot fallen = bot(1, "red", 0, 64, 0);
        Bot near = bot(2, "red", 5, 64, 0);
        Bot nearer = bot(3, "red", 0, 64, 3);
        Bot farOff = bot(4, "red", 24.01, 64, 0);
        Bot edge = bot(5, "red", 0, 64, 24);
        Bot foe = bot(6, "blue", 10, 64, 0);
        Bot dead = bot(7, "red", 1, 64, 0);
        answers.get(7).put("alive", false);
        AiBotsBase.died(fallen.body, ev, control);
        assertEquals(List.of("supply 1 500", "medic 1", "commander 1 500"), events);
        AiConfidence down = new AiConfidence(), up = new AiConfidence();
        down.add(-AiConfidence.FRIEND_DOWN, 500);
        up.add(AiConfidence.FOE_DOWN, 500);
        assertEquals(down.value(500), near.confidence.value(500));
        assertEquals(down.value(500), nearer.confidence.value(500));
        assertEquals(down.value(500), edge.confidence.value(500));
        assertEquals(fresh(500), farOff.confidence.value(500));
        assertEquals(fresh(500), dead.confidence.value(500));
        assertEquals(fresh(500), fallen.confidence.value(500));
        assertEquals(up.value(500), foe.confidence.value(500));
        // the nearest of its side calls it out
        assertEquals(500, nearer.saidAt);
        assertNotEquals(500, near.saidAt);
        assertNotEquals(500, foe.saidAt);
    }

    @Test
    void theFallenLetsGoOfItsGunNoOneElseDoes() {
        // the game ticks the gun in a dead mob's hand till its body is gone: a trigger left down fires on
        Bot fallen = bot(1, "red", 0, 64, 0);
        Bot near = bot(2, "red", 5, 64, 0);
        Bot foe = bot(3, "blue", 10, 64, 0);
        AiBotsBase.died(fallen.body, ev, control);
        assertEquals(1, fallen.gunner.dropped);
        // a player down: no gun of an AI mob's
        AiBotsBase.died(thing(50, "red", 1, 64, 0, true), ev, control);
        assertEquals(0, near.gunner.dropped);
        assertEquals(0, foe.gunner.dropped);
    }

    @Test
    void aFoeSeenToFallForgottenItsBuildingGoneThroughByThoseNear() {
        Bot sees = bot(1, "red", 0, 64, 0);
        Bot farSees = bot(2, "red", 41.5, 64, 0);
        Bot knew = bot(3, "red", 5, 64, 0);
        Bot tooFar = bot(4, "red", 42.01, 64, 0);
        Bot ofItsSide = bot(5, "blue", 12, 64, 0);
        Body foe = thing(50, "blue", 10, 64, 0, true);
        for (Bot b : new Bot[] {sees, farSees, knew, tooFar, ofItsSide}) b.memory.seen(50, 10, 64, 0, 400, 0);
        for (Bot b : new Bot[] {sees, farSees, tooFar, ofItsSide}) b.memory.contact(50).state = TargetMemory.State.VISIBLE;
        knew.memory.contact(50).state = TargetMemory.State.LOST;
        place = new TargetMemory.Contact(50);
        int seen0 = AiBotsBase.seenDown;
        AiBotsBase.mateDown = false;
        AiBotsBase.died(foe, ev, control);
        assertNull(sees.memory.contact(50));
        assertNull(farSees.memory.contact(50));
        assertNotNull(knew.memory.contact(50));
        assertNull(tooFar.memory.contact(50));
        // one of its side keeps it
        assertNotNull(ofItsSide.memory.contact(50));
        assertEquals(seen0 + 3, AiBotsBase.seenDown);
        // the place asked once, given to those within 32 of the fall (31.5 off: yes; 32.01: no)
        assertEquals(List.of("fought 50 500"), events);
        assertSame(place, sees.fought);
        assertSame(place, farSees.fought);
        assertNull(tooFar.fought);
        // no building: asked again by each that saw it
        Body foe2 = thing(51, "blue", 50, 64, 0, true);
        sees.memory.seen(51, 50, 64, 0, 400, 0).state = TargetMemory.State.VISIBLE;
        knew.memory.seen(51, 50, 64, 0, 400, 0).state = TargetMemory.State.VISIBLE;
        place = null;
        events.clear();
        sees.fought = null;
        AiBotsBase.died(foe2, ev, control);
        assertEquals(List.of("fought 51 500", "fought 51 500"), events);
        assertNull(sees.fought);
        // told off: kept
        Body foe3 = thing(52, "blue", 10, 64, 0, true);
        sees.memory.seen(52, 10, 64, 0, 400, 0).state = TargetMemory.State.VISIBLE;
        AiBotsBase.downTold = false;
        AiBotsBase.died(foe3, ev, control);
        assertNotNull(sees.memory.contact(52));
    }

    @Test
    void theFoeThatShotOneDownKnownToThoseOfItsSideThatSawOrHeardIt() {
        Bot fallen = bot(1, "red", 0, 64, 0);
        Bot heard = bot(2, "red", 8, 64, 0);
        Bot sightOk = bot(3, "red", 0, 64, 12);
        Bot sightNo = bot(4, "red", 0, 64, -12);
        Bot far = bot(5, "red", 16.01, 64, 0);
        Bot foe = bot(6, "blue", 40, 64, 0);
        // a bystander side's mob near the fall: the foe is its foe too, but the fallen is none of its own
        Bot other = bot(7, "green", 2, 64, 0);
        answers.get(1).put("lastHurtBy", foe.body);
        sees.put("3>1", true);
        AiBotsBase.downTold = false;
        AiBotsBase.died(fallen.body, ev, control);
        // sight asked only past MATE_HEARD, not of the far
        assertEquals(List.of("3>1", "4>1"), sights.stream().sorted().toList());
        assertNotNull(heard.memory.contact(6));
        assertNotNull(sightOk.memory.contact(6));
        assertNull(sightNo.memory.contact(6));
        assertNull(far.memory.contact(6));
        assertNull(other.memory.contact(6));
        // where the foe stands with the ear's error: 0.15 of its distance (32 from the one at 8: 4.8), up 2 at most
        var c = heard.memory.contact(6);
        assertEquals(TargetMemory.State.LOST, c.state);
        assertEquals(44.8, c.lostX, 1e-9);
        assertEquals(66, c.lostY, 1e-9);
        assertEquals(4.8, c.lostZ, 1e-9);
        assertEquals(6, draws);
    }

    @Test
    void aFriendHitLastTheKillIsWhoeverTheGameCreditsNoneWhenGoneOrOff() {
        Bot fallen = bot(1, "red", 0, 64, 0);
        Bot friend = bot(2, "red", 4, 64, 0);
        Body player = thing(50, "blue", 30, 64, 0, true);
        answers.get(1).put("lastHurtBy", friend.body);
        answers.get(1).put("killCredit", player);
        AiBotsBase.downTold = false;
        int m0 = AiBotsBase.matesDownHeard;
        AiBotsBase.died(fallen.body, ev, control);
        assertNotNull(friend.memory.contact(50));
        assertEquals(m0 + 1, AiBotsBase.matesDownHeard);
        // its killer gone: none
        Bot fallen2 = bot(3, "red", 0, 64, 2);
        Body gone = thing(51, "blue", 30, 64, 0, true);
        answers.get(51).put("alive", false);
        answers.get(3).put("lastHurtBy", gone);
        AiBotsBase.died(fallen2.body, ev, control);
        assertNull(friend.memory.contact(51));
        // off: none
        Bot fallen3 = bot(4, "red", 0, 64, 1);
        Body foe = thing(52, "blue", 30, 64, 0, true);
        answers.get(4).put("lastHurtBy", foe);
        AiBotsBase.mateDown = false;
        AiBotsBase.died(fallen3.body, ev, control);
        assertNull(friend.memory.contact(52));
    }

    @Test
    void theGamesDistanceInFloats() {
        Body a = thing(1, null, -21938.145, 20846.024, 15826.477, false), b = thing(2, null, -14695.858, -273.895, -3030.536, false);
        float dx = (float) (-21938.145 - -14695.858), dy = (float) (20846.024 - -273.895), dz = (float) (15826.477 - -3030.536);
        float game = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        double dxd = -21938.145 - -14695.858, dyd = 20846.024 - -273.895, dzd = 15826.477 - -3030.536;
        // these differ from the doubles' root: the floats it is
        assertNotEquals(Float.floatToRawIntBits(game), Float.floatToRawIntBits((float) Math.sqrt(dxd * dxd + dyd * dyd + dzd * dzd)));
        assertEquals(Float.floatToRawIntBits(game), Float.floatToRawIntBits(AiBotsBase.distanceTo(a, b)));
    }
}
