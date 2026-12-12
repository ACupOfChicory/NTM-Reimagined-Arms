package acup.gunfeel.mixins.late;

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
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.world.World;

// Server: NTM's FBI agent searches a path 16 blocks towards its target every tick (updateAITasks, NTM's partial search),
// and its goals put their own in before the navigation ticks on it. Its last path goes back in instead while the
// target stays within FbiPathBase.RADIUS and for at most FbiPathBase.MAX_AGE ticks: the navigation as busy as with a
// new one, for no search (26.2: MixinFbiPath). Left to NTM with another mod's mixin in EntityFBI (FbiPath.on).
@Mixin(value = EntityFBI.class, remap = false)
public abstract class MixinFbiPath {
    @Unique private @Nullable PathEntity gunfeel$path;
    @Unique private boolean gunfeel$had;
    @Unique private double gunfeel$x, gunfeel$y, gunfeel$z;
    @Unique private int gunfeel$at;

    @WrapOperation(method = "updateAITasks", remap = true, at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/pathfinder/PathFinderUtils;getPathEntityToEntityPartial(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;Lnet/minecraft/entity/Entity;FZZZZ)Lnet/minecraft/pathfinding/PathEntity;"))
    private @Nullable PathEntity gunfeel$path(World world, Entity from, Entity to, float range, boolean doors, boolean blocked,
            boolean water, boolean drown, Operation<PathEntity> original) {
        int now = ((Entity) (Object) this).ticksExisted;
        double x = to.posX, y = to.boundingBox.minY, z = to.posZ;
        if (FbiPath.on() && !FbiPathBase.rebuild(gunfeel$had, gunfeel$x, gunfeel$y, gunfeel$z, x, y, z, now - gunfeel$at,
                gunfeel$path != null && gunfeel$path.isFinished(), FbiPathBase.RADIUS, FbiPath.MAX_AGE)) {
            if (FbiPath.COUNT) FbiPathBase.reused++;
            return gunfeel$path;
        }
        PathEntity path = original.call(world, from, to, range, doors, blocked, water, drown);
        gunfeel$path = path;
        gunfeel$had = true;
        gunfeel$x = x;
        gunfeel$y = y;
        gunfeel$z = z;
        gunfeel$at = now;
        if (FbiPath.COUNT) FbiPathBase.searched++;
        return path;
    }

    // the stand's counts: the navigation done as the tick begins (what its door breaking reads; at its onLivingUpdate,
    // it has no onUpdate of its own), and whether the navigation then ticked on the agent's own path (its goals did not
    // put theirs in)
    @Inject(method = "onLivingUpdate", remap = true, at = @At("HEAD"))
    private void gunfeel$countStart(CallbackInfo ci) {
        EntityLiving self = (EntityLiving) (Object) this;
        if (!FbiPath.COUNT || self.worldObj.isRemote || self.getAttackTarget() == null) return;
        FbiPathBase.ticks++;
        if (self.getNavigator().noPath()) FbiPathBase.doneAtStart++;
    }

    @Inject(method = "updateAITasks", remap = true, at = @At("HEAD"))
    private void gunfeel$countFollowed(CallbackInfo ci) {
        if (FbiPath.COUNT && gunfeel$path != null && ((EntityLiving) (Object) this).getNavigator().getPath() == gunfeel$path) FbiPathBase.followed++;
    }
}
