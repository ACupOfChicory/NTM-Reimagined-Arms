package acup.gunfeel.mixin;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.client.render.GunItemRenderer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.RowSkins;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

@Mixin(value = GunItemRenderer.class, remap = false)
public abstract class MixinRowItem {
    //? if >=26 {
    @ModifyReturnValue(method = "upgradeState", at = @At("RETURN"))
    private static GunItemRenderer.UpgradeState gunfeel$row(GunItemRenderer.UpgradeState ntm, @Local(argsOnly = true) ItemStack stack) {
        Identifier own = RowSkins.of(stack);
        if (own == null || ntm.configurations().isEmpty()) return ntm;
        List<List<Identifier>> all = new ArrayList<>(ntm.configurations());
        List<Identifier> first = new ArrayList<>(all.getFirst());
        first.add(own);
        all.set(0, List.copyOf(first));
        return new GunItemRenderer.UpgradeState(List.copyOf(all));
    }

    @ModifyExpressionValue(method = "visitDraws", at = @At(value = "INVOKE",
            target = "Lcom/hbm/client/render/GunItemRenderer$BakedDraw;texture()Lnet/minecraft/resources/Identifier;"))
    private Identifier gunfeel$texture(Identifier ntm, @Local(argsOnly = true) GunItemRenderer.Argument argument) {
        List<List<Identifier>> all = argument.upgrades().configurations();
        return all.isEmpty() ? ntm : RowSkins.of(all.getFirst(), ntm);
    }
    //?} else {
    /*@ModifyReturnValue(method = "upgradeState", at = @At("RETURN"))
    private static GunItemRenderer.UpgradeState gunfeel$row(GunItemRenderer.UpgradeState ntm, @Local(argsOnly = true) ItemStack stack) {
        int number = RowSkins.number(stack);
        if (number == 0 || ntm.configurations().isEmpty()) return ntm;
        List<List<Integer>> all = new ArrayList<>(ntm.configurations());
        List<Integer> first = new ArrayList<>(all.getFirst());
        first.add(number);
        all.set(0, List.copyOf(first));
        return new GunItemRenderer.UpgradeState(List.copyOf(all));
    }

    @ModifyExpressionValue(method = "visitDraws", at = @At(value = "INVOKE",
            target = "Lcom/hbm/client/render/GunItemRenderer$BakedDraw;texture()Lnet/minecraft/resources/ResourceLocation;"))
    private Identifier gunfeel$texture(Identifier ntm, @Local(argsOnly = true) GunItemRenderer.Argument argument) {
        List<List<Integer>> all = argument.upgrades().configurations();
        return all.isEmpty() ? ntm : RowSkins.of(all.getFirst(), ntm);
    }
    *///?}
}
