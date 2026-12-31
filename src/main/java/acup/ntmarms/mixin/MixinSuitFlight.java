package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.client.ArmorMovementHandler;

import acup.ntmarms.SuitShock;
import net.minecraft.client.Minecraft;

// The DNS suit's flight after a hit (SuitShock): NTM moves its wearer here, on the client alone
@Mixin(value = ArmorMovementHandler.class, remap = false)
public abstract class MixinSuitFlight {
    @Inject(method = "clientTick", at = @At("RETURN"), require = 1)
    private static void ntmarms$held(CallbackInfo ci) {
        SuitShock.flown(Minecraft.getInstance().player);
    }
}
