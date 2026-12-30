package acup.gunfeel;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RowKeyPayload(byte[] key) implements CustomPacketPayload {
    public static final Type<RowKeyPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "rows"));
    public static final StreamCodec<ByteBuf, RowKeyPayload> CODEC = ByteBufCodecs.byteArray(64).map(RowKeyPayload::new, RowKeyPayload::key);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
