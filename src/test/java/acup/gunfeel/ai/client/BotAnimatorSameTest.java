package acup.gunfeel.ai.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Config;
import acup.gunfeel.ai.AiPose;
import acup.gunfeel.ai.AiPoseBase;
import acup.gunfeel.ai.client.BotAnimatorBase.Seen;
import acup.gunfeel.ai.client.old.OldFrame;

/** The unchanged animator and the shared one see the same numbers; every frame and every state field keep their bits. */
class BotAnimatorSameTest {
    private static final long SEED = 0x4b31426f74416e69L;

    interface FrameCheck {
        void accept(acup.gunfeel.ai.client.old.BotAnimator.Frame old, BotAnimator.Frame frame, Seen seen, String at)
                throws ReflectiveOperationException;
    }

    @Test
    void twoThousandHistoriesOfTwoHundredFrames() throws ReflectiveOperationException {
        histories(null, 2000);
    }

    static void histories(FrameCheck check, int histories) throws ReflectiveOperationException {
        System.out.println("BotAnimatorSameTest seed=" + SEED + "; histories=" + histories + "; frames=200");
        BotAnimator.initialize();
        var before = BotGaitOverride.BY_ENTITY;
        String run = Config.botRunGait;
        try {
            BotGaitOverride.BY_ENTITY = BotGaitOverride.OWN;
            SplittableRandom random = new SplittableRandom(SEED);
            Bits bits = new Bits();
            for (int history = 0; history < histories; history++) {
                Config.botRunGait = new String[] {"vanilla", "tempo", "stride"}[history % 3];
                Object key = new Object();
                var old = new acup.gunfeel.ai.client.old.BotAnimator();
                Seen s = new Seen();
                s.id = history - 1000;
                s.maxHealth = 20F + random.nextInt(200);
                s.health = s.maxHealth;
                long game = random.nextInt(100_000);
                s.tickCount = random.nextInt(5000);
                AiPose pose = AiPose.IDLE;
                double vx = 0.0, vz = 0.0;
                float targetYaw = history % 2 == 0 ? 179F : -179F;
                int diesAt = history % 4 == 0 ? random.nextInt(50, 160) : 201;
                for (int frame = 0; frame < 200; frame++) {
                    int tick = switch (random.nextInt(20)) {
                        case 0, 1, 2, 3 -> 0;
                        case 4 -> -1;
                        case 5 -> -8;
                        case 6 -> 25;
                        case 7 -> 3;
                        default -> 1;
                    };
                    game += tick;
                    s.tickCount += tick;
                    float partial = random.nextInt(8) == 0 ? 0F : random.nextInt(8) == 0 ? 1F : random.nextFloat();
                    if (frame % 13 == 0) {
                        byte action = (byte) ((history + frame / 13) % 11);
                        pose = new AiPose((byte) random.nextInt(3), (byte) random.nextInt(-100, 101),
                                (byte) random.nextInt(-100, 101), (int) game - random.nextInt(10),
                                (byte) ((history + frame / 13) % 7 - 1), action, (int) game + random.nextInt(-10, 4),
                                (short) (random.nextBoolean() ? 0 : random.nextInt(1, 61)), (byte) random.nextInt(2));
                    }
                    if (frame % 17 == 0) {
                        double speed = new double[] {0, 0.009, 0.02, 0.09, 0.19, 0.23, 0.27, 0.30, 0.32, 0.5}[random.nextInt(10)];
                        double angle = random.nextDouble(-Math.PI, Math.PI);
                        vx = speed * Math.sin(angle);
                        vz = speed * Math.cos(angle);
                    }
                    s.xo = s.x;
                    s.zo = s.z;
                    s.yo = s.y;
                    s.x += random.nextInt(100) == 0 ? 4.0 : vx;
                    s.z += vz;
                    s.y += frame % 40 < 8 ? 0.12 : frame % 40 < 16 ? -0.12 : 0.0;
                    s.deltaX = vx + (frame % 21 == 0 ? random.nextDouble(-0.8, 0.8) : 0);
                    s.deltaZ = vz + (frame % 21 == 0 ? random.nextDouble(-0.8, 0.8) : 0);
                    targetYaw += random.nextFloat() * 50F - 25F;
                    s.yBodyRotO = s.yBodyRot;
                    s.yHeadRotO = s.yHeadRot;
                    s.yRot = wrap(targetYaw);
                    s.headSent = wrap(targetYaw + random.nextFloat() * 120F - 60F);
                    s.yBodyRot = s.yRot;
                    s.yHeadRot = s.headSent;
                    s.onGround = frame % 40 >= 16;
                    s.inWater = history % 9 == 0 && frame % 60 < 20;
                    s.inLava = history % 11 == 0 && frame % 60 < 20;
                    s.passenger = history % 13 == 0 && frame % 60 < 20;
                    s.climbing = history % 17 == 0 && frame % 60 < 20;
                    s.fallFlying = history % 19 == 0 && frame % 60 < 20;
                    s.swimAmount = s.inWater || pose.stance() == AiPose.PRONE ? random.nextFloat() : 0F;
                    s.hurtTime = frame % 21 == 0 ? 10 : Math.max(0, s.hurtTime - 1);
                    s.deathTime = frame >= diesAt ? frame - diesAt + 1 : 0;
                    if (s.hurtTime == 10) s.health = Math.max(0F, s.health - random.nextFloat() * 3F);
                    s.positionX = s.xo + partial * (s.x - s.xo);
                    s.positionY = s.yo + partial * (s.y - s.yo);
                    s.positionZ = s.zo + partial * (s.z - s.zo);
                    compare(bits, old, key, s, pose, game, partial, history % 7 == 0,
                            "history=" + history + "; frame=" + frame + "; seed=" + SEED, check);
                }
            }
        } finally {
            BotGaitOverride.BY_ENTITY = before;
            Config.botRunGait = run;
        }
    }

    private static float wrap(float v) {
        return net.minecraft.util.Mth.wrapDegrees(v);
    }

    private static void compare(Bits bits, acup.gunfeel.ai.client.old.BotAnimator old, Object key, Seen s,
            AiPose pose, long game, float partial, boolean crouching, String at, FrameCheck check) throws ReflectiveOperationException {
        Object want = OldFrame.frame(old, s, pose, game, partial, crouching);
        BotAnimator.Frame got = BotAnimatorBase.frame(key, s, pose, game, partial, crouching);
        bits.same(want, got, at + ".Frame");
        Field all = BotAnimatorBase.class.getDeclaredField("ALL");
        all.setAccessible(true);
        Object current = ((Map<?, ?>) all.get(null)).get(key);
        assertNotNull(current);
        bits.same(old, current, at + ".state");
        if (check != null) {
            check.accept((acup.gunfeel.ai.client.old.BotAnimator.Frame) want, got, s, at);
            return;
        }
        // The poser writes the ankles back for the next frame; both animators receive the same deterministic feedback.
        Object oldFeet = Bits.field(want, "feet");
        float[] neutral = got.feet().neutral;
        float[] oldNeutral = (float[]) Bits.field(oldFeet, "neutral");
        float[] shortOf = got.feet().shortOf;
        float[] oldShort = (float[]) Bits.field(oldFeet, "shortOf");
        for (int i = 0; i < neutral.length; i++) oldNeutral[i] = neutral[i] =
                i % 3 == 1 ? 23F + 0.5F * (float) Math.sin(s.tickCount * 0.1 + i) : (i < 3 ? -1.9F : 1.9F);
        for (int i = 0; i < shortOf.length; i++) oldShort[i] = shortOf[i] = Math.max(0F, (float) Math.sin(s.tickCount + i));
    }

    @Test
    void recordedLegsInputs() throws Exception {
        int[] n = recorded(null);
        System.out.println("BotAnimatorSameTest recordings=" + n[0] + "; frames=" + n[1]
                + "; legs logs contain position, body yaw and pose; entity motion, health and render partial are not recorded");
    }

    /** The legs logs among the test files and the one at LEGS_TSV: how many, and their frames. */
    static int[] recorded(FrameCheck check) throws Exception {
        BotAnimator.initialize();
        int recordings = 0, frames = 0;
        try (var files = Files.walk(Path.of("src/test"))) {
            for (Path path : files.filter(Files::isRegularFile).filter(p -> p.toString().endsWith(".tsv")).sorted().toList()) {
                try (var lines = Files.lines(path)) {
                    String first = lines.findFirst().orElse("");
                    if (!first.startsWith("fight\ttick\tid\t")) continue;
                }
                frames += replay(path, check);
                recordings++;
            }
        }
        String external = System.getenv("LEGS_TSV");
        if (external != null && Files.isRegularFile(Path.of(external))) {
            frames += replay(Path.of(external), check);
            recordings++;
        }
        return new int[] { recordings, frames };
    }

    private static int replay(Path path, FrameCheck check) throws Exception {
        int count = 0;
        Bits bits = new Bits();
        for (List<BotLegsReplayTest.Row> rows : BotLegsReplayTest.read(path.toString()).values()) {
            Seen s = new Seen();
            var old = new acup.gunfeel.ai.client.old.BotAnimator();
            Object key = new Object();
            long first = rows.get(0).tick(), previous = Long.MIN_VALUE;
            double x = rows.get(0).x(), z = rows.get(0).z(), tx = x, tz = z;
            int steps = 0;
            for (var row : rows) {
                if (row.tick() != previous + 1) {
                    old = new acup.gunfeel.ai.client.old.BotAnimator();
                    key = new Object();
                    x = tx = row.x();
                    z = tz = row.z();
                    steps = 0;
                }
                previous = row.tick();
                if ((row.tick() - first) % BotLegsReplayTest.SENT == 0) {
                    tx = row.x();
                    tz = row.z();
                    steps = BotLegsReplayTest.SENT;
                }
                s.xo = x;
                s.zo = z;
                if (steps > 0) {
                    x += (tx - x) / steps;
                    z += (tz - z) / steps;
                    steps--;
                }
                s.x = s.positionX = x;
                s.z = s.positionZ = z;
                s.tickCount = (int) row.tick();
                s.id = row.id();
                s.yRot = s.yBodyRotO = s.yBodyRot = row.bodyYaw();
                s.headSent = s.yHeadRotO = s.yHeadRot = row.bodyYaw();
                s.onGround = true;
                s.maxHealth = s.health = 20F;
                compare(bits, old, key, s, row.pose(), row.tick(), 0F, false, path + ":" + count++, check);
            }
        }
        return count;
    }

    @Test
    void namesAndPoseValuesStayTheLoadersValues() throws ReflectiveOperationException {
        for (Field f : BotAnimatorBase.Names.class.getFields())
            assertEquals(BotClips.class.getField(f.getName()).get(null), f.get(null), f.getName());
        for (Field f : AiPoseBase.class.getFields())
            assertEquals(AiPose.class.getField(f.getName()).get(null), f.get(null), f.getName());
    }

    private static final class Bits {
        /**
         * fields the old tree has not, and what they are by default (Config.botStrafe): the legs turned from the body, a
         * clip's middle, the crouched ways
         */
        private static final Map<String, Object> SINCE = new HashMap<>(Map.of("steer", 0F, "steerVel", 0F, "steerBack", false, "middle", Float.NaN));
        static {
            SINCE.put("low", null);
        }
        private final Map<Class<?>, Field[]> fields = new HashMap<>();
        private final IdentityHashMap<Object, Object> recordings = new IdentityHashMap<>();

        static Object field(Object value, String name) throws ReflectiveOperationException {
            Field f = value.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(value);
        }

        private Field[] fields(Class<?> type) {
            return fields.computeIfAbsent(type, c -> {
                Field[] fs = Arrays.stream(c.getDeclaredFields()).filter(f -> !Modifier.isStatic(f.getModifiers()) && !f.isSynthetic())
                        .sorted(java.util.Comparator.comparing(Field::getName)).toArray(Field[]::new);
                for (Field f : fs) f.setAccessible(true);
                return fs;
            });
        }

        void same(Object a, Object b, String at) throws ReflectiveOperationException {
            if (a == b) return;
            assertTrue(a != null && b != null, at + ": null");
            if (a instanceof Float f) {
                assertEquals(Float.floatToIntBits(f), Float.floatToIntBits((Float) b), at);
            } else if (a instanceof Double d) {
                assertEquals(Double.doubleToLongBits(d), Double.doubleToLongBits((Double) b), at);
            } else if (a instanceof Number || a instanceof String || a instanceof Boolean) {
                assertEquals(a, b, at);
            } else if (a instanceof Enum<?> e) {
                assertEquals(e.name(), ((Enum<?>) b).name(), at);
            } else if (a.getClass().isArray()) {
                assertEquals(Array.getLength(a), Array.getLength(b), at);
                for (int i = 0; i < Array.getLength(a); i++) same(Array.get(a, i), Array.get(b, i), at + "[" + i + "]");
            } else if (a instanceof List<?> list) {
                List<?> other = (List<?>) b;
                assertEquals(list.size(), other.size(), at);
                for (int i = 0; i < list.size(); i++) same(list.get(i), other.get(i), at + "[" + i + "]");
            } else if (a instanceof Map<?, ?> map) {
                Map<?, ?> other = (Map<?, ?>) b;
                assertEquals(map.keySet(), other.keySet(), at);
                for (Object k : map.keySet()) same(map.get(k), other.get(k), at + "." + k);
            } else {
                String name = a.getClass().getSimpleName();
                boolean recording = name.equals("Move") || name.equals("BotClip");
                if (recording && recordings.get(a) == b) return;
                Field[] af = fields(a.getClass()), bf = fields(b.getClass());
                if (af.length < bf.length) {
                    for (Field f : bf) if (SINCE.containsKey(f.getName())) assertEquals(SINCE.get(f.getName()), f.get(b), at + "." + f.getName());
                    bf = Arrays.stream(bf).filter(f -> !SINCE.containsKey(f.getName())).toArray(Field[]::new);
                }
                assertEquals(af.length, bf.length, at);
                for (int i = 0; i < af.length; i++) {
                    assertEquals(af[i].getName(), bf[i].getName(), at);
                    same(af[i].get(a), bf[i].get(b), at + "." + af[i].getName());
                }
                if (recording) recordings.put(a, b);
            }
        }
    }
}
