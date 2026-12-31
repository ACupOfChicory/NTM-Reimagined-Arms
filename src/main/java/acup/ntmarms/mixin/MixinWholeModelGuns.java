package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.main.ResourceManager;
import com.hbm.render.item.weapon.sedna.GunRenderDefinition;
import com.hbm.render.loader.HFRWavefrontObject;

import acup.ntmarms.Arms;
import acup.ntmarms.NtmArms;

// Guns whose body NTM draws as one whole model instead of parts (the Coilgun, the M2, the Stinger): report it to Arms
// like a part. NTM draws the Sexy's bottle and the Tesla Cannon's toy by the same step: those are not the gun.
@Mixin(targets = "com.hbm.render.item.weapon.sedna.GunRenderDefinition$Whole", remap = false)
public abstract class MixinWholeModelGuns {
    @Shadow
    @Final
    private HFRWavefrontObject mesh;

    // the step's own argument is a private class of NTM's: its public face is Drawing
    @Inject(method = "draw", at = @At("HEAD"))
    private void ntmarms$wholeModel(@Coerce Object live, CallbackInfo ci) {
        if (NtmArms.current == null || mesh != ResourceManager.coilgun && mesh != ResourceManager.m2 && mesh != ResourceManager.stinger) return;
        Arms.part(((GunRenderDefinition.Drawing) live).pose(), mesh, -1);
    }
}
