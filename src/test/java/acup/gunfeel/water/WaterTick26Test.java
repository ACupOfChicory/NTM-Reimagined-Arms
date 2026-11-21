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
            R = "acup/gunfeel/water/WaterPath$Result.", M = "com/hbm/entity/projectile/EntityBulletBaseMK4.",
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
        assertEquals(List.of("acup/gunfeel/water/WaterBullet.gunfeel$waterTick()Lacup/gunfeel/water/WaterPath$Result;",
                R + "unit:D", R + "fAt(Lnet/minecraft/world/phys/Vec3;)D", R + "unit:D", T + "kOf(DD)F"),
                accesses(method(node(WaterTick.class), "k")));
    }

    // the end of the tick: the block test reads the path's end only when a block was found, the damage takes the base's
    // factor where it took the expression
    @Test void endReadsAsBefore() throws Exception {
        List<String> a = accesses(method(node(WaterTick.class), "end"));
        int in = a.indexOf(T + "inPath(D)Z");
        assertTrue(in > 0, a.toString());
        assertEquals(List.of(T + "inPath(D)Z", R + "end()Lnet/minecraft/world/phys/Vec3;", R + "t(Lnet/minecraft/world/phys/Vec3;)D",
                T + "before(DD)Z", R + "fAt(D)D", R + "f:D", M + "damage:F", T + "damageMult(DD)F", M + "damage:F"),
                a.subList(in, in + 9));
        assertFalse(a.contains("java/lang/Double.isNaN(D)Z"), a.toString());
    }

    // every method's instructions, pinned: a change outside the base's calls shows here
    @Test void instructionsPinned() throws Exception {
        ClassNode n = node(WaterTick.class);
        Map<String, String> expected = new TreeMap<>(Map.of(
                "blocks", "c403af003e42bdd9f97be64cd68c73c47adb21fcfd4d3dcb70fac2868a5dda11",
                "cut", "c04d79c825d960b4a18103076f5755f2a46f71648656b8e3d5a7c56223c37a24",
                "end", "eb2b1d5b113b1d23534527be9f50b8e2cbf10d6b2e562f48692f6b52d235c772",
                "flat", "6a49e3d3a68aeac5a1e42731f827b175b1dea13ea61b7942a5b1f6d690db2796",
                "fuze", "14d66c43239007478635eb45669326ee5ef6900221e99ba5a42ccf3bfed0362c",
                "k", "044d6e05fe9a5ee434dcab86f41063fc472aff717fe3c3549da0a64b8b75b84b",
                "mobsTo", "07c81d72f2736cbb4f2093181d283753d2d65599e2da303d71f259c667c24104",
                "path", "bdfb6b89391e46d398c70824de567abb621175d5cbdf788cf5bc3057d4a6d8a3",
                "sink", "ed81eb5eaafa54bd66ae205f2e092bc3b6331b124a3af2c3f2f7b23b23de925b",
                "surfaceHit", "7246c045fc23858e4df15c4165875aa2774062ebf0ca3b8b55b00e91a9c264d8"));
        Map<String, String> actual = new TreeMap<>();
        for (String m : expected.keySet()) actual.put(m, hash(instructions(method(n, m))));
        // WATER_TICK_BEFORE: the class compiled at e96baf6; the methods with no numbers in them are the same instructions
        // (fuze and cut work on core's events since the lift to LiquidEvents.Hit: WaterLift26Test)
        String before = System.getenv("WATER_TICK_BEFORE");
        if (before != null) {
            ClassNode old = node(java.nio.file.Files.readAllBytes(java.nio.file.Path.of(before)));
            for (String m : List.of("path", "blocks", "mobsTo", "surfaceHit"))
                assertEquals(instructions(method(old, m)), instructions(method(n, m)), m);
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
