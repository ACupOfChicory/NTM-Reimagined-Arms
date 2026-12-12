package acup.gunfeel.hitmarker;

import acup.gunfeel.Net;
import acup.gunfeel.hitmarker.client.HitMarkerClient;

/** The server to a player whose shot just hurt someone (HitMarkers): on the head, and whether it killed (26.2: the same) */
public record HitMarkerPayload(boolean head, boolean kill) {
    public static final Net.Kind<HitMarkerPayload> KIND = Net.toClient("hit_marker", (p, out) -> out.writeByte((p.head ? 1 : 0) | (p.kill ? 2 : 0)), in -> {
        int f = in.readByte();
        return new HitMarkerPayload((f & 1) != 0, (f & 2) != 0);
    }, p -> HitMarkerClient.receive(p));
}
