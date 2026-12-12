package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.fire.VoxelFire;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;

// 1.21.1's copy (no render states there): vanilla's fire on a burning entity seen from outside is drawn by the
// dispatcher when displayFireAnimation() says so; for one burning as NTM's (VoxelFire, the owner 11-19) it says no, the
// entity burns with cubes by its hitbox. The rest as the root's.
@Mixin(EntityRenderDispatcher.class)
public abstract class MixinEntityFireLook {
    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;displayFireAnimation()Z"))
    private boolean gunfeel$fireLook(boolean shown, @Local(argsOnly = true) Entity entity) {
        return shown && !VoxelFire.vanillaBurning(entity);
    }
}
