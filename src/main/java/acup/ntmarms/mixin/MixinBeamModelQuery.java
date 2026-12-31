package acup.ntmarms.mixin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import acup.ntmarms.ModelHits;
import com.hbm.entity.projectile.BulletBeamBaseEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = BulletBeamBaseEntity.class, remap = false)
public abstract class MixinBeamModelQuery {
    @WrapMethod(method="performHitscan")
    private void ntmarms$view(Operation<Void> original) {
        var previous=ModelHits.beginShot(((BulletBeamBaseEntity)(Object)this).getThrower());
        try{original.call();}finally{ModelHits.endShot(previous);}
    }
    //? if >=26 {
    // NTM's own search leaves out what a block hides, and a beam goes through some (BeamServer: "to" is where it stops)
    @WrapMethod(method = "traceEntities")
    private List<EntityHitResult> ntmarms$models(Vec3 from, Vec3 to, Operation<List<EntityHitResult>> original) {
        var self = (BulletBeamBaseEntity) (Object) this;
        AABB area = self.getBoundingBox().expandTowards(to.subtract(from)).inflate(1.0);
        var hits = new ArrayList<EntityHitResult>();
        for (Entity e : ModelHits.candidates(self.level(), self, self.level().getEntities(self, area, this::canHitEntity), area, this::canHitEntity))
            e.getBoundingBox().inflate(0.3).clip(from, to).ifPresent(at -> hits.add(new EntityHitResult(e, at)));
        hits.sort(Comparator.comparingDouble(hit -> from.distanceToSqr(hit.getLocation())));
        return hits;
    }

    @Shadow protected abstract boolean canHitEntity(Entity entity);
    //?} else {
    /*@Redirect(method = "performHitscan", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<Entity> ntmarms$modelCandidates(Level level, Entity except, AABB area) {
        return ModelHits.candidates(level, except, level.getEntities(except, area), area, e -> true);
    }
    *///?}
}
