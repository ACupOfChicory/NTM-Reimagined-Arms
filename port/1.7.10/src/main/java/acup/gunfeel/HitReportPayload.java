package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

/**
 * Client -> server: what this player's own bullets met on the client (26.2's HitReportPayload, read by ClientHits). For
 * each bullet: how far its path is tested, in ticks from its start (infinite: done), and the mobs it hit since the last
 * report: where, which part, when.
 */
public record HitReportPayload(List<HitReport.Entry> entries) {
    /** a report's bullets and a bullet's hits, at most */
    static final int MAX_ENTRIES = HitReport.MAX_ENTRIES, MAX_CLAIMS = HitReport.MAX_CLAIMS;

    public static final Net.Kind<HitReportPayload> KIND = Net.toServer("hit_report", (p, out) -> {
        int n = Math.min(p.entries.size(), MAX_ENTRIES);
        out.writeVarIntToBuffer(n);
        for (int i = 0; i < n; i++) {
            HitReport.Entry e = p.entries.get(i);
            out.writeVarIntToBuffer(e.bullet());
            out.writeFloat(e.tested());
            int c = Math.min(e.claims().size(), MAX_CLAIMS);
            out.writeVarIntToBuffer(c);
            for (int j = 0; j < c; j++) {
                HitReport.Claim h = e.claims().get(j);
                out.writeVarIntToBuffer(h.entity());
                out.writeFloat(h.age());
                out.writeDouble(h.point().x());
                out.writeDouble(h.point().y());
                out.writeDouble(h.point().z());
                out.writeByte(h.zone());
            }
        }
    }, in -> {
        int n = in.readVarIntFromBuffer();
        if (n < 0 || n > MAX_ENTRIES) throw new IllegalArgumentException("hit report: " + n + " bullets");
        List<HitReport.Entry> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            int bullet = in.readVarIntFromBuffer();
            float tested = in.readFloat();
            int c = in.readVarIntFromBuffer();
            if (c < 0 || c > MAX_CLAIMS) throw new IllegalArgumentException("hit report: " + c + " hits");
            List<HitReport.Claim> claims = new ArrayList<>(c);
            for (int j = 0; j < c; j++) claims.add(new HitReport.Claim(in.readVarIntFromBuffer(), in.readFloat(),
                    new Vec3d(in.readDouble(), in.readDouble(), in.readDouble()), in.readByte()));
            out.add(new HitReport.Entry(bullet, tested, claims));
        }
        return new HitReportPayload(out);
    }, ClientHits::receive);
}
