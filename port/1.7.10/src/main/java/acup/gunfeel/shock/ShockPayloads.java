package acup.gunfeel.shock;

import acup.gunfeel.Net;
import acup.gunfeel.shock.client.ShockClient;

/** The shock's packets, server to client (ShockServer, ShockClient). */
public final class ShockPayloads {
    private ShockPayloads() {
    }

    /** the player was shocked: for how many ticks */
    public record Shock(int ticks) {
        public static final Net.Kind<Shock> KIND = Net.toClient("shock", (p, out) -> out.writeVarIntToBuffer(p.ticks),
                in -> new Shock(in.readVarIntFromBuffer()), p -> ShockClient.shock(p));
    }
}
