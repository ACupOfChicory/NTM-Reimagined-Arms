package acup.ntmarms.mixin;

import acup.ntmarms.scope.ScopeGlass;
import com.hbm.render.item.weapon.sedna.Stg77ItemRenderer;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// NTM brings the StG 77's scope to the eye by the narrowest view of the gun, from far off: ScopeGlass brings the gun itself.
@Mixin(value = Stg77ItemRenderer.class, remap = false)
public abstract class MixinScopeStg77 {
    @ModifyReturnValue(method = "getBaseFOV", at = @At("RETURN"))
    private float ntmarms$wide(float narrow, ItemStack stack) {
        return ScopeGlass.on(stack) ? 70F : narrow;
    }
}
