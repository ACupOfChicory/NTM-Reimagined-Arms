package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.explosion.MiniNukeAftermath;

import acup.ntmarms.nuke.MiniNukeCloud;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// Server: NTM's muke (the particles of its small nuclear blasts: the mines, the bombs, the grenades, the creatures) not
// sent; the cloud of NTM's bombs spawned in its place (MiniNukeCloud), where a player would see it. Not applied: NTM's
// muke particles stay. The blast's ground is laid waste either way. The Fat Man's shells: MixinMiniNukeShell.
@Mixin(value = MiniNukeAftermath.class, remap = false)
public abstract class MixinMiniNukeSend {
    @Inject(method = "cloud", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$muke(Level level, Vec3 at, double lift, boolean balefire, CallbackInfo ci) {
        if (level instanceof ServerLevel server && MiniNukeCloud.instead(server, at.x, at.y + lift, at.z, false, balefire)) ci.cancel();
    }
}
