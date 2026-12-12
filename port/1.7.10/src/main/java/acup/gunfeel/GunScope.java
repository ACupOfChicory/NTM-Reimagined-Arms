package acup.gunfeel;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import net.minecraft.item.ItemStack;

/** Whether a gun is aimed through a scope (NTM's scope texture): asked by the client's hands and by the server's AI. */
public final class GunScope {
    private GunScope() {
    }

    public static boolean scoped(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemGunBaseNT gun && gun.getConfig(stack, 0).getScopeTexture(stack) != null;
    }
}
