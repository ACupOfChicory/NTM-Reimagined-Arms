package acup.gunfeel.gl54;

import net.minecraft.client.gui.GuiGraphicsExtractor;
//? if >=26 {
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
//?} else {
/*import com.hbm.backport.client.gui.ContainerScreenCompat;
*///?}
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

// The magazine window: NTM's own dark crate GUI glued into one row of 8 cells (MagScreenLayout draws it). Client only.
//? if >=26 {
public final class MagScreen extends AbstractContainerScreen<MagMenu> {
//?} else {
/*// DE's ContainerScreenCompat: 26.2's extract* calls over 1.21.1's screen, as NTM's own screens
public final class MagScreen extends ContainerScreenCompat<MagMenu> {
*///?}
    static final Identifier CRATE = Identifier.fromNamespaceAndPath("hbm", "textures/gui/storage/gui_crate_tungsten.png");
    public static final int W = MagScreenLayout.W, H = MagScreenLayout.H, LIGHT = MagScreenLayout.LIGHT, MOUTH = MagScreenLayout.MOUTH;

    public MagScreen(MagMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, W, H);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        Gl54ScreenCanvas c = Gl54ScreenCanvas.INSTANCE.on(g, font);
        try {
            MagScreenLayout.draw(c, CRATE, leftPos, topPos);
        } finally {
            c.off();
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int xm, int ym) {
        g.text(font, title, MagScreenLayout.LABEL_X, MagScreenLayout.TITLE_Y, LIGHT, false);
        g.text(font, playerInventoryTitle, MagScreenLayout.LABEL_X, MagMenu.LABEL_INVENTORY_Y, LIGHT, false);
    }
}
