package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.effect.EntityNukeTorex;

import acup.gunfeel.nuke.MiniNukeCloud;
import acup.gunfeel.nuke.client.MiniTorex;

// Client: a small nuclear blast's cloud (MiniNukeCloud) runs by the mod's own simulation (MiniTorex); it makes no sound
// and no shake of a bomb's. Not applied: a bomb's cloud and shock ring, drawn small.
@Mixin(value = EntityNukeTorex.class, remap = false)
public abstract class MixinMiniNukeTorex {
    @Inject(method = "onUpdate", at = @At("HEAD"), cancellable = true, remap = true)
    private void gunfeel$mini(CallbackInfo ci) {
        EntityNukeTorex self = (EntityNukeTorex) (Object) this;
        if (!self.worldObj.isRemote || !MiniNukeCloud.mini(self)) return;
        MiniTorex.tick(self);
        ci.cancel();
    }
}
