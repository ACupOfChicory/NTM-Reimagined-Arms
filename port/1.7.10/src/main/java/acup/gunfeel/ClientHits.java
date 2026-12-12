package acup.gunfeel;

import net.minecraft.entity.player.EntityPlayerMP;

/**
 * The server's side of a player's bullets hitting what its client saw them hit (26.2's ClientHits). A stub: the
 * settings flag the client asks; the reports are read and dropped, the server's own test decides every hit.
 */
public final class ClientHits {
    private ClientHits() {
    }

    public static boolean on() {
        return ReaimTimes.flag("clientHits", true);
    }

    static void receive(EntityPlayerMP player, HitReportPayload report) {
    }
}
