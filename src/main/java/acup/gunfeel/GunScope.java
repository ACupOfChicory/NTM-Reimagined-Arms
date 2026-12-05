package acup.gunfeel;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import net.minecraft.world.item.ItemStack;

/**
 * Whether a gun is aimed through a scope (NTM's scope texture, as the Little Macintosh's): asked by the client's hands
 * (PistolHold) and by the server's AI (AiRoles: a scoped gun makes a marksman). Kept apart from PistolHold, whose
 * fields are the client's: a dedicated server has none of those classes, and the first AI mob with an NTM gun stopped
 * it when the question was PistolHold's.
 */
public final class GunScope {
    private GunScope() {
    }

    public static boolean scoped(ItemStack stack) {
        return stack.getItem() instanceof ItemGunBaseNT gun && gun.getConfig(stack, 0).getScopeTexture(stack) != null;
    }
}
