package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

// 1.21.1 only: 26.2's Entity.lastKnownSpeed, which 1.21.1 lacks, for the shared EntityAccess (its @Accessor reads this
// field): the step the entity made over its last tick, counted once a tick at the start of its tick as 26.2's
// Entity.computeSpeed does (position less the last tick's). Applied before the accessor (priority 900).
@Mixin(value = Entity.class, priority = 900)
public abstract class MixinEntityKnownSpeed {
    private Vec3 lastKnownSpeed = Vec3.ZERO;
    private Vec3 gunfeel$lastKnownPosition;

    @Shadow
    public abstract Vec3 position();

    @Inject(method = "baseTick", at = @At("HEAD"))
    private void gunfeel$computeSpeed(CallbackInfo ci) {
        Vec3 now = position();
        lastKnownSpeed = gunfeel$lastKnownPosition == null ? Vec3.ZERO : now.subtract(gunfeel$lastKnownPosition);
        gunfeel$lastKnownPosition = now;
    }
}
