package acup.ntmarms.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.backport.client.itemmodel.ItemQuads;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.ntmarms.KeptQuads;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;

@Mixin(value = ItemQuads.class, remap = false)
public abstract class MixinKeptQuads {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$kept(MultiBufferSource buffers, PoseStack.Pose pose, ItemDisplayContext context, int light, int overlay,
            int[] tints, List<?> quads, Enum<?> foil, CallbackInfo ci) {
        if ((foil == null || foil.name().equals("NONE")) && KeptQuads.list(buffers, pose, light, overlay, tints, quads)) ci.cancel();
    }
}
