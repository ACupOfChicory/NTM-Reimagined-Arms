package acup.gunfeel.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.mob.EntityFBI;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ai.FbiPath;
import acup.gunfeel.ai.FbiPathBase;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;

// Server: NTM's FBI agent searches a path 16 blocks towards its target every tick, and its goals put their own in
// before the navigation ticks on it. Its last path goes back in instead while its point stays within FbiPathBase.RADIUS
// and for at most FbiPathBase.MAX_AGE ticks: the navigation as busy as with a new one, for no search. Left to NTM
// with another mod's mixin in EntityFBI (FbiPath.on).
@Mixin(value = EntityFBI.class, remap = false)
public abstract class MixinFbiPath {
    @Unique private @Nullable Path gunfeel$path;
    @Unique private boolean gunfeel$had;
    @Unique private double gunfeel$x, gunfeel$y, gunfeel$z;
    @Unique private int gunfeel$at;

    @WrapOperation(method = "customServerAiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;moveTo(DDDD)Z"))
    private boolean gunfeel$path(PathNavigation navigation, double x, double y, double z, double speed, Operation<Boolean> original) {
        int now = ((Mob) (Object) this).tickCount;
        if (FbiPath.on() && !FbiPathBase.rebuild(gunfeel$had, gunfeel$x, gunfeel$y, gunfeel$z, x, y, z, now - gunfeel$at,
                gunfeel$path != null && gunfeel$path.isDone(), FbiPathBase.RADIUS, FbiPath.MAX_AGE)) {
            if (FbiPath.COUNT) FbiPathBase.reused++;
            return navigation.moveTo(gunfeel$path, speed);
        }
        boolean moving = original.call(navigation, x, y, z, speed);
        gunfeel$path = navigation.getPath();
        // no path found (an agent in the air): nothing to put back, the next tick searches again as NTM does
        gunfeel$had = gunfeel$path != null;
        gunfeel$x = x;
        gunfeel$y = y;
        gunfeel$z = z;
        gunfeel$at = now;
        if (FbiPath.COUNT) FbiPathBase.searched++;
        return moving;
    }

    // the stand's counts: the navigation done as the tick begins (what EntityAIBreaking reads), and whether the
    // navigation then ticked on the agent's own path (its goals did not put theirs in)
    @Inject(method = "tick", at = @At("HEAD"))
    private void gunfeel$countStart(CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (!FbiPath.COUNT || self.level().isClientSide() || self.getTarget() == null) return;
        FbiPathBase.ticks++;
        if (self.getNavigation().isDone()) FbiPathBase.doneAtStart++;
    }

    @Inject(method = "customServerAiStep", at = @At("HEAD"))
    private void gunfeel$countFollowed(ServerLevel level, CallbackInfo ci) {
        if (FbiPath.COUNT && gunfeel$path != null && ((Mob) (Object) this).getNavigation().getPath() == gunfeel$path) FbiPathBase.followed++;
    }
}
