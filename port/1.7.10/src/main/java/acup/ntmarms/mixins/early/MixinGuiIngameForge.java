package acup.ntmarms.mixins.early;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.ntmarms.hitmarker.client.HitMarkerClient;
import acup.ntmarms.shock.client.ShockHud;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.GuiIngameForge;

// the places of the HUD 26.2 has layers for (ShockHud, HitMarkerClient)
@Mixin(GuiIngameForge.class)
public abstract class MixinGuiIngameForge {
    // the vignette, the pumpkin and the portal are drawn
    @Inject(method = "renderGameOverlay", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/multiplayer/PlayerControllerMP;enableEverythingIsScrewedUpMode()Z"))
    private void ntmarms$hud(float partial, boolean screen, int mouseX, int mouseY, CallbackInfo ci) {
        ShockHud.begin();
    }

    // right after the crosshair, also when someone took its place and cancelled it (NTM with every gun). Forge's own field
    @Inject(method = "renderGameOverlay", at = @At(value = "FIELD", ordinal = 0, opcode = Opcodes.GETSTATIC, remap = false,
            target = "Lnet/minecraftforge/client/GuiIngameForge;renderBossHealth:Z"))
    private void ntmarms$hitMarker(float partial, boolean screen, int mouseX, int mouseY, CallbackInfo ci) {
        ScaledResolution r = ntmarms$size();
        HitMarkerClient.draw(r.getScaledWidth(), r.getScaledHeight());
    }

    // all but the chat and the player list is drawn
    @Inject(method = "renderGameOverlay", at = @At(value = "INVOKE", ordinal = 0, remap = false,
            target = "Lnet/minecraftforge/client/GuiIngameForge;renderChat(II)V"))
    private void ntmarms$hudDone(float partial, boolean screen, int mouseX, int mouseY, CallbackInfo ci) {
        ScaledResolution r = ntmarms$size();
        ShockHud.end(r.getScaledWidth(), r.getScaledHeight());
    }

    // this frame's, the method makes it first
    @Unique
    private ScaledResolution ntmarms$size() {
        return ((GuiIngameForge) (Object) this).getResolution();
    }
}
