package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The server to the players seeing a living thing: the burning lumps on it now (StickyFuel), none when they are gone.
 * {@link #BYTES} a lump: x and z in its body's frame (-127..127 of half its width), y (-128..127 for its feet to its
 * head), the kind (0 napalm, 1 balefire); the model's part it is on (its name's index in {@code parts}, -1 none), which
 * of the parts so named, the place along the part's edges (0..255 each).
 */
public record StickyFuelPayload(int entity, byte[] lumps, List<String> parts) implements CustomPacketPayload {
    public static final int BYTES = 9, MOST = 16, PART_NAME = 64;
    public static final Type<StickyFuelPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("ntmgunfeel", "sticky_fuel"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StickyFuelPayload> CODEC = CustomPacketPayload.codec(StickyFuelPayload::write,
            StickyFuelPayload::read);

    private void write(RegistryFriendlyByteBuf b) {
        b.writeVarInt(entity);
        b.writeByteArray(lumps);
        b.writeVarInt(parts.size());
        for (String s : parts) b.writeUtf(s, PART_NAME);
    }

    private static StickyFuelPayload read(RegistryFriendlyByteBuf b) {
        int entity = b.readVarInt();
        byte[] lumps = b.readByteArray(BYTES * MOST);
        int n = b.readVarInt();
        if (n < 0 || n > MOST) throw new IllegalArgumentException("sticky fuel: " + n + " parts");
        List<String> parts = new ArrayList<>(n);
        for (int i = 0; i < n; i++) parts.add(b.readUtf(PART_NAME));
        return new StickyFuelPayload(entity, lumps, List.copyOf(parts));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
