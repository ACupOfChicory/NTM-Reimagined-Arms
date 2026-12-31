package acup.ntmarms.water;

import static org.junit.jupiter.api.Assertions.*;
import static acup.ntmarms.water.WaterImpact26Test.*;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.*;

// WaterTick is typed hooks over core's WaterTickBase: the same game reads in the same order as the class at ce2e92b,
// through the ports (NtmBullets: DamageCap.Reads, WaterShots: WaterBlast.Reads)
class WaterTick26Test {
    static final String B = "acup/ntmarms/water/WaterTickBase.", T = "acup/ntmarms/water/WaterTick.",
            R = "acup/ntmarms/water/LiquidPath$Result.", M = "com/hbm/entity/projectile/BulletBaseMK4Entity.",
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

    static final String BASE = "acup/ntmarms/water/WaterTickBase", TICK = "acup/ntmarms/water/WaterTick";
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
                } else if (x.owner.equals("acup/ntmarms/host/NtmBullets")) {
                    chain(own, exact(cls("acup/ntmarms/DamageCap$Reads"), x.name, x.desc), out);
                } else if (x.owner.equals("acup/ntmarms/host/WaterShots")) {
                    chain(own, exact(cls("acup/ntmarms/water/WaterBlast$Reads"), x.name, x.desc), out);
                } else if (x.owner.equals("acup/ntmarms/water/WaterPath") && x.name.equals("trace")) {
                    chain(own, exact(cls(x.owner), x.name, x.desc), out);
                } else if (!x.owner.equals("acup/ntmarms/Vec3d") && !x.owner.equals("acup/ntmarms/water/LiquidEvents$Hit"))
                    out.add(same(x.owner, x.name + x.desc));
            } else if (i instanceof FieldInsnNode x) {
                if (!x.owner.equals(BASE + "$Ports")) out.add(same(x.owner, x.name + ":" + x.desc));
            } else if (i instanceof InvokeDynamicInsnNode x) out.add("indy " + x.name + x.desc.replace("Lacup/ntmarms/water/WaterPath$Result;", "Lacup/ntmarms/water/LiquidPath$Result;"));
            else if (i instanceof TypeInsnNode x && i.getOpcode() == org.objectweb.asm.Opcodes.NEW) out.add("new " + x.desc);
        }
    }

    static String same(String owner, String what) {
        // the receiver's static type is the bullet's, the hit's, the bullet's water state's: the same virtual call
        String o = switch (owner) {
            case "net/minecraft/world/entity/Entity", "com/hbm/entity/projectile/BulletBaseMK4Entity" -> "E";
            case "net/minecraft/world/phys/HitResult", "net/minecraft/world/phys/BlockHitResult" -> "H";
            case "acup/ntmarms/water/WaterBullet", "acup/ntmarms/water/LiquidBullet" -> "W";
            case BASE, TICK -> "B";
            default -> owner;
        };
        // the old Vecs.mc(Vec3d) is new Vec3(x, y, z) of its fields; the port's point is the same Vec3
        if (owner.equals("acup/ntmarms/Vecs") && what.startsWith("mc(")) return "Vecs.mc";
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
            "blocks", "8d06b8577f0d1e3afb5d469c21b65aa58297df7d2756a483293f0d6e32d4504f",
            "end", "243efe57ef73312329be5aaeda5ebb4a3e1a3641cb71a15421c710e508dde9f4",
            "k", "c582bee0db25dad8d4abfa04720a75832de0215fb5a6854c9c6611fb1e9d5b3e",
            "mobsTo", "6c2c183090fe2b1c80334a19360d7bca712b9153fdde17b86ac7d0329c16a91c",
            "path", "fce27dae1225fe950415926a84a15663f30bb0450a7d249e67c39b3471980a18",
            "sinks", "8fdf1a37d1cc4304949644e43074bb526592132d16ea83648361aba10d8f1a22",
            "surfaceHit", "b71f3e3befa32ba51b243f28a820a336f870a7b747159d8ec0c3bbcdf5368329"));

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
                    "0043aa26d2f03777d17dd85b84f9266e8762383f20fe8ed61b05cd2e4c15dd2d"),
            Map.entry("WaterTick.end(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;)V",
                    "226205cc525495916492c92bdcc54103d6f11cdac83bc50fc324934ef60ae1e4"),
            Map.entry("WaterTick.flat(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
                    "ff297232579570db40b074f61a2fd929751c71ebd6977c945daecdbed196f453"),
            Map.entry("WaterTick.k(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)F",
                    "61e21ee1f80dc1e43371b18672360dd9bc24603838b5d156bb2a524b68dcf232"),
            Map.entry("WaterTick.mobsTo(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
                    "e40a742c8171f6ad0ff0c3f06c6558e2f24ed47d718b05ca3fcf95fdfdeab8bc"),
            Map.entry("WaterTick.path(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
                    "1ee00e88b6959c2a7b8577cc0bb72f586739407709299966f0f33502450d56f5"),
            Map.entry("WaterTick.sinks(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;)Z",
                    "5ef8cb4aced0b9dcc26aa1303facbfed2972820dce47845a41d949923caa1c0e"),
            Map.entry("WaterTick.surfaceHit(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/HitResult;)Z",
                    "56b37a930ca2de5cd0bba62ef1957775162328820a2f4ef5ad3d1d05d586d462"),
            Map.entry("WaterTickBase.before(DD)Z",
                    "f2fc4f135f0f794a43c8c15ed743d61a2ffb24a40a858f729d36f55077b0b169"),
            Map.entry("WaterTickBase.blocksOf(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
                    "19b57de115c2d356d76706d0430c972816a3d423ce17c0f6613fa5745e4bf45c"),
            Map.entry("WaterTickBase.blocksOf(Ljava/lang/Object;Ljava/lang/Object;Lacup/ntmarms/host/NtmBullets;Lacup/ntmarms/host/WaterShots;)Ljava/lang/Object;",
                    "93693d2217a442395bb1f06ef6629ad3fdbda8a418e43eac95e795279444fe5f"),
            Map.entry("WaterTickBase.cutAt(Lacup/ntmarms/water/LiquidPath$Result;Ljava/lang/Object;ZLacup/ntmarms/host/WaterShots;)V",
                    "9e1b0aed8e67a10f9db46b8f3fd3150bf3a705dd51152ee5bddf6f220b740358"),
            Map.entry("WaterTickBase.damageMult(DD)F",
                    "f0241e69299107dc5d02358c623069672935ba521d9f17d1217626b769ce0da8"),
            Map.entry("WaterTickBase.distanceToSqr(DDDLacup/ntmarms/Vec3d;)D",
                    "5ee3d6da5b6305ecbb347341033d00b5038177dbe22b2829439960149fb7a6a7"),
            Map.entry("WaterTickBase.endOf(Ljava/lang/Object;)V",
                    "6991fc2b4f7f97ddc5f6481b410300d8f6079cca77580d02640bf5b5b7b8062f"),
            Map.entry("WaterTickBase.endOf(Ljava/lang/Object;Lacup/ntmarms/host/NtmBullets;Lacup/ntmarms/host/WaterShots;)V",
                    "f2eed123aa14e32157eca9ccb5c721aa5bc6b7d69c2a5a7aa987761323813129"),
            Map.entry("WaterTickBase.flatLength(DD)D",
                    "6ce981e245192f5616c67e3da892c3a581e852bd9488ed1bc10cbe8c252d29cf"),
            Map.entry("WaterTickBase.inPath(D)Z",
                    "32416b6d6010594276a412b224b4dbeda08f54409cd18060ccae3daeaaa80c3e"),
            Map.entry("WaterTickBase.kAt(Ljava/lang/Object;Ljava/lang/Object;)F",
                    "a9aefeab66b8059f9e8ab3a359f244ab221f6d0075277875ab034528c930018a"),
            Map.entry("WaterTickBase.kAt(Ljava/lang/Object;Ljava/lang/Object;Lacup/ntmarms/host/WaterShots;)F",
                    "226be1806e1ff922db42a54f1fc7abbade3a0da85d5013212bbb4a2be787713a"),
            Map.entry("WaterTickBase.kOf(DD)F",
                    "6046ef3531aeb695300c5948388f62ffcbf88893b88196591c44dd0d325e8619"),
            Map.entry("WaterTickBase.mobsToOf(Ljava/lang/Object;DDDLjava/lang/Object;)Ljava/lang/Object;",
                    "a1505d7a198f8d7be74eb4234742a1da867c9a90d78124473c131913dfc6ca43"),
            Map.entry("WaterTickBase.pathOf(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
                    "14345b06a4ae615b302a822237b1593d98bd7755aba74d51d10c036c9f048569"),
            Map.entry("WaterTickBase.pathOf(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Lacup/ntmarms/host/NtmBullets;Lacup/ntmarms/host/WaterShots;)Ljava/lang/Object;",
                    "161a8d0ac6d023b932ada835667ff0f9f6f005d29e697e419ddcb2d43806c941"),
            Map.entry("WaterTickBase.seed(II)J",
                    "465d1d9dab54da1e1d5d9d0a82c519385ccdece3a53d8167c3f7cf7833cde39d"),
            Map.entry("WaterTickBase.sinkOf(Ljava/lang/Object;)V",
                    "9a6d212ece890c8e967a48857382540dfbd053476113de35bf5cb1c344a510d3"),
            Map.entry("WaterTickBase.sinkOf(Ljava/lang/Object;Lacup/ntmarms/host/NtmBullets;Lacup/ntmarms/BulletMotion;)V",
                    "162f70b17341d4c693199540d5ea94651eddb83c60c1f0ad338322befde662a8"),
            Map.entry("WaterTickBase.sinkOf(Ljava/lang/Object;Lacup/ntmarms/host/NtmBullets;)V",
                    "52bf5f7598032dbdccec2628869799052ccbf4e9357ff1c848031595102b72f0"),
            Map.entry("WaterTickBase.sinkSpeed(D)D",
                    "c55a2447bca0d4877e4c47a1ce602e47d854f6e55bcde9815d1d5e1f2078abb3"),
            Map.entry("WaterTickBase.sinkVy(DD)D",
                    "79c6c362eb1635c92559e2dba82fc0d62f73d9d4404250a2434940f1380cc08e"),
            Map.entry("WaterTickBase.sinksOf(Ljava/lang/Object;)Z",
                    "6a709e7c428dc3eef2ea3805c49b2fe7ac0991a1830c9fd14f68e99ee7ba9324"),
            Map.entry("WaterTickBase.sinksOf(Ljava/lang/Object;Lacup/ntmarms/host/NtmBullets;Lacup/ntmarms/host/WaterShots;)Z",
                    "728c6621ff97472b9f0c8d68ee48a51856535bf9ab0471917f54f010b1581e02"),
            Map.entry("WaterTickBase.surfaceFuze(Ljava/lang/Object;Lacup/ntmarms/water/LiquidPath$Result;Ljava/lang/Object;Lacup/ntmarms/host/NtmBullets;Lacup/ntmarms/host/WaterShots;)Ljava/lang/Object;",
                    "d3b013a5d75c4bccab3e3297bc20063f6cb7de2fef8d8a91ac8d06567491fe65"),
            Map.entry("WaterTickBase.surfaceHitOf(Ljava/lang/Object;Ljava/lang/Object;)Z",
                    "1feaa50dfd6c660028611843edab603f422ce622d57c4326dadc0ceceed7c782")));

    // the hooks stay on the typed methods, with their signatures
    @Test void hooksStay() throws Exception {
        ClassNode n = node(WaterTick.class);
        for (String m : List.of("path", "blocks", "mobsTo", "end"))
            assertTrue(method(n, m).invisibleAnnotations.stream().anyMatch(a -> a.desc.equals("Lacup/ntmarms/host/Hook;")
                    && Arrays.equals(new String[] {"Lacup/ntmarms/host/HookPoint;", "WATER_BULLET_TICK"}, (String[]) a.values.get(1))), m);
        Map<String, String> desc = new TreeMap<>();
        for (MethodNode m : n.methods) desc.put(m.name, m.desc);
        assertEquals("(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", desc.get("path"));
        assertEquals("(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)F", desc.get("k"));
        assertEquals("(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;)V", desc.get("end"));
    }
}
