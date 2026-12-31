package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.vertex.VertexConsumer;

import acup.ntmarms.KeptParts;
import net.minecraft.client.renderer.RenderType;

// Iris' buffers of the level and of its shadows: each type's drawn by the type at the end, as the game's
@Pseudo
@Mixin(targets = "net.irisshaders.batchedentityrendering.impl.SegmentedBufferBuilder", remap = false)
public abstract class MixinKeptIris {
    @Inject(method = "getBuffer", at = @At("RETURN"), require = 0)
    private void ntmarms$type(RenderType type, CallbackInfoReturnable<VertexConsumer> ci) {
        if (ci.getReturnValue() instanceof KeptParts.Buffer buffer) buffer.ntmarms$drawnBy(type);
    }
}
