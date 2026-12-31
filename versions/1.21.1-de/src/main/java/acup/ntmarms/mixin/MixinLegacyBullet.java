package acup.ntmarms.mixin;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityBullet;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.BulletServer;
import acup.ntmarms.DebugLog;
import acup.ntmarms.HeadDamage;
import acup.ntmarms.LegacyBullets;
import acup.ntmarms.ModelAABB;
import acup.ntmarms.ModelHits;
import net.minecraft.core.BlockPos;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Server: NTM's old bullet (the hunter chopper's, the cyber crab's) through the mod's systems, see LegacyBullets.
// Its tick meets the creatures by their boxes (model boxes, ModelAABB) and then hits the nearest at its middle: here
// the point where the model was met is kept for the damage. A block on its path goes by the bullet rules, and where it
// stops a hole is sent. A "critical" one (the crab's) flies through blocks in NTM and still does.
@Mixin(value = EntityBullet.class, remap = false)
public abstract class MixinLegacyBullet {
    @Shadow public double damage;
    @Shadow public Entity shootingEntity;

    @Shadow public abstract boolean getIsCritical();

    // this tick: where each creature's model was met, the one hit and where, the block it stopped in
    @Unique private final Map<Entity, Vec3> ntmarms$met = new IdentityHashMap<>();
    @Unique private Vec3 ntmarms$point;
    @Unique private BlockHitResult ntmarms$stuck;
    // the creatures it went through (none before the first)
    @Unique private acup.ntmarms.HitOnce<Entity> ntmarms$through;
    // the zone's multiplier the first hurt worked out, for the second one
    @Unique private float ntmarms$multiplier = 1F;
    // the zones' failure is written to the log once
    @Unique private static boolean ntmarms$warned;

    @Inject(method = "tick", at = @At("HEAD"))
    private void ntmarms$begin(CallbackInfo ci) {
        ntmarms$met.clear();
        ntmarms$point = null;
        ntmarms$stuck = null;
        ntmarms$multiplier = 1F;
    }

    // a creature whose model reaches out of its box is met too (as NTM's bullets, MixinThrowableHit)
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<Entity> ntmarms$candidates(Level level, Entity except, AABB area) {
        List<Entity> found = level.getEntities(except, area);
        if (level.isClientSide() || !LegacyBullets.on()) return found;
        found = ModelHits.candidates(level, except, found, area, e -> true);
        // it flies on through what it hits, and a model is met from inside too: each once
        if (ntmarms$through == null || found.stream().noneMatch(ntmarms$through::had)) return found;
        return found.stream().filter(e -> !ntmarms$through.had(e)).toList();
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/AABB;clip(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Ljava/util/Optional;"))
    private Optional<Vec3> ntmarms$clip(AABB box, Vec3 from, Vec3 to) {
        Optional<Vec3> out = box.clip(from, to);
        if (out.isPresent() && box instanceof ModelAABB model) ntmarms$met.put(model.entity(), out.get());
        return out;
    }

    @WrapOperation(method = "tick", at = @At(value = "NEW", target = "(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/EntityHitResult;"))
    private EntityHitResult ntmarms$hit(Entity entity, Operation<EntityHitResult> original) {
        ntmarms$point = ntmarms$met.get(entity);
        if (!entity.level().isClientSide()) {
            if (ntmarms$through == null) ntmarms$through = new acup.ntmarms.HitOnce<>();
            ntmarms$through.first(entity);
        }
        ntmarms$stuck = null; // a creature before the block: it hits the creature
        return original.call(entity);
    }

    // NTM hurts with its damage, or (the creature still shielded by its last hit) that plus the last hit; what of it
    // gets past the armour is multiplied by the zone of the place it met (HeadDamage.attack), whichever of the two lands
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ntmarms$hurt(Entity target, DamageSource source, float amount, Operation<Boolean> original) {
        float multiplier = 1F;
        try {
            if (ntmarms$point != null && LegacyBullets.on()) multiplier = LegacyBullets.multiplier(target, ntmarms$point);
        } catch (RuntimeException e) {
            // the zones failed: it hits as in NTM rather than take the server's tick down
            multiplier = 1F;
            if (!ntmarms$warned) {
                ntmarms$warned = true;
                DebugLog.LOGGER.warn("NTM's old bullet: its head and limb zones failed, it hits as in NTM", e);
            }
        }
        ntmarms$multiplier = multiplier;
        if (!(target instanceof LivingEntity living)) return original.call(target, source, amount);
        return HeadDamage.attack(living, amount, multiplier, d -> original.call(target, source, d));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ntmarms$hurtAgain(LivingEntity target, DamageSource source, float amount, Operation<Boolean> original) {
        return HeadDamage.attack(target, amount, ntmarms$multiplier, d -> original.call(target, source, d));
    }

    // the bullet rules: a block it breaks and flies on through is not met; the path goes on behind it. NTM's old bullet
    // flies on through the creatures it hits, so a block behind one is met as well
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"))
    private BlockHitResult ntmarms$blocks(Level level, ClipContext context) {
        BlockHitResult hit = level.clip(context);
        if (level.isClientSide() || getIsCritical() || !LegacyBullets.on()) return hit;
        Entity self = (Entity) (Object) this;
        Vec3 to = context.getTo();
        for (int i = 0; hit.getType() == HitResult.Type.BLOCK; i++) {
            if (i == 8) { // a stack of broken blocks past the limit: it stops in this one
                ntmarms$stuck = hit;
                return hit;
            }
            int got = BulletServer.blockHit(self, shootingEntity, (float) damage, hit);
            if (got == 1) return hit; // broke, and stops there: no block left for a hole
            if (got == 0) {
                ntmarms$stuck = hit;
                return hit;
            }
            Vec3 dir = to.subtract(hit.getLocation());
            if (dir.lengthSqr() < 1e-12) return BlockHitResult.miss(to, hit.getDirection(), BlockPos.containing(to));
            hit = level.clip(new ClipContext(hit.getLocation().add(dir.normalize().scale(1e-3)), to, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, self));
        }
        return hit;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void ntmarms$hole(CallbackInfo ci) {
        BlockHitResult stuck = ntmarms$stuck;
        ntmarms$stuck = null;
        if (stuck != null) LegacyBullets.stuck((EntityBullet) (Object) this, stuck);
    }
}
