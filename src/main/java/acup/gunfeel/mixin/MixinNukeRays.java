package acup.gunfeel.mixin;

import java.util.HashSet;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.standard.AttenuatedRayBlockSelector;

import acup.gunfeel.nuke.WasteRays;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

// Server: NTM's big blasts (resolution 64: the mini nukes, the det charge, the shuttle) get their rays from WasteRays,
// the same blocks in the same order for less: a block looked up once a blast, not at every 0.3 of a ray through it.
// Left to NTM with an exploder, with a subclass, with another mod's mixin in the class (WasteRays.forNtm), or beside a
// moving build of Sable's (WasteRays.besideBuilt).
@Mixin(value = AttenuatedRayBlockSelector.class, remap = false)
public abstract class MixinNukeRays {
    @Shadow protected int resolution;

    @Inject(method = "allocate", at = @At("HEAD"), cancellable = true)
    private void gunfeel$rays(ComposableExplosion explosion, Level world, double x, double y, double z, float size, CallbackInfoReturnable<HashSet<BlockPos>> ci) {
        if (WasteRays.forNtm(this, explosion, resolution) && !WasteRays.besideBuilt(world, x, y, z, size))
            ci.setReturnValue(WasteRays.inWorld(explosion, world, x, y, z, size, resolution));
    }
}
