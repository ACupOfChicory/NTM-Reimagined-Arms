package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

// 1.21.1's only: DE draws the GL-54 through its 26.2 item model, as its own guns (see MixinDeGunItems). Client only.
@Mixin(targets = "com.hbm.backport.client.itemmodel.ItemModelBootstrap")
public abstract class MixinDeGunDraw {
    private static final ResourceLocation GUNFEEL$GUN = ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "gun_gl54");

    // the items it draws (their client extension and colours)
    @ModifyReturnValue(method = "hbm", at = @At("RETURN"))
    private static boolean gunfeel$drawGun(boolean ntm, Item item) {
        return ntm || GUNFEEL$GUN.equals(BuiltInRegistries.ITEM.getKey(item));
    }
}
