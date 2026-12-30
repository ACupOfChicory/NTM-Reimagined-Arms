package acup.gunfeel.mixin;

import acup.gunfeel.scope.ScopeGlass;
import com.hbm.render.item.weapon.sedna.GunRenderDefinition;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// NTM draws no gun once it is aimed through a scope (its picture is over the screen then): ScopeGlass's guns are drawn on.
@Mixin(targets = "com.hbm.render.item.weapon.sedna.GunRenderDefinition$Live", remap = false)
public abstract class MixinScopeSteady {
    @ModifyReturnValue(method = "steadyAim", at = @At("RETURN"))
    private boolean gunfeel$drawn(boolean steady) {
        return steady && !ScopeGlass.on(((GunRenderDefinition.Reading) (Object) this).stack());
    }
}
