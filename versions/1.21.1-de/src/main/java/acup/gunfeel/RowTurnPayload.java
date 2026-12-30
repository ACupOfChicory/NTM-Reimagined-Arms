package acup.gunfeel;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RowTurnPayload() implements CustomPacketPayload {
    public static final Type<RowTurnPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "row_turn"));
    public static final StreamCodec<ByteBuf, RowTurnPayload> CODEC = StreamCodec.unit(new RowTurnPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
