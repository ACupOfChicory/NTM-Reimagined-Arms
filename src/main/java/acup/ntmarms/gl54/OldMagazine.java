package acup.ntmarms.gl54;

import java.util.Map;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

// The GL-54 was loaded with magazines once, filled with grenades in the ammo press; now it takes the grenades themselves. The
// magazines left in a world keep their names, or the game would drop them from every chest: in a player's inventory one turns
// into its grenades, an empty one goes. Nothing makes them any more.
public final class OldMagazine extends Item {
    public OldMagazine(Properties props) {
        super(props);
    }

    @Override
    //? if >=26 {
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, net.minecraft.world.entity.EquipmentSlot slot) {
    //?} else {
    /*public void inventoryTick(ItemStack stack, Level level, Entity owner, int slot, boolean selected) {
        if (level.isClientSide()) return;
    *///?}
        if (!(owner instanceof Player player) || stack.isEmpty()) return;
        var in = stack.get(Gl54Items.MAG_CONTENTS.get());
        Map<String, Integer> all = in == null ? Map.of() : in.grenades(stack.getCount());
        stack.setCount(0);
        all.forEach((kind, n) -> {
            var item = Gl54Items.GRENADES.get(kind);
            if (item == null) return;
            int most = new ItemStack(item.get()).getMaxStackSize();
            // what does not fit lies at the player's feet
            for (int left = n; left > 0; left -= most) player.getInventory().placeItemBackInInventory(new ItemStack(item.get(), Math.min(left, most)));
        });
    }
}
