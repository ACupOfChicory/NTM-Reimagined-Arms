package acup.ntmarms.gl54.frag;

import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Registers the fragment burst's packet (NtmArmsMod): the client draws it, the server only has the type to send
public final class FragNet {
    private FragNet() {
    }

    public static void payloads(PayloadRegistrar r, boolean client) {
        if (client) r.playToClient(FragPayload.TYPE, FragPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> FragFx.handle(p)));
        //? if >=26 {
        else r.playToClient(FragPayload.TYPE, FragPayload.CODEC);
        //?} else {
        /*else r.playToClient(FragPayload.TYPE, FragPayload.CODEC, (p, ctx) -> {
        });
        *///?}
    }
}
