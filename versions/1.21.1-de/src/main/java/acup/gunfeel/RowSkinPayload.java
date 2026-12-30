package acup.gunfeel;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RowSkinPayload(String id, int level, byte[] png) implements CustomPacketPayload {
    public static final Type<RowSkinPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "row_skin"));
    public static final StreamCodec<ByteBuf, RowSkinPayload> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, RowSkinPayload::id,
            ByteBufCodecs.VAR_INT, RowSkinPayload::level, ByteBufCodecs.byteArray(1 << 18), RowSkinPayload::png, RowSkinPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
