package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.DrawCapture;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;

// Items a block entity's renderer draws by RenderItem itself: not the block's (MixinRenderManagerCapture)
@Mixin(RenderItem.class)
public abstract class MixinRenderItemCapture {
    @Inject(method = "doRender(Lnet/minecraft/entity/item/EntityItem;DDDFF)V", at = @At("HEAD"), cancellable = true)
    private void gunfeel$notTheBlocks(EntityItem entity, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        if (DrawCapture.on()) ci.cancel();
    }

    @Inject(method = {"renderItemIntoGUI(Lnet/minecraft/client/gui/FontRenderer;Lnet/minecraft/client/renderer/texture/TextureManager;Lnet/minecraft/item/ItemStack;II)V",
            "renderItemAndEffectIntoGUI"}, at = @At("HEAD"), cancellable = true)
    private void gunfeel$noIcons(FontRenderer font, TextureManager textures, ItemStack stack, int x, int y, CallbackInfo ci) {
        if (DrawCapture.on()) ci.cancel();
    }
}
