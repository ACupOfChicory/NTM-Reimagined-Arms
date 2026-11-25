package acup.gunfeel.gas;

import static acup.gunfeel.gas.GasPoisonReads26Test.accesses;
import static acup.gunfeel.gas.GasPoisonReads26Test.node;
import static acup.gunfeel.gas.GasPoisonReads26Test.own;
import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

import acup.gunfeel.CoreServices;
import acup.gunfeel.host.ChemShots;

// NTM's gas weapons on 26.2 (ChemClouds.Reads): each method the game calls the old ChemClouds made in its place
// (b473f78), and the mixins, GasSetup, GasServer.Reads and ChemStand keep their methods
class ChemCloudsReads26Test {
    static final Map<String, List<String>> WANT = new TreeMap<>();

    static {
        WANT.put("contaminate", List.of("net/minecraft/core/BlockPos.<init>(III)V", "com/hbm/handler/radiation/RadiationSystemNT.incrementRad(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;DD)V"));
        WANT.put("feed", List.of("net/minecraft/world/phys/Vec3.<init>(DDD)V", "net/minecraft/world/phys/Vec3.<init>(DDD)V", "acup/gunfeel/smoke/SmokeClouds.feed(Lnet/minecraft/server/level/ServerLevel;ILnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;F)Z"));
        WANT.put("forget", List.of("acup/gunfeel/gas/ChemClouds$Reads.MISTS:Ljava/util/Map;", "java/util/Map.remove(Ljava/lang/Object;)Ljava/lang/Object;"));
        WANT.put("mistAffect", List.of("acup/gunfeel/EntityBody.entity(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/Entity;", "acup/gunfeel/gas/ChemClouds$Reads.MISTS:Ljava/util/Map;", "java/util/Map.get(Ljava/lang/Object;)Ljava/lang/Object;", "acup/gunfeel/gas/NtmGas.ordinal()I", "net/minecraft/world/entity/LivingEntity.getX()D", "net/minecraft/world/entity/LivingEntity.getY()D", "net/minecraft/world/entity/LivingEntity.getZ()D", "com/hbm/entity/effect/EntityMist.setPos(DDD)V", "acup/gunfeel/mixin/MistAccess.gunfeel$affect(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lcom/hbm/inventory/fluid/NTMFluidProperty;D)V"));
        WANT.put("on", List.of("acup/gunfeel/compat/Feature.NTM_GAS:Lacup/gunfeel/compat/Feature;", "acup/gunfeel/compat/Feature.on()Z", "acup/gunfeel/smoke/SmokeClouds.enabled()Z"));
        WANT.put("radPerMB", List.of("com/hbm/inventory/fluid/NTMFluidProperty.hasTrait(Ljava/lang/Class;)Z", "com/hbm/inventory/fluid/NTMFluidProperty.getTrait(Ljava/lang/Class;)Lcom/hbm/inventory/fluid/trait/FluidTrait;", "com/hbm/inventory/fluid/trait/FT_VentRadiation.getRadPerMB()F"));
        WANT.put("ready", List.of("acup/gunfeel/gas/ChemClouds$Reads.property(Lacup/gunfeel/gas/NtmGas;)Lcom/hbm/inventory/fluid/NTMFluidProperty;", "acup/gunfeel/gas/ChemClouds$Reads.mist(Lnet/minecraft/server/level/ServerLevel;Lacup/gunfeel/gas/NtmGas;)Lcom/hbm/entity/effect/EntityMist;"));
        WANT.put("spawn", List.of("net/minecraft/world/phys/Vec3.<init>(DDD)V", "net/minecraft/world/phys/Vec3.<init>(DDD)V", "acup/gunfeel/smoke/SmokeClouds.spawn(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lacup/gunfeel/smoke/SmokeKind;F)I"));
        WANT.put("~fluid", List.of("net/minecraft/core/registries/BuiltInRegistries.FLUID:Lnet/minecraft/core/DefaultedRegistry;", "acup/gunfeel/gas/NtmGas.fluid:Ljava/lang/String;", "net/minecraft/resources/Identifier.fromNamespaceAndPath(Ljava/lang/String;Ljava/lang/String;)Lnet/minecraft/resources/Identifier;", "net/minecraft/core/DefaultedRegistry.getOptional(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;", "java/util/Optional.orElse(Ljava/lang/Object;)Ljava/lang/Object;"));
        WANT.put("~mist", List.of("acup/gunfeel/gas/ChemClouds$Reads.MISTS:Ljava/util/Map;", "java/util/Map.computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;", "acup/gunfeel/gas/NtmGas.ordinal()I", "acup/gunfeel/gas/ChemClouds$Reads.fluid(Lacup/gunfeel/gas/NtmGas;)Lnet/minecraft/world/level/material/Fluid;", "acup/gunfeel/gas/NtmGas.ordinal()I", "com/hbm/entity/effect/EntityMist.<init>(Lnet/minecraft/world/level/Level;)V", "com/hbm/entity/effect/EntityMist.setType(Lnet/minecraft/world/level/material/Fluid;)Lcom/hbm/entity/effect/EntityMist;", "acup/gunfeel/gas/NtmGas.ordinal()I"));
        WANT.put("~property", List.of("acup/gunfeel/gas/ChemClouds$Reads.fluid(Lacup/gunfeel/gas/NtmGas;)Lnet/minecraft/world/level/material/Fluid;", "com/hbm/inventory/fluid/NTMFluidProperties.get(Lnet/minecraft/world/level/material/Fluid;)Lcom/hbm/inventory/fluid/NTMFluidProperty;"));
    }

    @Test
    void eachMethodIsItsGameCall() throws Exception {
        Class<?> reads = CoreServices.root().port(ChemShots.class).getClass();
        assertEquals("acup.gunfeel.gas.ChemClouds$Reads", reads.getName());
        ClassNode n = node(reads);
        Map<String, List<String>> actual = new TreeMap<>();
        // the old property(), fluid() and mist() moved into Reads as they were (~)
        for (String m : WANT.keySet()) actual.put(m, accesses(own(n, m.replace("~", ""))));
        assertEquals(WANT, actual);
        for (var m : ChemShots.class.getDeclaredMethods()) if (!Modifier.isStatic(m.getModifiers())) assertTrue(WANT.containsKey(m.getName()), m.getName());
    }

    // the facade's blob: the projectile read as before (isRemoved, level, on, the kind, the thrower, where, how fast),
    // the time now read in core after them
    @Test
    void theBlobIsReadAsBefore() throws Exception {
        assertEquals(List.of("com/hbm/entity/projectile/EntityChemical.isRemoved()Z", "com/hbm/entity/projectile/EntityChemical.level()Lnet/minecraft/world/level/Level;",
                "acup/gunfeel/gas/ChemClouds.on()Z", "com/hbm/entity/projectile/EntityChemical.getChemType()Lnet/minecraft/world/level/material/Fluid;",
                "acup/gunfeel/gas/ChemClouds.kindOf(Lnet/minecraft/world/level/material/Fluid;)Lacup/gunfeel/smoke/SmokeKind;",
                "com/hbm/entity/projectile/EntityChemical.getThrower()Lnet/minecraft/world/entity/LivingEntity;", "net/minecraft/world/entity/LivingEntity.getId()I",
                "com/hbm/entity/projectile/EntityChemical.position()Lnet/minecraft/world/phys/Vec3;",
                "com/hbm/entity/projectile/EntityChemical.getDeltaMovement()Lnet/minecraft/world/phys/Vec3;", "net/minecraft/world/phys/Vec3.x:D", "net/minecraft/world/phys/Vec3.y:D",
                "net/minecraft/world/phys/Vec3.z:D", "net/minecraft/world/phys/Vec3.x:D", "net/minecraft/world/phys/Vec3.y:D", "net/minecraft/world/phys/Vec3.z:D",
                "acup/gunfeel/gas/ChemClouds.blob(Ljava/lang/Object;ILacup/gunfeel/smoke/SmokeKind;DDDDDD)V"), accesses(own(node(ChemClouds.class), "blobEnded")));
    }

    @Test
    void theCallersKeepTheirMethods() throws Exception {
        String sl = "Lnet/minecraft/server/level/ServerLevel;";
        List<String> want = List.of("creeper(" + sl + "Lnet/minecraft/world/phys/Vec3;)Z", "kindOf(Lnet/minecraft/world/level/material/Fluid;)Lacup/gunfeel/smoke/SmokeKind;",
                "blobEnded(Lcom/hbm/entity/projectile/EntityChemical;Lnet/minecraft/world/phys/Vec3;)V", "tick(" + sl + ")V",
                "spares(" + sl + "Lacup/gunfeel/smoke/SmokeClouds$Cloud;)I", "forget(" + sl + ")V", "streams(" + sl + ")I");
        ClassNode n = node(ChemClouds.class);
        List<String> have = n.methods.stream().filter(m -> (m.access & Opcodes.ACC_PUBLIC) != 0 && (m.access & Opcodes.ACC_STATIC) != 0).map(m -> m.name + m.desc).toList();
        for (String m : want) assertTrue(have.contains(m), m);
        assertEquals("acup/gunfeel/gas/ChemCloudsBase", n.superName);
        for (String f : List.of("CREEPER_SCALE", "PER_BLOB", "LEAST"))
            assertTrue(node(ChemCloudsBase.class).fields.stream().anyMatch(x -> x.name.equals(f) && x.desc.equals("F") && (x.access & Opcodes.ACC_PUBLIC) != 0), f);
    }
}
