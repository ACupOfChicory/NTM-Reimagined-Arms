package acup.ntmarms.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.mob.FBIEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.ai.FbiPath;
import acup.ntmarms.ai.FbiPathBase;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;

// Server: NTM's FBI agent searches a path 16 blocks towards its target every tick, and its goals put their own in
// before the navigation ticks on it. Its last path goes back in instead while its point stays within FbiPathBase.RADIUS
// and for at most FbiPathBase.MAX_AGE ticks: the navigation as busy as with a new one, for no search. Left to NTM
// with another mod's mixin in FBIEntity (FbiPath.on).
@Mixin(value = FBIEntity.class, remap = false)
public abstract class MixinFbiPath {
    @Unique private @Nullable Path ntmarms$path;
    @Unique private boolean ntmarms$had;
    @Unique private double ntmarms$x, ntmarms$y, ntmarms$z;
    @Unique private int ntmarms$at;

    @WrapOperation(method = "customServerAiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;moveTo(DDDD)Z"))
    private boolean ntmarms$path(PathNavigation navigation, double x, double y, double z, double speed, Operation<Boolean> original) {
        int now = ((Mob) (Object) this).tickCount;
        if (FbiPath.on() && !FbiPathBase.rebuild(ntmarms$had, ntmarms$x, ntmarms$y, ntmarms$z, x, y, z, now - ntmarms$at,
                ntmarms$path != null && ntmarms$path.isDone(), FbiPathBase.RADIUS, FbiPath.MAX_AGE)) {
            if (FbiPath.COUNT) FbiPathBase.reused++;
            return navigation.moveTo(ntmarms$path, speed);
        }
        boolean moving = original.call(navigation, x, y, z, speed);
        ntmarms$path = navigation.getPath();
        // no path found (an agent in the air): nothing to put back, the next tick searches again as NTM does
        ntmarms$had = ntmarms$path != null;
        ntmarms$x = x;
        ntmarms$y = y;
        ntmarms$z = z;
        ntmarms$at = now;
        if (FbiPath.COUNT) FbiPathBase.searched++;
        return moving;
    }

    // the stand's counts: the navigation done as the tick begins (what EntityAIBreaking reads), and whether the
    // navigation then ticked on the agent's own path (its goals did not put theirs in)
    @Inject(method = "tick", at = @At("HEAD"))
    private void ntmarms$countStart(CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (!FbiPath.COUNT || self.level().isClientSide() || self.getTarget() == null) return;
        FbiPathBase.ticks++;
        if (self.getNavigation().isDone()) FbiPathBase.doneAtStart++;
    }

    @Inject(method = "customServerAiStep", at = @At("HEAD"))
    private void ntmarms$countFollowed(ServerLevel level, CallbackInfo ci) {
        if (FbiPath.COUNT && ntmarms$path != null && ((Mob) (Object) this).getNavigation().getPath() == ntmarms$path) FbiPathBase.followed++;
    }
}
