package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

import acup.gunfeel.ammo.FlamerArc;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Настоящие frame/Shot/core; вместо мира — плоскость стены или попадание meet в моба. */
public class FireStreamJitterTest {
    private static final String ROOT = "acup.gunfeel.fire.";
    private static final String STREAM = "acup/gunfeel/fire/FireStream";
    private static final sun.misc.Unsafe U;
    static {
        try {
            Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            U = (sun.misc.Unsafe) f.get(null);
        } catch (Exception e) { throw new ExceptionInInitializerError(e); }
    }
    public static long tick;
    public static double distance;
    public static boolean mob;
    public static boolean removeHits;
    private static boolean bypassTerminal;
    public static int impacts, clipHits, meetHits, contactPuffs;
    public static long time(Object level) { return tick; }
    public static void begin(double dt, float clock) { if (FireStreamProbe.capture != null) FireStreamProbe.capture.begin(dt); }
    public static boolean removed(Object e) { return removeHits; }
    public static boolean notEnded(Object e, float t) { return false; }
    public static net.minecraft.world.entity.Entity.RemovalReason reason(Object e) { return net.minecraft.world.entity.Entity.RemovalReason.KILLED; }
    public static net.minecraft.world.level.Level level(Object e) { return null; }
    public static int id(Object e) { return 1; }
    public static Vec3 muzzle(Object e, float partial) { return Vec3.ZERO; }
    public static Object fluid(Object level, Object pos) { return null; }
    public static boolean water(Object state, Object tag) { return false; }
    public static void impact(double x, double y, double z) { impacts++; }
    public static void puffAt(double x, double y, double z) { if (Math.abs(z - distance) <= 0.1) contactPuffs++; }
    public static double ground(Object level, double x, double y, double z, Object e) { return y - 3; }
    public static BlockHitResult clip(Object level, Vec3 a, Vec3 b) {
        if (!mob && a.z < distance && b.z >= distance) {
            clipHits++;
            Vec3 p = a.lerp(b, (distance - a.z) / (b.z - a.z));
            return new BlockHitResult(p, Direction.NORTH, BlockPos.containing(p), false);
        }
        return BlockHitResult.miss(b, Direction.NORTH, BlockPos.containing(b));
    }
    public static Vec3 meet(Object level, Vec3 a, Vec3 b, boolean first, int owner, Object shot) {
        if (mob && a.z < distance && b.z >= distance) {
            meetHits++;
            return a.lerp(b, (distance - a.z) / (b.z - a.z));
        }
        return null;
    }

    private static void put(Object o, String name, Object v) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(o, v);
    }
    private static Object get(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }
    private static void body(MethodNode m, AbstractInsnNode... code) {
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        m.localVariables = null;
        for (var insn : code) m.instructions.add(insn);
    }
    private static byte[] instrument(String name) throws Exception {
        ClassNode n = new ClassNode();
        try (var in = FireStreamJitterTest.class.getResourceAsStream("/" + name.replace('.', '/') + ".class")) {
            new ClassReader(in).accept(n, 0);
        }
        String probe = FireStreamJitterTest.class.getName().replace('.', '/');
        if (name.equals(ROOT + "VoxelFire")) {
            for (var m : n.methods) {
                if (m.name.equals("<clinit>")) {
                    body(m, new TypeInsnNode(Opcodes.NEW, "acup/gunfeel/fire/CpuCubes"), new InsnNode(Opcodes.DUP),
                            new LdcInsnNode(100000), new InsnNode(Opcodes.ICONST_0),
                            new MethodInsnNode(Opcodes.INVOKESPECIAL, "acup/gunfeel/fire/CpuCubes", "<init>", "(II)V", false),
                            new FieldInsnNode(Opcodes.PUTSTATIC, n.name, "SIM", "Lacup/gunfeel/fire/FireCubeSim;"),
                            new TypeInsnNode(Opcodes.NEW, "acup/gunfeel/fire/VoxelFire$Rng"), new InsnNode(Opcodes.DUP), new LdcInsnNode(0x5EEDL),
                            new MethodInsnNode(Opcodes.INVOKESPECIAL, "acup/gunfeel/fire/VoxelFire$Rng", "<init>", "(J)V", false),
                            new FieldInsnNode(Opcodes.PUTSTATIC, n.name, "RNG", "Lacup/gunfeel/fire/VoxelFire$Rng;"), new InsnNode(Opcodes.RETURN));
                } else if (m.name.equals("sky")) body(m, new InsnNode(Opcodes.FCONST_0), new InsnNode(Opcodes.FRETURN));
                else if (m.name.equals("density")) body(m, new InsnNode(Opcodes.FCONST_1), new InsnNode(Opcodes.FRETURN));
                else if (m.name.equals("fed")) body(m, new InsnNode(Opcodes.RETURN));
                else if (m.name.equals("impact")) body(m, new VarInsnNode(Opcodes.DLOAD, 0), new VarInsnNode(Opcodes.DLOAD, 2),
                        new VarInsnNode(Opcodes.DLOAD, 4), new MethodInsnNode(Opcodes.INVOKESTATIC, probe, "impact", "(DDD)V", false), new InsnNode(Opcodes.RETURN));
                else if (m.name.equals("faceBottom")) body(m, new InsnNode(Opcodes.DCONST_0), new InsnNode(Opcodes.DRETURN));
            }
        }
        if (name.equals(ROOT + "FireStream") || name.startsWith(ROOT + "FireStream$")) for (var m : n.methods) {
            if (m.name.equals("spots")) { body(m, new InsnNode(Opcodes.RETURN)); continue; }
            if (m.name.equals("puff")) {
                var observe = new InsnList();
                observe.add(new VarInsnNode(Opcodes.DLOAD, 0)); observe.add(new VarInsnNode(Opcodes.DLOAD, 2)); observe.add(new VarInsnNode(Opcodes.DLOAD, 4));
                observe.add(new MethodInsnNode(Opcodes.INVOKESTATIC, probe, "puffAt", "(DDD)V", false));
                m.instructions.insert(observe);
            }
            for (var insn : m.instructions.toArray()) {
                if (insn instanceof FieldInsnNode f && f.owner.equals("acup/gunfeel/ParticleStandHooks") && f.name.equals("ON")) {
                    m.instructions.set(insn, new InsnNode(Opcodes.ICONST_1));
                    continue;
                }
                if (!(insn instanceof MethodInsnNode c)) continue;
                if (c.owner.equals("acup/gunfeel/fire/FireStreamProbe") && c.name.equals("begin")) {
                    c.owner = probe;
                } else if (bypassTerminal && c.owner.equals(STREAM + "$Shot") && c.name.equals("ended")) {
                    c.setOpcode(Opcodes.INVOKESTATIC); c.owner = probe; c.name = "notEnded"; c.desc = "(Ljava/lang/Object;F)Z";
                } else if (c.owner.equals("net/minecraft/world/level/ClipContext") && c.name.equals("<init>") && c.desc.endsWith("Lnet/minecraft/world/entity/Entity;)V")) {
                    m.instructions.insertBefore(c, new InsnNode(Opcodes.POP));
                    m.instructions.insertBefore(c, new MethodInsnNode(Opcodes.INVOKESTATIC, "net/minecraft/world/phys/shapes/CollisionContext", "empty", "()Lnet/minecraft/world/phys/shapes/CollisionContext;", true));
                    c.desc = c.desc.replace("Lnet/minecraft/world/entity/Entity;", "Lnet/minecraft/world/phys/shapes/CollisionContext;");
                } else if (c.owner.equals("net/minecraft/client/multiplayer/ClientLevel") && c.name.equals("getGameTime")) {
                    c.setOpcode(Opcodes.INVOKESTATIC); c.owner = probe; c.name = "time"; c.desc = "(Ljava/lang/Object;)J";
                } else if (c.name.equals("getFluidState") && c.owner.equals("net/minecraft/client/multiplayer/ClientLevel")) {
                    c.setOpcode(Opcodes.INVOKESTATIC); c.owner = probe; c.name = "fluid"; c.desc = "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";
                } else if (c.owner.equals("net/minecraft/world/level/material/FluidState") && c.name.equals("is")) {
                    c.setOpcode(Opcodes.INVOKESTATIC); c.owner = probe; c.name = "water"; c.desc = "(Ljava/lang/Object;Ljava/lang/Object;)Z";
                } else if (c.owner.equals("acup/gunfeel/PassableClip") && c.name.equals("clip")) {
                    c.owner = probe; c.desc = "(Ljava/lang/Object;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/BlockHitResult;";
                } else if (c.owner.equals(STREAM) && c.name.equals("meet")) {
                    c.owner = probe; c.desc = "(Ljava/lang/Object;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;ZILjava/lang/Object;)Lnet/minecraft/world/phys/Vec3;";
                } else if (c.owner.equals(STREAM) && c.name.equals("muzzle")) {
                    c.owner = probe; c.desc = "(Ljava/lang/Object;F)Lnet/minecraft/world/phys/Vec3;";
                } else if (c.owner.equals(STREAM) && c.name.equals("ground")) {
                    c.owner = probe; c.desc = "(Ljava/lang/Object;DDDLjava/lang/Object;)D";
                } else if (c.owner.equals("com/hbm/entity/projectile/EntityBulletBaseMK4") && List.of("isRemoved", "level", "getId", "getRemovalReason").contains(c.name)) {
                    c.setOpcode(Opcodes.INVOKESTATIC); c.owner = probe;
                    switch (c.name) {
                        case "isRemoved" -> { c.name = "removed"; c.desc = "(Ljava/lang/Object;)Z"; }
                        case "level" -> c.desc = "(Ljava/lang/Object;)Lnet/minecraft/world/level/Level;";
                        case "getRemovalReason" -> { c.name = "reason"; c.desc = "(Ljava/lang/Object;)Lnet/minecraft/world/entity/Entity$RemovalReason;"; }
                        default -> { c.name = "id"; c.desc = "(Ljava/lang/Object;)I"; }
                    }
                }
            }
        }
        if (name.equals(ROOT + "FireLight")) for (var m : n.methods) if (m.name.equals("candidate")) body(m, new InsnNode(Opcodes.RETURN));
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        n.accept(w);
        return w.toByteArray();
    }
    private static ClassLoader loader() {
        return new ClassLoader(FireStreamJitterTest.class.getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.startsWith(ROOT) || name.startsWith(ROOT + "FireStreamProbe") || name.startsWith(ROOT + "FireStreamJitterTest")) return super.loadClass(name, resolve);
                Class<?> c = findLoadedClass(name);
                if (c == null) try {
                    byte[] bytes = instrument(name);
                    c = defineClass(name, bytes, 0, bytes.length);
                } catch (Exception e) { throw new ClassNotFoundException(name, e); }
                if (resolve) resolveClass(c);
                return c;
            }
        };
    }
    private record Fuel(double speed, double gravity, int life) { }
    /** Числа из реальной фабрики NTM без её инициализации (реестрам нужен Minecraft). */
    private static Fuel fuel(int fuel) throws Exception {
        if (fuel == FireStream.GAS) return new Fuel(FlamerArc.GAS_SPEED, 0, FlamerArc.GAS_LIFE);
        ClassNode n = new ClassNode();
        try (var in = FireStreamJitterTest.class.getResourceAsStream("/com/hbm/items/weapon/sedna/factory/XFactoryFlamer.class")) { new ClassReader(in).accept(n, 0); }
        double speed = Double.NaN, gravity = Double.NaN;
        int life = 0;
        for (var m : n.methods) for (var i : m.instructions) {
            if (i instanceof MethodInsnNode c && c.owner.endsWith("/BulletConfig")) {
                var p = c.getPrevious();
                while (p != null && p.getOpcode() < 0) p = p.getPrevious();
                double v = p instanceof LdcInsnNode l && l.cst instanceof Number num ? num.doubleValue()
                        : p instanceof IntInsnNode k ? k.operand : p.getOpcode() == Opcodes.FCONST_1 ? 1 : p.getOpcode() == Opcodes.DCONST_0 ? 0 : Double.NaN;
                if (c.name.equals("setVel")) speed = v;
                if (c.name.equals("setGrav")) gravity = v;
                if (c.name.equals("setLife")) life = (int) v;
            }
            if (i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTSTATIC && f.name.equals("flame_napalm") && Double.isFinite(speed) && Double.isFinite(gravity) && life > 0) return new Fuel(speed, gravity, life);
        }
        throw new AssertionError("Не найдена конфигурация напалма NTM");
    }
    private record Result(FireStreamProbe.Summary summary, int impacts, int clips, int meets) { }
    private static Result simulate(int fuel, int fps, double wall, boolean targetMob, int delay) throws Throwable {
        distance = wall;
        mob = targetMob;
        impacts = clipHits = meetHits = contactPuffs = 0;
        Fuel cfg = fuel(fuel);
        assertTrue(Double.isFinite(cfg.speed) && Double.isFinite(cfg.gravity) && cfg.life > 0, cfg.toString());
        ClassLoader loader = loader();
        Class<?> stream = loader.loadClass(ROOT + "FireStream"), shot = loader.loadClass(ROOT + "FireStream$Shot");
        Field sf = stream.getDeclaredField("SHOTS"); sf.setAccessible(true);
        @SuppressWarnings("unchecked") var shots = (Int2ObjectOpenHashMap<Object>) sf.get(null);
        var frame = stream.getDeclaredMethod("frame", net.minecraft.client.multiplayer.ClientLevel.class, float.class, float.class, boolean.class);
        frame.setAccessible(true);
        var cap = new FireStreamProbe.Capture();
        cap.geometry(0, 0, 0, 0, 0, 1, Double.isFinite(wall) ? wall : simulateForDensityLength);
        FireStreamProbe.capture = cap;
        int emitted = -1;
        try {
            // 2 секунды измерения после заполнения струи; сервер присылает новую пулю раз в тик.
            for (int k = 0; k < 3 * fps; k++) {
                double t = k * 20.0 / fps;
                tick = (long) Math.floor(t + 1e-7);
                while (emitted < tick) {
                    emitted++;
                    Object s = U.allocateInstance(shot);
                    put(s, "fuel", fuel); put(s, "mult", cfg.speed); put(s, "grav", cfg.gravity);
                    put(s, "mx", 0.0); put(s, "mz", 1.0); put(s, "hz", 1.0); put(s, "aimed", true);
                    put(s, "born", (long) emitted); put(s, "owner", 10); put(s, "mob", -1);
                    put(s, "last", -1F); put(s, "wasX", Double.NaN); put(s, "seed", emitted * 0x9E3779B97F4A7C15L + 1);
                    put(s, "qSteps", -1); put(s, "qEnd", Float.MAX_VALUE);
                    double start = Math.min(cfg.speed * (1 + delay), wall);
                    double[] path = new double[3 * (cfg.life + 1)]; path[2] = start;
                    put(s, "path", path); put(s, "pz", start); put(s, "sz", start);
                    put(s, "lead", delay);
                    if (start >= wall) {
                        put(s, "over", true);
                        Vec3 end = new Vec3(0, 0, cfg.speed * (1 + delay));
                        if (targetMob) put(s, "mobAt", meet(null, Vec3.ZERO, end, true, 10, s));
                        else put(s, "hit", clip(null, Vec3.ZERO, end));
                    }
                    shots.put(emitted, s);
                }
                try { frame.invoke(null, null, 1F / fps, (float) (t - tick), true); }
                catch (InvocationTargetException e) { throw e.getCause(); }
                if (k < fps) cap.frames.clear();
            }
            if (!bypassTerminal && Double.isFinite(wall)) assertTrue(contactPuffs > 0, "Нет брызг/огня у точки удара " + wall + "/" + targetMob);
            return new Result(cap.summary(), impacts, clipHits, meetHits);
        } finally { FireStreamProbe.capture = null; }
    }

    @Test void jitterAndNearHits() throws Throwable {
        List<String> rows = new ArrayList<>();
        rows.add("fuel\tfps\ttarget\t" + FireStreamProbe.HEADER.substring(FireStreamProbe.HEADER.indexOf("frames")) + "\timpacts\tclip_hits\tmeet_hits");
        List<String> failures = new ArrayList<>();
        for (int fuel : new int[] {FireStream.GAS, FireStream.NAPALM}) for (int fps : new int[] {60, 144}) {
            Result open = simulate(fuel, fps, Double.POSITIVE_INFINITY, false, 0);
            row(rows, fuel, fps, "air", open);
            if (open.summary.teleportPercent() > 0) failures.add("Телепорты " + fuel + "/" + fps + ": " + open.summary.teleportPercent());
            double beforeGap = fuel == FireStream.GAS ? (fps == 60 ? 0.105451 : 0.105065) : (fps == 60 ? 0.106044 : 0.106215);
            double beforeCv = fuel == FireStream.GAS ? (fps == 60 ? 0.250598 : 0.251398) : (fps == 60 ? 0.256166 : 0.252282);
            double beforeL1 = fuel == FireStream.GAS ? (fps == 60 ? 0.259992 : 0.251830) : (fps == 60 ? 0.262624 : 0.250308);
            if (open.summary.gapP95() > beforeGap + 0.05) failures.add("Разрыв у дула " + fuel + "/" + fps + ": " + open.summary.gapP95());
            if (open.summary.cv() > beforeCv * 1.1) failures.add("CV " + fuel + "/" + fps + ": " + open.summary.cv());
            if (open.summary.l1() > beforeL1) failures.add("L1 " + fuel + "/" + fps + ": " + open.summary.l1());
            double[] distances = fuel == FireStream.GAS ? new double[] {0.5, 1, 2, 2.49, 2.5, 2.51, 3, 4, 5}
                    : new double[] {0.5, 0.99, 1, 1.01, 2, 3, 4, 5};
            for (double d : distances) {
                Result near = simulate(fuel, fps, d, false, 0);
                row(rows, fuel, fps, "wall" + d, near);
                if (near.summary.teleportPercent() > 0) failures.add("Телепорты у стены " + fuel + "/" + fps + "/" + d);
                if (near.impacts == 0 || near.clips == 0) failures.add("Не проверено попадание в стену " + d);
                // Тот же открытый поток, измеренный лишь в цилиндре длины d.
                double density = openDensity(fuel, fps, d);
                if (near.summary.corePerBlock() < density * 0.7) failures.add("Стена " + fuel + "/" + fps + "/" + d + ": " + near.summary.corePerBlock() + " < " + density * 0.7);
            }
            Result atMob = simulate(fuel, fps, 1, true, 0);
            row(rows, fuel, fps, "mob1", atMob);
            if (atMob.impacts == 0 || atMob.meets == 0) failures.add("Не проверено попадание в моба");
            if (atMob.summary.corePerBlock() < openDensity(fuel, fps, 1) * 0.7) failures.add("Моб " + fuel + "/" + fps + ": пусто");
        }
        Path out = Path.of("notes/stream-jitter"); Files.createDirectories(out);
        Files.write(out.resolve("metrics.tsv"), rows);
        rows.forEach(System.out::println);
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }
    private static double openDensity(int fuel, int fps, double length) throws Throwable {
        // Сохраняем кадры открытого потока, не подменяя core эталонной формулой.
        simulateForDensityLength = length;
        try { return simulate(fuel, fps, Double.POSITIVE_INFINITY, false, 0).summary.corePerBlock(); }
        finally { simulateForDensityLength = 8; }
    }
    private static double simulateForDensityLength = 8;
    @Test void packetsOneAndTwoTicksLateKeepTheirCubesAndMuzzle() throws Throwable {
        for (int fuel : new int[] {FireStream.GAS, FireStream.NAPALM}) for (int fps : new int[] {60, 144})
            for (int delay : new int[] {1, 2}) {
                Result r = simulate(fuel, fps, Double.POSITIVE_INFINITY, false, delay);
                assertEquals(0, r.summary.teleportPercent(), fuel + "/" + fps + "/" + delay);
                assertTrue(r.summary.gapP95() < 0.16, r.summary.toString());
            }
    }
    @Test void removedBulletStillFeedsCloseWallAndMob() throws Throwable {
        removeHits = true;
        try {
            for (int fuel : new int[] {FireStream.GAS, FireStream.NAPALM}) for (boolean mob : new boolean[] {false, true}) {
                Result r = simulate(fuel, 60, 1, mob, 0);
                assertTrue(r.summary.corePerBlock() >= 6.3, r.toString());
                assertTrue(r.impacts > 0, "Попадание должно оставить огонь у цели");
            }
        } finally { removeHits = false; }
    }
    @Test void metricsUseAdjacentIdsAndEndpointSpeedAndCountEmptyFrames() {
        var c = new FireStreamProbe.Capture();
        c.geometry(0, 0, 0, 0, 0, 1, 1);
        c.begin(0.1); c.bullet(1); c.cube(1, 0, false, 0, 0, 0, 1, 2); c.end();
        c.begin(0.1); c.cube(1, 0, false, 0, 0, 0.25, 1, 2); c.end();
        assertEquals(0, FireStreamProbe.measure(c.frames.get(0), c.frames.get(1)).teleports());
        c.begin(0.1); c.bullet(2); c.cube(1, 0, false, 0, 0, 0.51, 1, 2); c.end();
        var m = FireStreamProbe.measure(c.frames.get(1), c.frames.get(2));
        assertEquals(1, m.teleports()); assertEquals(1, m.shared());
        assertEquals(100, c.summary().newBulletTeleportPercent());
        c.begin(0.1); c.end();
        assertTrue(Double.isInfinite(c.summary().gapMax()), "Пустой кадр не скрывается из разрыва");
        assertEquals(0, FireStreamProbe.measure(c.frames.get(0), c.frames.get(2)).shared());
    }
    @Test void muzzleCubesSurviveTheActualEyeCutoff() {
        FireCubes c = new FireCubes(8);
        c.spawn(0, 0, 0.05, 0, 0, 0, 1, -1, FireCubes.FIRE, 0, 0, 0, 0.2F);
        var glow = org.lwjgl.system.MemoryUtil.memAlloc(8 * FireCubeSim.STRIDE);
        var dark = org.lwjgl.system.MemoryUtil.memAlloc(8 * FireCubeSim.STRIDE);
        try {
            // Глаз на блок позади дула: реальный near=0.35 не отсекает даже первый кубик.
            assertEquals(1, c.write(glow, dark, 0, 0, -1, 0, 0, 1, CpuCubes.NEAR) & 0xffffffffL);
        } finally { org.lwjgl.system.MemoryUtil.memFree(glow); org.lwjgl.system.MemoryUtil.memFree(dark); }
    }
    @Test void clippingAloneDoesNotEmptyTheMuzzleToWallBridge() throws Throwable {
        // Диагностическое вмешательство только в фильтр ended, все clip/qEnd/free/room остаются настоящими.
        bypassTerminal = true;
        try {
            for (int fuel : new int[] {FireStream.GAS, FireStream.NAPALM}) {
                Result r = simulate(fuel, 60, 1, false, 0);
                assertTrue(r.summary.corePerBlock() >= 6.3, r.toString());
                assertTrue(r.clips > 0, "Стена действительно обрезала путь");
            }
        } finally { bypassTerminal = false; }
    }
    @Test void actualViewTestIncludesTheWholeCloseBridge() throws Exception {
        Class<?> voxel = loader().loadClass(ROOT + "VoxelFire");
        var view = voxel.getDeclaredMethod("inView", double.class, double.class, double.class, double.class);
        view.setAccessible(true);
        for (double d : new double[] {0, 0.5, 1, 2, 3}) assertEquals(true, view.invoke(null, 0.0, 0.0, d, 0.5));
    }
    private static void row(List<String> rows, int fuel, int fps, String target, Result r) {
        rows.add((fuel == FireStream.GAS ? "газ" : "напалм") + "\t" + fps + "\t" + target + "\t" + r.summary.tsv() + "\t" + r.impacts + "\t" + r.clips + "\t" + r.meets);
    }
}
