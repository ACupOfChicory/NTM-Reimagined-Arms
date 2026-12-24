package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.projectile.EntityThrowableNT;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.RestingBullet;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Server: a bullet that lives on after the block it hit (a ricochet, a block it broke and flies on from) stays where the
// block put it. NTM's tick adds the motion it worked out before the hit to the bullet's place after it: 16 blocks more
// the way it came, into the floor it bounced off or through what stands behind the glass, nothing on them looked at.
// The rest of the tick is flown from there on the bullet's new way (BulletRest, MixinBulletServer)
@Mixin(value = EntityThrowableNT.class, remap = false)
public abstract class MixinBulletRest {
    @Shadow protected boolean inGround;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/projectile/EntityThrowableNT;onImpact(Lnet/minecraft/world/phys/HitResult;)V"))
    private void gunfeel$livesOn(EntityThrowableNT self, HitResult mop, Operation<Void> original) {
        if (self.level().isClientSide() || !(self instanceof RestingBullet bullet)) {
            original.call(self, mop);
            return;
        }
        // a bullet that goes through creatures: each once, also when a tick of its way starts inside one
        if (mop instanceof EntityHitResult met && self.doesPenetrate() && !bullet.gunfeel$meets(met.getEntity())) return;
        if (!(mop instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            original.call(self, mop);
            return;
        }
        Vec3 from = self.position(), motion = self.getDeltaMovement();
        original.call(self, mop);
        if (!self.isRemoved() && !inGround) bullet.gunfeel$lived(hit, from, motion);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/projectile/EntityThrowableNT;setPos(DDD)V"))
    private void gunfeel$stays(EntityThrowableNT self, double x, double y, double z, Operation<Void> original) {
        if (self instanceof RestingBullet bullet && bullet.gunfeel$rest().stays()) return;
        original.call(self, x, y, z);
    }
}
