package acup.gunfeel;

import java.io.IOException;

import acup.gunfeel.compat.CompatClient;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import net.minecraft.client.Minecraft;

/**
 * Client: the server's settings (ServerSettings) count while connected to another game's server, and are forgotten on
 * leaving it (26.2: ServerSettingsClient). In single player and on a LAN host this game is the server and reads the same
 * files, so they are left alone; LAN guests and players on a dedicated server go by the server's.
 */
public final class ServerSettingsClient {
    private ServerSettingsClient() {
    }

    static void init() {
        FMLCommonHandler.instance().bus().register(new ServerSettingsClient());
    }

    // on the network's thread: the game's takes it up, after what came before it
    @SubscribeEvent
    public void left(FMLNetworkEvent.ClientDisconnectionFromServerEvent e) {
        Minecraft.getMinecraft().func_152344_a(ServerSettingsClient::leave);
    }

    private static void leave() {
        ServerSettings.useRemote(null);
        CompatClient.leave();
        ArmLayers.leave();
        ProneClient.leave();
        if (TestLog.client) TestLog.c(-1, "settings", "source", "own", "why", "left");
    }

    static void receive(ServerSettingsPayload p) {
        if (Minecraft.getMinecraft().isSingleplayer()) {
            if (TestLog.client) TestLog.c(-1, "settings", "source", "own", "why", "this game is the server");
            return;
        }
        try {
            ServerSettings.Snapshot s = ServerSettings.decode(p.data());
            ServerSettings.useRemote(s);
            if (TestLog.client) TestLog.c(-1, "settings", "source", "server", "ruleLines",
                    s.bullets().lines().filter(l -> !l.isBlank() && !l.trim().startsWith("#")).count(), "serverKeys", s.server().size(),
                    "shapes", s.shapes().size(), "bytes", p.data().length);
        } catch (IOException | RuntimeException e) {
            GunFeel.LOGGER.warn("Could not read the server's settings; going by this game's own", e);
            if (TestLog.client) TestLog.c(-1, "settings", "source", "own", "error", e.toString());
        }
    }
}
