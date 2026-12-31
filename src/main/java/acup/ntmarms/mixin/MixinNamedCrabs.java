package acup.ntmarms.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.mob.TaintCrabEntity;
import com.hbm.entity.mob.TeslaCrabEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.HurtDoor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// Server: the Tesla and the Taint Crab's discharge is a Tesla coil's, which names nobody; it is the crab's (HurtDoor)
@Mixin({TeslaCrabEntity.class, TaintCrabEntity.class})
public abstract class MixinNamedCrabs {
    //? if >=26 {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lcom/hbm/blockentity/machine/TeslaDischarge;discharge(Lnet/minecraft/server/level/ServerLevel;DDDDLnet/minecraft/world/entity/LivingEntity;)Ljava/util/List;"), require = 1)
    private List<Vec3> ntmarms$named(ServerLevel level, double x, double y, double z, double radius, LivingEntity crab, Operation<List<Vec3>> original) {
    //?} else {
    /*@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lcom/hbm/blockentity/machine/BlockEntityTesla;zap(Lnet/minecraft/server/level/ServerLevel;DDDDLnet/minecraft/world/entity/Entity;)Ljava/util/List;"), require = 1)
    private List<Vec3> ntmarms$named(ServerLevel level, double x, double y, double z, double radius, net.minecraft.world.entity.Entity crab, Operation<List<Vec3>> original) {
    *///?}
        var zapped = new java.util.concurrent.atomic.AtomicReference<List<Vec3>>();
        HurtDoor.ofMobsHit((LivingEntity) (Object) this, () -> zapped.set(original.call(level, x, y, z, radius, crab)));
        return zapped.get();
    }
}
