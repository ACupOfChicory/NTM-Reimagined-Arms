package acup.gunfeel.mixins.late;

import java.util.List;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityBullet;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BlockHit;
import acup.gunfeel.BulletServer;
import acup.gunfeel.LegacyBullets;
import acup.gunfeel.ModelAABB;
import acup.gunfeel.ModelHits;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * Server: NTM's old bullet (the hunter chopper's, the cyber crab's) through the mod's systems, see LegacyBullets (26.2:
 * MixinLegacyBullet). Its tick meets the creatures where their models are (ModelAABB). A block on its path goes by the
 * bullet rules, and where it stops a hole is sent. A "critical" one (the crab's) flies through blocks in NTM and still
 * does. The zone's multiplier on its two hurts comes with HeadDamage.
 */
@Mixin(value = EntityBullet.class, remap = false)
public abstract class MixinLegacyBullet {
    @Shadow public double damage;
    @Shadow public Entity shootingEntity;

    @Shadow public abstract boolean getIsCritical();

    // the block it stopped in this tick, and how it flew there (NTM makes its motion the way left to the block)
    @Unique private BlockHit gunfeel$stuck;
    @Unique private double gunfeel$vx, gunfeel$vy, gunfeel$vz;

    @Inject(method = "onUpdate", remap = true, at = @At("HEAD"))
    private void gunfeel$begin(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        gunfeel$stuck = null;
        gunfeel$vx = self.motionX;
        gunfeel$vy = self.motionY;
        gunfeel$vz = self.motionZ;
    }

    // a creature whose model reaches out of its box is met too (as NTM's bullets, MixinProjectileModelQuery)
    @WrapOperation(method = "onUpdate", remap = true, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;getEntitiesWithinAABBExcludingEntity(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/AxisAlignedBB;)Ljava/util/List;"))
    private List<Entity> gunfeel$candidates(World level, Entity except, AxisAlignedBB area, Operation<List<Entity>> original) {
        List<Entity> found = original.call(level, except, area);
        return level.isRemote || !LegacyBullets.on() ? found : ModelHits.candidates(level, except, found, area, e -> true);
    }

    @WrapOperation(method = "onUpdate", remap = true, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, remap = true,
            target = "Lnet/minecraft/entity/Entity;boundingBox:Lnet/minecraft/util/AxisAlignedBB;"))
    private AxisAlignedBB gunfeel$box(Entity entity, Operation<AxisAlignedBB> original) {
        AxisAlignedBB box = original.call(entity);
        return box == null || entity.worldObj.isRemote || !LegacyBullets.on() ? box : new ModelAABB(entity, box);
    }

    @WrapOperation(method = "onUpdate", remap = true, at = @At(value = "NEW", remap = true,
            target = "(Lnet/minecraft/entity/Entity;)Lnet/minecraft/util/MovingObjectPosition;"))
    private MovingObjectPosition gunfeel$hit(Entity entity, Operation<MovingObjectPosition> original) {
        gunfeel$stuck = null; // a creature before the block: it hits the creature
        return original.call(entity);
    }

    // the bullet rules: a block it breaks and flies on through is not met; the path goes on behind it. NTM's old bullet
    // flies on through the creatures it hits, so a block behind one is met as well
    @WrapOperation(method = "onUpdate", remap = true, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;func_147447_a(Lnet/minecraft/util/Vec3;Lnet/minecraft/util/Vec3;ZZZ)Lnet/minecraft/util/MovingObjectPosition;"))
    private MovingObjectPosition gunfeel$blocks(World level, Vec3 from, Vec3 to, boolean liquids, boolean noBox, boolean last,
            Operation<MovingObjectPosition> original) {
        if (level.isRemote || getIsCritical() || !LegacyBullets.on()) return original.call(level, from, to, liquids, noBox, last);
        // the game's ray moves the point it is given
        Vec3 at = from;
        for (int i = 0;; i++) {
            MovingObjectPosition met = original.call(level, Vec3.createVectorHelper(at.xCoord, at.yCoord, at.zCoord), to, liquids, noBox, last);
            BlockHit hit = BlockHit.of(met);
            if (hit == null || hit.miss()) return met;
            // a stack of broken blocks past the limit: it stops in this one
            int got = i == 8 ? 0 : BulletServer.blockHit((Entity) (Object) this, shootingEntity, (float) damage, hit);
            if (got == 1) return hit; // broke, and stops there: no block left for a hole
            if (got == 0) {
                gunfeel$stuck = hit;
                return hit;
            }
            double dx = to.xCoord - hit.hitVec.xCoord, dy = to.yCoord - hit.hitVec.yCoord, dz = to.zCoord - hit.hitVec.zCoord;
            double left = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (left < 1e-6) return null;
            at = hit.hitVec.addVector(dx / left * 1e-3, dy / left * 1e-3, dz / left * 1e-3);
        }
    }

    @Inject(method = "onUpdate", remap = true, at = @At("RETURN"))
    private void gunfeel$hole(CallbackInfo ci) {
        BlockHit stuck = gunfeel$stuck;
        gunfeel$stuck = null;
        if (stuck != null) LegacyBullets.stuck((EntityBullet) (Object) this, gunfeel$vx, gunfeel$vy, gunfeel$vz, stuck);
    }
}
