package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.List;

import acup.gunfeel.Net;

/**
 * The server to the players seeing a living thing: the burning lumps on it now (StickyFuel), none when they are gone.
 * {@link #BYTES} a lump: x and z in its body's frame (-127..127 of half its width), y (-128..127 for its feet to its
 * head), the kind (0 napalm, 1 balefire); the model's part it is on (its name's index in {@code parts}, -1 none), which
 * of the parts so named, the place along the part's edges (0..255 each).
 */
public record StickyFuelPayload(int entity, byte[] lumps, List<String> parts) {
    public static final int BYTES = 9, MOST = 16, PART_NAME = 64;

    public static final Net.Kind<StickyFuelPayload> KIND = Net.toClient("sticky_fuel", (p, out) -> {
        out.writeVarIntToBuffer(p.entity);
        out.writeVarIntToBuffer(p.lumps.length);
        out.writeBytes(p.lumps);
        out.writeVarIntToBuffer(p.parts.size());
        for (String s : p.parts) out.writeStringToBuffer(s);
    }, in -> {
        int entity = in.readVarIntFromBuffer(), bytes = in.readVarIntFromBuffer();
        if (bytes < 0 || bytes > BYTES * MOST) throw new IllegalArgumentException("sticky fuel: " + bytes + " bytes");
        byte[] lumps = new byte[bytes];
        in.readBytes(lumps);
        int n = in.readVarIntFromBuffer();
        if (n < 0 || n > MOST) throw new IllegalArgumentException("sticky fuel: " + n + " parts");
        List<String> parts = new ArrayList<>(n);
        for (int i = 0; i < n; i++) parts.add(in.readStringFromBuffer(PART_NAME));
        return new StickyFuelPayload(entity, lumps, parts);
    }, p -> Client.stuck(p));

    // the client's, loaded only there
    private static final class Client {
        static void stuck(StickyFuelPayload p) {
            VoxelFire.stuck(p);
        }
    }
}
