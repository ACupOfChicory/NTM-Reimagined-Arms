package acup.gunfeel.mixin;

import acup.gunfeel.scope.ScopeCamera;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// The world's field of view as a scope is looked through: ScopeCamera's.
@Mixin(value = ItemRenderWeaponBase.class, remap = false)
public abstract class MixinScopeFov {
    @ModifyReturnValue(method = "adjustViewFov", at = @At("RETURN"))
    private static float gunfeel$scope(float ntm, float plain) {
        var mc = Minecraft.getInstance();
        return mc.player == null || mc.getCameraEntity() != mc.player ? ntm : ScopeCamera.fov(plain, ntm);
    }
}
