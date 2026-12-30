package acup.gunfeel;

import java.util.Map;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.compat.Feature;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The row of the balance's table a stack goes by, when it is not its item's own. Kept by nothing that is saved: {@code RowStore} has its own. */
public final class StackRows {
    public record Mark(String id, int level, long one, String by) {
        public Mark(String id, int level, long one) {
            this(id, level, one, "");
        }

        static final StreamCodec<io.netty.buffer.ByteBuf, Mark> STREAM = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Mark::id, ByteBufCodecs.VAR_INT, Mark::level, ByteBufCodecs.VAR_LONG, Mark::one,
                ByteBufCodecs.STRING_UTF8, Mark::by, Mark::new);
    }

    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, "ntmgunfeel");
    public static final Supplier<DataComponentType<Mark>> MARK = COMPONENTS.register("row",
            () -> DataComponentType.<Mark>builder().networkSynchronized(Mark.STREAM).build());

    private StackRows() {
    }

    static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
    }

    public static Map<String, RowFile.Row> all() {
        return Feature.ROWS.on() ? RowFile.now().rows() : Map.of();
    }

    public static RowFile.@Nullable Row of(@Nullable ItemStack stack) {
        Map<String, RowFile.Row> all = all();
        if (all.isEmpty() || stack == null || stack.isEmpty()) return null;
        Mark mark = stack.get(MARK.get());
        return mark == null ? null : all.get(mark.id());
    }

    public static RowFile.@Nullable Level level(@Nullable ItemStack stack) {
        RowFile.Row row = of(stack);
        return row == null ? null : row.level(stack.get(MARK.get()).level());
    }

    public static void setLevel(ItemStack stack, int level) {
        Mark mark = stack.get(MARK.get());
        if (mark != null) stack.set(MARK.get(), new Mark(mark.id(), level, mark.one(), mark.by()));
    }

    static ItemStack alike(ItemStack stack, ItemStack plain) {
        if (of(stack) == null) return plain;
        ItemStack made = plain.copy();
        made.set(MARK.get(), stack.get(MARK.get()));
        return made;
    }

    static @Nullable String name(ItemStack stack, @Nullable String ntm) {
        RowFile.Row row = of(stack);
        return row == null ? ntm : row.line(stack.get(MARK.get()).level());
    }

    static @Nullable String name(LivingEntity holder, Item gun, @Nullable String ntm) {
        ItemStack main = holder.getMainHandItem();
        return name(main.getItem() == gun ? main : holder.getOffhandItem(), ntm);
    }

    public static float pace(@Nullable ItemStack stack) {
        RowFile.Row row = of(stack);
        return row == null ? 0F : ShotPace.of(row.ntmDelay(), level(stack).delay());
    }
}
