package acup.gunfeel;

import java.util.Map;
import java.util.WeakHashMap;

import com.hbm.items.armor.FueledModArmorItem;
import com.hbm.items.armor.ModArmorItem;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * The armour of a player wears by the health they have lost (SuitWearRule), told by the one door: a powered suit loses
 * charge, a steam or a diesel one fuel, any other durability. The game's own wear by the damage that came, and NTM's drain
 * of a suit in its place, are off for the same hurts (MixinHurtDoorWear). The inserts are not touched, nor what a suit
 * spends on its abilities. With the door shut nothing is told and all of it is NTM's.
 */
final class SuitWear {
    private SuitWear() {
    }

    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    // A deadly loss is told after the death, when the armour is on the ground already: the same stacks, no copies.
    // Server thread only
    private static final Map<Player, ItemStack[]> DROPPED = new WeakHashMap<>();

    static void register() {
        HurtDoorBase.onLoss(SuitWear::lost);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, e -> {
            if (e.getEntity() instanceof Player p && HurtDoor.marked(p)) DROPPED.put(p, worn(p));
        });
    }

    private static ItemStack[] worn(Player p) {
        ItemStack[] out = new ItemStack[WORN.length];
        for (int i = 0; i < out.length; i++) out[i] = p.getItemBySlot(WORN[i]);
        return out;
    }

    private static void lost(HurtDoorBase.Loss loss) {
        if (!(EntityBody.entity(loss.target()) instanceof Player p) || !(p.level() instanceof ServerLevel level)) return;
        ItemStack[] dropped = DROPPED.remove(p), worn = dropped == null ? worn(p) : dropped;
        if (p.hasInfiniteMaterials()) return;
        double hp = (double) loss.health() + loss.yellow() + loss.shield();
        for (int i = 0; i < worn.length; i++) if (!worn[i].isEmpty()) wear(level, p, WORN[i], worn[i], hp);
    }

    private static void wear(ServerLevel level, Player p, EquipmentSlot slot, ItemStack stack, double hp) {
        double share = SuitWearRule.share(HurtNumbers.get(), BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), hp), roll = p.getRandom().nextDouble();
        if (stack.getItem() instanceof FueledModArmorItem armor) {
            armor.setFill(stack, armor.getFill(stack) - (int) SuitWearRule.units(share * unbreaking(level, stack), armor.maxFuel(), roll));
        } else if (stack.getItem() instanceof ModArmorItem armor && armor.isPowered()) {
            // of the suit's own charge: a battery put into it makes it last longer
            armor.setCharge(stack, armor.getCharge(stack) - SuitWearRule.units(share * unbreaking(level, stack), armor.maxPower(), roll));
        } else {
            // elytra and the like do not wear by hits
            //? if >=26 {
            var worn = stack.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
            boolean wears = worn != null && worn.damageOnHurt();
            //?} else {
            /*var worn = com.hbm.backport.item.armor.Equippable.get(stack);
            boolean wears = stack.getItem() instanceof net.minecraft.world.item.ArmorItem && (worn == null || worn.damageOnHurt());
            *///?}
            if (!wears || !stack.isDamageableItem()) return;
            int units = (int) SuitWearRule.units(share, stack.getMaxDamage(), roll);
            if (units > 0) stack.hurtAndBreak(units, p, slot);
        }
    }

    // The game's enchantments thin out units of wear, one by one; a charge has millions of them. NTM lets Unbreaking spare
    // a suit's charge too
    private static double unbreaking(ServerLevel level, ItemStack stack) {
        return stack.isEnchanted() ? EnchantmentHelper.processDurabilityChange(level, stack, 100) / 100.0 : 1;
    }
}
