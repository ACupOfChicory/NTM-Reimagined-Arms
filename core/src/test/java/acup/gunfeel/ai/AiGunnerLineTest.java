package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.GameMath;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.NtmGuns;
import acup.gunfeel.host.ShotLines;

// The gunner's line of fire (AiGunnerBase.friendInLine): the line to the aim from the eye, then with X1227's wider
// line the look's and the body's lines from the muzzle as far as the aim at least two blocks; the gun's aim read only
// for the lead's muzzle. Its own cover: a block that stops bullets within MUZZLE_CLEAR of the gun, a tenth under the
// eye. From a crouch: clear to the aim from the crouching eye. The offset turned as the game's Vec3 turns it.
class AiGunnerLineTest {
    private final Object level = new Object();
    private final AiBotsBase.PerLevelBase<AiBotBase> l = new AiBotsBase.PerLevelBase<>();
    private final Map<String, Object> a = new HashMap<>();
    private final double[] eye = {0.5, 1.6, 0.5};

    private final class Gunner extends AiGunnerBase {
        Gunner(Body body) {
            super(body, new AiAmmo(0));
        }

        @Override boolean swims() { throw new AssertionError(); }
        @Override boolean lobsOnly() { throw new AssertionError(); }
        @Override void traceLine(boolean shoot, boolean friend) { throw new AssertionError(); }
        @Override void countSuppressHold() { throw new AssertionError(); }
        @Override boolean recoilLying() { throw new AssertionError(); }
        @Override void leanEye(double[] out) { System.arraycopy(eye, 0, out, 0, 3); }
        @Override float @Nullable [] rubberDrift() { throw new AssertionError(); }
        @Override boolean proneBlocks() { throw new AssertionError(); }

        // an automatic's cone, as its gun would give it (the base reads the game's guns for it)
        @Override double clearCone() { return AiGunnerBase.AUTO_CONE; }
    }

    private Body body() {
        a.putIfAbsent("player", false);
        a.putIfAbsent("team", "red");
        a.putIfAbsent("removed", false);
        a.putIfAbsent("alive", true);
        a.putIfAbsent("held", 7);
        a.putIfAbsent("tagged", false);
        a.putIfAbsent("yRot", 0F);
        a.putIfAbsent("xRot", 0F);
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, args) -> switch (m.getName()) {
            case "id" -> 1;
            case "level" -> level;
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == args[0];
            case "random" -> Proxy.newProxyInstance(acup.gunfeel.GameRandom.class.getClassLoader(), new Class<?>[] {acup.gunfeel.GameRandom.class},
                    (q, n, b) -> { throw new AssertionError("no draw"); });
            case "view" -> {
                double[] v = (double[]) a.getOrDefault("view", new double[] {0, 0, 1});
                System.arraycopy(v, 0, (double[]) args[1], 0, 3);
                yield null;
            }
            default -> {
                if (!a.containsKey(m.getName())) throw new AssertionError(m.getName());
                yield a.get(m.getName());
            }
        });
    }

    /** the lines begun (from, end) and the cones' tangents asked with; voxels: a wall at z = wallZ when set */
    private final class Lines implements ShotLines {
        final List<double[]> begun = new ArrayList<>();
        final List<Double> tans = new ArrayList<>();
        int crossAt = -1;
        int wallZ = Integer.MIN_VALUE, wallY = Integer.MIN_VALUE;

        @Override public VoxelRay.Source voxels(Object lv) { return (x, y, z) -> z == wallZ && (wallY == Integer.MIN_VALUE || y == wallY) ? Voxel.PROTECT_MASK : 0; }
        @Override public int players(Object lv, Body[][] out) { return 0; }
        @Override public void begin(double fx, double fy, double fz, double ex, double ey, double ez) { begun.add(new double[] {fx, fy, fz, ex, ey, ez}); }
        @Override public boolean crosses(Body m, double ux, double uy, double uz, double len, double tan, boolean wide, boolean leadLine, @Nullable AiGunnerBase lead) {
            tans.add(tan);
            return begun.size() - 1 == crossAt;
        }
    }

    /** a gun in hand; how many times its aim was read */
    private final class Guns implements java.lang.reflect.InvocationHandler {
        int aimingReads;

        @Override public Object invoke(Object p, java.lang.reflect.Method m, Object[] args) {
            return switch (m.getName()) {
                case "isGun" -> true;
                case "aiming" -> { aimingReads++; yield false; }
                default -> throw new AssertionError(m.getName());
            };
        }

        NtmGuns guns() {
            return (NtmGuns) Proxy.newProxyInstance(NtmGuns.class.getClassLoader(), new Class<?>[] {NtmGuns.class}, this);
        }
    }

    private static final class Bot extends AiBotBase {
        private final @Nullable AiGunnerBase gunner;

        Bot(Body body, @Nullable AiGunnerBase gunner) {
            super(body, SensesTest.P);
            this.gunner = gunner;
        }

        @Override public @Nullable Object serverLevel() { return body.level(); }
        @Override public @Nullable AiGunnerBase gunner() { return gunner; }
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

    private Gunner gunner;
    private Lines lines;

    private Gunner setUp(double ax, double ay, double az) {
        AiBotsBase.LEVELS.put(level, l);
        Body b = body();
        gunner = new Gunner(b);
        // one other of its own, for the level's mobs to be asked of at all
        Map<String, Object> o = new HashMap<>(a);
        lines = new Lines();
        gunner.tickLevel = level;
        gunner.aimAt(true, ax, ay, az);
        l.bots.put(1, new Bot(b, gunner));
        Body ob = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, args) -> switch (m.getName()) {
            case "id" -> 2;
            case "level" -> level;
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == args[0];
            case "random" -> Proxy.newProxyInstance(acup.gunfeel.GameRandom.class.getClassLoader(), new Class<?>[] {acup.gunfeel.GameRandom.class},
                    (q, n, bb) -> { throw new AssertionError("no draw"); });
            case "box" -> {
                double[] out = (double[]) args[0];
                out[0] = 20; out[1] = 0; out[2] = 20; out[3] = 20.6; out[4] = 1.8; out[5] = 20.6;
                yield null;
            }
            default -> o.get(m.getName());
        });
        l.bots.put(2, new Bot(ob, null));
        return gunner;
    }

    @AfterEach
    void forget() {
        AiBotsBase.LEVELS.remove(level);
        AiBotsBase.wideLine = true;
        AiBotsBase.leadLine = true;
    }

    @Test
    void theAimsLineThenTheLooksAndTheBodysFromTheMuzzle() {
        setUp(0.5, 1.6, 10.5);
        a.put("yRot", 90F);
        a.put("view", new double[] {0, 0, 1});
        AiBotsBase.leadLine = false;
        assertFalse(gunner.friendInLine(new Guns().guns(), lines));
        assertEquals(3, lines.begun.size());
        // the aim's line from the eye towards the aim; the look's along +z; the body's turned 90 degrees, along -x
        double[] aim = lines.begun.get(0), look = lines.begun.get(1), body = lines.begun.get(2);
        assertArrayEquals(new double[] {0.5, 1.6, 0.5}, java.util.Arrays.copyOf(aim, 3));
        assertEquals(0, look[3] - look[0]);
        assertTrue(look[5] > look[2]);
        assertTrue(body[3] < body[0] && Math.abs(body[5] - body[2]) < 1e-9, java.util.Arrays.toString(body));
    }

    @Test
    void theGunsWiderConeWithTheWideLineOnlyNarrowTheClearCone() {
        setUp(0.5, 1.6, 10.5);
        AiBotsBase.leadLine = false;
        AiBotsBase.wideLine = false;
        gunner.friendInLine(new Guns().guns(), lines);
        assertEquals(List.of(Math.tan(Math.toRadians(AiGunnerBase.CLEAR_CONE))), lines.tans);
        lines.tans.clear();
        AiBotsBase.wideLine = true;
        gunner.friendInLine(new Guns().guns(), lines);
        assertEquals(Math.tan(Math.toRadians(AiGunnerBase.AUTO_CONE)), lines.tans.get(0));
    }

    @Test
    void narrowTheAimsLineAlone() {
        setUp(0.5, 1.6, 10.5);
        AiBotsBase.wideLine = false;
        AiBotsBase.leadLine = false;
        assertFalse(gunner.friendInLine(new Guns().guns(), lines));
        assertEquals(1, lines.begun.size());
    }

    @Test
    void theFirstLineHeldStopsTheRest() {
        setUp(0.5, 1.6, 10.5);
        AiBotsBase.leadLine = false;
        lines.crossAt = 1;
        assertTrue(gunner.friendInLine(new Guns().guns(), lines));
        assertEquals(2, lines.begun.size());
    }

    @Test
    void asFarAsTheAimTwoBlocksAtLeast() {
        // the aim half a block off, a wall right after it: the look's line is two blocks long and one past
        setUp(0.5, 1.6, 1.0);
        lines.wallZ = 1;
        AiBotsBase.leadLine = false;
        gunner.friendInLine(new Guns().guns(), lines);
        double[] look = lines.begun.get(1);
        assertEquals(0.5 + (2 + 1), look[5], 1e-12);
    }

    @Test
    void theGunsAimReadOnlyForTheLead() {
        setUp(0.5, 1.6, 10.5);
        Guns g = new Guns();
        AiBotsBase.leadLine = false;
        gunner.friendInLine(g.guns(), lines);
        assertEquals(0, g.aimingReads);
        AiBotsBase.leadLine = true;
        gunner.friendInLine(g.guns(), lines);
        assertEquals(1, g.aimingReads);
    }

    @Test
    void itsOwnCoverIsABlockWithinMuzzleClear() {
        setUp(0.5, 1.6, 10.5);
        lines.wallZ = 2;
        assertTrue(gunner.ownCover(lines), "a wall 1.5 blocks off");
        lines.wallZ = 4;
        assertFalse(gunner.ownCover(lines), "a wall 3.5 blocks off");
        gunner.aimAt(true, 0.5, 1.6 - AiGunnerBase.MUZZLE_DROP, 10.5);
        lines.wallZ = 3;
        assertFalse(gunner.ownCover(lines), "a wall MUZZLE_CLEAR off exactly");
        lines.wallZ = Integer.MIN_VALUE;
        assertFalse(gunner.ownCover(lines));
        // the aim at the gun, across a wall's face: no line
        eye[2] = 0.9998;
        gunner.aimAt(true, 0.5, 1.6 - AiGunnerBase.MUZZLE_DROP, 1.0003);
        lines.wallZ = 1;
        assertFalse(gunner.ownCover(lines), "the aim at the gun: no line");
        eye[2] = 0.5;
        // the gun a tenth under the eye: a wall in that layer only
        eye[1] = 2.05;
        gunner.aimAt(true, 0.5, 1.95, 10.5);
        lines.wallZ = 2;
        lines.wallY = 1;
        assertTrue(gunner.ownCover(lines), "the line a tenth under the eye");
    }

    @Test
    void fromACrouchClearToTheAim() {
        setUp(0.5, 1.6, 10.5);
        a.put("x", 0.5);
        a.put("y", 0.0);
        a.put("z", 0.5);
        assertTrue(gunner.clearCrouched(lines, level));
        lines.wallZ = 5;
        assertFalse(gunner.clearCrouched(lines, level));
        // the crouching eye a tenth lower: a wall just over the line
        a.put("y", 0.8);
        gunner.aimAt(true, 0.5, 0.8 + (Stance.CROUCH_EYE - AiGunnerBase.MUZZLE_DROP), 10.5);
        lines.wallY = 2;
        assertTrue(gunner.clearCrouched(lines, level), "under the wall");
        lines.wallY = Integer.MIN_VALUE;
        gunner.aimAt(false, 0, 0, 0);
        assertFalse(gunner.clearCrouched(lines, level));
    }

    @Test
    void theOffsetTurnedAsTheGamesVec3() {
        double[] out = new double[3];
        float pitch = (float) Math.toRadians(-30F), yaw = (float) Math.toRadians(-135F);
        AiGunnerBase.turn(0.2, -0.1, 0.8, pitch, yaw, out);
        float c = GameMath.cos(pitch), s = GameMath.sin(pitch);
        double y1 = -0.1 * c + 0.8 * s, z1 = 0.8 * c - -0.1 * s;
        float c2 = GameMath.cos(yaw), s2 = GameMath.sin(yaw);
        assertEquals(0.2 * c2 + z1 * s2, out[0]);
        assertEquals(y1, out[1]);
        assertEquals(z1 * c2 - 0.2 * s2, out[2]);
    }
}
