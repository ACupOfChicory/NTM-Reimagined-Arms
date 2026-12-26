package acup.gunfeel.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.weapon.sedna.BulletConfig;
//? if <26 {
/*import com.hbm.items.weapon.sedna.mags.Magazine;
*///?}
import com.hbm.items.weapon.sedna.mags.MagazineBelt;

import acup.gunfeel.AmmoLock;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

// Ammo lock: a belt feeds the first ammo it takes found in the inventory (NTM); on a locked gun only the type it fed;
// the universal ammo bag feeds it without end
@Mixin(value = MagazineBelt.class, remap = false)
public abstract class MixinAmmoLockBelt {
    @Inject(method = "getFirstConfig", at = @At("HEAD"), cancellable = true)
    private void gunfeel$first(ItemStack stack, Container inventory, CallbackInfoReturnable<BulletConfig> cir) {
        AmmoLock.STACK.set(stack);
        // the chosen type (radial menu) while there is any; run out, the choice is gone and NTM's order counts
        if (inventory == null || AmmoLock.locked(stack)) return;
        BulletConfig next = AmmoLock.chosen(stack);
        if (next == null || !((MagazineBelt) (Object) this).acceptedBullets.contains(next)) return;
        if (AmmoLock.count(next, inventory) != 0) cir.setReturnValue(next);
        else com.hbm.items.weapon.sedna.GunBaseNTItem.setValueInt(stack, AmmoLock.NEXT, 0);
    }

    // the universal ammo bag: as many as NTM's infinite bag counts, and a shot takes none; the casing bag gets its casings
    // as with that one
    @Inject(method = "getAmount", at = @At("HEAD"), cancellable = true)
    private void gunfeel$endless(ItemStack stack, Container inventory, CallbackInfoReturnable<Integer> cir) {
        if (AmmoLock.endless((MagazineBelt) (Object) this, stack, inventory)) cir.setReturnValue(9999);
    }

    //? if >=26 {
    @Inject(method = "consumeAmmo", at = @At("HEAD"), cancellable = true)
    //?} else {
    /*@Inject(method = "useUpAmmo", at = @At("HEAD"), cancellable = true)
    *///?}
    private void gunfeel$spend(ItemStack stack, Container inventory, int amount, CallbackInfo ci) {
        MagazineBelt self = (MagazineBelt) (Object) this;
        if (!AmmoLock.endless(self, stack, inventory)) return;
        ci.cancel();
        BulletConfig fed = self.getFirstConfig(stack, inventory);
        //? if >=26 {
        if (com.hbm.items.armor.ArmorSuitEffects.spendsRound(inventory)) com.hbm.items.tool.CasingBagItem.collectCasings(inventory, fed, amount);
        //?} else {
        /*if (Magazine.shouldUseUpTrenchie(inventory)) Magazine.handleAmmoBag(inventory, fed, amount);
        *///?}
    }

    @Redirect(method = "getFirstConfig", at = @At(value = "FIELD", opcode = 180 /* GETFIELD */,
            target = "Lcom/hbm/items/weapon/sedna/mags/MagazineBelt;acceptedBullets:Ljava/util/List;"))
    private List<BulletConfig> gunfeel$accepted(MagazineBelt self) {
        return AmmoLock.belt(self, AmmoLock.STACK.get());
    }
}
