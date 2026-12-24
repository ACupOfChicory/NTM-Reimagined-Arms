package acup.gunfeel.compat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * A recipe's condition {@code ntmgunfeel:system}: it loads while that system ({@code id}, Feature's) is on. A system
 * that is off leaves its items in the world, doing nothing (StandIns); nobody should spend anything on new ones.
 */
public record SystemCondition(Feature system) implements ICondition {
    private static final Codec<Feature> SYSTEM = Codec.STRING.comapFlatMap(id -> {
        Feature f = Feature.byId(id);
        return f == null ? DataResult.error(() -> "no system " + id) : DataResult.success(f);
    }, f -> f.id);
    public static final MapCodec<SystemCondition> CODEC = SYSTEM.fieldOf("id").xmap(SystemCondition::new, SystemCondition::system);

    // made here, not at class load: the tests read the codec without NeoForge
    public static void register(IEventBus modBus) {
        DeferredRegister<MapCodec<? extends ICondition>> conditions = DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, Compat.MOD_ID);
        conditions.register("system", () -> CODEC);
        conditions.register(modBus);
    }

    @Override
    public boolean test(IContext context) {
        return system.on();
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}
