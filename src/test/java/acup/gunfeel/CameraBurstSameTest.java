package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

/**
 * Core's CameraBurst under 26.2's CameraRecoil against main 9310864's CameraRecoil, word for word with the game's player
 * as P: the same shots, frames, mouse moves and settings into both, and after each step the view (bits), the roll, the
 * burst's state, the kicks in flight with every number of the last one, and the camera generator's next number at the
 * end. Here and not in core: the jar's recoil presets (ntmgunfeel-recoil.properties) are on this classpath.
 */
class CameraBurstSameTest {
    // the game's player: what CameraRecoil reads and writes of it
    static final class P {
        float xRot, yRot, xRotO, yRotO;

        float getXRot() {
            return xRot;
        }

        float getYRot() {
            return yRot;
        }

        void setXRot(float x) {
            xRot = x;
        }

        void setYRot(float y) {
            yRot = y;
        }
    }

    // main's CameraRecoil, word for word; Minecraft's player is p, the reads that stay in 26.2 are arguments
    static final class Old {
        P p;
        private final float[] SUM = new float[3];
        private float appliedPitch, appliedYaw;
        private int burstShots;
        private float drift;
        private float burstPitch;
        private boolean burstStopped, burst;
        float roll;

        void addImpulse(float vertical, float horizontal, float min, boolean aiming0, float armor) {
            P holder = p;
            CameraKick.makeRoom();
            boolean held = min > 0F;
            boolean aiming = holder != null && aiming0;
            float ads = aiming ? Config.adsRecoil : 1F;
            float scale = Math.max(Config.cameraScale * ads, min) * armor;
            Recoil cPitch = held ? shipped("cameraPitch") : RecoilPresets.channel("cameraPitch");
            P pl = p;
            boolean first = !burst;
            if (pl != null && !burst) {
                burst = true;
                burstPitch = pl.getXRot();
                burstStopped = false;
            }
            burstShots = first ? 1 : burstShots + 1;
            float ramp = CameraKick.ramp(burstShots, Config.cameraClimbRamp);
            float climb = Config.cameraClimb * ramp;
            float deg = Config.cameraClimbDeg * ads * armor * ramp;
            float side = 0F;
            if (Config.cameraDriftDeg > 0F) {
                drift = CameraKick.nextDrift(drift, first, (float) Rng.camera().nextGaussian());
                side = Config.cameraDriftDeg * ads * armor * ramp * drift;
            }
            float[] reach = climb > 0F || deg > 0F || side != 0F ? CameraKick.reachTable(cPitch) : CameraKick.NO_REACH;
            if (TestLog.client) TestLog.c(-1, "recoil", "phase", "kick", "scale", scale, "cameraScale", Config.cameraScale, "min", min, "held", held,
                    "time", held ? Math.max(1F, Config.cameraTime) : Config.cameraTime, "ownCurves", !held, "preset", RecoilPresets.presetOf("cameraPitch"), "up", vertical * scale, "pitch", pl == null ? null : pl.getXRot(),
                    "cameraClimb", climb, "cameraClimbDeg", deg, "ramp", ramp, "shot", burstShots, "keep", vertical * scale * climb * reach[reach.length - 1] + deg,
                    "side", side);
            CameraKick.add(new CameraKick.Shot(GunClock.nanos(), vertical * scale, horizontal * scale,
                    Config.cameraShake * ads * armor * (Rng.camera().nextDouble() < 0.5 ? 1F : -1F), 1F,
                    cPitch,
                    held ? shipped("cameraYaw") : RecoilPresets.channel("cameraYaw"),
                    RecoilPresets.channel("cameraRoll"), held ? Math.max(1F, Config.cameraTime) : Config.cameraTime,
                    climb, deg, side, reach));
        }

        private static Spring shipped(String channel) {
            String gun = Config.selectedGun();
            String p = gun == null ? null : Grips.shipped(gun, "cameraPreset");
            if (p == null && gun != null) p = Grips.shipped(gun, "kickPreset");
            if (p == null) p = Config.codeValue("kickPreset");
            Spring s = RecoilPresets.preset(p == null ? RecoilPresets.DEFAULT : p, channel, true);
            return s.amount() == 0F ? s : s.with(0, Math.copySign(Math.max(1F, Math.abs(s.amount())), s.amount()));
        }

        void reset() {
            CameraKick.clear();
            appliedPitch = appliedYaw = roll = 0F;
        }

        void frame(boolean paused) {
            P player = p;
            if (player == null) {
                reset();
                return;
            }
            if (paused) return;
            long now = GunClock.nanos();
            boolean traced = TestLog.frames() && !CameraKick.idle();
            CameraKick.at(now, SUM);
            float pitch = SUM[0], yaw = SUM[1], r = SUM[2];
            roll = r;
            appliedPitch += turn(player, pitch - appliedPitch, yaw - appliedYaw);
            appliedYaw = yaw;
            if (traced) TestLog.c(-1, "camera", "shots", CameraKick.shots(), "pitch", pitch, "yaw", yaw, "roll", r, "applied", appliedPitch,
                    "xRot", player.getXRot(), "yRot", player.getYRot(), "kept", CameraKick.kept(), "keptSide", CameraKick.keptSide());
            if (CameraKick.idle()) {
                float climbed = appliedPitch, drifted = appliedYaw;
                appliedPitch = appliedYaw = 0F;
                CameraKick.clearKept();
                if (burst) {
                    burst = false;
                    if (TestLog.client) TestLog.c(-1, "recoil", "phase", "back", "from", burstPitch, "to", player.getXRot(), "stopped", burstStopped,
                            "climb", climbed, "drift", drifted);
                }
            }
        }

        private float turn(P player, float up, float left) {
            if (up == 0F && left == 0F) return 0F;
            float applied = CameraKick.pitchTurn(player.getXRot(), up);
            if (Math.abs(applied - up) > 1e-4F) burstStopped = true;
            player.setXRot(player.getXRot() - applied);
            player.xRotO -= applied;
            player.setYRot(player.getYRot() - left);
            player.yRotO -= left;
            return applied;
        }
    }

    // the new side: 26.2's CameraRecoil's lines over core, its VIEW turning p
    static P now;
    static final CameraBurst.View VIEW = new CameraBurst.View() {
        @Override
        public float xRot() {
            return now.getXRot();
        }

        @Override
        public float yRot() {
            return now.getYRot();
        }

        @Override
        public void turn(float applied, float left) {
            P player = now;
            player.setXRot(player.getXRot() - applied);
            player.xRotO -= applied;
            player.setYRot(player.getYRot() - left);
            player.yRotO -= left;
        }
    };

    static void newShot(float vertical, float horizontal, float min, boolean aiming0, float armor) {
        P holder = now;
        CameraKick.makeRoom();
        boolean aiming = holder != null && aiming0;
        P pl = now;
        CameraBurst.shot(vertical, horizontal, min, aiming, armor, pl != null, pl == null ? 0F : pl.getXRot());
    }

    static void newFrame(boolean paused) {
        P player = now;
        if (player == null) {
            CameraBurst.reset();
            return;
        }
        if (paused) return;
        CameraBurst.frame(GunClock.nanos(), VIEW);
    }

    // one step of a run, made once and played into both
    record Op(int kind, float a, float b, float c, boolean d, float e, long dt, String s1, String s2, String s3, String s4, String s5) {
    }

    static final int SHOT = 0, FRAME = 1, MOUSE = 2, SETTINGS = 3, NO_PLAYER = 4, PLAYER = 5, LOG = 6;

    static final String[] PRESETS = {"default", "pistol", "revolver", "smg", "assault", "rifle", "lever", "shotgun", "sniper", "mg", "nosuch", ""};
    static final String[] GUNS = {null, null, "hbm:gun_amat", "hbm:gun_b92", "hbm:gun_fatman", "hbm:gun_congolake", "hbm:gun_am180", "hbm:no_such_gun"};
    static final String[] OWN = {"", "", "", "1,0.035,0.28,0.04", "-0.6,0.02,0.1", "0:0 0.02:1 0.2:0", "0:0 0.05:-0.4 0.3:0.1 0.5:0", "2,0.05,0.4,0.1,0.01,9", "bad", "0:1"};

    static List<Op> script(SplittableRandom r, int n) {
        List<Op> ops = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int roll = r.nextInt(100);
            if (roll < 30) {
                float v = switch (r.nextInt(6)) {
                    case 0 -> 0F;
                    case 1 -> (float) r.nextDouble(-0.5, 0.5);
                    case 2 -> (float) r.nextDouble(-15, 0);
                    default -> (float) r.nextDouble(0, 25);
                };
                float h = r.nextInt(4) == 0 ? 0F : (float) r.nextDouble(-6, 6);
                float min = switch (r.nextInt(10)) {
                    case 0 -> 0.3F;
                    case 1 -> 1F;
                    case 2 -> -0.5F;
                    default -> 0F;
                };
                float armor = switch (r.nextInt(6)) {
                    case 0 -> 0.5F;
                    case 1 -> 0.25F;
                    case 2 -> 0F;
                    default -> 1F;
                };
                ops.add(new Op(SHOT, v, h, min, r.nextInt(3) == 0, armor, r.nextInt(3) == 0 ? 0L : r.nextLong(1, 120_000_000L), null, null, null, null, null));
            } else if (roll < 80) {
                long dt = r.nextInt(15) == 0 ? r.nextLong(300_000_000L, 4_000_000_000L) : r.nextLong(0, 35_000_000L);
                ops.add(new Op(FRAME, 0, 0, 0, r.nextInt(20) == 0, 0, dt, null, null, null, null, null));
            } else if (roll < 92) {
                float x = r.nextInt(6) == 0 ? (float) r.nextDouble(-90, 90) : Float.NaN;
                if (r.nextInt(8) == 0) x = r.nextBoolean() ? -89.5F - (float) r.nextDouble(0, 0.6) : 89.5F + (float) r.nextDouble(0, 0.6);
                ops.add(new Op(MOUSE, x, (float) r.nextDouble(-3, 3), (float) r.nextDouble(-20, 20), false, 0, 0L, null, null, null, null, null));
            } else if (roll < 95) {
                ops.add(new Op(SETTINGS, 0, 0, 0, false, 0, r.nextLong(), PRESETS[r.nextInt(PRESETS.length)], PRESETS[r.nextInt(PRESETS.length)],
                        OWN[r.nextInt(OWN.length)], OWN[r.nextInt(OWN.length)], OWN[r.nextInt(OWN.length)]));
            } else if (roll < 96) {
                ops.add(new Op(NO_PLAYER, 0, 0, 0, false, 0, 0L, null, null, null, null, null));
            } else if (roll < 98) {
                ops.add(new Op(PLAYER, (float) r.nextDouble(-90, 90), (float) r.nextDouble(-180, 180), 0, false, 0, 0L, null, null, null, null, null));
            } else {
                ops.add(new Op(LOG, 0, 0, 0, r.nextBoolean(), 0, 0L, null, null, null, null, null));
            }
        }
        return ops;
    }

    static void settings(Op o) {
        SplittableRandom r = new SplittableRandom(o.dt());
        // the gun in hand (the server's minimum takes its jar preset): none, kickPreset only, a launcher's (amount 0.9)
        Config.select(GUNS[r.nextInt(GUNS.length)]);
        Config.kickPreset = o.s1();
        Config.cameraPreset = o.s2();
        Config.cameraPitch = o.s3();
        Config.cameraYaw = o.s4();
        Config.cameraRoll = o.s5();
        Config.cameraScale = r.nextInt(5) == 0 ? 0F : (float) r.nextDouble(0, 2);
        Config.cameraTime = r.nextInt(3) == 0 ? 1F : (float) r.nextDouble(0.2, 3);
        Config.cameraShake = r.nextInt(4) == 0 ? 0F : (float) r.nextDouble(0, 2);
        Config.cameraClimb = r.nextInt(3) == 0 ? 0F : (float) r.nextDouble(0, 1);
        Config.cameraClimbDeg = r.nextInt(3) == 0 ? 0F : (float) r.nextDouble(0, 1.5);
        Config.cameraDriftDeg = r.nextInt(3) == 0 ? 0F : (float) r.nextDouble(-0.2, 1.5);
        Config.cameraClimbRamp = r.nextInt(3) == 0 ? 0F : (float) r.nextDouble(0, 8);
        Config.adsRecoil = (float) r.nextDouble(0, 1.2);
    }

    static final Field[] OLD = fields(Old.class), NEW = fields(CameraBurst.class);

    static Field[] fields(Class<?> c) {
        String[] names = {"appliedPitch", "appliedYaw", "burstShots", "drift", "burstPitch", "burstStopped", "burst", "roll"};
        Field[] f = new Field[names.length];
        try {
            for (int i = 0; i < names.length; i++) {
                f[i] = c.getDeclaredField(names[i]);
                f[i].setAccessible(true);
            }
        } catch (NoSuchFieldException e) {
            throw new AssertionError(e);
        }
        return f;
    }

    static String state(Field[] f, Object o) throws IllegalAccessException {
        StringBuilder b = new StringBuilder();
        for (Field x : f) {
            Object v = x.get(o);
            b.append(x.getName()).append('=').append(v instanceof Float g ? Integer.toHexString(Float.floatToRawIntBits(g)) : v).append(' ');
        }
        return b.toString();
    }

    @SuppressWarnings("unchecked")
    static String kicks() throws ReflectiveOperationException {
        Field f = CameraKick.class.getDeclaredField("SHOTS");
        f.setAccessible(true);
        List<CameraKick.Shot> shots = (List<CameraKick.Shot>) f.get(null);
        StringBuilder b = new StringBuilder("shots=").append(shots.size()).append(" kept=").append(bits(CameraKick.kept())).append(" keptSide=")
                .append(bits(CameraKick.keptSide()));
        if (shots.isEmpty()) return b.toString();
        CameraKick.Shot s = shots.get(shots.size() - 1);
        b.append(" last ").append(s.start()).append(' ').append(bits(s.up())).append(' ').append(bits(s.left())).append(' ').append(bits(s.shake()))
                .append(' ').append(bits(s.speed())).append(' ').append(bits(s.time())).append(' ').append(bits(s.climb())).append(' ')
                .append(bits(s.deg())).append(' ').append(bits(s.side())).append(" reach=").append(s.reach() == CameraKick.NO_REACH ? "none" : "")
                .append(java.util.Arrays.hashCode(s.reach())).append('/').append(s.reach().length);
        for (Recoil c : new Recoil[] {s.cPitch(), s.cYaw(), s.cRoll()}) {
            b.append(' ').append(c.getClass().getSimpleName()).append(':').append(bits(c.length()));
            for (float t = 0F; t < 0.6F; t += 0.013F) b.append(',').append(bits(c.at(t)));
        }
        return b.toString();
    }

    static String bits(float f) {
        return Integer.toHexString(Float.floatToRawIntBits(f));
    }

    static String view(P p) {
        return p == null ? "none" : bits(p.xRot) + " " + bits(p.yRot) + " " + bits(p.xRotO) + " " + bits(p.yRotO);
    }

    // one run into one side; every step's look
    static List<String> run(List<Op> ops, long seed, boolean old) throws ReflectiveOperationException {
        long[] clock = {1_000_000_000L};
        GunClock.use(() -> clock[0]);
        Rng.seed(seed);
        CameraKick.clear();
        TestLog.client = false;
        settings(new Op(SETTINGS, 0, 0, 0, false, 0, seed, "default", "", "", "", ""));
        for (Field x : NEW) {
            if (x.getType() == float.class) x.setFloat(null, 0F);
            else if (x.getType() == int.class) x.setInt(null, 0);
            else x.setBoolean(null, false);
        }
        Old o = new Old();
        P p = new P();
        p.xRot = p.xRotO = 10F;
        o.p = p;
        now = p;
        List<String> out = new ArrayList<>();
        for (Op op : ops) {
            switch (op.kind()) {
                case SHOT -> {
                    clock[0] += op.dt();
                    if (old) o.addImpulse(op.a(), op.b(), op.c(), op.d(), op.e());
                    else newShot(op.a(), op.b(), op.c(), op.d(), op.e());
                }
                case FRAME -> {
                    clock[0] += op.dt();
                    if (old) o.frame(op.d());
                    else newFrame(op.d());
                }
                case MOUSE -> {
                    if (p != null) {
                        p.xRotO = p.xRot;
                        p.yRotO = p.yRot;
                        p.xRot = Float.isNaN(op.a()) ? Math.max(-90F, Math.min(90F, p.xRot + op.b())) : op.a();
                        p.yRot += op.c();
                    }
                }
                case SETTINGS -> settings(op);
                case NO_PLAYER -> p = o.p = now = null;
                case PLAYER -> {
                    p = new P();
                    p.xRot = p.xRotO = op.a();
                    p.yRot = p.yRotO = op.b();
                    o.p = now = p;
                }
                default -> TestLog.client = op.d();
            }
            String st = old ? state(OLD, o) : state(NEW, null);
            out.add(op.kind() + " | " + view(p) + " | " + st + "| " + kicks() + " | idle=" + CameraKick.idle());
        }
        out.add("rng " + Rng.camera().nextLong());
        return out;
    }

    @Test
    void same() throws ReflectiveOperationException {
        // what the runs change, put back after
        String kp = Config.kickPreset, cp = Config.cameraPreset, p0 = Config.cameraPitch, y0 = Config.cameraYaw, r0 = Config.cameraRoll;
        float[] f0 = {Config.cameraScale, Config.cameraTime, Config.cameraShake, Config.cameraClimb, Config.cameraClimbDeg, Config.cameraDriftDeg,
                Config.cameraClimbRamp, Config.adsRecoil};
        boolean log = TestLog.client;
        String gun0 = Config.selectedGun();
        long seed0 = Rng.seed();
        int steps = 0, shots = 0, stopped = 0, bursts = 0, drifted = 0, held = 0, full = 0;
        try {
            SplittableRandom r = new SplittableRandom(11L);
            for (int run = 0; run < 300; run++) {
                List<Op> ops = script(r, 1500);
                long seed = r.nextLong();
                List<String> a = run(ops, seed, true), b = run(ops, seed, false);
                assertEquals(a.size(), b.size());
                for (int i = 0; i < a.size(); i++) {
                    assertEquals(a.get(i), b.get(i), "run " + run + " step " + i);
                    String s = a.get(i);
                    if (s.contains("burstStopped=true")) stopped++;
                    if (s.startsWith("0 ")) shots++;
                    if (s.contains("shots=16")) full++;
                    if (!s.contains("drift=0 ") && s.contains("drift=")) drifted++;
                }
                for (Op op : ops) if (op.kind() == SHOT && op.c() > 0F) held++;
                bursts += (int) a.stream().filter(s -> s.contains("burst=true")).count();
                steps += a.size();
            }
        } finally {
            Config.select(gun0);
            Config.kickPreset = kp;
            Config.cameraPreset = cp;
            Config.cameraPitch = p0;
            Config.cameraYaw = y0;
            Config.cameraRoll = r0;
            Config.cameraScale = f0[0];
            Config.cameraTime = f0[1];
            Config.cameraShake = f0[2];
            Config.cameraClimb = f0[3];
            Config.cameraClimbDeg = f0[4];
            Config.cameraDriftDeg = f0[5];
            Config.cameraClimbRamp = f0[6];
            Config.adsRecoil = f0[7];
            TestLog.client = log;
            Rng.seed(seed0);
            GunClock.use(null);
            CameraKick.clear();
        }
        String counts = steps + " steps, " + shots + " shots, " + stopped + " stopped, " + bursts + " in a burst, " + drifted + " drifting, " + held
                + " held, " + full + " at 16 kicks";
        System.out.println("CameraBurstSameTest: " + counts);
        assertTrue(shots > 100_000 && stopped > 1000 && bursts > 10_000 && drifted > 10_000 && held > 10_000 && full > 1000,
                counts);
    }
}
