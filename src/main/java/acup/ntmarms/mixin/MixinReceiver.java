package acup.ntmarms.mixin;

import java.util.function.BiFunction;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.hbm.data.DataGroups;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.items.weapon.sedna.mods.InstalledWeaponMods;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.ReceiverAccess;
import acup.ntmarms.ReceiverChange;
import net.minecraft.world.item.ItemStack;

// The balance's gun lines on NTM NEXT's receivers: their numbers in place of the receiver's own where NTM works out what
// the weapon mods make of them (ReceiverChange).
@Mixin(value = Receiver.class, remap = false)
public abstract class MixinReceiver implements ReceiverAccess {
    @Shadow @Final private DataGroups.@Nullable Param<Float> configuredDamage;
    @Unique private final ReceiverChange ntmarms$change = new ReceiverChange();

    @WrapOperation(method = "resolved", at = @At(value = "INVOKE",
            target = "Lcom/hbm/items/weapon/sedna/mods/InstalledWeaponMods;resolved(Ljava/lang/Object;Ljava/util/function/BiFunction;)Ljava/lang/Object;"))
    private Object ntmarms$values(InstalledWeaponMods mods, Object self, BiFunction<Object, InstalledWeaponMods, Object> work, Operation<Object> original) {
        return ntmarms$change.values(mods, () -> original.call(mods, self, work), () -> work.apply(self, mods));
    }

    // a damage of NTM's data: worked out at each look, not in resolve with the rest
    @ModifyArg(method = "getBaseDamage", at = @At(value = "INVOKE",
            target = "Lcom/hbm/items/weapon/sedna/mods/GunAttribute$OfFloat;resolve(FLcom/hbm/items/weapon/sedna/mods/InstalledWeaponMods;)F"))
    private float ntmarms$dataDamage(float own) {
        return ntmarms$change.damage(own);
    }

    @ModifyExpressionValue(method = "resolve", at = @At(value = "FIELD", target = "Lcom/hbm/items/weapon/sedna/Receiver$Values;baseDamage:F"))
    private static float ntmarms$damageOf(float own) {
        Float now = ReceiverChange.working().damage();
        return now == null ? own : now;
    }

    @ModifyExpressionValue(method = "resolve", at = @At(value = "FIELD", target = "Lcom/hbm/items/weapon/sedna/Receiver$Values;delayAfterFire:I"))
    private static int ntmarms$delayOf(int own) {
        Integer now = ReceiverChange.working().delay();
        return now == null ? own : now;
    }

    @ModifyExpressionValue(method = "resolve", at = @At(value = "FIELD", target = "Lcom/hbm/items/weapon/sedna/Receiver$Values;refireOnHold:Z"))
    private static boolean ntmarms$autoOf(boolean own) {
        Boolean now = ReceiverChange.working().auto();
        return now == null ? own : now;
    }

    // without a stack there are no weapon mods: the numbers as they are now
    @Override public int ntmarms$delay() { return ntmarms$self().getDelayAfterFire(ItemStack.EMPTY); }
    @Override public boolean ntmarms$auto() { return ntmarms$self().getRefireOnHold(ItemStack.EMPTY); }
    @Override public float ntmarms$damage() { return ntmarms$self().getBaseDamage(ItemStack.EMPTY); }
    @Override public Magazine<?> ntmarms$magazine() { return ntmarms$self().getMagazine(ItemStack.EMPTY); }

    @Override public void ntmarms$setDelay(int v) { ntmarms$change.delay(ReceiverChange.own(this::ntmarms$delay), v); }
    @Override public void ntmarms$setAuto(boolean v) { ntmarms$change.auto(ReceiverChange.own(this::ntmarms$auto), v); }
    @Override public void ntmarms$setDamage(float v) { ntmarms$change.damage(ReceiverChange.own(this::ntmarms$damage), v); }

    @Override public void ntmarms$own() { ntmarms$change.clear(); }

    @Override
    public boolean ntmarms$changedByData() {
        return configuredDamage != null && !configuredDamage.get().equals(configuredDamage.defaultValue());
    }

    @Override
    public double ntmarms$timesByData() {
        return configuredDamage == null || !(configuredDamage.defaultValue() > 0F) ? 1 : (double) configuredDamage.get() / configuredDamage.defaultValue();
    }

    @Unique
    private Receiver ntmarms$self() {
        return (Receiver) (Object) this;
    }
}
