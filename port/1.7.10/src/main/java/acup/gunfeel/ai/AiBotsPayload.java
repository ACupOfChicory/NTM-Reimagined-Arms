package acup.gunfeel.ai;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import acup.gunfeel.Net;

/**
 * The server to a player watching /armsai debug: what the AI mobs round them have in mind (26.2's AiBotsPayload, its
 * order on the wire). Per mob: its entity id, a few lines of text ('\n' between: what it does, whom it knows of, what it
 * decided and why), where it watches (NaN: nowhere), its cover cell and peek (Long.MIN_VALUE: none) and the path it
 * walks (PosLong.block longs). No mobs: none to show.
 */
public record AiBotsPayload(List<Bot> bots) {
    /** the most mobs, path cells a mob and characters of its text one payload carries */
    public static final int LIMIT = 256, PATH = 64, TEXT = 256;

    public record Bot(int entity, String text, double wx, double wy, double wz, long spot, long peek, long[] path) {}

    public static final Net.Kind<AiBotsPayload> KIND = Net.toClient("ai_bots", (p, out) -> {
        out.writeVarIntToBuffer(p.bots.size());
        for (Bot m : p.bots) {
            out.writeVarIntToBuffer(m.entity);
            out.writeStringToBuffer(m.text.length() > TEXT ? m.text.substring(0, TEXT) : m.text);
            out.writeDouble(m.wx);
            out.writeDouble(m.wy);
            out.writeDouble(m.wz);
            out.writeLong(m.spot);
            out.writeLong(m.peek);
            int n = Math.min(PATH, m.path.length);
            out.writeVarIntToBuffer(n);
            for (int i = 0; i < n; i++) out.writeLong(m.path[i]);
        }
    }, in -> {
        int n = in.readVarIntFromBuffer();
        if (n < 0 || n > LIMIT) throw new IOException("ai_bots: " + n + " mobs");
        List<Bot> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            int id = in.readVarIntFromBuffer();
            String text = in.readStringFromBuffer(TEXT);
            double x = in.readDouble(), y = in.readDouble(), z = in.readDouble();
            long spot = in.readLong(), peek = in.readLong();
            int p = in.readVarIntFromBuffer();
            if (p < 0 || p > PATH) throw new IOException("ai_bots: a path of " + p);
            long[] path = new long[p];
            for (int k = 0; k < p; k++) path[k] = in.readLong();
            out.add(new Bot(id, text, x, y, z, spot, peek, path));
        }
        return new AiBotsPayload(out);
    }, p -> Client.took(p));

    // the client's classes, loaded with its first packet
    private static final class Client {
        static void took(AiBotsPayload p) {
            acup.gunfeel.ai.client.AiBotsClient.receive(p);
        }
    }
}
