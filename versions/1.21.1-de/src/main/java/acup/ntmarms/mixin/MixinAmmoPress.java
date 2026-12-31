package acup.ntmarms.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.blockentity.machine.BlockEntityMachineAmmoPress;

import acup.ntmarms.gl54.GrenadeItem;
import acup.ntmarms.gl54.Gl54Items;
import acup.ntmarms.gl54.PressLayouts;
import acup.ntmarms.gl54.PressLoading;
import acup.ntmarms.gl54.PressMemory;
import acup.ntmarms.gl54.PressRules;
import acup.ntmarms.gl54.PressSync;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import com.hbm.backport.storage.ValueInput;
import com.hbm.backport.storage.ValueOutput;

// The GL-54's magazines in NTM's ammo press (PressLoading): with no recipe chosen the press loads our grenades, in any order,
// into an empty magazine, and remembers a layout that is not a preset (PressLayouts, saved with the press and gone with it);
// the recipe selector lists the remembered ones after NTM's recipes (MixinAmmoPressScreen), and selecting one works like a
// preset. With one of NTM's recipes chosen nothing here acts.
// 1.21.1's copy (NTM DE): DE's press saves through its backported ValueInput/ValueOutput and syncs its fields
// itself (written, then setChanged), with no generated hbm$syncSet setters.
@Mixin(value = BlockEntityMachineAmmoPress.class, remap = false)
public abstract class MixinAmmoPress implements PressMemory {
    private static final String SAVED = "ntmarms_layouts";

    @Shadow
    public int selectedRecipe;

    @Shadow
    public int playAnimation;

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
            selectedRecipe = PressRules.follow(next, sel, PressSync::recipes);
        }
        ((net.minecraft.world.level.block.entity.BlockEntity) (Object) this).setChanged();
        PressSync.broadcast((BlockEntityMachineAmmoPress) (Object) this);
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void ntmarms$save(ValueOutput output, CallbackInfo ci) {
        if (!ntmarms$layouts.isEmpty()) output.store(SAVED, PressLayouts.CODEC, ntmarms$layouts);
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void ntmarms$load(ValueInput input, CallbackInfo ci) {
        ntmarms$layouts = List.copyOf(input.read(SAVED, PressLayouts.CODEC).orElse(List.of()));
    }

    @Inject(method = "performRecipe", at = @At("HEAD"), cancellable = true)
    private void ntmarms$perform(CallbackInfo ci) {
        List<String> layout = ntmarms$selected();
        if (layout == null && !PressLoading.ours(selectedRecipe)) return;
        List<String> made = PressLoading.perform(selectedRecipe, layout, (Container) (Object) this);
        if (made != null) {
            playAnimation = 40;
            ntmarms$store(PressLayouts.remember(ntmarms$layouts, made, PressSync.presets()));
            ((net.minecraft.world.level.block.entity.BlockEntity) (Object) this).setChanged();
        }
        ci.cancel();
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
        if (player instanceof ServerPlayer sp) PressSync.send((BlockEntityMachineAmmoPress) (Object) this, sp);
    }

    // the screen's controls: "ntmarmsForget" deletes a stored layout (Shift+click); a selection past the stored ones is ignored
    @Inject(method = "receiveControl", at = @At("HEAD"), cancellable = true)
    private void ntmarms$control(CompoundTag data, CallbackInfo ci) {
        if (data.contains("ntmarmsForget")) {
            ntmarms$store(PressLayouts.forget(ntmarms$layouts, data.getInt("ntmarmsForget")));
            ci.cancel();
        } else if (PressRules.past(data.contains("selection") ? data.getInt("selection") : -1, PressSync.recipes(), ntmarms$layouts.size())) {
            ci.cancel();
        }
    }
}
