package acup.gunfeel.mixin;

import java.util.function.BiFunction;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.items.weapon.sedna.mods.InstalledWeaponMods;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ReceiverAccess;
import acup.gunfeel.ReceiverChange;
import net.minecraft.world.item.ItemStack;

// The balance's gun lines on NTM 1.0.5's receivers: their numbers in place of the receiver's own where NTM works out what
// the weapon mods make of them (ReceiverChange).
@Mixin(value = Receiver.class, remap = false)
public abstract class MixinReceiver implements ReceiverAccess {
    @Unique private final ReceiverChange gunfeel$change = new ReceiverChange();

    @WrapOperation(method = "resolved", at = @At(value = "INVOKE",
            target = "Lcom/hbm/items/weapon/sedna/mods/InstalledWeaponMods;resolved(Ljava/lang/Object;Ljava/util/function/BiFunction;)Ljava/lang/Object;"))
    private Object gunfeel$values(InstalledWeaponMods mods, Object self, BiFunction<Object, InstalledWeaponMods, Object> work, Operation<Object> original) {
        return gunfeel$change.values(mods, () -> original.call(mods, self, work), () -> work.apply(self, mods));
    }

    @ModifyExpressionValue(method = "resolve", at = @At(value = "FIELD", target = "Lcom/hbm/items/weapon/sedna/Receiver$Values;baseDamage:F"))
    private static float gunfeel$damageOf(float own) {
        Float now = ReceiverChange.working().damage();
        return now == null ? own : now;
    }

    @ModifyExpressionValue(method = "resolve", at = @At(value = "FIELD", target = "Lcom/hbm/items/weapon/sedna/Receiver$Values;delayAfterFire:I"))
    private static int gunfeel$delayOf(int own) {
        Integer now = ReceiverChange.working().delay();
        return now == null ? own : now;
    }

    @ModifyExpressionValue(method = "resolve", at = @At(value = "FIELD", target = "Lcom/hbm/items/weapon/sedna/Receiver$Values;refireOnHold:Z"))
    private static boolean gunfeel$autoOf(boolean own) {
        Boolean now = ReceiverChange.working().auto();
        return now == null ? own : now;
    }

    // without a stack there are no weapon mods: the numbers as they are now
    @Override public int gunfeel$delay() { return gunfeel$self().getDelayAfterFire(ItemStack.EMPTY); }
    @Override public boolean gunfeel$auto() { return gunfeel$self().getRefireOnHold(ItemStack.EMPTY); }
    @Override public float gunfeel$damage() { return gunfeel$self().getBaseDamage(ItemStack.EMPTY); }
    @Override public Magazine<?> gunfeel$magazine() { return gunfeel$self().getMagazine(ItemStack.EMPTY); }

    @Override public void gunfeel$setDelay(int v) { gunfeel$change.delay(ReceiverChange.own(this::gunfeel$delay), v); }
    @Override public void gunfeel$setAuto(boolean v) { gunfeel$change.auto(ReceiverChange.own(this::gunfeel$auto), v); }
    @Override public void gunfeel$setDamage(float v) { gunfeel$change.damage(ReceiverChange.own(this::gunfeel$damage), v); }

    @Unique
    private Receiver gunfeel$self() {
        return (Receiver) (Object) this;
    }
}
