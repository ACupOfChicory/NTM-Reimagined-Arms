package acup.gunfeel;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** The bullets' part of the game's ticks: the wear on blocks, and the rules' file looked at again (BulletRules). */
public final class BulletEvents {
    private BulletEvents() {
    }

    static void register() {
        ServerSettingsPayload.shapes = PassableClip.SENT;
        FMLCommonHandler.instance().bus().register(new BulletEvents());
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        BulletServer.tick();
        BulletRuleText.tick(System.currentTimeMillis());
    }

    // a client on another's server: no server tick here
    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent e) {
        if (e.phase == TickEvent.Phase.END) BulletRuleText.tick(System.currentTimeMillis());
    }
}
