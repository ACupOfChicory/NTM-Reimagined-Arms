package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.animloader.AnimatedModel;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;

import acup.gunfeel.DrawCapture;

// NTM's animated model (the transition seal) under a renderer run for its triangles (RenderedMesh): each shown part is
// kept at the call of its display list, whose triangles MixinColladaLists kept
@Mixin(value = AnimatedModel.class, remap = false)
public abstract class MixinAnimatedModelCapture {
    @WrapWithCondition(method = {"renderWithIndex", "render(Lcom/hbm/animloader/AnimatedModel$IAnimatedModelCallback;)V"},
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glCallList(I)V"))
    private boolean gunfeel$part(int list) {
        return !DrawCapture.on() || !DrawCapture.list(list);
    }
}
