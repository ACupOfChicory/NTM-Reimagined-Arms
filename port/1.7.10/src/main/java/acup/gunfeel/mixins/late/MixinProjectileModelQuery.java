package acup.gunfeel.mixins.late;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.entity.projectile.EntityThrowableNT;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ClientHits;
import acup.gunfeel.ModelAABB;
import acup.gunfeel.ModelHits;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

/**
 * Server: NTM's thrown things (its bullets) meet a mob where its model is drawn (ModelHits; 26.2: MixinThrowableHit's
 * candidates and ModelAABB). A wing or an arm out of the mob's box is among the entities the tick looks at; a mob's box
 * is a ModelAABB, which NTM grows by 0.3 and crosses with the tick's way. The shot's shooter and speed are the hits'
 * context for the tick (a player's view of the mob, ModelHitsBase).
 */
@Mixin(value = EntityThrowableNT.class, remap = false)
public abstract class MixinProjectileModelQuery {
    @Shadow public abstract net.minecraft.entity.EntityLivingBase getThrower();
    @Shadow protected abstract double motionMult();

    @Unique private ModelHits.ShotContext gunfeel$shot;

    @Inject(method = "onUpdate", at = @At("HEAD"), remap = true)
    private void gunfeel$begin(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (self.worldObj.isRemote) return;
        double speed = Math.sqrt(self.motionX * self.motionX + self.motionY * self.motionY + self.motionZ * self.motionZ);
        gunfeel$shot = ModelHits.beginProjectile(getThrower(), speed * motionMult());
    }

    @Inject(method = "onUpdate", at = @At("RETURN"), remap = true)
    private void gunfeel$end(CallbackInfo ci) {
        if (((Entity) (Object) this).worldObj.isRemote) return;
        ModelHits.endShot(gunfeel$shot);
        gunfeel$shot = null;
    }

    @WrapOperation(method = "onUpdate", remap = true, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;getEntitiesWithinAABBExcludingEntity(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/AxisAlignedBB;)Ljava/util/List;"))
    @SuppressWarnings("unchecked")
    private List<Entity> gunfeel$candidates(World world, Entity except, AxisAlignedBB area, Operation<List<Entity>> original) {
        List<Entity> list = original.call(world, except, area);
        // a player's bullet: the mobs its client hit too, wherever they are here (ClientHits)
        if (ClientHits.decides(this)) list = ClientHits.candidates((EntityBulletBaseMK4) (Object) this, list);
        return ModelHits.candidates(world, except, list, area, e -> true);
    }

    // another entity's box (not the bullet's own): a ModelAABB
    @WrapOperation(method = "onUpdate", remap = true, at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.GETFIELD, remap = true,
            target = "Lnet/minecraft/entity/Entity;boundingBox:Lnet/minecraft/util/AxisAlignedBB;"))
    private AxisAlignedBB gunfeel$box(Entity entity, Operation<AxisAlignedBB> original) {
        AxisAlignedBB box = original.call(entity);
        return entity == (Object) this || entity.worldObj.isRemote || box == null ? box : new ModelAABB(entity, box, ClientHits.decides(this) ? (EntityBulletBaseMK4) (Object) this : null);
    }
}
