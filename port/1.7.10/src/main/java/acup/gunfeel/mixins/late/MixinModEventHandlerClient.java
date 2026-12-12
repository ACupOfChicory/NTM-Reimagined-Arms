package acup.gunfeel.mixins.late;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.main.ModEventHandlerClient;

import acup.gunfeel.CameraRecoil;
import acup.gunfeel.Config;
import acup.gunfeel.compat.Feature;
import cpw.mods.fml.common.gameevent.TickEvent;

@Mixin(value = ModEventHandlerClient.class, remap = false)
public abstract class MixinModEventHandlerClient {
    // NTM turns the camera 20 times a second by its recoil (26.2: ItemGunBaseNT.clientRecoilTick; here inline in
    // clientTick): the new impulse goes to CameraRecoil, which applies it each frame, and NTM's numbers are zeroed, so
    // its own code there turns the camera by nothing.
    @Inject(method = "clientTick", at = @At(value = "FIELD", target = "Lcom/hbm/items/weapon/sedna/ItemGunBaseNT;offsetVertical:F",
            opcode = Opcodes.GETSTATIC, ordinal = 0))
    private void gunfeel$recoilTick(TickEvent.ClientTickEvent event, CallbackInfo ci) {
        if (!Config.enabled || !Feature.RECOIL.on()) return;
        if (ItemGunBaseNT.recoilVertical != 0F || ItemGunBaseNT.recoilHorizontal != 0F) {
            CameraRecoil.addImpulse(ItemGunBaseNT.recoilVertical, ItemGunBaseNT.recoilHorizontal);
        }
        ItemGunBaseNT.recoilVertical = 0F;
        ItemGunBaseNT.recoilHorizontal = 0F;
        ItemGunBaseNT.offsetVertical = 0F;
        ItemGunBaseNT.offsetHorizontal = 0F;
    }
}
