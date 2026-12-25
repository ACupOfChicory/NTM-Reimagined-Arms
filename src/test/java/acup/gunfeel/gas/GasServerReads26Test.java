package acup.gunfeel.gas;

import static acup.gunfeel.gas.GasPoisonReads26Test.accesses;
import static acup.gunfeel.gas.GasPoisonReads26Test.node;
import static acup.gunfeel.gas.GasPoisonReads26Test.own;
import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;

import acup.gunfeel.CoreServices;
import acup.gunfeel.GameMath;
import acup.gunfeel.host.GasBodies;
import net.minecraft.core.BlockPos;

// The gases' living on 26.2 (GasServer.Reads): each method the game calls GasServer's tick and step made in its place
// before they went to core (badf67f; notes/ports-base/codex-runs/bravo/g1-chains), core's floor key is BlockPos.asLong,
// the block of the eyes BlockPos.containing, and the callers outside keep their methods
class GasServerReads26Test {
    @Test
    void eachMethodIsItsGameCall() throws Exception {
        Class<?> reads = CoreServices.root().port(GasBodies.class).getClass();
        assertEquals("acup.gunfeel.gas.GasServer$Reads", reads.getName());
        ClassNode n = node(reads);
        Map<String, List<String>> e = new TreeMap<>();
        e.put("near", List.of("net/minecraft/world/phys/AABB.<init>(DDDDDD)V", "net/minecraft/world/level/Level.getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;", "java/util/List.iterator()Ljava/util/Iterator;", "java/util/Iterator.hasNext()Z", "java/util/Iterator.next()Ljava/lang/Object;", "acup/gunfeel/EntityBody.of(Lnet/minecraft/world/entity/Entity;)Lacup/gunfeel/host/Body;", "java/util/List.add(Ljava/lang/Object;)Z"));
        e.put("spared", List.of("acup/gunfeel/gas/ChemClouds.spares(Lnet/minecraft/server/level/ServerLevel;Lacup/gunfeel/smoke/SmokeClouds$Cloud;)I"));
        e.put("floorKey", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "net/minecraft/world/entity/LivingEntity.blockPosition()Lnet/minecraft/core/BlockPos;", "net/minecraft/core/BlockPos.asLong()J"));
        e.put("wetOrRain", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "net/minecraft/world/entity/LivingEntity.isInWaterOrRain()Z"));
        e.put("state", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "acup/gunfeel/gas/GasServer.state(Lnet/minecraft/world/entity/LivingEntity;)Lacup/gunfeel/gas/GasState;"));
        e.put("existing", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "acup/gunfeel/gas/GasAttach.STATE:Ljava/util/function/Supplier;", "java/util/function/Supplier.get()Ljava/lang/Object;", "net/minecraft/world/entity/LivingEntity.getExistingDataOrNull(Lnet/neoforged/neoforge/attachment/AttachmentType;)Ljava/lang/Object;"));
        e.put("drop", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "net/minecraft/world/entity/ai/attributes/Attributes.MOVEMENT_SPEED:Lnet/minecraft/core/Holder;", "net/minecraft/world/entity/LivingEntity.getAttribute(Lnet/minecraft/core/Holder;)Lnet/minecraft/world/entity/ai/attributes/AttributeInstance;", "acup/gunfeel/gas/GasServer.SLOW_ID:Lnet/minecraft/resources/Identifier;", "net/minecraft/world/entity/ai/attributes/AttributeInstance.removeModifier(Lnet/minecraft/resources/Identifier;)Z", "acup/gunfeel/gas/GasAttach.STATE:Ljava/util/function/Supplier;", "java/util/function/Supplier.get()Ljava/lang/Object;", "net/minecraft/world/entity/LivingEntity.removeData(Lnet/neoforged/neoforge/attachment/AttachmentType;)Ljava/lang/Object;"));
        e.put("head", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "net/minecraft/world/entity/EquipmentSlot.HEAD:Lnet/minecraft/world/entity/EquipmentSlot;", "net/minecraft/world/entity/LivingEntity.getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"));
        e.put("empty", List.of("net/minecraft/world/item/ItemStack.isEmpty()Z"));
        e.put("protects", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "net/minecraft/world/entity/EquipmentSlot.HEAD:Lnet/minecraft/world/entity/EquipmentSlot;", "acup/gunfeel/gas/GasServer.hazard(Lacup/gunfeel/gas/GasProtection;)Lcom/hbm/hazard/HazardClass;", "com/hbm/util/ArmorRegistry.hasProtection(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;Lcom/hbm/hazard/HazardClass;)Z"));
        e.put("hazmat", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "com/hbm/handler/ArmorUtil.checkForHazmat(Lnet/minecraft/world/entity/LivingEntity;)Z"));
        e.put("filterLeft", List.of("acup/gunfeel/gas/GasServer.filterLeft(Lnet/minecraft/world/item/ItemStack;)F"));
        e.put("bareSlots", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "acup/gunfeel/gas/GasServer.bareSlots(Lnet/minecraft/world/entity/LivingEntity;)I"));
        e.put("wearFilter", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "com/hbm/handler/ArmorUtil.damageGasMaskFilter(Lnet/minecraft/world/entity/LivingEntity;I)V"));
        e.put("slow", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "net/minecraft/world/entity/ai/attributes/Attributes.MOVEMENT_SPEED:Lnet/minecraft/core/Holder;", "net/minecraft/world/entity/LivingEntity.getAttribute(Lnet/minecraft/core/Holder;)Lnet/minecraft/world/entity/ai/attributes/AttributeInstance;", "acup/gunfeel/gas/GasServer.SLOW_ID:Lnet/minecraft/resources/Identifier;", "net/minecraft/world/entity/ai/attributes/AttributeModifier$Operation.ADD_MULTIPLIED_TOTAL:Lnet/minecraft/world/entity/ai/attributes/AttributeModifier$Operation;", "net/minecraft/world/entity/ai/attributes/AttributeModifier.<init>(Lnet/minecraft/resources/Identifier;DLnet/minecraft/world/entity/ai/attributes/AttributeModifier$Operation;)V", "net/minecraft/world/entity/ai/attributes/AttributeInstance.addOrUpdateTransientModifier(Lnet/minecraft/world/entity/ai/attributes/AttributeModifier;)V"));
        e.put("unslow", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "net/minecraft/world/entity/ai/attributes/Attributes.MOVEMENT_SPEED:Lnet/minecraft/core/Holder;", "net/minecraft/world/entity/LivingEntity.getAttribute(Lnet/minecraft/core/Holder;)Lnet/minecraft/world/entity/ai/attributes/AttributeInstance;", "acup/gunfeel/gas/GasServer.SLOW_ID:Lnet/minecraft/resources/Identifier;", "net/minecraft/world/entity/ai/attributes/AttributeInstance.getModifier(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/world/entity/ai/attributes/AttributeModifier;", "acup/gunfeel/gas/GasServer.SLOW_ID:Lnet/minecraft/resources/Identifier;", "net/minecraft/world/entity/ai/attributes/AttributeInstance.removeModifier(Lnet/minecraft/resources/Identifier;)Z"));
        e.put("stopSprint", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "net/minecraft/world/entity/LivingEntity.isSwimming()Z", "net/minecraft/world/entity/LivingEntity.setSprinting(Z)V"));
        e.put("refresh", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "net/minecraft/world/effect/MobEffects.NAUSEA:Lnet/minecraft/core/Holder;", "net/minecraft/world/effect/MobEffects.DARKNESS:Lnet/minecraft/core/Holder;", "net/minecraft/world/entity/LivingEntity.getEffect(Lnet/minecraft/core/Holder;)Lnet/minecraft/world/effect/MobEffectInstance;", "net/minecraft/world/effect/MobEffectInstance.getDuration()I", "net/minecraft/world/effect/MobEffectInstance.<init>(Lnet/minecraft/core/Holder;IIZZZ)V", "net/minecraft/world/entity/LivingEntity.addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"));
        e.put("blackLung", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "com/hbm/extprop/HbmLivingProps.incrementBlackLung(Lnet/minecraft/world/entity/LivingEntity;I)V"));
        e.put("serverPlayer", List.of("acup/gunfeel/EntityBody.entity(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/Entity;"));
        e.put("cough", List.of("acup/gunfeel/EntityBody.entity(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/Entity;", "acup/gunfeel/ReaimTimes.flag(Ljava/lang/String;Z)Z", "acup/gunfeel/gas/GasPayloads$Cough.<init>(IZ)V", "net/neoforged/neoforge/network/PacketDistributor.sendToPlayer(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;[Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V", "net/minecraft/server/level/ServerPlayer.getX()D", "net/minecraft/server/level/ServerPlayer.getY()D", "net/minecraft/server/level/ServerPlayer.getZ()D", "net/minecraft/sounds/SoundEvents.PLAYER_HURT:Lnet/minecraft/sounds/SoundEvent;", "net/minecraft/sounds/SoundSource.PLAYERS:Lnet/minecraft/sounds/SoundSource;", "net/minecraft/server/level/ServerLevel.getRandom()Lnet/minecraft/util/RandomSource;", "net/minecraft/util/RandomSource.nextFloat()F", "net/minecraft/server/level/ServerLevel.playSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"));
        e.put("smell", List.of("acup/gunfeel/EntityBody.entity(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/Entity;", "net/minecraft/network/chat/Component.translatable(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;", "net/minecraft/server/level/ServerPlayer.sendSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"));
        e.put("hurt", List.of("acup/gunfeel/gas/GasServer.living(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/LivingEntity;", "net/minecraft/server/level/ServerLevel.registryAccess()Lnet/minecraft/core/RegistryAccess;", "net/minecraft/core/registries/Registries.DAMAGE_TYPE:Lnet/minecraft/resources/ResourceKey;", "net/minecraft/core/RegistryAccess.lookupOrThrow(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/core/Registry;", "com/hbm/lib/ModDamageTypes.CLOUD:Lnet/minecraft/resources/ResourceKey;", "net/minecraft/core/Registry.get(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;", "java/util/Optional.map(Ljava/util/function/Function;)Ljava/util/Optional;", "java/util/Optional.orElseGet(Ljava/util/function/Supplier;)Ljava/lang/Object;", "net/minecraft/world/entity/LivingEntity.invulnerableTime:I", "acup/gunfeel/mixin/mc/LivingEntityAccess.gunfeel$lastHurt()F", "net/minecraft/world/entity/LivingEntity.invulnerableTime:I", "net/minecraft/world/damagesource/DamageSource.<init>(Lnet/minecraft/core/Holder;)V", "net/minecraft/world/entity/LivingEntity.hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z",
                // the cooldown and the hurt it is of put back, after the damage and where it threw
                "net/minecraft/world/entity/LivingEntity.invulnerableTime:I", "acup/gunfeel/mixin/mc/LivingEntityAccess.gunfeel$lastHurt(F)V",
                "net/minecraft/world/entity/LivingEntity.invulnerableTime:I", "acup/gunfeel/mixin/mc/LivingEntityAccess.gunfeel$lastHurt(F)V"));
        e.put("send", List.of("acup/gunfeel/EntityBody.entity(Lacup/gunfeel/host/Body;)Lnet/minecraft/world/entity/Entity;", "acup/gunfeel/gas/GasPayloads$State.<init>([FFZ)V", "net/neoforged/neoforge/network/PacketDistributor.sendToPlayer(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;[Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V"));
        Map<String, List<String>> actual = new TreeMap<>();
        for (String m : e.keySet()) actual.put(m, accesses(own(n, m)));
        assertEquals(e, actual);
        // every method of the port is here
        for (var m : GasBodies.class.getDeclaredMethods()) if (!Modifier.isStatic(m.getModifiers())) assertTrue(e.containsKey(m.getName()), m.getName());
        // the search's filter is the old one: alive and not watching only
        List<String> filter = accesses(n.methods.stream().filter(m -> m.name.startsWith("lambda$near$")).findFirst().orElseThrow());
        assertEquals(List.of("net/minecraft/world/entity/LivingEntity.isAlive()Z", "net/minecraft/world/entity/LivingEntity.isSpectator()Z"), filter);
    }

    // GasFloor.key is BlockPos.asLong, also where a coordinate is out of the packed range (it is cut as the game cuts it)
    @Test
    void theFloorKeyIsAsLong() {
        int[] edge = {0, 1, -1, 2, -2, 2047, 2048, -2048, -2049, 4095, 33554431, 33554432, -33554432, -33554433, 30000000, -30000000, Integer.MAX_VALUE,
                Integer.MIN_VALUE, 1000, -2000, 64, -64, 319, -63};
        for (int x : edge) for (int y : edge) for (int z : edge) {
            assertEquals(BlockPos.asLong(x, y, z), GasFloor.key(x, y, z), x + " " + y + " " + z);
            assertEquals(new BlockPos(x, y, z).asLong(), GasFloor.key(x, y, z));
        }
        Random r = new Random(11);
        for (int i = 0; i < 200_000; i++) {
            int x = r.nextInt(), y = r.nextInt(), z = r.nextInt();
            if (i % 2 == 0) {
                x = r.nextInt(60_000_001) - 30_000_000;
                y = r.nextInt(4096) - 2048;
                z = r.nextInt(60_000_001) - 30_000_000;
            }
            assertEquals(BlockPos.asLong(x, y, z), GasFloor.key(x, y, z), x + " " + y + " " + z);
        }
    }

    // the block of the eyes: GameMath.floor of each coordinate is BlockPos.containing, at the borders too
    @Test
    void theEyesBlockIsContaining() {
        double[] edge = {0.0, -0.0, 1e-9, -1e-9, 0.9999999999999999, -0.9999999999999999, 1.0, -1.0, 63.99999999999999, 64.0, -64.00000000000001, 1.5, -1.5,
                29_999_999.999999996, -29_999_999.999999996, 3.0e7, -3.0e7, 1e15, -1e15, 2.147483647e9, -2.147483648e9, 1e300, -1e300, Double.MIN_VALUE,
                -Double.MIN_VALUE, Math.nextDown(1.0), Math.nextUp(-1.0), Math.nextDown(-5.0), Math.nextUp(5.0)};
        for (double x : edge) for (double y : edge) for (double z : edge) check(x, y, z);
        Random r = new Random(12);
        for (int i = 0; i < 200_000; i++) {
            double s = i % 3 == 0 ? 1e3 : i % 3 == 1 ? 3e7 : 1e10;
            check((r.nextDouble() - 0.5) * s, (r.nextDouble() - 0.5) * s, (r.nextDouble() - 0.5) * s);
        }
    }

    private static void check(double x, double y, double z) {
        BlockPos p = BlockPos.containing(x, y, z);
        BlockPos q = BlockPos.containing(new net.minecraft.world.phys.Vec3(x, y, z));
        assertEquals(p, q);
        assertEquals(p.getX(), GameMath.floor(x), "x " + x);
        assertEquals(p.getY(), GameMath.floor(y), "y " + y);
        assertEquals(p.getZ(), GameMath.floor(z), "z " + z);
    }

    // the callers outside call the same methods of GasServer (MixinGasCorrosion, MixinVanillaBack, HurtNowPort,
    // BalanceCheck, GasStand, ChemStand, GasSetup): each is GasServer's own, or core's reached through it
    @Test
    void theCallersKeepTheirMethods() throws Exception {
        String L = "Lnet/minecraft/world/entity/LivingEntity;";
        List<String> want = List.of("corrosion(" + L + ")F", "state(" + L + ")Lacup/gunfeel/gas/GasState;", "noRegen(" + L + ")Z", "regenerates(" + L + "F)Z", "hungerShut(" + L + ")Z",
                "hungerOf(Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/entity/player/Player;", "milk(" + L + ")V",
                "joined(" + L + ")V", "tick(Lnet/minecraft/server/level/ServerLevel;)V", "forget(Lnet/minecraft/world/level/Level;)V", "forget(Ljava/util/UUID;)V",
                "filterLeft(Lnet/minecraft/world/item/ItemStack;)F", "bareSlots(" + L + ")I",
                "standStep(Lnet/minecraft/server/level/ServerLevel;" + L + "Lacup/gunfeel/gas/GasKind;F)V");
        ClassNode n = node(GasServer.class);
        List<String> have = n.methods.stream().filter(m -> (m.access & (org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC)) != 0)
                .map(m -> m.name + m.desc).toList();
        for (String m : want) assertTrue(have.contains(m), m);
        assertEquals("acup/gunfeel/gas/GasServerBase", n.superName);
        ClassNode base = node(GasServerBase.class);
        assertTrue(base.methods.stream().anyMatch(m -> (m.name + m.desc).equals("gasNow()Z") && (m.access & org.objectweb.asm.Opcodes.ACC_PUBLIC) != 0));
        for (String f : List.of("lastNanos", "ticks"))
            assertTrue(base.fields.stream().anyMatch(x -> x.name.equals(f) && x.desc.equals("J") && (x.access & org.objectweb.asm.Opcodes.ACC_PUBLIC) != 0), f);
    }
}
