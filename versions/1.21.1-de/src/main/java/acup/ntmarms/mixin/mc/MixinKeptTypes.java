package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.vertex.VertexConsumer;

import acup.ntmarms.KeptParts;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

// the game's own buffers alone: a source some mod makes of this class may do anything with what is written to it
@Mixin(MultiBufferSource.BufferSource.class)
public abstract class MixinKeptTypes {
    @Inject(method = "getBuffer", at = @At("RETURN"))
    private void ntmarms$type(RenderType type, CallbackInfoReturnable<VertexConsumer> ci) {
        if (((Object) this).getClass() == MultiBufferSource.BufferSource.class && ci.getReturnValue() instanceof KeptParts.Buffer buffer) buffer.ntmarms$drawnBy(type);
    }
}
