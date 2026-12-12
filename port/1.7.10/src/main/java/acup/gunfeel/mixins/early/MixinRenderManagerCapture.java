package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.DrawCapture;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;

// Entities a block entity's renderer draws (an item on a table, a spawner's mob) are not the block's (26.2: the recorder
// leaves submitItem and entities out)
@Mixin(RenderManager.class)
public abstract class MixinRenderManagerCapture {
    @Inject(method = "func_147939_a", at = @At("HEAD"), cancellable = true, remap = false)
    private void gunfeel$notTheBlocks(Entity entity, double x, double y, double z, float yaw, float partial, boolean hideBox,
            CallbackInfoReturnable<Boolean> cir) {
        if (DrawCapture.on()) cir.setReturnValue(false);
    }
}
