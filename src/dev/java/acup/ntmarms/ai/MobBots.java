package acup.ntmarms.ai;

import com.hbm.items.ModItems;

import net.minecraft.server.level.ServerLevel;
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
        taken.bot().gunner.ammo.setInfinite();
        AiBots.refreshTargets((ServerLevel) mob.level());
    }

    /** what it does and whom it knows of, in a line */
    public static String state(LivingEntity mob) {
        AiBot bot = AiBots.get((Mob) mob);
        String does = bot == null ? "not the AI's" : !bot.active() ? "asleep" : bot.brain instanceof AiSoldier s ? s.describe(bot).replace('\n', ';') : "" + bot.brain;
        return (mob.isAlive() ? "" : "dead, ") + "at " + mob.position() + ", " + AiBots.targets((ServerLevel) mob.level()).size() + " to fight, " + does;
    }
}
