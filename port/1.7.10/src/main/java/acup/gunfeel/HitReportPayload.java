package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

/**
 * client → server: what this player's own bullets met on the client (ClientHits). For each bullet: how far its path
 * is tested, in ticks from its start (+∞: done), and the mobs it hit since the last report: where, which part, when.
 */
public record HitReportPayload(List<HitReport.Entry> entries) {
    /** a report's bullets and a bullet's hits, at most */
    static final int MAX_ENTRIES = HitReport.MAX_ENTRIES, MAX_CLAIMS = HitReport.MAX_CLAIMS;

    /** the part hit: the body, the head, a limb */
    public static final byte BODY = ClientHitRules.BODY, HEAD = ClientHitRules.HEAD, LIMB = ClientHitRules.LIMB;

    /**
     * a bullet's entry at most, in bytes: its id, tested and count, and its hits (id, age, the point, the part). A
     * client's packet to the server in 1.7.10 holds 32 767 bytes: a report of {@link #PER_PACKET} bullets fits whatever
     * they hit, with room for the channel's name (26.2 sends one of MAX_ENTRIES)
     */
    static final int ENTRY_BYTES = 5 + 4 + 5 + MAX_CLAIMS * (5 + 4 + 24 + 1), PER_PACKET = (32_767 - 256) / ENTRY_BYTES;

    /** the reports to send for these bullets, each one packet (the client's HitReports) */
    public static List<HitReportPayload> of(List<HitReport.Entry> entries) {
        List<HitReportPayload> out = new ArrayList<>();
        int n = Math.min(entries.size(), MAX_ENTRIES);
        for (int i = 0; i < n; i += PER_PACKET) out.add(new HitReportPayload(new ArrayList<>(entries.subList(i, Math.min(n, i + PER_PACKET)))));
        return out;
    }

    /** the report's bytes as it goes on the wire (the dev check's size) */
    public static int size(HitReportPayload report) {
        return KIND.bytes(report).length;
    }

    public static final Net.Kind<HitReportPayload> KIND = Net.toServer("hit_report", (r, b) -> {
        int n = Math.min(r.entries.size(), PER_PACKET);
        b.writeVarIntToBuffer(n);
        for (int i = 0; i < n; i++) {
            HitReport.Entry e = r.entries.get(i);
            b.writeVarIntToBuffer(e.bullet());
            b.writeFloat(e.tested());
            int c = Math.min(e.claims().size(), MAX_CLAIMS);
            b.writeVarIntToBuffer(c);
            for (int j = 0; j < c; j++) {
                HitReport.Claim h = e.claims().get(j);
                b.writeVarIntToBuffer(h.entity());
                b.writeFloat(h.age());
                b.writeDouble(h.point().x());
                b.writeDouble(h.point().y());
                b.writeDouble(h.point().z());
                b.writeByte(h.zone());
            }
        }
    }, b -> {
        int n = b.readVarIntFromBuffer();
        if (n < 0 || n > MAX_ENTRIES) throw new IllegalArgumentException("hit report: " + n + " bullets");
        List<HitReport.Entry> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            int bullet = b.readVarIntFromBuffer();
            float tested = b.readFloat();
            int c = b.readVarIntFromBuffer();
            if (c < 0 || c > MAX_CLAIMS) throw new IllegalArgumentException("hit report: " + c + " hits");
            List<HitReport.Claim> claims = new ArrayList<>(c);
            for (int j = 0; j < c; j++)
                claims.add(new HitReport.Claim(b.readVarIntFromBuffer(), b.readFloat(), new Vec3d(b.readDouble(), b.readDouble(), b.readDouble()), b.readByte()));
            out.add(new HitReport.Entry(bullet, tested, claims));
        }
        return new HitReportPayload(out);
    }, ClientHits::receive);
}
