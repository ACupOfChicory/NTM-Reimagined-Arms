package acup.gunfeel.compat;

import acup.gunfeel.Net;
import acup.gunfeel.host.HostVersions;

/**
 * server -> client when a player joins: the server's versions of this mod and of NTM (26.2: HelloPayload). The client
 * says in chat when NTM's differs from its own (CompatClient.hello). The mod's own build is always the same here: a
 * different one does not connect (GunFeelMod.remote).
 */
public record HelloPayload(String mod, String hbm) {
    public static final Net.Kind<HelloPayload> KIND = Net.toClient("hello", (p, out) -> {
        out.writeStringToBuffer(p.mod);
        out.writeStringToBuffer(p.hbm);
    }, in -> new HelloPayload(in.readStringFromBuffer(256), in.readStringFromBuffer(256)), p -> CompatClient.hello(p));

    public static HelloPayload ours() {
        return new HelloPayload(HostVersions.get().mod(), HostVersions.get().ntm());
    }
}
