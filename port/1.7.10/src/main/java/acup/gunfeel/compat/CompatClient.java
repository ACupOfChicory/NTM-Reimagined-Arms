package acup.gunfeel.compat;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.TestLog;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;

/** The client's side of the versions: the server's NTM in chat when it is not this game's (26.2: CompatClient). */
public final class CompatClient {
    private static volatile @Nullable HelloPayload server;

    private CompatClient() {
    }

    public static void hello(HelloPayload p) {
        server = p;
        HelloPayload ours = HelloPayload.ours();
        if (TestLog.client) TestLog.c(-1, "hello", "serverMod", p.mod(), "serverNtm", p.hbm(), "mod", ours.mod(), "ntm", ours.hbm(),
                "sameMod", p.mod().equals(ours.mod()), "sameNtm", p.hbm().equals(ours.hbm()));
        var player = Minecraft.getMinecraft().thePlayer;
        if (player == null || p.hbm().equals(ours.hbm())) return;
        var text = new ChatComponentTranslation("ntmgunfeel.compat.server_hbm", p.hbm(), ours.hbm());
        text.getChatStyle().setColor(EnumChatFormatting.GOLD);
        player.addChatMessage(text);
    }

    /** the server's versions as last said; null: not connected */
    public static @Nullable HelloPayload serverHello() {
        return server;
    }

    public static void leave() {
        server = null;
    }
}
