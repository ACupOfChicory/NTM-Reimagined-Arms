package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.client.gui.TurretBaseScreen;
import com.hbm.inventory.container.TurretBaseMenu;

import acup.ntmarms.TurretHealth;
import acup.ntmarms.TurretHits;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

// Client: what the turret has left, over its window: NTM's own picture has no room for a line
@Mixin(value = TurretBaseScreen.class, remap = false)
public abstract class MixinTurretScreen {
    @Inject(method = "extractLabels", at = @At("TAIL"), require = 1)
    private void ntmarms$strength(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        TurretBaseMenu menu = (TurretBaseMenu) ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) (Object) this).getMenu();
        TurretHealth health = TurretHits.health(menu.blockEntity());
        if (health == null) return;
        int colour = switch (health.look()) {
            case SOUND -> 0xFFFFFFFF;
            case SMOKING -> 0xFFFFAA00;
            case SPARKING -> 0xFFFF5555;
        };
        graphics.text(Minecraft.getInstance().font, TurretHits.line(health), 8, -11, colour, true);
    }
}
