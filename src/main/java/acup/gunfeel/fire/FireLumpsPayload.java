package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The server to a player, once a tick at most: what became of the lumps of thick fuel it sees (FireLumps), all of the
 * tick in one: one born (falling: its way; lying: the face it is on), one landed, one gone.
 */
public record FireLumpsPayload(List<Event> events) implements CustomPacketPayload {
    public static final byte BORN = 0, LANDED = 1, GONE = 2, MOVED = 3, SLIDING = 4;
    // MOVED: поправка полёта. SLIDING: положение и скорость на грани стены;
    // лицо стены сохраняется, скорость передаётся так же, как у свободной капли.
    /** Events one payload carries at most. */
    public static final int MOST = 1024;
    public static final Type<FireLumpsPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("ntmgunfeel", "fire_lumps"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FireLumpsPayload> CODEC = CustomPacketPayload.codec(FireLumpsPayload::write,
            FireLumpsPayload::read);

    /**
     * One lump's: {@code face} the Direction it lies on (out of the block it lies against; -1 falling), its way a tick
     * while falling.
     */
    public record Event(byte type, int id, byte kind, double x, double y, double z, float vx, float vy, float vz, byte face) {
        static Event gone(int id) {
            return new Event(GONE, id, (byte) 0, 0, 0, 0, 0F, 0F, 0F, (byte) -1);
        }
    }

    private void write(RegistryFriendlyByteBuf b) {
        b.writeVarInt(events.size());
        for (Event e : events) {
            b.writeByte(e.type());
            b.writeVarInt(e.id());
            if (e.type() == GONE) continue;
            b.writeByte(e.kind());
            b.writeDouble(e.x());
            b.writeDouble(e.y());
            b.writeDouble(e.z());
            b.writeByte(e.face());
            if (e.face() < 0 || e.type() == SLIDING) {
                b.writeFloat(e.vx());
                b.writeFloat(e.vy());
                b.writeFloat(e.vz());
            }
        }
    }

    private static FireLumpsPayload read(RegistryFriendlyByteBuf b) {
        int n = b.readVarInt();
        if (n < 0 || n > MOST) throw new IllegalArgumentException("fire lumps: " + n + " events");
        List<Event> events = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            byte type = b.readByte();
            int id = b.readVarInt();
            if (type == GONE) {
                events.add(Event.gone(id));
                continue;
            }
            byte kind = b.readByte();
            double x = b.readDouble(), y = b.readDouble(), z = b.readDouble();
            byte face = b.readByte();
            float vx = 0F, vy = 0F, vz = 0F;
            if (face < 0 || type == SLIDING) {
                vx = b.readFloat();
                vy = b.readFloat();
                vz = b.readFloat();
            }
            events.add(new Event(type, id, kind, x, y, z, vx, vy, vz, face));
        }
        return new FireLumpsPayload(List.copyOf(events));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
