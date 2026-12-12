package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.tacz.LivingEntityCrawl;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.common.MinecraftForge;

/**
 * Lying down on the prone key (X), as TaCZ's crawl (acup.gunfeel.tacz: CrawlKey, LocalPlayerCrawl, LivingEntityCrawl):
 * the player crawls (a 0.6 box, eyes at 0.4, a third of the walking speed), with an NTM gun or, by proneWithoutGun,
 * without one. The client lies down and tells the server, which checks the same rules and holds the stance; either side
 * stands up when a rule no longer holds (off the ground, jumping, riding, asleep, dead). 1.7.10's game has no crawl of
 * its own: the box and the eyes are {@link Stances}', the pace MixinProneStep's, the camera {@link ProneCamera}'s.
 *
 * <p>Server keys (ntm-gunfeel-server.properties): prone, proneWithoutGun, proneMaxUp and proneMaxDown (how far the
 * view turns up and down while lying, TaCZ's CrawlMaxUpAngle and CrawlMaxDownAngle). Client keys: proneHold (hold the
 * key instead of a press each to lie down and get up), proneRecoil (all recoil while lying, TaCZ's
 * crawl_recoil_multiplier). The spread while lying is spreadCrawl (Spread). The client's part (the key, the local
 * player's crawl) is ProneClient; this class is loaded on a dedicated server too.
 *
 * <p>The key is X, not TaCZ's C: NTM's jetpack switch is on C, its magnet on Z.
 */
public final class Prone {
    /** the client's answer to {@link #STOOD} (ProneClient.serverStood) */
    public static volatile Runnable stood = () -> { };

    /** client -> server: the player lay down (true) or got up with the prone key; getting up the server always lets */
    public static final Net.Kind<Boolean> ASK = Net.toServer("prone", (p, out) -> out.writeBoolean(p), in -> in.readBoolean(), Prone::receive);
    /** server -> client: the server has the player standing, so its client gets up too and does not answer */
    static final Net.Kind<Boolean> STOOD = Net.toClient("prone_stand", (p, out) -> { }, in -> true, p -> stood.run());

    // the server's crawls by player (server thread only); one made for an older player object (before a respawn) is
    // dropped when the new one is met, and the player's is dropped on leaving
    private static final Map<UUID, LivingEntityCrawl> SERVER = new HashMap<>();

    private Prone() {
    }

    // ---- settings

    /** Lying down is allowed (the server's file, or its copy on a connected client). */
    public static boolean enabled() { return ProneRules.enabled(Feature.PRONE.on()); }
    public static boolean withoutGun() { return ProneRules.withoutGun(); }
    public static float maxUp() { return ProneRules.maxUp(); }
    public static float maxDown() { return ProneRules.maxDown(); }

    /** Lying now: by the key, by the AI, or still under a ceiling too low to get up. */
    public static boolean lying(EntityLivingBase e) {
        return e != null && EntityBody.of(e).lying();
    }

    // ---- recoil (drawn by the client: the power armour's share is the server's, the lying one's the player's)

    /** The multiplier of the player's recoil: what power armour leaves of it, times proneRecoil while lying. */
    public static float recoil(EntityPlayer player) {
        return PowerArmor.recoil(player) * ProneRules.factor(Feature.PRONE.on() && lying(player), Config.proneRecoil);
    }

    /** The same for the camera's kick: at least half on a server that sets a minimum (cameraScaleMin). */
    public static float cameraRecoil(EntityPlayer player) {
        return ProneRules.cameraRecoil(recoil(player));
    }

    // ---- server

    private static LivingEntityCrawl crawlOf(EntityPlayer player) {
        LivingEntityCrawl c = SERVER.get(player.getUniqueID());
        return c != null && c.shooter() == player ? c : null;
    }

    static void receive(EntityPlayerMP player, boolean crawl) {
        // 进入条件由服务端趴下逻辑统一验证；禁用功能后仍允许退出。
        LivingEntityCrawl c = crawlOf(player);
        if (c == null) SERVER.put(player.getUniqueID(), c = new LivingEntityCrawl(player));
        c.crawl(crawl);
        // turned down: the client, which lay down already, gets up too
        if (crawl && !c.isCrawling()) STOOD.to(player, true);
        if (TestLog.server) TestLog.s(-1, "prone", "asked", crawl, "lying", c.isCrawling(), "pose", EntityBody.of(player).poseName(),
                "height", player.height, "eye", player.getEyeHeight());
    }

    public static boolean serverLying(EntityPlayer player) {
        LivingEntityCrawl c = crawlOf(player);
        return c != null && c.isCrawling();
    }

    static void register() {
        FMLCommonHandler.instance().bus().register(new Events());
        MinecraftForge.EVENT_BUS.register(new Stances.Events());
    }

    /** the client's, past the side check */
    static void registerClient() {
        FMLCommonHandler.instance().bus().register(new ProneCamera.Events());
    }

    public static final class Events {
        // another dimension: the client makes a new player, standing, and its crawl starts again; so does the server's
        @SubscribeEvent
        public void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
            if (!(e.player instanceof EntityPlayerMP player)) return;
            LivingEntityCrawl c = crawlOf(player);
            boolean was = c != null && c.isCrawling();
            if (was) c.crawl(false);
            Stances.stand(player);
            if (was) STOOD.to(player, true);
        }

        @SubscribeEvent
        public void left(PlayerEvent.PlayerLoggedOutEvent e) {
            SERVER.remove(e.player.getUniqueID());
        }

        @SubscribeEvent
        public void tick(TickEvent.PlayerTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            if (e.player instanceof EntityPlayerMP player) server(player);
            // on a client only its own player lies by force, the others' stances the server tells
            Stances.tick(e.player);
        }

        private static void server(EntityPlayerMP player) {
            LivingEntityCrawl c = SERVER.get(player.getUniqueID());
            if (c == null) return;
            if (c.shooter() != player) {
                SERVER.remove(player.getUniqueID());
                return;
            }
            boolean was = c.isCrawling();
            c.tickCrawling();
            if (was && !c.isCrawling()) STOOD.to(player, true);
        }
    }
}
