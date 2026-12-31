package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// how long the held item's name is still shown over the hotbar, in ticks (RadialMenu)
//? if >=26 {
@Mixin(net.minecraft.client.gui.Hud.class)
//?} else {
/*@Mixin(net.minecraft.client.gui.Gui.class)
*///?}
public interface HudAccess {
    @Accessor("toolHighlightTimer")
    int ntmarms$nameTicks();
}
