package acup.ntmarms.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.blockentity.processing.AmmoPressBlockEntity;
import com.hbm.inventory.recipes.AmmoPressRecipe;

import acup.ntmarms.gl54.GrenadeItem;
import acup.ntmarms.gl54.Gl54Items;
import acup.ntmarms.gl54.PressLayouts;
import acup.ntmarms.gl54.PressLoading;
import acup.ntmarms.gl54.PressMemory;
import acup.ntmarms.gl54.PressRules;
import acup.ntmarms.gl54.PressSync;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

// The GL-54's magazines in NTM's ammo press (PressLoading): with no recipe chosen the press loads our grenades, in any order,
// into an empty magazine, and remembers a layout that is not a preset (PressLayouts, saved with the press and gone with it);
// the recipe selector lists the remembered ones after NTM's recipes (MixinAmmoPressScreen), and selecting one works like a
// preset. With one of NTM's recipes chosen nothing here acts.
@Mixin(value = AmmoPressBlockEntity.class, remap = false)
public abstract class MixinAmmoPress implements PressMemory {
    private static final String SAVED = "ntmarms_layouts";

    @Shadow
    public int selectedRecipe;

    @Shadow
    public abstract void hbm$syncSet$AmmoPressBlockEntity$playAnimation(int next);

    @Shadow
    public abstract void hbm$syncSet$AmmoPressBlockEntity$selectedRecipe(int next);

    @Unique
    private List<List<String>> ntmarms$layouts = List.of();

    @Override
    public List<List<String>> ntmarms$layouts() {
        return ntmarms$layouts;
    }

    @Override
    public void ntmarms$layouts(List<List<String>> layouts) {
        ntmarms$layouts = layouts;
    }

    // the stored layout the selection means, null when it means none
    @Unique
    private List<String> ntmarms$selected() {
        int k = PressLayouts.stored(selectedRecipe, PressSync.recipes(), ntmarms$layouts.size());
        return k < 0 ? null : ntmarms$layouts.get(k);
    }

    // the layouts replaced: a selected one is followed to its new place (or deselected when gone), saved, sent to the windows
    @Unique
    private void ntmarms$store(List<List<String>> next) {
        if (next.equals(ntmarms$layouts)) return;
        List<String> sel = ntmarms$selected();
        ntmarms$layouts = next;
        if (sel != null) {
            hbm$syncSet$AmmoPressBlockEntity$selectedRecipe(PressRules.follow(next, sel, PressSync::recipes));
        }
        ((net.minecraft.world.level.block.entity.BlockEntity) (Object) this).setChanged();
        PressSync.broadcast((AmmoPressBlockEntity) (Object) this);
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void ntmarms$save(ValueOutput output, CallbackInfo ci) {
        if (!ntmarms$layouts.isEmpty()) output.store(SAVED, PressLayouts.CODEC, ntmarms$layouts);
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void ntmarms$load(ValueInput input, CallbackInfo ci) {
        ntmarms$layouts = List.copyOf(input.read(SAVED, PressLayouts.CODEC).orElse(List.of()));
    }

    // NTM looks the selection up in its recipes unchecked, and ours go on after them: none of NTM's is chosen then
    @Inject(method = "selected", at = @At("HEAD"), cancellable = true)
    private void ntmarms$ntmHasNone(CallbackInfoReturnable<AmmoPressRecipe> cir) {
        if (selectedRecipe >= PressSync.recipes()) cir.setReturnValue(null);
    }

    // NTM's own pressing follows and finds no recipe whenever this one acts
    @Inject(method = "tickServer", at = @At(value = "INVOKE", target = "Lcom/hbm/blockentity/processing/AmmoPressBlockEntity;selected()Lcom/hbm/inventory/recipes/AmmoPressRecipe;"))
    private void ntmarms$perform(CallbackInfo ci) {
        List<String> layout = ntmarms$selected();
        if (layout == null && !PressLoading.ours(selectedRecipe)) return;
        List<String> made = PressLoading.perform(selectedRecipe, layout, (Container) (Object) this);
        if (made != null) {
            hbm$syncSet$AmmoPressBlockEntity$playAnimation(40);
            ntmarms$store(PressLayouts.remember(ntmarms$layouts, made, PressSync.presets()));
            ((net.minecraft.world.level.block.entity.BlockEntity) (Object) this).setChanged();
        }
    }

    // with no recipe NTM takes nothing; ours takes our grenades in slots 0..7 and an empty magazine in slot 8, and with a
    // stored layout selected each slot takes only the grenade of its place in the layout
    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void ntmarms$place(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        List<String> layout = ntmarms$selected();
        boolean empty = stack.getItem() == Gl54Items.MAG_EMPTY.get();
        String kind = stack.getItem() instanceof GrenadeItem g ? g.kind : null;
        int answer = PressRules.place(layout, selectedRecipe, slot, kind, empty);
        if (answer != PressRules.PASS) cir.setReturnValue(answer == PressRules.YES);
    }

    // a window opening gets the press's layouts
    @Inject(method = "createMenu", at = @At("RETURN"))
    private void ntmarms$open(int id, net.minecraft.world.entity.player.Inventory inv, Player player, CallbackInfoReturnable<net.minecraft.world.inventory.AbstractContainerMenu> cir) {
        if (player instanceof ServerPlayer sp) PressSync.send((AmmoPressBlockEntity) (Object) this, sp);
    }

    // the window's selection: one below -1 forgets a stored layout (Shift+click), one past the stored ones is ignored
    @Inject(method = "selectRecipe", at = @At("HEAD"), cancellable = true)
    private void ntmarms$select(int index, CallbackInfo ci) {
        int forgotten = PressRules.forgotten(index);
        if (forgotten >= 0) ntmarms$store(PressLayouts.forget(ntmarms$layouts, forgotten));
        if (forgotten >= 0 || PressRules.past(index, PressSync.recipes(), ntmarms$layouts.size())) ci.cancel();
    }
}
