package acup.gunfeel.mixins.late;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.main.ModEventHandlerClient;

import acup.gunfeel.Config;
import acup.gunfeel.crosshair.DynamicCrosshair;
import cpw.mods.fml.common.gameevent.TickEvent;

// The dynamic crosshair jumps out with the kick, NTM's camera recoil or the mod's alike (26.2: MixinItemGunBaseNT at the
// head of clientRecoilTick): before NTM looks whether its recoil is on, and before MixinModEventHandlerClient takes it
@Mixin(value = ModEventHandlerClient.class, remap = false)
public abstract class MixinGunKick {
    @Inject(method = "clientTick", at = @At(value = "FIELD", ordinal = 0, opcode = Opcodes.GETSTATIC,
            target = "Lcom/hbm/config/ClientConfig;GUN_VISUAL_RECOIL:Lcom/hbm/config/RunningConfig$ConfigWrapper;"))
    private void gunfeel$kick(TickEvent.ClientTickEvent event, CallbackInfo ci) {
        if (Config.enabled) DynamicCrosshair.kick(ItemGunBaseNT.recoilVertical);
    }
}
