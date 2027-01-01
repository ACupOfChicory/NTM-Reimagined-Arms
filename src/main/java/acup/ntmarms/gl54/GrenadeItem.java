package acup.ntmarms.gl54;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

// A 20 mm grenade of one kind (stack 64), the GL-54's ammunition.
public final class GrenadeItem extends Item {
    public final String kind;

    public GrenadeItem(Properties props, String kind) {
        super(props);
        this.kind = kind;
    }

    // the kind's own name: "High-explosive"
    public static Component kindName(String kind) {
        GrenadeKind k = GrenadeKind.of(kind);
        return Component.translatable(k != null ? k.nameKey() : "item.ntmarms.gl54_kind.unknown");
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.ntmarms.gl54_grenade", kindName(kind));
    }
}
