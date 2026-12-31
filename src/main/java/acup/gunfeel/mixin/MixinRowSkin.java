package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//? if >=26 {
import org.spongepowered.asm.mixin.injection.Coerce;

import com.hbm.render.item.weapon.sedna.GunRenderDefinition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.RowSkins;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

// the step of a gun's description that says its texture
@Mixin(targets = "com.hbm.render.item.weapon.sedna.GunRenderDefinition$Skin", remap = false)
public abstract class MixinRowSkin {
    // the drawing and the rest pose are NTM's private classes behind a public interface
    @WrapOperation(method = "draw", at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
            target = "Lcom/hbm/render/item/weapon/sedna/GunRenderDefinition$Live;skin:Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private void gunfeel$body(@Coerce Object live, RenderType ntm, Operation<Void> set) {
        Identifier own = RowSkins.of(((GunRenderDefinition.Reading) live).stack());
        set.call(live, own == null ? ntm : RenderTypes.entityCutout(own));
    }

    @WrapOperation(method = "pose", at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
            target = "Lcom/hbm/render/item/weapon/sedna/GunRenderDefinition$Rest;skin:Lnet/minecraft/resources/Identifier;"))
    private void gunfeel$rest(@Coerce Object rest, Identifier ntm, Operation<Void> set) {
        Identifier own = RowSkins.of(((GunRenderDefinition.Reading) rest).stack());
        set.call(rest, own == null ? ntm : own);
    }
}
//?} else {
/*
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
*///?}
