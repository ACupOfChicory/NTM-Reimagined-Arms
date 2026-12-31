package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.HurtDoorBase.Strike;
import acup.ntmarms.HurtFires.Behind;
import acup.ntmarms.host.Body;
import acup.ntmarms.host.CapNow;
import acup.ntmarms.host.ExplosiveShots;
import acup.ntmarms.host.NtmBullets;

/** Whose a hurt is, counted by core, is what 26.2's own HurtDoor counted before: its code is kept here as it was. */
class HurtDoorWhoseSameTest {
    /** 26.2's HurtDoor before the move, the game's types put by what it asked of them. */
    private static final class Old extends HurtDoorBase {
        final NtmBullets bullets;
        final CapNow cap;
        final Rule rule;
        final ThreadLocal<Object> beam = new ThreadLocal<>();

        Old(NtmBullets bullets, CapNow cap, Rule rule) {
            this.bullets = bullets;
            this.cap = cap;
            this.rule = rule;
        }

        Behind behind(Mark mark, Asked hurt) {
            if (hurt.turret()) return Behind.TURRET;
            Body striker = hurt.strikerBody();
            return striker != null ? Behind.of(striker) : mark.behind != null ? mark.behind : Behind.THING;
        }

        HurtCapRule.Cut damage(Mark mark, Body target, UUID id, long now, float damage) {
            var cut = leave(mark, id, mark.capped ? rule.own(target) : null, null, now, damage);
            if (cut.shield() > 0F && target.player()) cap.withShield(target, (props, shield) -> new CapNow.ShieldBack<>(null, true, cut.shield()));
            if (damage > 0F) rule.struck(target, mark.shocks, mark.capped);
            return cut;
        }

        static final List<String> BURNS = List.of("FIRE", "PHOSPHORUS", "BALEFIRE", "BLACK_FIRE");

        static void burning(UUID target, String kind, int period, Runnable hurt) {
            String fire = kind.toLowerCase(java.util.Locale.ROOT);
            var lit = HurtFires.lit(target, BURNS.indexOf(kind));
            during(new Strike(HurtWhat.burn(fire.equals("black_fire") ? "black" : fire), lit != null, period / 20.0, null, lit), hurt);
        }

        /** {@code found}: the entity of the id; a Body: a living one */
        static Behind behind(int shooter, @Nullable Object found) {
            var who = shooter < 0 ? null : found;
            return shooter < 0 ? Behind.TURRET : who instanceof Body b ? Behind.of(b) : Behind.THING;
        }

        Behind behind(Object bullet) {
            if (BalanceFinalBase.turretsNow(bullet)) return Behind.TURRET;
            Strike strike = strikeOf(bullet);
            if (strike != null && strike.behind() != null) return strike.behind();
            Body striker = bullets.shooter(bullet);
            return striker == null ? Behind.THING : Behind.of(striker);
        }

        @Nullable Behind behindNow() {
            Strike strike = strikeNow();
            if (strike != null) return strike.behind() != null ? strike.behind() : strike.attack() ? Behind.THING : null;
            Object bullet = ExplosiveDamageBase.bulletNow();
            if (bullet != null) return behind(bullet);
            return BalanceFinalBase.turretsNow(null) ? Behind.TURRET : null;
        }

        static void goesOff(HurtWhat what, @Nullable Object by, Runnable blast) {
            if (on()) during(new Strike(what, true, 1, null, by instanceof Body b ? Behind.of(b) : null), blast);
            else blast.run();
        }

        static void shoulderRocket(@Nullable Body owner, long now, Runnable shot) {
            if (owner != null && on() && HurtPause.shoulderHeld(owner.uuid(), now)) return;
            goesOff(HurtWhat.once(HurtWhat.SHOULDER_ROCKET), owner, shot);
        }

        void joined(Thing thing) {
            if (!on()) return;
            Object beam = this.beam.get();
            if (beam != null && thing.round) HurtBurst.sheds(beam, thing);
            if (thing.fire) HurtFires.puddle(thing, behindNow());
            boolean wave = thing.wave;
            if (strikeNow() == null) {
                Strike round = wave ? roundNow() : null;
                if (round != null) during(round, () -> letOut(thing, true));
                return;
            }
            if (wave || thing.round || thing.flies) letOut(thing, wave);
        }

        private @Nullable Strike roundNow() {
            Object bullet = ExplosiveDamageBase.bulletNow();
            if (bullet == null || BalanceFinalBase.turretsNow(bullet)) return null;
            String pair = BalanceFinalBase.pairOf(bullet);
            if (pair == null) return null;
            Body shooter = bullets.shooter(bullet);
            return new Strike(HurtWhat.shot(pair, true, shooter != null && !shooter.player()), true, 1, null, behind(bullet));
        }

        void beamStrikes(Object beam, Runnable impact) {
            Object was = this.beam.get();
            this.beam.set(beam);
            try {
                impact.run();
            } finally {
                if (was == null) this.beam.remove();
                else this.beam.set(was);
            }
        }

        /** {@code round}: the thing is NTM's bullet or beam */
        @Nullable Object roundOf(@Nullable Object direct, boolean round) {
            if (round) return direct;
            Object bullet = ExplosiveDamageBase.bulletNow();
            return bullet != null ? bullet : beam.get();
        }

        @Nullable Body strikerBody(@Nullable Object entity, @Nullable Object direct, BooleanSupplier blast) {
            Body by = bullets.shooter(entity);
            if (by == null) by = bullets.shooter(direct);
            if (by == null && entity == null && direct == null) {
                Strike strike = strikeNow();
                if (strike != null && strike.behind() != null && strike.what() != null && strike.what().of() == HurtWhat.Of.SHOT) return strike.behind().body();
            }
            Object bullet = by == null && entity == null && direct == null ? ExplosiveDamageBase.bulletNow() : null;
            return bullet != null && blast.getAsBoolean() ? bullets.shooter(bullet) : by;
        }
    }

    /** what comes into the world */
    private static final class Thing {
        final boolean round, flies, wave, fire;

        Thing(int bits) {
            round = (bits & 1) != 0;
            flies = (bits & 2) != 0;
            wave = (bits & 4) != 0;
            fire = (bits & 8) != 0;
        }
    }

    private static Body body(boolean player, UUID id) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "equals" -> p == a[0];
            case "hashCode" -> System.identityHashCode(p);
            case "toString" -> player ? "player" : "mob";
            case "player" -> player;
            case "uuid" -> id;
            default -> throw new AssertionError(m.getName());
        });
    }

    private final Body person = body(true, new UUID(1, 1)), mob = body(false, new UUID(1, 2));
    private final Object ofPerson = "a bullet of a person's", ofMob = "a bullet of a mob's", ofNobody = "a bullet of nobody's", ofTurret = "a turret's bullet",
            unnamed = "a bullet of no gun known", fragment = "a fragment let out by a mob's strike", beam = "a beam";
    private final Map<Object, Body> shooters = new HashMap<>();

    private final NtmBullets bullets = new NtmBullets() {
        @Override public @Nullable Body shooter(@Nullable Object e) { return e instanceof Body b ? b : e == null ? null : shooters.get(e); }
        @Override public boolean capProjectile(Object e) { throw new AssertionError(); }
        @Override public boolean pellet(Object e) { throw new AssertionError(); }
        @Override public boolean removed(Object bullet) { return false; }
    };
    private final ExplosiveShots shots = (ExplosiveShots) Proxy.newProxyInstance(ExplosiveShots.class.getClassLoader(), new Class<?>[] {ExplosiveShots.class}, (p, m, a) -> switch (m.getName()) {
        case "client" -> false;
        default -> throw new AssertionError(m.getName());
    });

    private final List<String> given = new ArrayList<>();
    private final CapNow cap = (CapNow) Proxy.newProxyInstance(CapNow.class.getClassLoader(), new Class<?>[] {CapNow.class}, (p, m, a) -> {
        if (!m.getName().equals("withShield")) throw new AssertionError(m.getName());
        var back = ((CapNow.ShieldUse<?>) a[1]).take(new Object(), 5F);
        given.add(a[0] + " " + back);
        return null;
    });
    private final HurtDoorBase.Rule rule = new HurtDoorBase.Rule() {
        @Override public float health(Body target, Object hurt, float arrived, HurtNumbers.Part part, @Nullable Strike strike) { return arrived; }
        @Override public void struck(Body target, boolean shocks, boolean attack) { given.add("struck " + target + shocks + attack); }
        @Override public HurtCapRule.@Nullable Cap own(Body target) { return target.player() ? new HurtCapRule.Cap(6, 20) : null; }
    };

    private final Old old = new Old(bullets, cap, rule);

    @SuppressWarnings("unchecked")
    private static <T> T held(Class<?> of, String name) throws ReflectiveOperationException {
        Field f = of.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(null);
    }

    @BeforeEach
    void open() throws ReflectiveOperationException {
        HurtDoorBase.open(() -> true);
        HurtDoorWhose.ruled(rule);
        shooters.put(ofPerson, person);
        shooters.put(ofMob, mob);
        shooters.put(unnamed, person);
        shooters.put(beam, person);
        Map<Object, String> pairs = held(BalanceFinalBase.class, "PAIR");
        for (Object b : new Object[] {ofPerson, ofMob, ofNobody, ofTurret, beam}) pairs.put(b, "fatman.nuke_standard");
        BalanceFinalBase.turretBeamOnMob(ofTurret);
        HurtDoorBase.during(new Strike(HurtWhat.mobBlast("creeper"), true, 1, null, Behind.of(mob)), () -> HurtDoorBase.letOut(fragment, false));
        assertTrue(HurtDoorBase.on());
    }

    @AfterEach
    void shut() {
        HurtDoorBase.open(null);
        HurtDoorWhose.ruled(HurtDoorBase.ARRIVED);
        HurtDoorBase.forgetLedgers();
    }

    /** every way something may be going off: a strike or none, a bullet's impact or none, a turret's shell or not, a beam or none */
    private void everywhere(java.util.function.Consumer<String> check) {
        Strike[] strikes = {null, new Strike(null, true), new Strike(null, false), new Strike(HurtWhat.once("mine_ap"), true),
                new Strike(HurtWhat.once("mine_ap"), true, 1, null, Behind.of(person)), new Strike(HurtWhat.shot("fatman.nuke_standard", true, false), true, 1, null, Behind.of(person)),
                new Strike(HurtWhat.shot("fatman.nuke_standard", true, true), true, 1, null, Behind.THING), new Strike(HurtWhat.burn("fire"), false)};
        for (Strike strike : strikes) for (Object bullet : new Object[] {null, ofPerson, ofMob, ofNobody, ofTurret, unnamed, fragment})
            for (boolean shell : new boolean[] {false, true}) for (Object by : new Object[] {null, beam}) {
                String at = strike + ", " + bullet + ", shell " + shell + ", " + by;
                Runnable run = () -> HurtDoorBase.during(strike, () -> check.accept(at));
                Runnable beamed = by == null ? run : () -> old.beamStrikes(by, () -> HurtDoorWhose.beamStrikes(by, run));
                Runnable shelled = shell ? () -> BalanceFinalBase.turretShell(beamed) : beamed;
                if (bullet == null) shelled.run();
                else ExplosiveDamageBase.impact((b, h) -> shelled.run(), bullet, "hit", false, shots, bullets);
            }
    }

    @Test
    void whoIsBehind() {
        int[] n = new int[1];
        everywhere(at -> {
            assertEquals(old.behindNow(), HurtDoorWhose.behindNow(bullets), at);
            for (Object b : new Object[] {ofPerson, ofMob, ofNobody, ofTurret, unnamed, fragment, beam}) assertEquals(old.behind(b), HurtDoorWhose.behind(b, bullets), at + ": " + b);
            for (Object by : new Object[] {null, person, mob, ofPerson, ofNobody}) for (Object direct : new Object[] {null, person, ofMob, ofNobody}) for (boolean blast : new boolean[] {false, true})
                assertSame(old.strikerBody(by, direct, () -> blast), HurtDoorWhose.striker(by, direct, () -> blast, bullets), at + ": " + by + ", " + direct + ", " + blast);
            for (Object direct : new Object[] {null, ofPerson, beam}) assertSame(old.roundOf(direct, direct != null), HurtDoorWhose.roundBehind(direct), at);
            assertSame(old.roundOf("an arrow", false), HurtDoorWhose.roundBehind(null), at);
            n[0]++;
        });
        assertEquals(8 * 7 * 2 * 2, n[0]);
        for (int id : new int[] {-1, 0, 7}) for (Object found : new Object[] {null, person, mob, "a boat"})
            assertEquals(Old.behind(id, found), HurtDoorWhose.behind(id, found instanceof Body b ? b : null));
        record Hurt(boolean turret, @Nullable Body strikerBody) implements HurtDoorBase.Asked {
            @Override public @Nullable String type() { return null; }
            @Override public boolean gas() { return false; }
            @Override public boolean blast() { return false; }
            @Override public @Nullable Body directBody() { return null; }
        }
        for (Behind lit : new Behind[] {null, Behind.TURRET, Behind.of(mob)}) for (boolean turret : new boolean[] {false, true}) for (Body by : new Body[] {null, person, mob}) {
            var mark = new HurtDoorBase.Mark(true, null, false, lit);
            assertEquals(old.behind(mark, new Hurt(turret, by)), HurtDoorWhose.behind(mark, new Hurt(turret, by)));
        }
    }

    private static List<Object> told(@Nullable Strike s) {
        return s == null ? List.of() : Arrays.asList(s.what(), s.attack(), s.share(), s.met() != null, s.behind());
    }

    @Test
    void whatComesIntoTheWorld() {
        int[] let = new int[2];
        for (boolean on : new boolean[] {true, false}) {
            HurtDoorBase.open(() -> on);
            everywhere(at -> {
                for (int bits = 0; bits < 16; bits++) {
                    Thing was = new Thing(bits), is = new Thing(bits);
                    old.joined(was);
                    HurtDoorWhose.cameIn(is, is.round, is.flies, is.wave, is.fire, bullets);
                    assertEquals(told(HurtDoorBase.strikeOf(was)), told(HurtDoorBase.strikeOf(is)), at + ", " + bits);
                    assertEquals(HurtFires.puddleOf(was), HurtFires.puddleOf(is), at + ", " + bits);
                    if (HurtDoorBase.strikeOf(is) != null) let[0]++;
                    if (HurtFires.puddleOf(is) != null) let[1]++;
                }
            });
        }
        assertTrue(let[0] > 1000 && let[1] > 500, let[0] + " let out, " + let[1] + " fires");
    }

    /** the shells of the Shredder's beam have one count with it */
    @Test
    void whatABeamSheds() throws ReflectiveOperationException {
        Map<Object, Map<Object, Double>> counts = held(HurtBurst.class, "SHOTS");
        Thing was = new Thing(1), is = new Thing(1), arrow = new Thing(2);
        old.beamStrikes(beam, () -> old.joined(was));
        HurtDoorWhose.beamStrikes(beam, () -> {
            HurtDoorWhose.cameIn(is, true, false, false, false, bullets);
            HurtDoorWhose.cameIn(arrow, false, true, false, false, bullets);
        });
        assertNotNull(counts.get(was));
        assertSame(counts.get(was), counts.get(is));
        assertEquals(null, counts.get(arrow));
    }

    @Test
    void whatGoesOff() {
        for (boolean on : new boolean[] {true, false}) {
            HurtDoorBase.open(() -> on);
            for (Object by : new Object[] {null, person, mob, "a cart"}) for (HurtWhat what : List.of(HurtWhat.once("mine_ap"), HurtWhat.grenade("he", true), HurtWhat.mob("zombie"))) {
                List<Object> was = new ArrayList<>(), is = new ArrayList<>();
                Old.goesOff(what, by, () -> was.addAll(told(HurtDoorBase.strikeNow())));
                HurtDoorWhose.strikes(what, by instanceof Body b ? b : null, () -> is.addAll(told(HurtDoorBase.strikeNow())));
                assertEquals(was, is);
                assertEquals(on, !is.isEmpty());
            }
            for (Body owner : new Body[] {null, person}) for (long now : new long[] {99, 100, 100 + HurtPause.SHOULDER - 1, 100 + HurtPause.SHOULDER}) {
                HurtPause.shoulderFired(person.uuid(), 100);
                List<Object> was = new ArrayList<>(), is = new ArrayList<>();
                Old.shoulderRocket(owner, now, () -> was.add(told(HurtDoorBase.strikeNow())));
                HurtDoorWhose.shoulderRocket(owner, now, () -> is.add(told(HurtDoorBase.strikeNow())));
                assertEquals(was, is, owner + " at " + now);
            }
        }
        // what is let out hurts by the name of its strike, anything else by none
        HurtDoorWhose.ofLetOut(fragment, () -> assertSame(HurtDoorBase.strikeOf(fragment), HurtDoorBase.strikeNow()));
        HurtDoorWhose.ofLetOut("a stone", () -> assertEquals(null, HurtDoorBase.strikeNow()));
    }

    @Test
    void whatABurningIs() {
        UUID id = new UUID(3, 4);
        for (boolean lit : new boolean[] {false, true}) {
            if (lit) {
                HurtFires.touch(id, Behind.of(person), 10);
                HurtFires.before(id, new int[] {5, 5, 0, 5}, 10);
            }
            for (String kind : new String[] {"FIRE", "PHOSPHORUS", "BALEFIRE", "BLACK_FIRE"}) {
                List<Object> was = new ArrayList<>(), is = new ArrayList<>();
                Old.burning(id, kind, 10, () -> was.addAll(told(HurtDoorBase.strikeNow())));
                HurtDoorWhose.burning(id, kind, 10, () -> is.addAll(told(HurtDoorBase.strikeNow())));
                assertEquals(was, is, kind);
            }
        }
    }

    @Test
    void whatIsTaken() {
        UUID was = new UUID(5, 1), is = new UUID(5, 2);
        for (Body target : new Body[] {person, mob}) for (boolean capped : new boolean[] {true, false}) for (boolean shocks : new boolean[] {true, false})
            for (float shield : new float[] {0F, 4F, 30F}) for (float damage : new float[] {0F, 3F, 40F}) for (long now : new long[] {1, 5, 100}) {
                var mark = new HurtDoorBase.Mark(capped, null, shocks);
                var same = new HurtDoorBase.Mark(capped, null, shocks);
                mark.shielded(shield, 0F);
                same.shielded(shield, 0F);
                given.clear();
                var before = old.damage(mark, target, was, now, damage);
                var told = List.copyOf(given);
                given.clear();
                assertEquals(before, HurtDoorWhose.taken(same, target, is, now, damage, null, cap, bullets));
                assertEquals(told, given);
            }
    }

    @Test
    void thePauseOfAPress() {
        assertEquals(0, HurtDoorWhose.pause("panzerschreck", null));
        HurtNumbers n = HurtNumbers.get();
        for (String[] shot : new String[][] {{"panzerschreck", "rocket_he"}, {"amat_subtlety", "bmg50_sm"}}) assertEquals(n.shot(shot[0], shot[1], null).delay(), HurtDoorWhose.pause(shot[0], shot[1]));
    }
}
