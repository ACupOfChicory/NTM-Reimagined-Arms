package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;

import acup.gunfeel.CoreServices;
import acup.gunfeel.host.Gl54World;

// G4b: each method is precisely its game read/effect, including tag order, owner, predicate and one volatile watch read.
class Gl54WorldReads26Test {
    static final Map<String, List<String>> WANT = new TreeMap<>();

    static {
        WANT.put("body", List.of("CHECKCAST net/minecraft/world/entity/Entity", "acup/gunfeel/EntityBody.of(Lnet/minecraft/world/entity/Entity;)Lacup/gunfeel/host/Body;", "ARETURN"));
        WANT.put("bullet", List.of("INSTANCEOF com/hbm/entity/projectile/EntityBulletBaseMK4", "IRETURN"));
        WANT.put("clientSide", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.level()Lnet/minecraft/world/level/Level;", "net/minecraft/world/level/Level.isClientSide()Z", "IRETURN"));
        WANT.put("discard", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.discard()V", "RETURN"));
        WANT.put("dud", List.of("CHECKCAST com/hbm/entity/projectile/EntityBulletBaseMK4", "com/hbm/entity/projectile/EntityBulletBaseMK4.damage:F", "RETURN"));
        WANT.put("entityHit", List.of("INSTANCEOF net/minecraft/world/phys/EntityHitResult", "IRETURN"));
        WANT.put("explode", List.of("CHECKCAST com/hbm/entity/projectile/EntityBulletBaseMK4", "CHECKCAST net/minecraft/world/phys/HitResult", "com/hbm/items/weapon/sedna/factory/Lego.standardExplode(Lcom/hbm/entity/projectile/EntityBulletBaseMK4;Lnet/minecraft/world/phys/HitResult;F)V", "RETURN"));
        WANT.put("eye", List.of("CHECKCAST net/minecraft/world/entity/LivingEntity", "net/minecraft/world/entity/LivingEntity.getEyePosition()Lnet/minecraft/world/phys/Vec3;", "ICONST_0", "net/minecraft/world/phys/Vec3.x:D", "DASTORE", "ICONST_1", "net/minecraft/world/phys/Vec3.y:D", "DASTORE", "ICONST_2", "net/minecraft/world/phys/Vec3.z:D", "DASTORE", "RETURN"));
        WANT.put("fuseHit", List.of("NEW net/minecraft/world/phys/Vec3", "DUP", "net/minecraft/world/phys/Vec3.<init>(DDD)V", "NEW net/minecraft/world/phys/BlockHitResult", "DUP", "net/minecraft/core/Direction.UP:Lnet/minecraft/core/Direction;", "net/minecraft/core/BlockPos.containing(Lnet/minecraft/core/Position;)Lnet/minecraft/core/BlockPos;", "ICONST_0", "net/minecraft/world/phys/BlockHitResult.<init>(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;Z)V", "ARETURN"));
        WANT.put("gas", List.of("CHECKCAST net/minecraft/server/level/ServerLevel", "CHECKCAST com/hbm/entity/projectile/EntityBulletBaseMK4", "CHECKCAST net/minecraft/world/phys/HitResult", "acup/gunfeel/gas/GasGrenades.burst(Lnet/minecraft/server/level/ServerLevel;Lcom/hbm/entity/projectile/EntityBulletBaseMK4;Lnet/minecraft/world/phys/HitResult;)Z", "IRETURN"));
        WANT.put("glassHit", List.of("CHECKCAST com/hbm/entity/projectile/EntityBulletBaseMK4", "NEW net/minecraft/core/BlockPos", "DUP", "net/minecraft/core/BlockPos.<init>(III)V", "com/hbm/entity/projectile/EntityBulletBaseMK4.getOwner()Lnet/minecraft/world/entity/Entity;", "NEW net/minecraft/world/phys/BlockHitResult", "DUP", "net/minecraft/world/phys/Vec3.atCenterOf(Lnet/minecraft/core/Vec3i;)Lnet/minecraft/world/phys/Vec3;", "net/minecraft/core/Direction.UP:Lnet/minecraft/core/Direction;", "ICONST_0", "net/minecraft/world/phys/BlockHitResult.<init>(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;Z)V", "acup/gunfeel/BulletServer.blockHit(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/BlockHitResult;)I", "POP", "RETURN"));
        WANT.put("glassNamed", List.of("acup/gunfeel/BlockStates.state(I)Lnet/minecraft/world/level/block/state/BlockState;", "net/minecraft/core/registries/Registries.BLOCK:Lnet/minecraft/resources/ResourceKey;", "ldc c", "ldc glass_blocks", "net/minecraft/resources/Identifier.fromNamespaceAndPath(Ljava/lang/String;Ljava/lang/String;)Lnet/minecraft/resources/Identifier;", "net/minecraft/tags/TagKey.create(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/Identifier;)Lnet/minecraft/tags/TagKey;", "net/minecraft/world/level/block/state/BlockState.is(Lnet/minecraft/tags/TagKey;)Z", "IFNE", "net/minecraft/core/registries/Registries.BLOCK:Lnet/minecraft/resources/ResourceKey;", "ldc c", "ldc glass_panes", "net/minecraft/resources/Identifier.fromNamespaceAndPath(Ljava/lang/String;Ljava/lang/String;)Lnet/minecraft/resources/Identifier;", "net/minecraft/tags/TagKey.create(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/Identifier;)Lnet/minecraft/tags/TagKey;", "net/minecraft/world/level/block/state/BlockState.is(Lnet/minecraft/tags/TagKey;)Z", "IFNE", "net/minecraft/core/registries/BuiltInRegistries.BLOCK:Lnet/minecraft/core/DefaultedRegistry;", "net/minecraft/world/level/block/state/BlockState.getBlock()Lnet/minecraft/world/level/block/Block;", "net/minecraft/core/DefaultedRegistry.getKey(Ljava/lang/Object;)Lnet/minecraft/resources/Identifier;", "net/minecraft/resources/Identifier.getPath()Ljava/lang/String;", "ldc glass", "java/lang/String.contains(Ljava/lang/CharSequence;)Z", "IFEQ", "ICONST_1", "GOTO", "ICONST_0", "IRETURN"));
        WANT.put("hand", List.of("CHECKCAST com/hbm/entity/projectile/EntityBulletBaseMK4", "com/hbm/entity/projectile/EntityBulletBaseMK4.getThrower()Lnet/minecraft/world/entity/LivingEntity;", "INSTANCEOF net/minecraft/world/entity/LivingEntity", "IFEQ", "net/minecraft/world/entity/LivingEntity.getMainHandItem()Lnet/minecraft/world/item/ItemStack;", "GOTO", "ACONST_NULL", "ARETURN"));
        WANT.put("lambda$pickable$0", List.of("net/minecraft/world/entity/Entity.isPickable()Z", "IFEQ", "net/minecraft/world/entity/Entity.isAlive()Z", "IFEQ", "net/minecraft/world/entity/Entity.isSpectator()Z", "IFNE", "ICONST_1", "GOTO", "ICONST_0", "IRETURN"));
        WANT.put("location", List.of("CHECKCAST net/minecraft/world/phys/HitResult", "net/minecraft/world/phys/HitResult.getLocation()Lnet/minecraft/world/phys/Vec3;", "ICONST_0", "net/minecraft/world/phys/Vec3.x:D", "DASTORE", "ICONST_1", "net/minecraft/world/phys/Vec3.y:D", "DASTORE", "ICONST_2", "net/minecraft/world/phys/Vec3.z:D", "DASTORE", "RETURN"));
        WANT.put("look", List.of("CHECKCAST net/minecraft/world/entity/LivingEntity", "net/minecraft/world/entity/LivingEntity.getLookAngle()Lnet/minecraft/world/phys/Vec3;", "ICONST_0", "net/minecraft/world/phys/Vec3.x:D", "DASTORE", "ICONST_1", "net/minecraft/world/phys/Vec3.y:D", "DASTORE", "ICONST_2", "net/minecraft/world/phys/Vec3.z:D", "DASTORE", "RETURN"));
        WANT.put("offset", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/gl54/Gl54Range.offset(Lnet/minecraft/world/item/ItemStack;)I", "IRETURN"));
        WANT.put("oldPos", List.of("CHECKCAST net/minecraft/world/entity/Entity", "NEW net/minecraft/world/phys/Vec3", "DUP", "net/minecraft/world/entity/Entity.xo:D", "net/minecraft/world/entity/Entity.yo:D", "net/minecraft/world/entity/Entity.zo:D", "net/minecraft/world/phys/Vec3.<init>(DDD)V", "ARETURN"));
        WANT.put("pick", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.getBoundingBox()Lnet/minecraft/world/phys/AABB;", "net/minecraft/world/entity/Entity.getPickRadius()F", "F2D", "net/minecraft/world/phys/AABB.inflate(D)Lnet/minecraft/world/phys/AABB;", "NEW net/minecraft/world/phys/Vec3", "DUP", "net/minecraft/world/phys/Vec3.<init>(DDD)V", "NEW net/minecraft/world/phys/Vec3", "DUP", "net/minecraft/world/phys/Vec3.<init>(DDD)V", "net/minecraft/world/phys/AABB.clip(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Ljava/util/Optional;", "java/util/Optional.isEmpty()Z", "IFEQ", "ICONST_0", "IRETURN", "java/util/Optional.get()Ljava/lang/Object;", "CHECKCAST net/minecraft/world/phys/Vec3", "ICONST_0", "net/minecraft/world/phys/Vec3.x:D", "DASTORE", "ICONST_1", "net/minecraft/world/phys/Vec3.y:D", "DASTORE", "ICONST_2", "net/minecraft/world/phys/Vec3.z:D", "DASTORE", "ICONST_1", "IRETURN"));
        WANT.put("pickable", List.of("CHECKCAST net/minecraft/world/level/Level", "CHECKCAST net/minecraft/world/entity/Entity", "NEW net/minecraft/world/phys/AABB", "DUP", "net/minecraft/world/phys/AABB.<init>(DDDDDD)V", "indy test [(Ljava/lang/Object;)Z, acup/gunfeel/gl54/Gl54Grenade$World.lambda$pickable$0(Lnet/minecraft/world/entity/Entity;)Z (6), (Lnet/minecraft/world/entity/Entity;)Z]", "net/minecraft/world/level/Level.getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;", "ARETURN"));
        WANT.put("px", List.of("CHECKCAST net/minecraft/world/phys/Vec3", "net/minecraft/world/phys/Vec3.x:D", "DRETURN"));
        WANT.put("py", List.of("CHECKCAST net/minecraft/world/phys/Vec3", "net/minecraft/world/phys/Vec3.y:D", "DRETURN"));
        WANT.put("pz", List.of("CHECKCAST net/minecraft/world/phys/Vec3", "net/minecraft/world/phys/Vec3.z:D", "DRETURN"));
        WANT.put("range", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/gl54/Gl54Range.get(Lnet/minecraft/world/item/ItemStack;)F", "FRETURN"));
        WANT.put("removed", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.isRemoved()Z", "IRETURN"));
        WANT.put("serverLevel", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.level()Lnet/minecraft/world/level/Level;", "INSTANCEOF net/minecraft/server/level/ServerLevel", "IFEQ", "CHECKCAST net/minecraft/server/level/ServerLevel", "GOTO", "ACONST_NULL", "ARETURN"));
        WANT.put("target", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/gl54/Gl54Range.target(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/phys/Vec3;", "ARETURN"));
        WANT.put("through", List.of("acup/gunfeel/BlockStates.state(I)Lnet/minecraft/world/level/block/state/BlockState;", "acup/gunfeel/BulletRules.through(Lnet/minecraft/world/level/block/state/BlockState;)Z", "IRETURN"));
        WANT.put("watch", List.of("acup/gunfeel/gl54/Gl54Grenade.watch:Ljava/util/function/Consumer;", "IFNULL", "ICONST_4", "ANEWARRAY java/lang/Object", "DUP", "ICONST_0", "CHECKCAST net/minecraft/world/phys/HitResult", "net/minecraft/world/phys/HitResult.getLocation()Lnet/minecraft/world/phys/Vec3;", "AASTORE", "DUP", "ICONST_1", "java/lang/Double.valueOf(D)Ljava/lang/Double;", "AASTORE", "DUP", "ICONST_2", "java/lang/Boolean.valueOf(Z)Ljava/lang/Boolean;", "AASTORE", "DUP", "ICONST_3", "AASTORE", "java/util/function/Consumer.accept(Ljava/lang/Object;)V", "RETURN"));
        WANT.put("watching", List.of("acup/gunfeel/gl54/Gl54Grenade.watch:Ljava/util/function/Consumer;", "IFNULL", "ICONST_1", "GOTO", "ICONST_0", "IRETURN"));
        WANT.put("x", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.getX()D", "DRETURN"));
        WANT.put("xo", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.xo:D", "DRETURN"));
        WANT.put("y", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.getY()D", "DRETURN"));
        WANT.put("yo", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.yo:D", "DRETURN"));
        WANT.put("z", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.getZ()D", "DRETURN"));
        WANT.put("zo", List.of("CHECKCAST net/minecraft/world/entity/Entity", "net/minecraft/world/entity/Entity.zo:D", "DRETURN"));
    }

    @Test
    void eachMethodIsItsGameCall() throws Exception {
        Class<?> world = CoreServices.root().port(Gl54World.class).getClass();
        assertEquals(Gl54Grenade.World.class, world);
        ClassNode n = MagShelfReads26Test.node(world);
        Map<String, List<String>> actual = new TreeMap<>();
        for (var m : Gl54World.class.getDeclaredMethods()) {
            if (!Modifier.isStatic(m.getModifiers())) actual.put(m.getName(), MagShelfReads26Test.code(MagShelfReads26Test.own(n, m.getName())));
        }
        actual.put("lambda$pickable$0", MagShelfReads26Test.code(MagShelfReads26Test.desc(n, "lambda$pickable$0", "(Lnet/minecraft/world/entity/Entity;)Z")));
        assertEquals(WANT, actual);
        assertEquals(Gl54World.class.getMethods().length + 1, WANT.size());
    }

    @Test
    void facadesOnlyPassToCore() throws Exception {
        ClassNode grenade = MagShelfReads26Test.node(Gl54Grenade.class), range = MagShelfReads26Test.node(Gl54Range.class);
        assertEquals(List.of("acup/gunfeel/gl54/Gl54Grenades.update(Ljava/lang/Object;)V", "RETURN"),
                MagShelfReads26Test.code(MagShelfReads26Test.desc(grenade, "update", "(Lnet/minecraft/world/entity/Entity;)V")));
        assertEquals(List.of("acup/gunfeel/gl54/Gl54Grenades.impact(Ljava/lang/Object;Ljava/lang/Object;)V", "RETURN"),
                MagShelfReads26Test.code(MagShelfReads26Test.desc(grenade, "impact", "(Lcom/hbm/entity/projectile/EntityBulletBaseMK4;Lnet/minecraft/world/phys/HitResult;)V")));
        assertEquals(List.of("acup/gunfeel/gl54/RangeFinder.measure(Ljava/lang/Object;Ljava/lang/Object;)Lacup/gunfeel/gl54/RangeFinder$Found;", "IFNONNULL", "ACONST_NULL", "GOTO",
                "NEW acup/gunfeel/gl54/Gl54Range$Hit", "DUP", "NEW net/minecraft/world/phys/Vec3", "DUP",
                "acup/gunfeel/gl54/RangeFinder$Found.x()D", "acup/gunfeel/gl54/RangeFinder$Found.y()D", "acup/gunfeel/gl54/RangeFinder$Found.z()D",
                "net/minecraft/world/phys/Vec3.<init>(DDD)V", "acup/gunfeel/gl54/RangeFinder$Found.entity()Z",
                "acup/gunfeel/gl54/Gl54Range$Hit.<init>(Lnet/minecraft/world/phys/Vec3;Z)V", "ARETURN"),
                MagShelfReads26Test.code(MagShelfReads26Test.desc(range, "measure", "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lacup/gunfeel/gl54/Gl54Range$Hit;")));
    }
}
