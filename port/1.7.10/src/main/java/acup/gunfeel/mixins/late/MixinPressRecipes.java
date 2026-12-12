package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.inventory.recipes.AmmoPressRecipes;
import com.hbm.inventory.recipes.loader.SerializableRecipe;

import acup.gunfeel.ammo.PressRecipes;

// The mod's ammo press recipes (PressRecipes): NTM fills each of its recipe lists anew from its defaults, the player's file
// or the server's, and calls this on the list after any of them
@Mixin(value = SerializableRecipe.class, remap = false)
public abstract class MixinPressRecipes {
    @Inject(method = "registerPost", at = @At("RETURN"), require = 1)
    private void gunfeel$ours(CallbackInfo ci) {
        if ((Object) this instanceof AmmoPressRecipes) PressRecipes.append(AmmoPressRecipes.recipes);
    }
}
