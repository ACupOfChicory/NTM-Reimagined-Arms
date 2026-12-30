package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.backport.client.rendertype.RenderTypes;
import com.hbm.render.item.weapon.sedna.ItemRenderAmat;
import com.hbm.render.item.weapon.sedna.ItemRenderAtlas;
import com.hbm.render.item.weapon.sedna.ItemRenderDoubleBarrel;
import com.hbm.render.item.weapon.sedna.ItemRenderFlamer;
import com.hbm.render.item.weapon.sedna.ItemRenderHeavyRevolver;
import com.hbm.render.item.weapon.sedna.ItemRenderHenry;
import com.hbm.render.item.weapon.sedna.ItemRenderLaserPistol;
import com.hbm.render.item.weapon.sedna.ItemRenderMaresleg;
import com.hbm.render.item.weapon.sedna.ItemRenderMinigun;
import com.hbm.render.item.weapon.sedna.ItemRenderMissileLauncher;
import com.hbm.render.item.weapon.sedna.ItemRenderSexy;
import com.hbm.render.item.weapon.sedna.ItemRenderShredder;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.RowSkins;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@Mixin(value = {ItemRenderAmat.class, ItemRenderAtlas.class, ItemRenderDoubleBarrel.class, ItemRenderFlamer.class, ItemRenderHeavyRevolver.class, ItemRenderHenry.class, 
        ItemRenderLaserPistol.class, ItemRenderMaresleg.class, ItemRenderMinigun.class, ItemRenderMissileLauncher.class, ItemRenderSexy.class, ItemRenderShredder.class}, remap = false)
public abstract class MixinRowSkin {
    @ModifyExpressionValue(method = "renderFirstPerson", at = @At(value = "FIELD",
            target = "body:Lnet/minecraft/client/renderer/RenderType;"))
    private RenderType gunfeel$body(RenderType ntm, @Local(argsOnly = true) ItemStack stack) {
        ResourceLocation own = RowSkins.of(stack);
        return own == null ? ntm : RenderTypes.entityCutout(own);
    }

    @ModifyExpressionValue(method = "restBody", at = @At(value = "FIELD",
            target = "texture:Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation gunfeel$rest(ResourceLocation ntm, @Local(argsOnly = true) ItemStack stack) {
        ResourceLocation own = RowSkins.of(stack);
        return own == null ? ntm : own;
    }
}
