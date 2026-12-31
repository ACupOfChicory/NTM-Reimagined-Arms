package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.explosion.MiniNukeExplosion;

import acup.ntmarms.nuke.MiniNukeCloud;

import net.minecraft.world.level.Level;

// Server: the radius of NTM's small nukes that send their muke before the blast (MiniNukeExplosion: the artillery mini
// nuke, HIMARS, the Micro missile, the UFO, the waffle), for MiniNukeCloud to size the cloud by. Not applied: those
// clouds take the Fat Mine's size.
@Mixin(value = MiniNukeExplosion.class, remap = false)
public abstract class MixinMiniNukeParams {
    @Inject(method = "detonate", at = @At("HEAD"))
    private void ntmarms$small(Level level, double x, double y, double z, CallbackInfo ci) {
        MiniNukeCloud.hint(level, x, y + 0.5, z, ((MiniNukeExplosion) (Object) this).blastRadius());
    }
}
