package acup.gunfeel;

import java.util.function.Supplier;

import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.items.weapon.sedna.mags.MagazineSingleReload;

import acup.gunfeel.compat.Feature;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * A gun loaded shell by shell that takes more than one at a time: the count is on the stack (never saved),
 * so one gun may load by twos and another of the same kind singly. The time of a cycle stays NTM's.
 */
public final class ShellsAtOnce {
    public static final int MOST = 4;

    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, "ntmgunfeel");
    public static final Supplier<DataComponentType<Integer>> COUNT = COMPONENTS.register("shells_at_once",
            () -> DataComponentType.<Integer>builder().networkSynchronized(ByteBufCodecs.VAR_INT).build());

    private ShellsAtOnce() {
    }

    static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
    }

    /** how many shells one push of the hand loads */
    public static int of(ItemStack gun) {
        if (!Feature.AMMO_CHOICE.on()) return 1;
        RowFile.Level row = StackRows.level(gun);
        return Math.clamp(gun.getOrDefault(COUNT.get(), row == null ? 1 : row.shells()), 1, MOST);
    }

    /** how many of them the next push will find: there may be room or shells for fewer. Neither the gun nor {@code from} changes */
    static int next(ItemStack gun, Container from) {
        int most = of(gun);
        if (most == 1 || !(AmmoLock.primary(gun) instanceof MagazineSingleReload)) return 1;
        ItemStack copy = gun.copy();
        SimpleContainer pockets = new SimpleContainer(from.getContainerSize());
        for (int i = 0; i < from.getContainerSize(); i++) pockets.setItem(i, from.getItem(i).copy());
        Magazine<?> mag = AmmoLock.primary(copy);
        int had = mag.getAmount(copy, pockets);
        mag.reloadAction(copy, pockets);
        return Math.clamp(mag.getAmount(copy, pockets) - had, 1, most);
    }
}
