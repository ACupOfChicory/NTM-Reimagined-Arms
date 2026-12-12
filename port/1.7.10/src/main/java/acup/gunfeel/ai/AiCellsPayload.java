package acup.gunfeel.ai;

import java.io.IOException;

import acup.gunfeel.Net;

/**
 * The server to a player watching /armsai debug: the tactical map's cells around them, as offsets from origin (each
 * within a byte; origin a PosLong.block long), with their cover and flags (26.2's AiCellsPayload, its order on the
 * wire). No cells: the view is off.
 */
public record AiCellsPayload(long origin, byte[] offsets, int[] cover, short[] flags) {
    /** the most cells one payload carries */
    public static final int LIMIT = 8192;

    public int count() {
        return cover.length;
    }

    public static final Net.Kind<AiCellsPayload> KIND = Net.toClient("ai_cells", (p, out) -> {
        out.writeLong(p.origin);
        out.writeVarIntToBuffer(p.cover.length);
        out.writeBytes(p.offsets, 0, p.cover.length * 3);
        for (int c : p.cover) out.writeInt(c);
        for (int i = 0; i < p.cover.length; i++) out.writeShort(p.flags[i]);
    }, in -> {
        long origin = in.readLong();
        int n = in.readVarIntFromBuffer();
        if (n < 0 || n > LIMIT) throw new IOException("ai_cells: " + n + " cells");
        byte[] offsets = new byte[n * 3];
        in.readBytes(offsets);
        int[] cover = new int[n];
        for (int i = 0; i < n; i++) cover[i] = in.readInt();
        short[] flags = new short[n];
        for (int i = 0; i < n; i++) flags[i] = in.readShort();
        return new AiCellsPayload(origin, offsets, cover, flags);
    }, p -> Client.took(p));

    // the client's classes, loaded with its first packet
    private static final class Client {
        static void took(AiCellsPayload p) {
            acup.gunfeel.ai.client.AiDebugClient.receive(p);
        }
    }
}
