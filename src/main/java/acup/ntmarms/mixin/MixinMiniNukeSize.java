package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.explosion.vanillant.ComposableExplosion;

import acup.ntmarms.NtmBlast;
import acup.ntmarms.nuke.MiniNukeCloud;

// Server: a blast's radius where it goes off, for the muke NTM sends there right after (the Fat Mine, the Fat Man's
// shells, the grenades: MiniNukeCloud sizes the cloud by it). Not applied: those clouds take the Fat Mine's size.
@Mixin(value = ComposableExplosion.class, remap = false)
public abstract class MixinMiniNukeSize {
    @Inject(method = "<init>*", at = @At("RETURN"))
    private void ntmarms$size(CallbackInfo ci) {
        ComposableExplosion self = (ComposableExplosion) (Object) this;
        MiniNukeCloud.hint(NtmBlast.level(self), NtmBlast.x(self), NtmBlast.y(self), NtmBlast.z(self), NtmBlast.size(self));
    }
}
