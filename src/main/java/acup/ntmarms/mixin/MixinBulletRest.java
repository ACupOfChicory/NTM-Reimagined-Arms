package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.projectile.ProjectileEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.RestingBullet;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Server: a bullet that lives on after the block it hit (a ricochet, a block it broke and flies on from) stays where the
// block put it. NTM's tick (up to NEXT 1.0.3, and DE's) adds the motion it worked out before the hit to the bullet's place after it: 16 blocks more
// the way it came, into the floor it bounced off or through what stands behind the glass, nothing on them looked at.
// The rest of the tick is flown from there on the bullet's new way (BulletRest, MixinBulletServer)
@Mixin(value = ProjectileEntity.class, remap = false)
public abstract class MixinBulletRest {
    @Shadow protected boolean inGround;

    //? if >=26 {
    // where the tick's whole way ends (MixinThrowableHit)
    @Shadow private Vec3 flightEnd;

    @WrapOperation(method = {"onHitEntity", "onHitBlock"}, require = 2, at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/projectile/ProjectileEntity;onImpact(Lnet/minecraft/world/phys/HitResult;)V"))
    //?} else {
    /*@WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/projectile/ProjectileEntity;onImpact(Lnet/minecraft/world/phys/HitResult;)V"))
    *///?}
    private void ntmarms$livesOn(ProjectileEntity self, HitResult mop, Operation<Void> original) {
        if (self.level().isClientSide() || !(self instanceof RestingBullet bullet)) {
            original.call(self, mop);
            return;
        }
        // a bullet that goes through creatures: each once, also when a tick of its way starts inside one
        if (mop instanceof EntityHitResult met && self.doesPenetrate() && !bullet.ntmarms$meets(met.getEntity())) return;
        if (!(mop instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            original.call(self, mop);
            return;
        }
        Vec3 from = self.position(), motion = self.getDeltaMovement(); // NEXT 1.0.5: already at the hit
        original.call(self, mop);
        if (self.isRemoved() || inGround) return;
        //? if >=26 {
        bullet.ntmarms$lived(hit, flightEnd, motion);
        //?} else {
        /*bullet.ntmarms$lived(hit, from.add(motion.scale(acup.ntmarms.BulletWay.speed((com.hbm.entity.projectile.BulletBaseMK4Entity) self))), motion);
        *///?}
    }

    // NEXT 1.0.5 puts a bullet at what it hit before the hit, and nothing after it
    //? if <26 {
    /*@WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/projectile/ProjectileEntity;setPos(DDD)V"))
    private void ntmarms$stays(ProjectileEntity self, double x, double y, double z, Operation<Void> original) {
        if (self instanceof RestingBullet bullet && bullet.ntmarms$rest().stays()) return;
        original.call(self, x, y, z);
    }
    *///?}
}
