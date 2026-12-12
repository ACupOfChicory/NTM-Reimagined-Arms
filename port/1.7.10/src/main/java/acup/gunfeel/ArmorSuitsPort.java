package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.items.ModItems;
import com.hbm.items.armor.ArmorDNT;
import com.hbm.items.armor.ArmorDigamma;
import com.hbm.items.armor.ArmorFSB;
import com.hbm.items.armor.ArmorFSBPowered;
import com.hbm.util.ArmorUtil;

import acup.gunfeel.host.ArmorSuits;
import acup.gunfeel.host.Body;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * NTM's full suits for core (ArmorSuits). NTM asks them of players only (ArmorFSB.hasFSBArmor); a mob or a bot in the
 * same pieces is asked here by the same rules.
 */
final class ArmorSuitsPort implements ArmorSuits {
    @Override
    public boolean fullSet(Body b, int suit) {
        EntityLivingBase e = (EntityLivingBase) ((EntityBody) b).entity();
        switch (suit) {
            case DNS: return suit(e) instanceof ArmorDNT;
            case DIGAMMA: return suit(e) instanceof ArmorDigamma;
            // not one of NTM's suits (ArmorFSB), a check of its own
            case EUPHEMIUM: return ArmorUtil.checkArmor(e, ModItems.euphemium_helmet, ModItems.euphemium_plate, ModItems.euphemium_legs, ModItems.euphemium_boots);
            default: throw new IllegalArgumentException("no suit " + suit);
        }
    }

    @Override
    public boolean powered(int item) {
        // 0 is the empty slot, no item of 1.7.10's
        if (item == 0) return false;
        Item it = ItemNumbers.item(item);
        if (it == null) throw new IllegalArgumentException("no item has number " + item);
        return powered(it);
    }

    static boolean powered(@Nullable Item chest) {
        return chest instanceof ArmorFSBPowered;
    }

    /** the chestplate of the full suit {@code e} wears, charged or fuelled as NTM counts it, or null */
    static @Nullable ArmorFSB suit(EntityLivingBase e) {
        if (e instanceof EntityPlayer p) return ArmorFSB.hasFSBArmor(p) ? (ArmorFSB) p.inventory.armorInventory[2].getItem() : null;
        ItemStack plate = e.getEquipmentInSlot(3);
        if (plate == null || !(plate.getItem() instanceof ArmorFSB chest)) return null;
        // feet to head
        for (int slot = 1; slot <= (chest.noHelmet ? 3 : 4); slot++) {
            ItemStack piece = e.getEquipmentInSlot(slot);
            if (piece == null || !(piece.getItem() instanceof ArmorFSB armor) || armor.getArmorMaterial() != chest.getArmorMaterial()
                    || !armor.isArmorEnabled(piece)) return null;
        }
        return chest;
    }
}
