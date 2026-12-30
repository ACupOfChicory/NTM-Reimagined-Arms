package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

// 1.21.1's only: DE draws the mod's guns through its 26.2 item model, as its own guns (see MixinDeGunItems). Client only.
@Mixin(targets = "com.hbm.backport.client.itemmodel.ItemModelBootstrap")
public abstract class MixinDeGunDraw {
    // the items it draws (their client extension and colours)
    @ModifyReturnValue(method = "hbm", at = @At("RETURN"))
    private static boolean gunfeel$drawGun(boolean ntm, Item item) {
        return ntm || acup.gunfeel.moreguns.GunMoves.drawnAsGun(BuiltInRegistries.ITEM.getKey(item).toString());
    }
}
