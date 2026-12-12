package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.entity.projectile.EntityThrowableNT;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BlockHit;
import acup.gunfeel.BulletServer;
import acup.gunfeel.ClientHits;
import acup.gunfeel.ClientHitsBase;
import acup.gunfeel.ModelAABB;
import acup.gunfeel.PaidBlocks;
import acup.gunfeel.PosLong;
import acup.gunfeel.Rng;
import acup.gunfeel.Trace;
import acup.gunfeel.mixins.early.EntityRandomAccess;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * Server: an NTM bullet's path through blocks is ours (BulletServer.clip), and point-blank hits (26.2: MixinThrowableHit). NTM's bullet starts a little in front of the shooter's eyes: what
 * stands between the eyes and the muzzle is not met, and a bullet goes through a wall its shooter leans on. On the
 * bullet's first tick its path starts at the shooter's eyes (blocks and mobs in between count). A path starting inside a
 * mob's hitbox hits it there: the game's calculateIntercept gives the far side it comes out of (26.2's AABB.clip
 * misses), and the hit point is the model hits' and the head's. NTM 1.7.10 runs this tick on the server only: a client's
 * EntityThrowableInterp follows the server's positions.
 */
@Mixin(value = EntityThrowableNT.class, remap = false)
public abstract class MixinThrowableHit {
    // a trace (-Dntmgunfeel.trace): NTM's spread draws from the new bullet's own random, a fresh one each time; seeded
    // from the trace's seed by the order of the shots, so every run fires the same bullets
    @Inject(method = "setThrowableHeading", at = @At("HEAD"), remap = true)
    private void gunfeel$traceSpread(double x, double y, double z, float velocity, float inaccuracy, CallbackInfo ci) {
        EntityThrowableNT self = (EntityThrowableNT) (Object) this;
        if (Trace.ON && !self.worldObj.isRemote) ((EntityRandomAccess) self).gunfeel$rand().setSeed(Rng.spread());
    }

    /** the blocks this bullet already paid for */
    @Unique private final PaidBlocks gunfeel$paid = new PaidBlocks();

    @WrapOperation(method = "onUpdate", remap = true, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;func_147447_a(Lnet/minecraft/util/Vec3;Lnet/minecraft/util/Vec3;ZZZ)Lnet/minecraft/util/MovingObjectPosition;"))
    private MovingObjectPosition gunfeel$blocks(World world, Vec3 from, Vec3 to, boolean liquids, boolean noBox, boolean last,
            Operation<MovingObjectPosition> original) {
        if (world.isRemote || !((Object) this instanceof EntityBulletBaseMK4 bullet)) return original.call(world, from, to, liquids, noBox, last);
        // through the blocks that do not stop a bullet, piercing what it can (BulletServer); NTM takes a miss as null
        Vec3 start = gunfeel$start(from);
        BlockHit hit = BulletServer.clip(bullet, world, start, to, gunfeel$paid);
        // the stand: the blocks a player's bullet went through
        if (ClientHitsBase.standLog)
            gunfeel$paid.forEach(p -> ClientHits.standPierced(bullet, PosLong.blockX(p), PosLong.blockY(p), PosLong.blockZ(p), start));
        return hit.miss() ? null : hit;
    }

    @WrapOperation(method = "onUpdate", remap = true, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/util/AxisAlignedBB;calculateIntercept(Lnet/minecraft/util/Vec3;Lnet/minecraft/util/Vec3;)Lnet/minecraft/util/MovingObjectPosition;"))
    private MovingObjectPosition gunfeel$clip(AxisAlignedBB box, Vec3 from, Vec3 to, Operation<MovingObjectPosition> original) {
        if (!((Object) this instanceof EntityBulletBaseMK4)) return original.call(box, from, to);
        // a player's bullet: the point its client reported, whatever the path (ClientHits)
        if (box instanceof ModelAABB model && model.client()) return original.call(box, from, to);
        Vec3 start = gunfeel$start(from);
        // 26.2's AABB.contains: the least sides in, the greatest out (isVecInside leaves out both)
        if (start.xCoord >= box.minX && start.xCoord < box.maxX && start.yCoord >= box.minY && start.yCoord < box.maxY
                && start.zCoord >= box.minZ && start.zCoord < box.maxZ)
            return new MovingObjectPosition(0, 0, 0, -1, Vec3.createVectorHelper(start.xCoord, start.yCoord, start.zCoord));
        return original.call(box, start, to);
    }

    // always a vector of its own when it is not `from`: the game's ray moves the one it is given
    @Unique
    private Vec3 gunfeel$start(Vec3 from) {
        EntityThrowableNT self = (EntityThrowableNT) (Object) this;
        if (self.ticksInAir != 1) return from;
        EntityLivingBase shooter = self.getThrower();
        if (shooter == null) return from;
        // only a bullet fired from the shooter's gun; one spawned elsewhere (Shredder's plasma drops at the beam's
        // end) starts where it is
        Vec3 eye = BulletServer.eyes(shooter);
        return eye.squareDistanceTo(from) < 9.0 ? eye : from;
    }
}
