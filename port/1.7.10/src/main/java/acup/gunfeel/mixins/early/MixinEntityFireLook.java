package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.fire.VoxelFire;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;

// Vanilla's fire on a burning entity (seen from outside) with NTM's fire as cubes (VoxelFire): its sheets of fire not
// drawn, the entity burns with cubes by its hitbox as NTM's burning does. The fire on the screen in first person, fire
// blocks and lava are vanilla's; with a shader pack all of it is
@Mixin(Render.class)
public abstract class MixinEntityFireLook {
    @ModifyExpressionValue(method = "doRenderShadowAndFire",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;canRenderOnFire()Z"))
    private boolean gunfeel$fireLook(boolean burning, @Local(argsOnly = true) Entity entity) {
        return burning && !VoxelFire.vanillaBurning(entity);
    }
}
