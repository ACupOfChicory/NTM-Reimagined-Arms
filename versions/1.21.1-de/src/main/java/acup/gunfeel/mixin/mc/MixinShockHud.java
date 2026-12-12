package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import acup.gunfeel.shock.client.ShockHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.gui.GuiLayerManager;

// 1.21.1's copy (no render states there): the HUD's layers glitched while shocked, where Gui.render draws them (ShockHud)
@Mixin(Gui.class)
public abstract class MixinShockHud {
    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/gui/GuiLayerManager;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"))
    private void gunfeel$shock(GuiLayerManager layers, GuiGraphics graphics, DeltaTracker delta) {
        ShockHud.extract(layers, graphics, delta);
    }
}
