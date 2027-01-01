package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import acup.ntmarms.gl54.frag.FragSpec;
import acup.ntmarms.host.BulletBlocks;
import acup.ntmarms.host.Gl54World;
import acup.ntmarms.host.RayHit;
import acup.ntmarms.host.WorldView;

// The range fuse against what stands behind its point, in the order NTM runs a grenade's tick: the whole step (4.7 blocks)
// is tested for blocks and creatures first and the impact runs, then the grenade moves, then its update looks at the fuse.
class Gl54FuseStepTest {
    record P(double x, double y, double z) {
    }

    record Hit(P at, boolean mob) {
    }

    static final class Grenade {
        P old, pos;
        boolean removed;
        final float range;

        Grenade(P from, float range) {
            old = pos = from;
            this.range = range;
        }
    }

    GrenadeKind kind;
    int struck;
    boolean forward, smart = true;
    List<double[]> foes = List.of();
    double wallZ = Double.NaN;
    final Map<Object, Object> starts = new HashMap<>();
    final Map<Object, Double> fuses = new HashMap<>();
    // where a grenade went off, what a dud hit
    final List<Hit> bursts = new ArrayList<>(), duds = new ArrayList<>();

    final Gl54World world = proxy(Gl54World.class, (name, a) -> switch (name) {
        case "clientSide", "watching", "gas" -> false;
        case "bullet" -> true;
        case "oldPos" -> ((Grenade) a[0]).old;
        case "px" -> ((P) a[0]).x();
        case "py" -> ((P) a[0]).y();
        case "pz" -> ((P) a[0]).z();
        case "xo" -> ((Grenade) a[0]).old.x();
        case "yo" -> ((Grenade) a[0]).old.y();
        case "zo" -> ((Grenade) a[0]).old.z();
        case "x" -> ((Grenade) a[0]).pos.x();
        case "y" -> ((Grenade) a[0]).pos.y();
        case "z" -> ((Grenade) a[0]).pos.z();
        case "removed" -> ((Grenade) a[0]).removed;
        // the gun is the grenade itself here
        case "hand" -> a[0];
        case "smart" -> smart;
        case "target" -> null;
        case "kind" -> kind;
        case "foes" -> {
            List<double[]> in = new ArrayList<>();
            for (double[] f : foes) if (f[0] <= (double) a[4] && f[3] >= (double) a[1] && f[1] <= (double) a[5] && f[4] >= (double) a[2] && f[2] <= (double) a[6] && f[5] >= (double) a[3]) in.add(f);
            yield in;
        }
        case "range" -> ((Grenade) a[0]).range;
        case "offset" -> 0;
        case "fuseHit" -> new Hit(new P((double) a[0], (double) a[1], (double) a[2]), false);
        case "serverLevel" -> "level";
        case "location" -> {
            P at = ((Hit) a[0]).at();
            double[] out = (double[]) a[1];
            out[0] = at.x();
            out[1] = at.y();
            out[2] = at.z();
            yield null;
        }
        case "entityHit" -> ((Hit) a[0]).mob();
        case "dud" -> null;
        case "strike" -> {
            if (((Hit) a[1]).mob()) struck++;
            yield null;
        }
        case "discard" -> {
            ((Grenade) a[0]).removed = true;
            yield null;
        }
        case "explode" -> {
            bursts.add((Hit) a[1]);
            yield null;
        }
        default -> throw new AssertionError(name);
    });
    final WorldView air = proxy(WorldView.class, (name, a) -> switch (name) {
        case "state" -> 0;
        case "air" -> true;
        // a wall along the flight at z = wallZ
        case "clip" -> {
            RayHit out = (RayHit) a[9];
            out.block = ((double) a[2] - wallZ) * ((double) a[5] - wallZ) < 0;
            yield out.block;
        }
        default -> throw new AssertionError(name);
    });
    final BulletBlocks blocks = proxy(BulletBlocks.class, (name, a) -> {
        throw new AssertionError(name);
    });

    boolean went(Object grenade, Object hit, boolean ahead) {
        forward = ahead;
        return false;
    }

    interface Answer {
        Object of(String name, Object[] args);
    }

    @SuppressWarnings("unchecked")
    static <T> T proxy(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (o, m, a) -> answer.of(m.getName(), a));
    }

    // NTM's tick of a grenade flying along +x and falling `drop` a step, something standing at x = wall
    void tick(Grenade g, double wall, boolean mob, double drop) {
        g.old = g.pos;
        P end = new P(g.pos.x() + Gl54Ballistics.SPEED, g.pos.y() - drop, g.pos.z());
        if (g.pos.x() <= wall && wall <= end.x()) {
            double t = (wall - g.pos.x()) / Gl54Ballistics.SPEED;
            Hit hit = new Hit(new P(wall, g.pos.y() - drop * t, g.pos.z()), mob);
            if (!Gl54Grenades.burstBefore(g, hit, world, blocks, l -> air, this::went, starts, fuses)) {
                Gl54Grenades.impact(g, hit, false, world, blocks, l -> air, this::went, starts);
                if (bursts.isEmpty()) {
                    duds.add(hit);
                    g.removed = true;
                }
            }
        }
        g.pos = end;
        Gl54Grenades.update(g, world, blocks, l -> air, this::went, starts, fuses);
    }

    void fly(float range, double wall, boolean mob, double drop) {
        starts.clear();
        fuses.clear();
        bursts.clear();
        duds.clear();
        Grenade g = new Grenade(new P(0, 70, 0.5), range);
        for (int i = 0; i < 12 && !g.removed; i++) tick(g, wall, mob, drop);
    }

    @Test
    void aWallOrACreatureBehindThePointDoesNotTakeTheBlast() {
        for (boolean mob : new boolean[] {false, true}) for (double wall : new double[] {10.01, 10.5, 12, 14, 14.2, 18}) {
            fly(10F, wall, mob, 0.2);
            assertEquals(1, bursts.size(), "wall at " + wall);
            Hit at = bursts.get(0);
            assertEquals(10.0, at.at().x(), 1e-9, "wall at " + wall);
            // on its way there: 10 of the third step's 4.7 blocks, 0.2 down a step
            assertEquals(70 - 0.2 * 10 / Gl54Ballistics.SPEED, at.at().y(), 1e-6);
            assertFalse(at.mob(), "nobody was hit");
            assertEquals(List.of(), duds);
        }
    }

    @Test
    void whatStandsBeforeThePointIsHit() {
        for (boolean mob : new boolean[] {false, true}) for (double wall : new double[] {5, 9.5, 9.99}) {
            fly(10F, wall, mob, 0);
            assertEquals(List.of(new Hit(new P(wall, 70, 0.5), mob)), bursts, "wall at " + wall);
        }
    }

    @Test
    void theOneItStrikesTakesItsBlowToo() {
        fly(Float.NaN, 12, true, 0);
        assertEquals(1, struck);
        // not one the fuse spared, nor a wall
        fly(10F, 12, true, 0);
        fly(Float.NaN, 12, false, 0);
        assertEquals(1, struck);
    }

    @Test
    void withNoMeasurementItGoesOffWhereItHits() {
        fly(Float.NaN, 12, false, 0);
        assertEquals(List.of(new Hit(new P(12, 70, 0.5), false)), bursts);
    }

    // the rangefinder switched off: the range on the gun sets no fuse, on the first step neither
    @Test
    void switchedOffItGoesOffWhereItHitsOrByAnEnemy() {
        smart = false;
        fly(10F, 12, false, 0);
        assertEquals(List.of(new Hit(new P(12, 70, 0.5), false)), bursts);
        // the first step: a dud, as with no measurement
        fly(3.5F, 4.2, false, 0);
        assertEquals(List.of(), bursts);
        assertEquals(1, duds.size());
        past(GrenadeKind.AIRBURST, 10F, 45, man(20, 2));
        assertEquals(20, bursts.get(0).at().x(), 0.31);
        past(GrenadeKind.AIRBURST, 10F, 45);
        assertEquals(45, bursts.get(0).at().x(), 1e-6);
    }

    // ---- by an enemy

    // a man whose middle stands at (x, z), the flight goes at the height of his chest along z = 0.5
    static double[] man(double x, double z) {
        return new double[] {x - 0.3, 68.8, z - 0.3, x + 0.3, 70.6, z + 0.3};
    }

    void past(GrenadeKind what, float range, double wall, double[]... men) {
        kind = what;
        foes = List.of(men);
        fly(range, wall, false, 0);
    }

    @Test
    void itGoesOffNearestToOneItGoesPast() {
        for (double x : new double[] {9, 12, 14.1, 20.5, 31}) for (double aside : new double[] {-2, 1, 2.7}) {
            past(GrenadeKind.AIRBURST, Float.NaN, 45, man(x, 0.5 + aside));
            assertEquals(1, bursts.size());
            assertEquals(x, bursts.get(0).at().x(), 0.31, "at " + x + " aside " + aside);
        }
        // past the range's point he is too far for it, and before it he is first
        past(GrenadeKind.AIRBURST, 15F, 45, man(25, 2));
        assertEquals(15, bursts.get(0).at().x(), 1e-6);
        past(GrenadeKind.AIRBURST, 25F, 45, man(15, 2));
        assertEquals(15, bursts.get(0).at().x(), 0.31);
        // a wall behind him does not take it
        past(GrenadeKind.INCENDIARY, Float.NaN, 16, man(15, 2));
        assertEquals(15, bursts.get(0).at().x(), 0.31);
    }

    @Test
    void theFirstOfSeveral() {
        past(GrenadeKind.AIRBURST, Float.NaN, 45, man(22, 2), man(20, 2), man(21, -1));
        assertEquals(20, bursts.get(0).at().x(), 0.31);
    }

    @Test
    void nearItsShooterItGoesOffBeforeThemAndAllAhead() {
        for (double x : new double[] {4.9, 5.2, 5.9}) for (double aside : new double[] {-1, 0.9}) {
            past(GrenadeKind.AIRBURST, Float.NaN, 45, man(x, 0.5 + aside));
            assertEquals(1, bursts.size());
            double at = bursts.get(0).at().x(), before = x - at, side = Math.abs(aside);
            assertTrue(at >= 3 && at < x, "at " + at);
            assertTrue(forward);
            // the middle of them is in the cone
            assertTrue(side < before * Math.tan(Math.toRadians(FragSpec.AIRBURST.aheadDegrees() / 2)), "aside " + side + " ahead " + before);
        }
        // not armed yet by the time it could have them ahead
        for (double x : new double[] {2, 3, 4}) {
            past(GrenadeKind.AIRBURST, Float.NaN, 45, man(x, 2.5));
            assertEquals(45, bursts.get(0).at().x(), 1e-6, "at " + x);
            assertFalse(forward);
        }
        // from six blocks on every way, and a wall close by bursts it as ever
        past(GrenadeKind.AIRBURST, Float.NaN, 45, man(6.5, 2));
        assertEquals(6.5, bursts.get(0).at().x(), 0.31);
        assertFalse(forward);
        past(GrenadeKind.AIRBURST, Float.NaN, 5);
        assertEquals(5, bursts.get(0).at().x(), 1e-6);
        assertFalse(forward);
    }

    @Test
    void notFarOffNorBehindAWall() {
        past(GrenadeKind.AIRBURST, Float.NaN, 45, man(15, 3.4));
        assertEquals(45, bursts.get(0).at().x(), 1e-6);
        wallZ = 1.2;
        past(GrenadeKind.AIRBURST, Float.NaN, 45, man(15, 2));
        assertEquals(45, bursts.get(0).at().x(), 1e-6);
        wallZ = Double.NaN;
    }

    @Test
    void theOtherKindsDoNot() {
        for (GrenadeKind k : GrenadeKind.values()) if (k != GrenadeKind.AIRBURST && k != GrenadeKind.INCENDIARY) {
            past(k, Float.NaN, 45, man(15, 2));
            assertEquals(45, bursts.get(0).at().x(), 1e-6, k.key);
        }
    }

    @Test
    void oneItHitsIsHit() {
        past(GrenadeKind.AIRBURST, Float.NaN, 14.7, man(15, 0.5));
        assertEquals(List.of(new Hit(new P(14.7, 70, 0.5), false)), bursts);
    }

    @Test
    void thePiercingOneBurstsShortOfItsTarget() {
        assertEquals(-2, Gl54Flight.defaultOffset(true, GrenadeKind.AP));
        assertEquals(-2, Gl54Flight.defaultOffset(false, GrenadeKind.AP));
        for (GrenadeKind k : GrenadeKind.values()) if (k != GrenadeKind.AP) for (boolean e : new boolean[] {false, true})
            assertEquals(Gl54Flight.defaultOffset(e), Gl54Flight.defaultOffset(e, k), k.key);
        assertEquals(1, Gl54Flight.defaultOffset(false, null));
    }

    // on the first step the fuse is not lit yet: NTM's impact comes before the first update
    @Test
    void theFirstStepsFuseCountsToo() {
        for (boolean mob : new boolean[] {false, true}) {
            fly(3.5F, 4.2, mob, 0);
            assertEquals(1, bursts.size());
            assertEquals(3.5, bursts.get(0).at().x(), 1e-6);
        }
    }

    // arming is as it was: a hit on the first step with no fuse before it is a dud
    @Test
    void aHitOnTheFirstStepIsStillADud() {
        for (float range : new float[] {Float.NaN, 20F, 4F}) {
            fly(range, 3.4, false, 0);
            assertEquals(List.of(), bursts, "range " + range);
            assertEquals(1, duds.size(), "range " + range);
        }
    }
}
