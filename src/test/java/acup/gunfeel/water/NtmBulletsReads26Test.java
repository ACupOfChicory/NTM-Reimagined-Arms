package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;
import static acup.gunfeel.water.WaterImpact26Test.*;
import acup.gunfeel.CoreServices;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.*;

import acup.gunfeel.host.NtmBullets;

// The bullet entity's own operations on 26.2 (DamageCap.Reads): each one the same game call it was in the port it came
// from (WaterTick, ExplosiveDamage.Reads, PierceSteps.Reads, WaterBlast.Reads, Duplex.Reads), on NTM's bullet
class NtmBulletsReads26Test {
    static final String M = "com/hbm/entity/projectile/BulletBaseMK4Entity.";

    @Test void eachOperationIsItsOneGameCall() throws Exception {
        Class<?> reads = CoreServices.root().port(NtmBullets.class).getClass();
        assertEquals("acup.gunfeel.DamageCap$Reads", reads.getName());
        ClassNode n = node(reads);
        Map<String, List<String>> expected = new TreeMap<>(Map.ofEntries(
                Map.entry("id", List.of(M + "getId()I")),
                Map.entry("config", List.of(M + "config:Lcom/hbm/items/weapon/sedna/BulletConfig;")),
                Map.entry("level", List.of(M + "level()Lnet/minecraft/world/level/Level;")),
                Map.entry("removed", List.of(M + "isRemoved()Z")),
                Map.entry("gravity", List.of(M + "config:Lcom/hbm/items/weapon/sedna/BulletConfig;", M + "config:Lcom/hbm/items/weapon/sedna/BulletConfig;",
                        "com/hbm/items/weapon/sedna/BulletConfig.gravity:D")),
                Map.entry("motionY", List.of(M + "getDeltaMovement()Lnet/minecraft/world/phys/Vec3;", "net/minecraft/world/phys/Vec3.y:D")),
                Map.entry("move", List.of(M + "setDeltaMovement(DDD)V")),
                Map.entry("setPos", List.of(M + "setPos(DDD)V")),
                Map.entry("stopMotion", List.of("net/minecraft/world/phys/Vec3.ZERO:Lnet/minecraft/world/phys/Vec3;", M + "setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V")),
                Map.entry("speed", List.of(M + "getDeltaMovement()Lnet/minecraft/world/phys/Vec3;", "net/minecraft/world/phys/Vec3.length()D")),
                Map.entry("scaleDamage", List.of(M + "damage:F", M + "damage:F")),
                Map.entry("discard", List.of(M + "discard()V"))));
        Map<String, List<String>> actual = new TreeMap<>();
        for (String m : expected.keySet()) actual.put(m, accesses(method(n, m)));
        assertEquals(expected, actual);
        // and the opcodes that make them what they are: no other branch, constant or arithmetic
        assertTrue(instructions(method(n, "removed")).endsWith(";182:com/hbm/entity/projectile/BulletBaseMK4Entity.isRemoved()Z:false;172"),
                instructions(method(n, "removed")));
    }
}
