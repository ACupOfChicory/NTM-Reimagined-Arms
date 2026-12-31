package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.client.ClientRegistry;
import com.hbm.items.weapon.sedna.GunBaseNTItem;

import acup.ntmarms.Config;
import acup.ntmarms.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

@Mixin(value = ClientRegistry.class, remap = false)
public abstract class MixinClientRegistry {
    // Replace NTM's ammo counter and durability bar next to the hotbar with the corner HUD.
    @Inject(method = "renderGunHudComponents", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$hud(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (!Config.enabled || !Config.cornerHud) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof GunBaseNTItem gun)) return;
        Hud.render(graphics, player, stack, gun);
        ci.cancel();
    }

    // The dynamic crosshair in place of NTM's (DynamicCrosshair); NTM's own for the Stinger and the guns of no class.
    // Neither for the GL-54 while its ammo menu is open.
    @Inject(method = "renderGunCrosshair", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$crosshair(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (acup.ntmarms.RadialMenu.hidesCrosshair() || acup.ntmarms.crosshair.DynamicCrosshair.render(graphics)) ci.cancel();
    }
}
