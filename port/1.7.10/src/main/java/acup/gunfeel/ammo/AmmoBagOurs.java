package acup.gunfeel.ammo;

import org.jspecify.annotations.Nullable;

import net.minecraft.item.ItemStack;

/** The mod's rounds in NTM's ammo bags (MixinAmmoBagOurs): a plain stack, with no data on it, as NTM's own */
public final class AmmoBagOurs {
    private AmmoBagOurs() {
    }

    public static boolean takes(@Nullable ItemStack stack) {
        return stack != null && !stack.hasTagCompound() && NewAmmo.items().contains(stack.getItem());
    }
}
