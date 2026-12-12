package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.impl.ItemGunStinger;

import acup.gunfeel.Config;
import acup.gunfeel.Hud;
import acup.gunfeel.compat.Feature;
import acup.gunfeel.crosshair.DynamicCrosshair;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;

// NTM's HUD of a gun (26.2: MixinClientRegistry): the Stinger has a whole one of its own, its counters go as the others'
@Mixin(value = {ItemGunBaseNT.class, ItemGunStinger.class}, remap = false)
public abstract class MixinGunHud {
    @Inject(method = "renderHUD", at = @At("HEAD"), cancellable = true)
    private void gunfeel$hud(RenderGameOverlayEvent.Pre event, ElementType type, EntityPlayer player, ItemStack stack, CallbackInfo ci) {
        int width = event.resolution.getScaledWidth(), height = event.resolution.getScaledHeight();
        if (type == ElementType.CROSSHAIRS) {
            // the dynamic crosshair in place of NTM's (DynamicCrosshair); NTM's own for the Stinger and the guns of no class
            if (!DynamicCrosshair.render(width, height, event.partialTicks)) return;
            event.setCanceled(true);
        } else if (type == ElementType.HOTBAR) {
            // the corner HUD in place of NTM's ammo counter and durability bar next to the hotbar
            if (!Config.enabled || !Config.cornerHud || !Feature.HUD.on()) return;
            Hud.render(width, height, player, stack);
        } else return;
        ci.cancel();
        // as NTM leaves it
        Minecraft.getMinecraft().renderEngine.bindTexture(Gui.icons);
    }
}
