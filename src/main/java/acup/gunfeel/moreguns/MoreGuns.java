package acup.gunfeel.moreguns;

import com.mojang.serialization.MapCodec;

import acup.gunfeel.ReaimTimes;
import acup.gunfeel.compat.Feature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Whether a game has the three guns (OwnGuns): with the server setting moreGuns, or with MechHBM installed. Without them
 * they and what is put on them have no recipe and no place in the creative list; the items are there all the same, so that
 * players may join whatever their own file says and a world keeps the guns made in it.
 */
public final class MoreGuns {
    private static final String MECH_HBM = "mechhbm";

    private MoreGuns() {
    }

    public static boolean on() {
        return Feature.MORE_GUNS.on() && (ModList.get().isLoaded(MECH_HBM) || ReaimTimes.flag("moreGuns", false));
    }

    /** the recipe loads with the guns on */
    public record When() implements ICondition {
        public static final MapCodec<When> CODEC = MapCodec.unit(new When());

        @Override
        public boolean test(IContext context) {
            return on();
        }

        @Override
        public MapCodec<? extends ICondition> codec() {
            return CODEC;
        }
    }

    // with the guns' system off too: their recipes name it
    public static void register(IEventBus modBus) {
        DeferredRegister<MapCodec<? extends ICondition>> conditions = DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, "ntmgunfeel");
        conditions.register("more_guns", () -> When.CODEC);
        conditions.register(modBus);
    }
}
