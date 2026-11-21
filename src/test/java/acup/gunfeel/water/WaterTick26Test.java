package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;
import static acup.gunfeel.water.WaterImpact26Test.*;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.*;

// WaterTick's numbers are core's (WaterTickBase); the rest of the tick stays as it was: the same game reads in the same
// order, the base's calls where the expressions were (e96baf6)
class WaterTick26Test {
    static final String B = "acup/gunfeel/water/WaterTickBase.", T = "acup/gunfeel/water/WaterTick.",
            R = "acup/gunfeel/water/LiquidPath$Result.", M = "com/hbm/entity/projectile/EntityBulletBaseMK4.",
            V = "net/minecraft/world/phys/Vec3.";

    @Test void extendsTheBase() {
        assertEquals(WaterTickBase.class, WaterTick.class.getSuperclass());
        assertEquals(WaterTickBase.SINK, WaterTick.SINK);
        assertEquals(WaterTick.seed(5, 2), WaterTickBase.seed(5, 2));
    }

    @Test void sinkReadsAsBefore() throws Exception {
        assertEquals(List.of(M + "config:Lcom/hbm/items/weapon/sedna/BulletConfig;", M + "getGravityVelocity()D",
                M + "getDeltaMovement()Lnet/minecraft/world/phys/Vec3;", V + "y:D", T + "sinkVy(DD)D", T + "sinkSpeed(D)D",
                M + "setDeltaMovement(DDD)V"), accesses(method(node(WaterTick.class), "sink")));
    }

    @Test void flatReadsAsBefore() throws Exception {
        assertEquals(List.of(V + "x:D", V + "z:D", T + "flatLength(DD)D", V + "x:D", V + "z:D",
                V + "<init>(DDD)V"), accesses(method(node(WaterTick.class), "flat")));
    }

    @Test void kReadsAsBefore() throws Exception {
        assertEquals(List.of("acup/gunfeel/water/WaterBullet.gunfeel$waterTick()Lacup/gunfeel/water/LiquidPath$Result;",
                R + "unit:D", "acup/gunfeel/Vecs.of(Lnet/minecraft/world/phys/Vec3;)Lacup/gunfeel/Vec3d;", R + "fAt(Lacup/gunfeel/Vec3d;)D",
                R + "unit:D", T + "kOf(DD)F"),
                accesses(method(node(WaterTick.class), "k")));
    }

    // the end of the tick: the block test reads the path's end only when a block was found, the damage takes the base's
    // factor where it took the expression
    @Test void endReadsAsBefore() throws Exception {
        List<String> a = accesses(method(node(WaterTick.class), "end"));
        int in = a.indexOf(T + "inPath(D)Z");
        assertTrue(in > 0, a.toString());
        assertEquals(List.of(T + "inPath(D)Z", R + "end()Lacup/gunfeel/Vec3d;", R + "t(Lacup/gunfeel/Vec3d;)D",
                T + "before(DD)Z", R + "fAt(D)D", R + "f:D", M + "damage:F", T + "damageMult(DD)F", M + "damage:F"),
                a.subList(in, in + 9));
        assertFalse(a.contains("java/lang/Double.isNaN(D)Z"), a.toString());
    }

    // every method's instructions, pinned: a change outside the base's calls shows here
    @Test void instructionsPinned() throws Exception {
        ClassNode n = node(WaterTick.class);
        Map<String, String> expected = new TreeMap<>(Map.of(
                "blocks", "a951f7add81dc54089a30cb3f5f778ae466261b4978cf73ebfff6d3e71466f6a",
                "cut", "0fec9753b342ff8b41c47c2e1072bdf5e82ac2f040af08b386a28acddd291f16",
                "end", "3bcc99cd1e80245836dba1b984710705bc48a5b29ff7a6c632911421b40b0e76",
                "flat", "6a49e3d3a68aeac5a1e42731f827b175b1dea13ea61b7942a5b1f6d690db2796",
                "fuze", "990886ba9552e62a02328e63ce6e6cb4f4429ff9f4299f611f1d0e5523ca6028",
                "k", "326fa7b1c774c65174df9ddb30edb2f99a0ce776fd53431d84c60da3ad39b103",
                "mobsTo", "d380e4a6ed167c2097442a0c0146d87a8869841c98aeb17b228074485be01437",
                "path", "41be253927eaad01a77143d82c32a22acec70e73ed90e5b5f83dbacfe9bddea0",
                "sink", "ed81eb5eaafa54bd66ae205f2e092bc3b6331b124a3af2c3f2f7b23b23de925b",
                "surfaceHit", "8f4bf1fa578e9a498d7ff1cd17c3ff2bdb60239d38746a7330e59d57a6aa1410"));
        Map<String, String> actual = new TreeMap<>();
        for (String m : expected.keySet()) actual.put(m, hash(instructions(method(n, m))));
        // WATER_TICK_BEFORE: the class compiled at e96baf6; the methods with no numbers in them are the same instructions
        // (fuze and cut work on core's events since the lift to LiquidEvents.Hit, path, mobsTo, k and end on core's
        // LiquidPath.Result since WaterTick keeps it: WaterLift26Test; blocks and surfaceHit read its fields under the
        // new owner, the rest the same)
        String before = System.getenv("WATER_TICK_BEFORE");
        if (before != null) {
            ClassNode old = node(java.nio.file.Files.readAllBytes(java.nio.file.Path.of(before)));
            for (String m : List.of("blocks", "surfaceHit"))
                assertEquals(instructions(method(old, m)).replace("acup/gunfeel/water/WaterPath$Result", "acup/gunfeel/water/LiquidPath$Result")
                                .replace("fuzeHitLnet/minecraft/world/phys/BlockHitResult", "fuzeHitLjava/lang/Object"),
                        instructions(method(n, m)), m);
        }
        assertEquals(expected, actual);
    }

    // the hooks stay on the typed methods, with their signatures
    @Test void hooksStay() throws Exception {
        ClassNode n = node(WaterTick.class);
        for (String m : List.of("path", "blocks", "mobsTo", "end"))
            assertTrue(method(n, m).invisibleAnnotations.stream().anyMatch(a -> a.desc.equals("Lacup/gunfeel/host/Hook;")
                    && Arrays.equals(new String[] {"Lacup/gunfeel/host/HookPoint;", "WATER_BULLET_TICK"}, (String[]) a.values.get(1))), m);
        Map<String, String> desc = new TreeMap<>();
        for (MethodNode m : n.methods) desc.put(m.name, m.desc);
        assertEquals("(Lcom/hbm/entity/projectile/EntityBulletBaseMK4;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", desc.get("path"));
        assertEquals("(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)F", desc.get("k"));
        assertEquals("(Lcom/hbm/entity/projectile/EntityBulletBaseMK4;)V", desc.get("end"));
    }
}
