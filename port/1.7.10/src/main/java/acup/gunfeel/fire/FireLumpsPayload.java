package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.List;

import acup.gunfeel.Net;

/**
 * The server to a player, once a tick at most: what became of the lumps of thick fuel it sees (FireLumps), all of the
 * tick in one: born, sliding, detached, landed, gone. Moving states include velocity; lying ones include their face.
 */
public record FireLumpsPayload(List<Event> events) {
    public static final byte BORN = 0, LANDED = 1, GONE = 2, FALLING = 3, SLIDING = 4;
    // FALLING: a drop detached; SLIDING: a drop began running down a wall, its face and velocity retained.
    /** Events one payload carries at most. */
    public static final int MOST = 1024;

    /**
     * One lump's: {@code face} the side it lies on (out of the block it lies against; -1 falling), its way a tick while
     * falling.
     */
    public record Event(byte type, int id, byte kind, double x, double y, double z, float vx, float vy, float vz, byte face) {
        static Event gone(int id) {
            return new Event(GONE, id, (byte) 0, 0, 0, 0, 0F, 0F, 0F, (byte) -1);
        }
    }

    public static final Net.Kind<FireLumpsPayload> KIND = Net.toClient("fire_lumps", (p, out) -> {
        out.writeVarIntToBuffer(p.events.size());
        for (Event e : p.events) {
            out.writeByte(e.type());
            out.writeVarIntToBuffer(e.id());
            if (e.type() == GONE) continue;
            out.writeByte(e.kind());
            out.writeDouble(e.x());
            out.writeDouble(e.y());
            out.writeDouble(e.z());
            out.writeByte(e.face());
            if (e.face() < 0 || e.type() == SLIDING) {
                out.writeFloat(e.vx());
                out.writeFloat(e.vy());
                out.writeFloat(e.vz());
            }
        }
    }, in -> {
        int n = in.readVarIntFromBuffer();
        if (n < 0 || n > MOST) throw new IllegalArgumentException("fire lumps: " + n + " events");
        List<Event> events = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            byte type = in.readByte();
            int id = in.readVarIntFromBuffer();
            if (type == GONE) {
                events.add(Event.gone(id));
                continue;
            }
            byte kind = in.readByte();
            double x = in.readDouble(), y = in.readDouble(), z = in.readDouble();
            byte face = in.readByte();
            float vx = 0F, vy = 0F, vz = 0F;
            if (face < 0 || type == SLIDING) {
                vx = in.readFloat();
                vy = in.readFloat();
                vz = in.readFloat();
            }
            events.add(new Event(type, id, kind, x, y, z, vx, vy, vz, face));
        }
        return new FireLumpsPayload(events);
    }, p -> Client.lumps(p));

    // the client's, loaded only there
    private static final class Client {
        static void lumps(FireLumpsPayload p) {
            VoxelFire.lumps(p);
        }
    }
}
