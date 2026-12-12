package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.handler.HbmKeybinds;
import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.main.ServerProxy;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.gas.client.GasClient;

// Client: a cough in the gas knocks the aim out of the hands and shuts it meanwhile (GasClient.aimKey): NTM finds its
// aim key up. Not applied: the player aims through a cough.
@Mixin(value = HbmKeybinds.class, remap = false)
public abstract class MixinGasAim {
    @WrapOperation(method = "handleProps(ZI)V",
            at = @At(value = "INVOKE", target = "Lcom/hbm/main/ServerProxy;getIsKeyPressed(Lcom/hbm/handler/HbmKeybinds$EnumKeybind;)Z"))
    private static boolean gunfeel$aim(ServerProxy proxy, EnumKeybind key, Operation<Boolean> original) {
        boolean down = original.call(proxy, key);
        return key == EnumKeybind.GUN_TERTIARY ? GasClient.aimKey(down) : down;
    }
}
