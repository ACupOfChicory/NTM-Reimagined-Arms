package acup.ntmarms.ai;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * The clock of the gun in an AI mob's hand. 26.2's game ticks what a mob holds as it does a player's inventory; 1.21.1's
 * does not, and NTM ticks a mob's gun there only from its own goal to shoot, which the mob AI takes away: the gun was
 * drawn for ever and never fired. Ticked here once a tick of the mob, before its goals, as 26.2 has it; not one that is
 * down. Mobs the mob AI does not have are left to NTM.
 */
public final class AiGunClock {
    private AiGunClock() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, EntityTickEvent.Pre.class, AiGunClock::tick);
    }

    private static void tick(EntityTickEvent.Pre e) {
        if (!(e.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level) || !mob.isAlive()) return;
        ItemStack stack = mob.getMainHandItem();
        if (stack.getItem() instanceof ItemGunBaseNT gun && AiBots.get(mob) != null) gun.inventoryTick(stack, level, mob, EquipmentSlot.MAINHAND);
    }

    /**
     * Whether a tick of the gun in this one's main hand is to be let through (MixinAiGunClock): an AI mob's once a game
     * tick, whoever ticks it (NTM's goal, given back to a mob for up to a second as its chunk loads; another mod); anyone
     * else's always.
     */
    public static boolean due(Entity e) {
        AiBot bot = e instanceof Mob ? AiBots.get(e) : null;
        return bot == null || bot.gunner.clock(e.level().getGameTime());
    }
}
