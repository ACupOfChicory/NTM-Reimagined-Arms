package acup.gunfeel.gl54;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.blockentity.machine.BlockEntityMachineAmmoPress;
import com.hbm.packet.PacketWire;
import com.hbm.packet.toserver.NbtControlPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

// Client: the layouts an ammo press remembers, as entries of NTM's recipe selector after its own recipes (PressSelector:
// which, where, what a click does, what is drawn; ScreenMachineAmmoPress, MixinAmmoPressScreen calls this). An entry's index
// in the press's selection is NTM's recipe count plus the layout's place, so NTM's own toggle and sync work on it as they do
// on a recipe. Here the game's side: the stacks and the tooltip's text, made once per list (and per language), the click's
// packet and sound.
public final class PressScreenExtras implements PressSelector.Host {
    public static final int NOT_HIT = PressSelector.NOT_HIT;
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("hbm", "textures/gui/processing/gui_ammo_press.png");

    private final PressSelector selector = new PressSelector();
    private @Nullable Language language;
    // the press drawn now (slotEmpty reads it)
    private @Nullable BlockEntityMachineAmmoPress press;

    public int shown() {
        return selector.shown();
    }

    public boolean changed(BlockEntityMachineAmmoPress press) {
        return selector.changed(((PressMemory) press).gunfeel$layouts());
    }

    // the entries the search term lets through (the same match as NTM's: the output's name)
    public void search(BlockEntityMachineAmmoPress press, String term, int recipes) {
        language();
        selector.search(((PressMemory) press).gunfeel$layouts(), term, this);
    }

    static ItemStack stack(List<String> layout) {
        return Gl54Items.magazine(new MagContents(layout));
    }

    // a click: NOT_HIT when it is not on an entry, else the screen's selection after it (a plain click selects or, on the
    // selected one, deselects; Shift+click asks the press to forget the layout and keeps the selection)
    public int click(BlockEntityMachineAmmoPress press, int left, int top, int mx, int my, int index, int recipes, boolean shift, int selection) {
        int next = selector.click(left, top, mx, my, index, recipes, shift, selection, PressSync.recipes());
        if (next == NOT_HIT) return NOT_HIT;
        CompoundTag data = new CompoundTag();
        if (selector.forget() >= 0) data.putInt("gunfeelForget", selector.forget());
        else data.putInt("selection", next);
        PacketWire.sendToServer(new NbtControlPayload(press.getBlockPos(), data));
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        return next;
    }

    // the labels' layer (the window's own corner is the origin)
    public void draw(GuiGraphicsExtractor g, BlockEntityMachineAmmoPress press, int index, int recipes, int selection) {
        language();
        List<List<String>> layouts = ((PressMemory) press).gunfeel$layouts();
        int recipeCount = PressSync.recipes();
        Gl54ScreenCanvas c = Gl54ScreenCanvas.INSTANCE.on(g, Minecraft.getInstance().font);
        this.press = press;
        try {
            selector.draw(c, this, TEXTURE, layouts, index, recipes, selection, recipeCount,
                    PressLayouts.stored(selection, recipeCount, layouts.size()), PressLoading.GRENADES);
        } finally {
            c.off();
            this.press = null;
        }
    }

    public void tooltip(GuiGraphicsExtractor g, int left, int top, int mx, int my, int index, int recipes) {
        language();
        Gl54ScreenCanvas c = Gl54ScreenCanvas.INSTANCE.on(g, Minecraft.getInstance().font);
        try {
            selector.tooltip(c, this, left, top, mx, my, index, recipes);
        } finally {
            c.off();
        }
    }

    // another language: the names and tooltip are made again (the stacks too, as the radial menu does)
    private void language() {
        Language now = Language.getInstance();
        if (now == language) return;
        language = now;
        selector.reset();
    }

    @Override
    public Object magazine(List<String> layout) {
        return stack(layout);
    }

    @Override
    public String name(Object magazine) {
        return ((ItemStack) magazine).getHoverName().getString();
    }

    @Override
    public @Nullable Object grenade(String kind) {
        var h = Gl54Items.GRENADES.get(kind);
        return h == null ? null : new ItemStack(h.get());
    }

    @Override
    public boolean slotEmpty(int i) {
        return press.getItem(i).isEmpty();
    }

    @Override
    public Object tooltip(Object magazine, String[] keys, int[] runs, int n) {
        List<Component> lines = new ArrayList<>();
        lines.add(((ItemStack) magazine).getHoverName());
        lines.add(Component.translatable("item.ntmgunfeel.gl54_mag.order").withColor(0xAAAAAA));
        for (int r = 0; r < n; r++)
            lines.add(Component.literal(runs[r] > 1 ? runs[r] + "× " : "").append(MagItem.kindName(keys[r])).withColor(GrenadeKind.argbOf(keys[r]) & 0xFFFFFF));
        lines.add(Component.translatable("ntmgunfeel.gl54_press.forget").withColor(0x777777));
        return lines;
    }
}
