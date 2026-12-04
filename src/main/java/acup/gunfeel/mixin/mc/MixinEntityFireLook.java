package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.fire.VoxelFire;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

// Vanilla's fire on a burning entity (seen from outside) with NTM's fire as cubes (VoxelFire, the owner 11-19): its
// sheets of fire not drawn, the entity burns with cubes by its hitbox as NTM's burning does. The fire on the screen in
// first person, fire blocks and lava are vanilla's; with an Iris shader pack all of it is
@Mixin(EntityRenderer.class)
public abstract class MixinEntityFireLook {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void gunfeel$fireLook(Entity entity, EntityRenderState state, float partial, CallbackInfo ci) {
        if (state.displayFireAnimation && VoxelFire.vanillaBurning(entity)) state.displayFireAnimation = false;
    }
}
