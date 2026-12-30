package acup.gunfeel;

import java.util.UUID;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public record RowStackPayload(UUID who, ItemStack gun) implements CustomPacketPayload {
    public static final Type<RowStackPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "row_stack"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RowStackPayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, RowStackPayload::who, ItemStack.OPTIONAL_STREAM_CODEC, RowStackPayload::gun, RowStackPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
