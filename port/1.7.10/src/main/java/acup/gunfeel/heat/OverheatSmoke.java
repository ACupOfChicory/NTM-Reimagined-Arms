package acup.gunfeel.heat;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

/**
 * NTM's smoke after a shot (Lego.handleStandardSmoke, client) hangs on longer from a hot barrel: from SMOKE_FROM up to
 * SMOKE_EXTRA ms more (core's OverheatBase.smokeExtraMillis); here the gun's heat now.
 */
public final class OverheatSmoke {
    private OverheatSmoke() {
    }

    public static int extraMillis(ItemStack stack, EntityLivingBase entity) {
        if (entity == null || Overheat.gun(stack) == null) return 0;
        return Overheat.smokeExtraMillis(Overheat.heat(stack, entity.worldObj.getTotalWorldTime()));
    }
}
