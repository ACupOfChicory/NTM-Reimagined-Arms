package acup.gunfeel;

import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * What a turret has lost (TurretHealth), kept with its block and told to those who see it; the item it is dug up as
 * takes it along. A sound one has nothing saved. Registered with the balance off too: a world keeps what is in it.
 */
public record TurretWear(double lost, long hitAt) {
    static final MapCodec<TurretWear> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.DOUBLE.fieldOf("lost").forGetter(TurretWear::lost),
            Codec.LONG.optionalFieldOf("hit_at", TurretHealth.NEVER).forGetter(TurretWear::hitAt)).apply(i, TurretWear::new));
    static final StreamCodec<ByteBuf, TurretWear> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.DOUBLE, TurretWear::lost,
            ByteBufCodecs.VAR_LONG, TurretWear::hitAt, TurretWear::new);
    public static final TurretWear NONE = new TurretWear(0, TurretHealth.NEVER);

    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "ntmgunfeel");
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, "ntmgunfeel");
    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, "ntmgunfeel");

    /** the block's */
    public static final Supplier<AttachmentType<TurretWear>> BLOCK = TYPES.register("turret_wear", () -> AttachmentType.builder(() -> NONE)
            //? if >=26 {
            .serialize(MAP_CODEC, TurretWear::some)
            //?} else {
            /*.serialize(MAP_CODEC.codec(), TurretWear::some)
            *///?}
            .sync(STREAM_CODEC).build());
    /** the item's */
    public static final Supplier<DataComponentType<TurretWear>> ITEM = COMPONENTS.register("turret_wear",
            () -> DataComponentType.<TurretWear>builder().persistent(MAP_CODEC.codec()).networkSynchronized(STREAM_CODEC).build());

    static {
        LOOT.register("turret_wear", () -> Drop.CODEC);
    }

    static void register(IEventBus modBus) {
        TYPES.register(modBus);
        COMPONENTS.register(modBus);
        LOOT.register(modBus);
    }

    private boolean some() {
        return lost > 0;
    }

    static TurretWear of(BlockEntity turret) {
        TurretWear wear = turret.getExistingDataOrNull(BLOCK);
        return wear == null ? NONE : wear;
    }

    static void set(BlockEntity turret, TurretWear wear) {
        if (!wear.equals(of(turret))) turret.setData(BLOCK, wear);
    }

    /** the block placed from an item: {@code kept}, what that one had lost */
    public static void placed(BlockEntity turret, @Nullable TurretWear kept) {
        if (kept != null && kept.some() && TurretHits.name(turret) != null) set(turret, kept);
    }

    /** What a turret drops as remembers what it has lost: dug up, or thrown out by a blast that took its block. */
    public static final class Drop implements IGlobalLootModifier {
        static final MapCodec<Drop> CODEC = MapCodec.unit(new Drop());

        @Override
        public it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack> apply(it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack> drops, LootContext context) {
            //? if >=26 {
            BlockEntity turret = context.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
            //?} else {
            /*BlockEntity turret = context.getParamOrNull(LootContextParams.BLOCK_ENTITY);
            *///?}
            if (turret == null || TurretHits.name(turret) == null || !HurtDoorBase.on()) return drops;
            TurretWear wear = of(turret);
            if (wear.some()) for (ItemStack drop : drops) if (drop.is(turret.getBlockState().getBlock().asItem())) drop.set(ITEM.get(), wear);
            return drops;
        }

        /** among the others', the game's usual place; 1.21.1 does not ask */
        public int priority() {
            return 1000;
        }

        @Override
        public MapCodec<? extends IGlobalLootModifier> codec() {
            return CODEC;
        }
    }
}
