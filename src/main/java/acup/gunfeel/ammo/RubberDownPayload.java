package acup.gunfeel.ammo;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * server to client: a rubber slug threw the player down, it lies until the server has it up again (ProneStandPayload;
 * Prone.knockDown, ProneClient.serverThrew)
 */
public record RubberDownPayload() implements CustomPacketPayload {
    public static final RubberDownPayload INSTANCE = new RubberDownPayload();
    public static final Type<RubberDownPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("ntmgunfeel", "rubber_down"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RubberDownPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
