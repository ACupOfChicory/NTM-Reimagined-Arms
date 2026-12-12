package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;

import acup.gunfeel.DrawCapture;
import net.minecraft.client.model.ModelRenderer;

// The game's box models under a renderer run for its triangles (RenderedMesh): taken at the call of a part's display list,
// where GL's matrix is the part's own; its children come the same way. Asked at every part the game draws: a condition makes no
// object, as a wrapped call would. Angelica redirects the same call, which this one goes round.
@Mixin(ModelRenderer.class)
public abstract class MixinModelRendererCapture {
    @WrapWithCondition(method = {"render", "renderWithRotation"}, at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glCallList(I)V", remap = false))
    private boolean gunfeel$boxes(int list, float scale) {
        return !DrawCapture.on() || !DrawCapture.boxes((ModelRenderer) (Object) this, scale);
    }

    @Inject(method = "compileDisplayList", at = @At("HEAD"))
    private void gunfeel$compiling(float scale, CallbackInfo ci) {
        if (DrawCapture.on()) DrawCapture.compiling(true);
    }

    @Inject(method = "compileDisplayList", at = @At("RETURN"))
    private void gunfeel$compiled(float scale, CallbackInfo ci) {
        if (DrawCapture.on()) DrawCapture.compiling(false);
    }
}
