package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.items.weapon.sedna.factory.XFactoryCatapult;

import acup.gunfeel.nuke.MiniNukeCloud;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// Server: the muke of the Fat Man's shells, which NTM sends by a method of its own: as MixinMiniNukeSend has the others
@Mixin(value = XFactoryCatapult.class, remap = false)
public abstract class MixinMiniNukeShell {
    @Inject(method = "sendMuke", at = @At("HEAD"), cancellable = true)
    private static void gunfeel$muke(Level level, Vec3 hit, boolean tinytot, boolean balefire, CallbackInfo ci) {
        if (level instanceof ServerLevel server && MiniNukeCloud.instead(server, hit.x, hit.y + 0.5, hit.z, tinytot, balefire)) ci.cancel();
    }
}
