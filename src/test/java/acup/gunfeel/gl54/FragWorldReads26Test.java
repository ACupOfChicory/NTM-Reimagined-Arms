package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;

import acup.gunfeel.CoreServices;
import acup.gunfeel.gl54.frag.Frag;
import acup.gunfeel.gl54.frag.FragBurst;
import acup.gunfeel.host.FragWorld;

// FragBursts' world on 26.2 (FragBurst.World): each method the one game call FragBurst and Frag made in its place (main
// 1a8289c), named after it; the facades the grenade's flight (Gl54Grenade, Gl54Fuse), FragStand and BalanceCheck call
// keep their descriptors and only pass on to core
class FragWorldReads26Test {
    static final Map<String, List<String>> WANT = new TreeMap<>();

    static {
        WANT.put("near", List.of("CHECKCAST net/minecraft/server/level/ServerLevel", "ldc Lnet/minecraft/world/entity/LivingEntity;", "NEW net/minecraft/world/phys/AABB", "DUP", "net/minecraft/world/phys/AABB.<init>(DDDDDD)V", "indy test [(Ljava/lang/Object;)Z, acup/gunfeel/gl54/frag/FragBurst$World.lambda$near$0(Lnet/minecraft/world/entity/LivingEntity;)Z (6), (Lnet/minecraft/world/entity/LivingEntity;)Z]", "net/minecraft/server/level/ServerLevel.getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;", "ARETURN"));
        WANT.put("box", List.of("CHECKCAST net/minecraft/world/entity/LivingEntity", "net/minecraft/world/entity/LivingEntity.getBoundingBox()Lnet/minecraft/world/phys/AABB;", "net/minecraft/world/phys/AABB.minX:D", "DASTORE", "ICONST_1", "IADD", "net/minecraft/world/phys/AABB.minY:D", "DASTORE", "ICONST_2", "IADD", "net/minecraft/world/phys/AABB.minZ:D", "DASTORE", "ICONST_3", "IADD", "net/minecraft/world/phys/AABB.maxX:D", "DASTORE", "ICONST_4", "IADD", "net/minecraft/world/phys/AABB.maxY:D", "DASTORE", "ICONST_5", "IADD", "net/minecraft/world/phys/AABB.maxZ:D", "DASTORE", "RETURN"));
        WANT.put("source", List.of("com/hbm/lib/ModDamageTypes.PHYSICAL:Lnet/minecraft/resources/ResourceKey;", "NEW com/hbm/items/weapon/sedna/DamageSourceSedna", "DUP", "CHECKCAST net/minecraft/server/level/ServerLevel", "net/minecraft/server/level/ServerLevel.registryAccess()Lnet/minecraft/core/RegistryAccess;", "net/minecraft/core/registries/Registries.DAMAGE_TYPE:Lnet/minecraft/resources/ResourceKey;", "net/minecraft/core/RegistryAccess.lookupOrThrow(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/core/Registry;", "net/minecraft/core/Registry.getOrThrow(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/core/Holder$Reference;", "CHECKCAST net/minecraft/world/entity/Entity", "CHECKCAST net/minecraft/world/entity/Entity", "com/hbm/items/weapon/sedna/DamageSourceSedna.<init>(Lnet/minecraft/core/Holder;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V", "ARETURN"));
        WANT.put("id", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.getId()I", "IRETURN"));
        WANT.put("clip", List.of("CHECKCAST net/minecraft/server/level/ServerLevel", "NEW net/minecraft/world/phys/Vec3", "DUP", "net/minecraft/world/phys/Vec3.<init>(DDD)V", "NEW net/minecraft/world/phys/Vec3", "DUP", "net/minecraft/world/phys/Vec3.<init>(DDD)V", "indy apply [(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;, acup/gunfeel/gl54/frag/FragBurst$World.lambda$clip$0(Ljava/lang/Object;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/BlockHitResult; (6), (Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/BlockHitResult;]", "acup/gunfeel/TurretHulls.clip(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Ljava/util/function/BiFunction;)Lnet/minecraft/world/phys/BlockHitResult;", "ARETURN"));
        WANT.put("miss", List.of("CHECKCAST net/minecraft/world/phys/HitResult", "net/minecraft/world/phys/HitResult.getType()Lnet/minecraft/world/phys/HitResult$Type;", "net/minecraft/world/phys/HitResult$Type.MISS:Lnet/minecraft/world/phys/HitResult$Type;", "IF_ACMPNE", "ICONST_1", "GOTO", "ICONST_0", "IRETURN"));
        WANT.put("location", List.of("CHECKCAST net/minecraft/world/phys/HitResult", "net/minecraft/world/phys/HitResult.getLocation()Lnet/minecraft/world/phys/Vec3;", "ICONST_0", "net/minecraft/world/phys/Vec3.x:D", "DASTORE", "ICONST_1", "net/minecraft/world/phys/Vec3.y:D", "DASTORE", "ICONST_2", "net/minecraft/world/phys/Vec3.z:D", "DASTORE", "RETURN"));
        WANT.put("blockHit", List.of("CHECKCAST net/minecraft/server/level/ServerLevel", "CHECKCAST net/minecraft/world/entity/Entity", "CHECKCAST net/minecraft/world/phys/BlockHitResult", "acup/gunfeel/BulletServer.blockHit(Lnet/minecraft/world/level/Level;ILnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/BlockHitResult;)I", "IRETURN"));
        WANT.put("ignite", List.of("CHECKCAST net/minecraft/world/entity/LivingEntity", "net/minecraft/world/entity/LivingEntity.igniteForSeconds(F)V", "RETURN"));
        WANT.put("sound", List.of("CHECKCAST net/minecraft/server/level/ServerLevel", "ACONST_NULL", "net/minecraft/sounds/SoundEvents.FIREWORK_ROCKET_BLAST:Lnet/minecraft/sounds/SoundEvent;", "net/minecraft/sounds/SoundSource.PLAYERS:Lnet/minecraft/sounds/SoundSource;", "ldc 1.6", "ldc 1.5", "net/minecraft/server/level/ServerLevel.playSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V", "RETURN"));
        WANT.put("send", List.of("CHECKCAST net/minecraft/server/level/ServerLevel", "ACONST_NULL", "ldc 128.0", "NEW acup/gunfeel/gl54/frag/FragPayload", "DUP", "NEW net/minecraft/world/phys/Vec3", "DUP", "net/minecraft/world/phys/Vec3.<init>(DDD)V", "NEW net/minecraft/world/phys/Vec3", "DUP", "net/minecraft/world/phys/Vec3.<init>(DDD)V", "acup/gunfeel/gl54/frag/FragPayload.<init>(Lacup/gunfeel/gl54/GrenadeKind;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;J)V", "ICONST_0", "ANEWARRAY net/minecraft/network/protocol/common/custom/CustomPacketPayload", "net/neoforged/neoforge/network/PacketDistributor.sendToPlayersNear(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;DDDDLnet/minecraft/network/protocol/common/custom/CustomPacketPayload;[Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V", "RETURN"));
        WANT.put("watch", List.of("acup/gunfeel/gl54/frag/FragBurst.watch:Ljava/util/function/Consumer;", "IFNULL", "BIPUSH", "ANEWARRAY java/lang/Object", "DUP", "ICONST_0", "AASTORE", "DUP", "ICONST_1", "NEW net/minecraft/world/phys/Vec3", "DUP", "net/minecraft/world/phys/Vec3.<init>(DDD)V", "AASTORE", "DUP", "ICONST_2", "java/lang/System.nanoTime()J", "LSUB", "java/lang/Long.valueOf(J)Ljava/lang/Long;", "AASTORE", "DUP", "ICONST_3", "ICONST_0", "ANEWARRAY net/minecraft/world/entity/LivingEntity", "java/util/List.toArray([Ljava/lang/Object;)[Ljava/lang/Object;", "AASTORE", "DUP", "ICONST_4", "AASTORE", "DUP", "ICONST_5", "java/lang/Integer.valueOf(I)Ljava/lang/Integer;", "AASTORE", "java/util/function/Consumer.accept(Ljava/lang/Object;)V", "RETURN"));
        WANT.put("lingering", List.of("NEW com/hbm/entity/effect/FireLingeringEntity", "DUP", "CHECKCAST net/minecraft/server/level/ServerLevel", "com/hbm/entity/effect/FireLingeringEntity.<init>(Lnet/minecraft/world/level/Level;)V", "com/hbm/entity/effect/FireLingeringEntity.setArea(FF)Lcom/hbm/entity/effect/FireLingeringEntity;", "com/hbm/entity/effect/FireLingeringEntity.setDuration(I)Lcom/hbm/entity/effect/FireLingeringEntity;", "ICONST_0", "com/hbm/entity/effect/FireLingeringEntity.setType(I)Lcom/hbm/entity/effect/FireLingeringEntity;", "com/hbm/entity/effect/FireLingeringEntity.setPos(DDD)V", "CHECKCAST net/minecraft/server/level/ServerLevel", "net/minecraft/server/level/ServerLevel.addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z", "POP", "RETURN"));
        WANT.put("serverPlayer", List.of("INSTANCEOF net/minecraft/server/level/ServerPlayer", "IRETURN"));
        WANT.put("mobGriefing", List.of("CHECKCAST net/minecraft/server/level/ServerLevel", "net/minecraft/server/level/ServerLevel.getGameRules()Lnet/minecraft/world/level/gamerules/GameRules;", "net/minecraft/world/level/gamerules/GameRules.MOB_GRIEFING:Lnet/minecraft/world/level/gamerules/GameRule;", "net/minecraft/world/level/gamerules/GameRules.get(Lnet/minecraft/world/level/gamerules/GameRule;)Ljava/lang/Object;", "CHECKCAST java/lang/Boolean", "java/lang/Boolean.booleanValue()Z", "IRETURN"));
        WANT.put("flammable", List.of("NEW net/minecraft/core/BlockPos", "DUP", "net/minecraft/core/BlockPos.<init>(III)V", "CHECKCAST net/minecraft/server/level/ServerLevel", "net/minecraft/server/level/ServerLevel.getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;", "CHECKCAST net/minecraft/server/level/ServerLevel", "net/minecraft/core/Direction.values()[Lnet/minecraft/core/Direction;", "AALOAD", "net/minecraft/world/level/block/state/BlockState.isFlammable(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z", "IRETURN"));
        WANT.put("fire", List.of("CHECKCAST net/minecraft/server/level/ServerLevel", "NEW net/minecraft/core/BlockPos", "DUP", "net/minecraft/core/BlockPos.<init>(III)V", "net/minecraft/world/level/block/Blocks.FIRE:Lnet/minecraft/world/level/block/Block;", "net/minecraft/world/level/block/Block.defaultBlockState()Lnet/minecraft/world/level/block/state/BlockState;", "net/minecraft/server/level/ServerLevel.setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z", "POP", "RETURN"));
        WANT.put("kind", List.of("CHECKCAST com/hbm/entity/projectile/BulletBaseMK4Entity", "com/hbm/entity/projectile/BulletBaseMK4Entity.config:Lcom/hbm/items/weapon/sedna/BulletConfig;", "INSTANCEOF acup/gunfeel/gl54/GrenadeType", "IFEQ", "CHECKCAST acup/gunfeel/gl54/GrenadeType", "acup/gunfeel/gl54/GrenadeType.grenade()Lacup/gunfeel/gl54/GrenadeKind;", "GOTO", "ACONST_NULL", "ARETURN"));
        WANT.put("serverLevel", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.level()Lnet/minecraft/world/level/Level;", "INSTANCEOF net/minecraft/server/level/ServerLevel", "IFEQ", "CHECKCAST net/minecraft/server/level/ServerLevel", "GOTO", "ACONST_NULL", "ARETURN"));
        WANT.put("motion", List.of("INSTANCEOF com/hbm/entity/projectile/BulletBaseMK4Entity", "IFEQ", "CHECKCAST com/hbm/entity/projectile/BulletBaseMK4Entity", "acup/gunfeel/BulletWay.heading(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;)Lnet/minecraft/world/phys/Vec3;", "GOTO", "CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.getDeltaMovement()Lnet/minecraft/world/phys/Vec3;", "ICONST_0", "net/minecraft/world/phys/Vec3.x:D", "DASTORE", "ICONST_1", "net/minecraft/world/phys/Vec3.y:D", "DASTORE", "ICONST_2", "net/minecraft/world/phys/Vec3.z:D", "DASTORE", "RETURN"));
        WANT.put("look", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.getLookAngle()Lnet/minecraft/world/phys/Vec3;", "ICONST_0", "net/minecraft/world/phys/Vec3.x:D", "DASTORE", "ICONST_1", "net/minecraft/world/phys/Vec3.y:D", "DASTORE", "ICONST_2", "net/minecraft/world/phys/Vec3.z:D", "DASTORE", "RETURN"));
        WANT.put("entityHit", List.of("INSTANCEOF net/minecraft/world/phys/EntityHitResult", "IRETURN"));
        WANT.put("owner", List.of("INSTANCEOF com/hbm/entity/projectile/BulletBaseMK4Entity", "IFEQ", "CHECKCAST com/hbm/entity/projectile/BulletBaseMK4Entity", "com/hbm/entity/projectile/BulletBaseMK4Entity.getOwner()Lnet/minecraft/world/entity/Entity;", "GOTO", "ACONST_NULL", "ARETURN"));
        WANT.put("discard", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.discard()V", "RETURN"));
    }

    // the world's own stop, asked by TurretHulls up to a turret's housing: what the clip was before the turrets
    static final List<String> BLOCKS = List.of("CHECKCAST net/minecraft/server/level/ServerLevel", "acup/gunfeel/gl54/frag/FragBurst.FLY:Ljava/util/function/Consumer;", "acup/gunfeel/PassableClip.clip(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Ljava/util/function/Consumer;)Lnet/minecraft/world/phys/BlockHitResult;", "ARETURN");

    // the living near: alive and not a spectator, as FragBurst's filter was
    static final List<String> NEAR_FILTER = List.of("net/minecraft/world/entity/LivingEntity.isAlive()Z", "IFEQ", "net/minecraft/world/entity/LivingEntity.isSpectator()Z", "IFNE", "ICONST_1", "GOTO", "ICONST_0", "IRETURN");

    @Test
    void eachMethodIsItsGameCall() throws Exception {
        Class<?> world = CoreServices.root().port(FragWorld.class).getClass();
        assertEquals("acup.gunfeel.gl54.frag.FragBurst$World", world.getName());
        ClassNode n = MagShelfReads26Test.node(world);
        Map<String, List<String>> actual = new TreeMap<>();
        for (String m : WANT.keySet()) actual.put(m, MagShelfReads26Test.code(MagShelfReads26Test.own(n, m)));
        assertEquals(WANT, actual);
        assertEquals(BLOCKS, MagShelfReads26Test.code(MagShelfReads26Test.desc(n, "lambda$clip$0", "(Ljava/lang/Object;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/BlockHitResult;")));
        assertEquals(NEAR_FILTER, MagShelfReads26Test.code(MagShelfReads26Test.desc(n, "lambda$near$0", "(Lnet/minecraft/world/entity/LivingEntity;)Z")));
        for (var m : FragWorld.class.getDeclaredMethods()) if (!Modifier.isStatic(m.getModifiers())) assertTrue(WANT.containsKey(m.getName()), m.getName());
        assertEquals(FragWorld.class.getMethods().length, WANT.size());
    }

    // the facades keep what their callers link against and pass on to core with nothing more read than the vectors' numbers
    @Test
    void theFacadesPassOn() throws Exception {
        List<String> vectors = List.of("net/minecraft/world/phys/Vec3.x:D", "net/minecraft/world/phys/Vec3.y:D", "net/minecraft/world/phys/Vec3.z:D",
                "net/minecraft/world/phys/Vec3.x:D", "net/minecraft/world/phys/Vec3.y:D", "net/minecraft/world/phys/Vec3.z:D");
        ClassNode burst = MagShelfReads26Test.node(FragBurst.class), frag = MagShelfReads26Test.node(Frag.class);
        List<String> b = new java.util.ArrayList<>(vectors);
        b.addAll(List.of("acup/gunfeel/gl54/frag/FragBursts.burst(Lacup/gunfeel/gl54/frag/FragSpec;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;DDDDDDJ)V", "RETURN"));
        assertEquals(b, MagShelfReads26Test.code(MagShelfReads26Test.desc(burst, "burst",
                "(Lacup/gunfeel/gl54/frag/FragSpec;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;J)V")), "FragBurst.burst");
        assertEquals(List.of("acup/gunfeel/gl54/frag/FragBursts.crosses(DDDDDD[DID)Z", "IRETURN"), MagShelfReads26Test.code(MagShelfReads26Test.desc(burst, "crosses", "(DDDDDD[DID)Z")), "FragBurst.crosses");
        assertEquals(List.of("acup/gunfeel/gl54/frag/FragBursts.onImpact(Ljava/lang/Object;Ljava/lang/Object;)Z", "IRETURN"), MagShelfReads26Test.code(MagShelfReads26Test.desc(frag, "onImpact",
                "(Lcom/hbm/entity/projectile/BulletBaseMK4Entity;Lnet/minecraft/world/phys/HitResult;)Z")), "Frag.onImpact");
        List<String> f = new java.util.ArrayList<>(vectors);
        f.addAll(List.of("acup/gunfeel/gl54/frag/FragBursts.burst(Lacup/gunfeel/gl54/GrenadeKind;Ljava/lang/Object;DDDDDD)Z", "IRETURN"));
        assertEquals(f, MagShelfReads26Test.code(MagShelfReads26Test.desc(frag, "burst",
                "(Lacup/gunfeel/gl54/GrenadeKind;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Z")), "Frag.burst");
        // the stand's hook stays where FragStand and BalanceCheck set it
        assertNotNull(FragBurst.class.getField("watch"));
    }
}
