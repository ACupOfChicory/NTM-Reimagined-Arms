package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.tacz.CrawlKey;
import acup.gunfeel.tacz.LocalPlayerCrawl;
import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;

/** Client: the prone key and the local player's crawl ({@link Prone} has the rules and the server's part). */
public final class ProneClient {
    // the local player's crawl, made again for a new player object (respawn, another dimension)
    private static @Nullable LocalPlayerCrawl local;

    private ProneClient() {
    }

    public static @Nullable LocalPlayerCrawl local(@Nullable EntityClientPlayerMP player) {
        if (player == null) return null;
        if (local == null || local.player() != player) local = new LocalPlayerCrawl(player);
        return local;
    }

    /** the server has the player standing: up, without telling it back */
    public static void serverStood() {
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        if (player != null && local != null && local.player() == player) local.serverStood();
    }

    public static boolean localLying() {
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        return player != null && local != null && local.player() == player && local.isCrawling();
    }

    static void registerClient() {
        Prone.stood = ProneClient::serverStood;
        ClientRegistry.registerKeyBinding(CrawlKey.CRAWL_KEY);
        FMLCommonHandler.instance().bus().register(new ProneClient());
    }

    /** leaving the world: the last player and its level are not kept */
    static void leave() {
        local = null;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase == TickEvent.Phase.END) clientTick();
    }

    private static void clientTick() {
        LocalPlayerCrawl crawl = local(Minecraft.getMinecraft().thePlayer);
        if (crawl == null) {
            while (CrawlKey.CRAWL_KEY.isPressed()) {
            }
            return;
        }
        crawl.tickCrawl();
        while (CrawlKey.CRAWL_KEY.isPressed()) CrawlKey.onCrawlPress();
        CrawlKey.onCrawlHoldingInput();
    }
}
