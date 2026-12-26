package acup.gunfeel.settings.client;

import java.util.List;

import acup.gunfeel.settings.GameSettings;
import acup.gunfeel.settings.SettingsProblem;
import acup.gunfeel.settings.SettingsServer;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

/** The player's side of the settings: the screen behind the mods' menu, a slip in the player's own file told in the chat. */
public final class SettingsClient {
    private static List<SettingsProblem> told = List.of();
    private static int ticks;

    private SettingsClient() {
    }

    public static void init(ModContainer container) {
        IConfigScreenFactory screen = (mod, parent) -> new SettingsScreen(parent, SettingsScreen.Tab.PLAYER);
        container.registerExtensionPoint(IConfigScreenFactory.class, screen);
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingIn.class, e -> told = List.of());
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    // everything a second after joining a world, what comes up later as it does
    private static void tick() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            ticks = 0;
            return;
        }
        if (++ticks % 20 != 0) return;
        List<SettingsProblem> now = GameSettings.PLAYER.problems();
        if (now.equals(told)) return;
        for (SettingsProblem p : now) if (!told.contains(p)) player.sendSystemMessage(SettingsServer.line(p));
        told = now;
    }
}
