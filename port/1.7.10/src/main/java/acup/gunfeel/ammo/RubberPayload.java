package acup.gunfeel.ammo;

import acup.gunfeel.Net;
import acup.gunfeel.ammo.client.RubberClient;

/** server to client: a rubber slug hit the player, its controls are mixed up for {@code ticks} game ticks (RubberClient) */
public record RubberPayload(int ticks) {
    public static final Net.Kind<RubberPayload> KIND = Net.toClient("rubber_confuse", (p, out) -> out.writeVarIntToBuffer(p.ticks),
            in -> new RubberPayload(in.readVarIntFromBuffer()), p -> RubberClient.confuse(p));
}
