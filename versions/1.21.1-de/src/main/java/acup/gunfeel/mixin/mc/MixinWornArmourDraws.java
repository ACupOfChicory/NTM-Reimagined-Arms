package acup.gunfeel.mixin.mc;

import acup.gunfeel.NtmMeshHits;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.armortrim.ArmorTrim;
import org.spongepowered.asm.mixin.Mixin;

// 1.21.1 only: what the armour layer draws now, told by the layer itself. By the consumer (MixinBufferTypes) it is not
// always known: Iris, with a shader pack or without, draws the level's entities into buffers of its own
// (FullyBufferedMultiBufferSource, whose getBuffer never comes to vanilla's), and a trim's consumer wraps the buffer's
// (SpriteCoordinateExpander). A piece
// without its texture was taken as whole cubes: the helmet's empty hat half a pixel off it, sleeves down to the hand,
// boots up to the hip.
@Mixin(HumanoidArmorLayer.class)
public abstract class MixinWornArmourDraws {
    @WrapMethod(method = "renderModel(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/Model;ILnet/minecraft/resources/ResourceLocation;)V")
    private void gunfeel$piece(PoseStack stack, MultiBufferSource buffers, int light, Model model, int color, ResourceLocation texture,
            Operation<Void> original) {
        NtmMeshHits.armor(texture, true);
        try {
            original.call(stack, buffers, light, model, color, texture);
        } finally {
            NtmMeshHits.armor(texture, false);
        }
    }

    @WrapMethod(method = "renderTrim(Lnet/minecraft/core/Holder;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/armortrim/ArmorTrim;Lnet/minecraft/client/model/Model;Z)V")
    private void gunfeel$trim(Holder<ArmorMaterial> material, PoseStack stack, MultiBufferSource buffers, int light, ArmorTrim trim, Model model,
            boolean inner, Operation<Void> original) {
        NtmMeshHits.armor(null, true);
        try {
            original.call(material, stack, buffers, light, trim, model, inner);
        } finally {
            NtmMeshHits.armor(null, false);
        }
    }

    @WrapMethod(method = "renderGlint(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/Model;)V")
    private void gunfeel$glint(PoseStack stack, MultiBufferSource buffers, int light, Model model, Operation<Void> original) {
        NtmMeshHits.armor(null, true);
        try {
            original.call(stack, buffers, light, model);
        } finally {
            NtmMeshHits.armor(null, false);
        }
    }
}
