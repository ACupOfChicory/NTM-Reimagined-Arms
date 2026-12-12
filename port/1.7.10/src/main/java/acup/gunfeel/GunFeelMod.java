package acup.gunfeel;

import java.io.File;

import org.apache.logging.log4j.LogManager;

import acup.gunfeel.ammo.Duplex;
import acup.gunfeel.ammo.FlamerGravity;
import acup.gunfeel.ammo.NuclearBmg;
import acup.gunfeel.ammo.RubberPayload;
import acup.gunfeel.ammo.RubberSlug;
import acup.gunfeel.compat.CompatClient;
import acup.gunfeel.compat.CompatRange;
import acup.gunfeel.compat.Feature;
import acup.gunfeel.compat.HelloPayload;
import acup.gunfeel.fire.FireLumpsPayload;
import acup.gunfeel.fire.StickyFuelPayload;
import acup.gunfeel.gas.client.GasClient;
import acup.gunfeel.hitmarker.DamageFrom;
import acup.gunfeel.hitmarker.HitMarkerPayload;
import acup.gunfeel.host.HostVersions;
import acup.gunfeel.shock.ShockAmmo;
import acup.gunfeel.shock.ShockPayloads;
import acup.gunfeel.smoke.client.SmokeClientSetup;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.network.NetworkCheckHandler;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.server.MinecraftServer;

/**
 * The mod for Minecraft 1.7.10 Forge with NTM 1.7.10. Its mixins: {@link EarlyMixins}, {@link LateMixins}; what core
 * gets of the game: {@link Wiring}.
 */
@Mod(modid = GunFeelMod.MODID, name = "NTM Reimagined Arms " + BuildInfo.DISPLAY, version = BuildInfo.VERSION,
        acceptedMinecraftVersions = "[1.7.10]", dependencies = "required-after:hbm")
public final class GunFeelMod {
    public static final String MODID = "ntmgunfeel";

    /** A dev run (runServer, runClient), not the players' game. */
    static boolean dev() {
        return Boolean.TRUE.equals(Launch.blackboard.get("fml.deobfuscatedEnvironment"));
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        DebugLog.setup(dev());
        // the one line of the mod's in the game's log at start (a logger of its own, past DebugLog's)
        LogManager.getLogger("NTM Reimagined Arms").info("NTM Reimagined Arms {} ({}) with NTM {} on Java {}: its own log in {}",
                BuildInfo.DISPLAY, HostVersions.get().mod(), HostVersions.get().ntm(), System.getProperty("java.version"), DebugLog.FILE);
        if (!(CoreServices.root() instanceof Wiring))
            throw new IllegalStateException("core has not this port's wiring but " + CoreServices.root());
        LevelEvents.register();
        // ---- server side (golf)
        BulletEvents.register();

        // golf: beams

        // golf: blasts, spread, old bullets, hit marker
        SuppressionServer.register();

        // golf: bullet shapes

        // golf: ammunition, recipes
        if (Feature.SHOCK.on()) ShockAmmo.register();
        if (Feature.RUBBER_SLUG.on()) RubberSlug.register();
        if (Feature.DUPLEX.on()) Duplex.register();
        if (Feature.NUCLEAR_BMG50.on()) NuclearBmg.register();

        // golf: water

        // golf: heat, nuclear, shock

        // golf: GL-54

        // ---- AI and the bots (charlie)
        acup.gunfeel.ai.AiEvents.register();

        // ---- base (foxtrot)
        Prone.register();
        CompatRange.init();
        TraceHooks.register(event.getSide().isClient());
        DamageEvents.register();
        BalanceGuns.register();
        BalanceLog.register();
        GunWeight.register();
        BalanceKit.register();
        // ---- the client's (hotel)
        DamageFrom.register();
        // the jar's shapes of NTM's machines, read on a thread of its own (K2b)
        ShapePack.preload();
        // ---- hitboxes (delta)
        ModelHitEvents.register();
        // ---- fire, smoke, gas (alpha)
        acup.gunfeel.smoke.SmokeNet.register();
        acup.gunfeel.gas.GasSetup.register();
        acup.gunfeel.fire.StickyFuel.register();
        acup.gunfeel.fire.FireLumps.register();
        acup.gunfeel.fire.FireSupport.register();
        payloads();
        Net.init();
        if (event.getSide().isClient()) {
            ServerSettingsClient.init();
            GunFeelClient.init();
            Prone.registerClient();
            GunWeightClient.register();
            // ---- the bots on the client (delta)
            if (acup.gunfeel.compat.Feature.MOB_AI.on()) {
                ArmorInstances.init();
                acup.gunfeel.ai.client.AiDebugClient.init();
            }
            // the prone key, the NTM warning, /gunfeel (hotel, the hands)
            if (Feature.PRONE.on()) ProneClient.registerClient();
            CompatClient.init();
            GripCommand.register();
            HudClient.init();
            // smoke, gas
            SmokeClientSetup.init();
            GasClient.init();
        }
    }

    // once every mod's items are there: NTM's guns, recipes and ore names are (its pre-init), its hbmServer.json is not read
    // yet (its post-init); the mod's rounds' configs are made here on both sides in the same order (their ids agree)
    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        // ---- base (foxtrot)
        BalanceGuns.Bases.note();
        BalanceRecipes.init();
        GunMechanismRecipes.init();
        // ---- server side (golf)
        if (Feature.SHOCK.on()) ShockAmmo.setup();
        if (Feature.RUBBER_SLUG.on()) RubberSlug.setup();
        if (Feature.DUPLEX.on()) Duplex.setup();
        if (Feature.NUCLEAR_BMG50.on()) NuclearBmg.setup();
        if (Feature.FLAMER_ARC.on()) FlamerGravity.setup();
    }

    // every payload on both sides, whatever features are on (Net): a line or more for each part
    private static void payloads() {
        // ---- base (foxtrot)
        Net.register(HelloPayload.KIND, ServerSettingsPayload.KIND, TestLogPayload.KIND, Stances.KIND, Prone.ASK, Prone.STOOD);
        // ---- server side (golf)
        Net.register(ShotPayload.KIND, BulletStopPayload.KIND);

        // golf: beams

        // golf: blasts, spread, old bullets, hit marker
        Net.register(ImpactHolePayload.KIND, SuppressionBlastPayload.KIND);

        // golf: bullet shapes

        // golf: ammunition, recipes

        // golf: water

        // golf: heat, nuclear, shock

        // golf: GL-54

        // ---- the client's (hotel)
        // the water's effects (K3)
        Net.register(acup.gunfeel.water.WaterBlastPayload.KIND);
        // the HUD, the ammo menu, the shock (K6)
        Net.register(AmmoLockPayload.KIND, AmmoSelectPayload.KIND, HitMarkerPayload.KIND, DamageFrom.KIND, RubberPayload.KIND,
                ShockPayloads.Shock.KIND);

        // ---- AI and the bots (charlie)
        Net.register(acup.gunfeel.ai.AiPose.KIND);
        // the debug views' and the call-outs' packets (delta: the client's side; charlie sends them)
        Net.register(acup.gunfeel.ai.AiBotsPayload.KIND);
        Net.register(acup.gunfeel.ai.AiCellsPayload.KIND);
        Net.register(acup.gunfeel.ai.AiRoomsPayload.KIND);
        Net.register(acup.gunfeel.ai.AiVoicePacket.KIND);

        // ---- hitboxes, armour models (delta)
        Net.register(ModelPosePayload.KIND, ModelMeshPayload.KIND, GunHitPayload.KIND, HitReportPayload.KIND);

        // ---- fire, smoke, gas (alpha)
        Net.register(StickyFuelPayload.KIND, FireLumpsPayload.KIND);
        Net.register(acup.gunfeel.smoke.SmokePayloads.kinds());
        Net.register(acup.gunfeel.gas.GasPayloads.kinds());
    }

    // needed on both sides, the very same build (26.2: the channel's version is the build)
    @NetworkCheckHandler
    public boolean remote(java.util.Map<String, String> mods, Side side) {
        return BuildInfo.VERSION.equals(mods.get(MODID));
    }

    // the server's commands (/gunfeel is a client's: GripCommand), for each server anew
    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        // ---- base (foxtrot)

        // ---- server side (golf)

        // ---- AI and the bots (charlie)

        // ---- fire, smoke, gas (alpha)
        acup.gunfeel.smoke.SmokeCommand.register(event);
    }

    // dev runs (runServer): the file "checks" in the run folder names the checks to run once the server is up (classes of
    // acup.gunfeel.dev, a line each, not in the jar); a file "autostop" stops the dedicated server after them
    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        if (!dev()) return;
        MinecraftServer server = MinecraftServer.getServer();
        File checks = new File("checks");
        if (checks.exists()) runChecks(checks, server);
        if (!server.isDedicatedServer() || !new File("autostop").exists()) return;
        GunFeel.LOGGER.info("autostop file found: stopping the server");
        server.initiateShutdown();
    }

    private static void runChecks(File list, MinecraftServer server) {
        var log = LogManager.getLogger("NTM Reimagined Arms");
        try {
            for (String line : java.nio.file.Files.readAllLines(list.toPath())) {
                String name = line.trim();
                if (name.isEmpty() || name.startsWith("#")) continue;
                try {
                    Class.forName("acup.gunfeel.dev." + name).getMethod("run", MinecraftServer.class).invoke(null, server);
                    log.info("CHECK {} PASSED", name);
                } catch (java.lang.reflect.InvocationTargetException e) {
                    log.error("CHECK " + name + " FAILED", e.getCause());
                } catch (ReflectiveOperationException | LinkageError e) {
                    log.error("CHECK " + name + " FAILED: not run", e);
                }
            }
        } catch (java.io.IOException e) {
            log.error("CHECKS FAILED: the list could not be read", e);
        }
    }
}
