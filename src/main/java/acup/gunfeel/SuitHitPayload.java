package acup.gunfeel;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * server -> client, to the one hit (SuitShock): for {@code shock} ticks their set has no abilities, for {@code hold} its
 * flight is slow; 0: as it was. The client flies by itself.
 */
public record SuitHitPayload(int shock, int hold) implements CustomPacketPayload {
    public static final Type<SuitHitPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("ntmgunfeel", "suit_hit"));
    public static final StreamCodec<ByteBuf, SuitHitPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, SuitHitPayload::shock,
            ByteBufCodecs.VAR_INT, SuitHitPayload::hold, SuitHitPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
