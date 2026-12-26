package acup.gunfeel.ai;

import com.hbm.items.ModItems;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/** A mob made a fighter as the authors' files do it (AiRecruit), for MobCheck. */
public final class MobBots {
    private MobBots() {
    }

    public static void take(LivingEntity mob) {
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.GUN_G3.get()));
        var taken = AiRecruit.take((Mob) mob, null, null, 0);
        if (taken.bot() == null) throw new IllegalStateException("not taken: " + taken.why());
    }
}
