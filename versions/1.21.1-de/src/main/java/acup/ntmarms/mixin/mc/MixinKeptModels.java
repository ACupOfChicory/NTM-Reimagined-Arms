package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import acup.ntmarms.KeptQuads;
import net.minecraft.client.color.item.ItemColors;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;

// before the quads are gone through one by one, by the game or by Sodium in its place
@Mixin(ItemRenderer.class)
public abstract class MixinKeptModels {
    @Shadow @Final private ItemColors itemColors;

    @Inject(method = "renderModelLists", at = @At("HEAD"), cancellable = true)
    private void ntmarms$kept(BakedModel model, ItemStack stack, int light, int overlay, PoseStack pose, VertexConsumer to, CallbackInfo ci) {
        if (KeptQuads.model(model, to, pose.last(), light, overlay, tint -> stack.isEmpty() ? -1 : itemColors.getColor(stack, tint))) ci.cancel();
    }
}
