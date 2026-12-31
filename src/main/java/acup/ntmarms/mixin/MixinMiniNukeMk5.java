package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.entity.logic.NukeExplosionMK5Entity;

import acup.ntmarms.nuke.MiniNukeCloud;

import net.minecraft.world.level.Level;

// Server: the radius of the MK5 blast the Fat Man's high-yield shell, the death blast and the Zeta bomblet start before
// their muke, for MiniNukeCloud to size
// the cloud by. Not applied: that cloud takes the Fat Mine's size.
@Mixin(value = NukeExplosionMK5Entity.class, remap = false)
public abstract class MixinMiniNukeMk5 {
    @Inject(method = "statFac(Lnet/minecraft/world/level/Level;IDDD)Lcom/hbm/entity/logic/NukeExplosionMK5Entity;", at = @At("HEAD"))
    private static void ntmarms$mk5(Level level, int r, double x, double y, double z, CallbackInfoReturnable<NukeExplosionMK5Entity> cir) {
        MiniNukeCloud.hint(level, x, y, z, r);
    }

    // EntityDeathBlast's (radius 40)
    @Inject(method = "statFacNoRad(Lnet/minecraft/world/level/Level;IDDD)Lcom/hbm/entity/logic/NukeExplosionMK5Entity;", at = @At("HEAD"))
    private static void ntmarms$mk5NoRad(Level level, int r, double x, double y, double z, CallbackInfoReturnable<NukeExplosionMK5Entity> cir) {
        MiniNukeCloud.hint(level, x, y, z, r);
    }
}
