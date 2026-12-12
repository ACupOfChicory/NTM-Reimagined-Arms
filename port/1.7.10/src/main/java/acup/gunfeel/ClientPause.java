package acup.gunfeel;

import acup.gunfeel.host.GamePause;
import net.minecraft.client.Minecraft;

/** The game's pause for core (GamePause): the single-player pause on a client. The client's, named only there. */
final class ClientPause implements GamePause {
    @Override
    public boolean paused() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc != null && mc.isGamePaused();
    }
}
