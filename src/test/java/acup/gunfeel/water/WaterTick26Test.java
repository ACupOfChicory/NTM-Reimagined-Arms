package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;
import static acup.gunfeel.water.WaterImpact26Test.*;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.*;

// WaterTick is typed hooks over core's WaterTickBase: the same game reads in the same order as the class at ce2e92b,
// through the ports (NtmBullets: DamageCap.Reads, WaterShots: WaterBlast.Reads)
class WaterTick26Test {
    static final String B = "acup/gunfeel/water/WaterTickBase.", T = "acup/gunfeel/water/WaterTick.",
            R = "acup/gunfeel/water/LiquidPath$Result.", M = "com/hbm/entity/projectile/BulletBaseMK4Entity.",
            V = "net/minecraft/world/phys/Vec3.";

    @Test void extendsTheBase() {
        assertEquals(WaterTickBase.class, WaterTick.class.getSuperclass());
        assertEquals(WaterTickBase.SINK, WaterTick.SINK);
        assertEquals(WaterTick.seed(5, 2), WaterTickBase.seed(5, 2));
    }

    @Test void flatReadsAsBefore() throws Exception {
        assertEquals(List.of(V + "x:D", V + "z:D", T + "flatLength(DD)D", V + "x:D", V + "z:D",
                V + "<init>(DDD)V"), accesses(method(node(WaterTick.class), "flat")));
    }

    // ---- the tick through the base: every hook's game reads and core reads, in order, as the old class had them

    static final String BASE = "acup/gunfeel/water/WaterTickBase", TICK = "acup/gunfeel/water/WaterTick";
    // the base's own steps, followed into (the version's facades call them; the old class called its own)
    static final Set<String> STEPS = Set.of("pathOf", "sinksOf", "sinkOf", "blocksOf", "surfaceFuze", "surfaceHitOf", "cutAt",
            "mobsToOf", "kAt", "endOf", "sinks", "sink", "fuze", "cut", "surfaceHit");

    static ClassNode cls(String internal) throws Exception {
        try (var in = WaterTick26Test.class.getResourceAsStream("/" + internal + ".class")) {
            assertNotNull(in, internal);
            return node(in.readAllBytes());
        }
    }

    static MethodNode exact(ClassNode n, String name, String desc) {
        return n.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc)).findFirst().orElseThrow(() -> new AssertionError(n.name + "." + name + desc));
    }

    // a method's accesses with the base's steps and the ports followed into (NtmBullets: DamageCap.Reads, WaterShots:
    // WaterBlast.Reads), the old path's trace into WaterPath; one name for what is the same read under two owners. A
    // core point's and a core event's own fields (records, final, nothing else read) are left out: the base takes them
    // into locals where the old class read them in an argument list
    static void chain(ClassNode own, MethodNode m, List<String> out) throws Exception {
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode x) {
                if ((x.owner.equals(BASE) || x.owner.equals(TICK)) && STEPS.contains(x.name)) {
                    ClassNode c = x.owner.equals(own.name) ? own : cls(x.owner);
                    MethodNode t = c.methods.stream().filter(k -> k.name.equals(x.name) && k.desc.equals(x.desc)).findFirst().orElse(null);
                    if (t == null && x.owner.equals(TICK)) t = exact(cls(BASE), x.name, x.desc); // inherited
                    chain(t == null ? own : c, t, out);
                } else if (x.owner.equals("acup/gunfeel/host/NtmBullets")) {
                    chain(own, exact(cls("acup/gunfeel/DamageCap$Reads"), x.name, x.desc), out);
                } else if (x.owner.equals("acup/gunfeel/host/WaterShots")) {
                    chain(own, exact(cls("acup/gunfeel/water/WaterBlast$Reads"), x.name, x.desc), out);
                } else if (x.owner.equals("acup/gunfeel/water/WaterPath") && x.name.equals("trace")) {
                    chain(own, exact(cls(x.owner), x.name, x.desc), out);
                } else if (!x.owner.equals("acup/gunfeel/Vec3d") && !x.owner.equals("acup/gunfeel/water/LiquidEvents$Hit"))
                    out.add(same(x.owner, x.name + x.desc));
            } else if (i instanceof FieldInsnNode x) {
                if (!x.owner.equals(BASE + "$Ports")) out.add(same(x.owner, x.name + ":" + x.desc));
            } else if (i instanceof InvokeDynamicInsnNode x) out.add("indy " + x.name + x.desc.replace("Lacup/gunfeel/water/WaterPath$Result;", "Lacup/gunfeel/water/LiquidPath$Result;"));
            else if (i instanceof TypeInsnNode x && i.getOpcode() == org.objectweb.asm.Opcodes.NEW) out.add("new " + x.desc);
        }
    }

    static String same(String owner, String what) {
        // the receiver's static type is the bullet's, the hit's, the bullet's water state's: the same virtual call
        String o = switch (owner) {
            case "net/minecraft/world/entity/Entity", "com/hbm/entity/projectile/BulletBaseMK4Entity" -> "E";
            case "net/minecraft/world/phys/HitResult", "net/minecraft/world/phys/BlockHitResult" -> "H";
            case "acup/gunfeel/water/WaterBullet", "acup/gunfeel/water/LiquidBullet" -> "W";
            case BASE, TICK -> "B";
            default -> owner;
        };
        // the old Vecs.mc(Vec3d) is new Vec3(x, y, z) of its fields; the port's point is the same Vec3
        if (owner.equals("acup/gunfeel/Vecs") && what.startsWith("mc(")) return "Vecs.mc";
        return o + "." + what;
    }

    static List<String> chainOf(ClassNode c, String hook) throws Exception {
        List<String> out = new ArrayList<>();
        chain(c, method(c, hook), out);
        return out;
    }

    // what the new chain makes of the old reads where the base works on core's points and the facade unpacks
    static List<String> normalized(List<String> a) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < a.size(); i++) {
            String s = a.get(i);
            // Vecs.mc(v) = new Vec3(v.x(), v.y(), v.z()): the port takes the three numbers and makes the same Vec3
            if (s.equals("Vecs.mc")) {
                out.add("new net/minecraft/world/phys/Vec3");
                out.add(V + "<init>(DDD)V");
                continue;
            }
            out.add(s);
        }
        return out;
    }

    static final Map<String, String> CHAINS = new TreeMap<>(Map.of(
            "blocks", "7451b50c21c2f4042848280f7ff6a7924f32cebdc00c0f7a85ca13e326ba9519",
            "end", "7f838c230693c378e05d052fcea862a19dca27f3fd4c389d321fcf6807adfd9e",
            "k", "c56dbce6f2684194813344f1f0f64445a03f6aae87b480ca4ffb55b211b76ebf",
            "mobsTo", "dacba7c4af91091a83c37cb6e6af18790bdbdb93a55a49ee59ceb643a8dac25d",
            "path", "6343802d41a638b5eaf8e5de2217a3f04f257ccf8dfa7d2ed37974eca066edd3",
            "sinks", "c271ec4511b7af5206f7a1cbf4cefbf6ee1c6eb0ed5e9bd8c5471debeb75194c",
            "surfaceHit", "10c86515ed1573219c118b9634fa5cb33d3be1c352e366864df3d50701335040"));

    // WATER_TICK_BEFORE (the class compiled at ce2e92b): each hook's chain against the old method's, read for read
    @Test void chainsAsBefore() throws Exception {
        ClassNode n = node(WaterTick.class);
        Map<String, String> actual = new TreeMap<>();
        for (String m : CHAINS.keySet()) actual.put(m, hash(String.join("\n", normalized(chainOf(n, m)))));
        String before = System.getenv("WATER_TICK_BEFORE");
        if (before != null) {
            ClassNode old = node(java.nio.file.Files.readAllBytes(java.nio.file.Path.of(before)));
            for (String m : CHAINS.keySet()) {
                List<String> was = normalized(chainOf(old, m)), now = normalized(chainOf(n, m));
                if (m.equals("mobsTo")) {
                    // the facade reads to.x, to.y, to.z before the base; the old read them last, after the same checks
                    List<String> xyz = List.of(V + "x:D", V + "y:D", V + "z:D");
                    assertEquals(xyz, now.subList(0, 3), m);
                    now = new ArrayList<>(now.subList(3, now.size()));
                    int at = Collections.indexOfSubList(was, xyz);
                    assertTrue(at > 0, was.toString());
                    was = new ArrayList<>(was);
                    for (int k = 0; k < 3; k++) was.remove(at);
                    // and fails on a null `to` where the old read of to.x did
                    now.remove("new java/lang/NullPointerException");
                    now.remove("java/lang/NullPointerException.<init>(Ljava/lang/String;)V");
                }
                if (m.equals("end")) {
                    // damage *= m: the base works the factor out (core's numbers, nothing read) before the port reads
                    // the field; the old read the field first. The same float product: WaterTickBaseTest.damageCompoundAsBefore
                    int at = Collections.indexOfSubList(now, List.of("B.damageMult(DD)F", "E.damage:F", "E.damage:F"));
                    assertTrue(at > 0, now.toString());
                    now = new ArrayList<>(now);
                    now.set(at, "E.damage:F");
                    now.set(at + 1, "B.damageMult(DD)F");
                }
                assertEquals(String.join("\n", was), String.join("\n", now), m);
            }
        }
        assertEquals(CHAINS, actual);
    }

    // every method's instructions, pinned: a change shows here
    @Test void instructionsPinned() throws Exception {
        Map<String, String> actual = new TreeMap<>();
        for (Class<?> c : List.of(WaterTick.class, WaterTickBase.class)) {
            ClassNode n = node(c);
            for (MethodNode m : n.methods)
                if (!m.name.startsWith("lambda$") && !m.name.equals("<init>") && !m.name.equals("<clinit>"))
                    actual.put(c.getSimpleName() + "." + m.name + m.desc, hash(instructions(m)));
        }
        assertEquals(PINS, actual);
    }

    static final Map<String, String> PINS = new TreeMap<>(Map.ofEntries(
            Map.entry("WaterTick.blocks(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/phys/BlockHitResult;",
                    "73e40b56d0fb82c7a4b90acd0026cf3b6e9f8662c3ee085bc52e86365a9045fe"),
            Map.entry("WaterTick.end(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;)V",
                    "63c7885087deaa25463b3bd540d2ed119e6e286ab84d4b5a94af35f4d9077a24"),
            Map.entry("WaterTick.flat(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
                    "6a49e3d3a68aeac5a1e42731f827b175b1dea13ea61b7942a5b1f6d690db2796"),
            Map.entry("WaterTick.k(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)F",
                    "b53c85817e9573e8afaed6ef16ae90e06f854cb7ccbecfc174448e155e6ae162"),
            Map.entry("WaterTick.mobsTo(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
                    "34fe8cae7360b5b11d5848f8d5c560d9f088a3b62deb9532374627de5951043e"),
            Map.entry("WaterTick.path(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
                    "fd66ff27b603d190b1e5a37406d62802e67eb0f4228ffbce72284a703b8bac53"),
            Map.entry("WaterTick.sinks(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;)Z",
                    "2c998c2561ae7c67077b786339d374a979e52ec2b2f6be47771e820b003077c2"),
            Map.entry("WaterTick.surfaceHit(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/HitResult;)Z",
                    "3947aff74f78dee11519dea0535bf1eb9853c4813fb0444e9c7bf37c8c57cc2e"),
            Map.entry("WaterTickBase.before(DD)Z",
                    "f2fc4f135f0f794a43c8c15ed743d61a2ffb24a40a858f729d36f55077b0b169"),
            Map.entry("WaterTickBase.blocksOf(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
                    "ab4c1545dba27d802aa2c1327fe21cb9e6ad9911402e3581f998166e0d87c77f"),
            Map.entry("WaterTickBase.blocksOf(Ljava/lang/Object;Ljava/lang/Object;Lacup/gunfeel/host/NtmBullets;Lacup/gunfeel/host/WaterShots;)Ljava/lang/Object;",
                    "e3aab3530afe5f4bfc0ee83477d7321d6ff48ca3b87538852eec717e96a80bbf"),
            Map.entry("WaterTickBase.cutAt(Lacup/gunfeel/water/LiquidPath$Result;Ljava/lang/Object;ZLacup/gunfeel/host/WaterShots;)V",
                    "7e39fbca4ecc5c098157945800230f86e38033d73759163ad5c7d3a2b017aed1"),
            Map.entry("WaterTickBase.damageMult(DD)F",
                    "f0241e69299107dc5d02358c623069672935ba521d9f17d1217626b769ce0da8"),
            Map.entry("WaterTickBase.distanceToSqr(DDDLacup/gunfeel/Vec3d;)D",
                    "a0688584a7b857498392348f5ba2b4d526a71578f02799340b4d29cefca6dee9"),
            Map.entry("WaterTickBase.endOf(Ljava/lang/Object;)V",
                    "89d0907770a71b4f92e977a129bba878a46564ec57765e869ea24ccea46c2fc2"),
            Map.entry("WaterTickBase.endOf(Ljava/lang/Object;Lacup/gunfeel/host/NtmBullets;Lacup/gunfeel/host/WaterShots;)V",
                    "2eeffec489fcd0421585c57182b8315f44d87a093f0427d1511c27c0556fc7e9"),
            Map.entry("WaterTickBase.flatLength(DD)D",
                    "6ce981e245192f5616c67e3da892c3a581e852bd9488ed1bc10cbe8c252d29cf"),
            Map.entry("WaterTickBase.inPath(D)Z",
                    "32416b6d6010594276a412b224b4dbeda08f54409cd18060ccae3daeaaa80c3e"),
            Map.entry("WaterTickBase.kAt(Ljava/lang/Object;Ljava/lang/Object;)F",
                    "40cefefbd56b6f2925bbfd533605d11d5ea9c6a789a59300df6eed8cdea86195"),
            Map.entry("WaterTickBase.kAt(Ljava/lang/Object;Ljava/lang/Object;Lacup/gunfeel/host/WaterShots;)F",
                    "6459eee5b84cc0f9399364f5d0fef9f8a042fe7d0fda128857ec8f5622e80509"),
            Map.entry("WaterTickBase.kOf(DD)F",
                    "6046ef3531aeb695300c5948388f62ffcbf88893b88196591c44dd0d325e8619"),
            Map.entry("WaterTickBase.mobsToOf(Ljava/lang/Object;DDDLjava/lang/Object;)Ljava/lang/Object;",
                    "b6a68ffca8a85ccb41910be3c6a09bf0dbffc86f07f6cdf42a054e02d68fcc8f"),
            Map.entry("WaterTickBase.pathOf(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
                    "b1f73574b07af287b8845d8d50a3067e46c17af56bd6fe214b72cc21f77387aa"),
            Map.entry("WaterTickBase.pathOf(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Lacup/gunfeel/host/NtmBullets;Lacup/gunfeel/host/WaterShots;)Ljava/lang/Object;",
                    "271ef63dc49d25de5bd41c99ff4581c7c7937c5c4906cd1f8bec9d2d8e36c6ff"),
            Map.entry("WaterTickBase.seed(II)J",
                    "465d1d9dab54da1e1d5d9d0a82c519385ccdece3a53d8167c3f7cf7833cde39d"),
            Map.entry("WaterTickBase.sinkOf(Ljava/lang/Object;)V",
                    "f5de6fbc9e1d8d4575a5dbba3cfd6a9fe00fc9e0fd9a4fe948338393052e12cb"),
            Map.entry("WaterTickBase.sinkOf(Ljava/lang/Object;Lacup/gunfeel/host/NtmBullets;Lacup/gunfeel/BulletMotion;)V",
                    "0c576b8486cac33fbde6c68f57d09d08d7ed0164bd56194955a143c2aede853e"),
            Map.entry("WaterTickBase.sinkOf(Ljava/lang/Object;Lacup/gunfeel/host/NtmBullets;)V",
                    "8fafcf6c10d8b38bdfa4727cb7ee76a600ec3181a5efee26b1d16be53656a981"),
            Map.entry("WaterTickBase.sinkSpeed(D)D",
                    "c55a2447bca0d4877e4c47a1ce602e47d854f6e55bcde9815d1d5e1f2078abb3"),
            Map.entry("WaterTickBase.sinkVy(DD)D",
                    "79c6c362eb1635c92559e2dba82fc0d62f73d9d4404250a2434940f1380cc08e"),
            Map.entry("WaterTickBase.sinksOf(Ljava/lang/Object;)Z",
                    "3dfa28687ae0e5097fccd64b135b944cfe0a501687c85bea4208442bdb44d628"),
            Map.entry("WaterTickBase.sinksOf(Ljava/lang/Object;Lacup/gunfeel/host/NtmBullets;Lacup/gunfeel/host/WaterShots;)Z",
                    "3bde2fcfd0e752c3d19d5968c7c3cf36979dd4995dcb462b37401044d0721057"),
            Map.entry("WaterTickBase.surfaceFuze(Ljava/lang/Object;Lacup/gunfeel/water/LiquidPath$Result;Ljava/lang/Object;Lacup/gunfeel/host/NtmBullets;Lacup/gunfeel/host/WaterShots;)Ljava/lang/Object;",
                    "59295a25b59bd31f8a39f3318c716297bda8642cf2bfd7d40a4d42f54c4f3a59"),
            Map.entry("WaterTickBase.surfaceHitOf(Ljava/lang/Object;Ljava/lang/Object;)Z",
                    "42dfe608ddb37b32bfd66d705a0cdbc3ea8b64cc832c722e765d5ed3f9973027")));

    // the hooks stay on the typed methods, with their signatures
    @Test void hooksStay() throws Exception {
        ClassNode n = node(WaterTick.class);
        for (String m : List.of("path", "blocks", "mobsTo", "end"))
            assertTrue(method(n, m).invisibleAnnotations.stream().anyMatch(a -> a.desc.equals("Lacup/gunfeel/host/Hook;")
                    && Arrays.equals(new String[] {"Lacup/gunfeel/host/HookPoint;", "WATER_BULLET_TICK"}, (String[]) a.values.get(1))), m);
        Map<String, String> desc = new TreeMap<>();
        for (MethodNode m : n.methods) desc.put(m.name, m.desc);
        assertEquals("(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", desc.get("path"));
        assertEquals("(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)F", desc.get("k"));
        assertEquals("(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;)V", desc.get("end"));
    }
}
