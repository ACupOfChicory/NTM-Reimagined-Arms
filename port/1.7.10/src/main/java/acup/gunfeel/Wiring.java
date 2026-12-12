package acup.gunfeel;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ammo.Duplex;
import acup.gunfeel.ammo.NewAmmo;
import acup.gunfeel.ammo.RubberServer;
import acup.gunfeel.compat.PortVersions;
import acup.gunfeel.host.AmmoCatalog;
import acup.gunfeel.host.AmmoShelf;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.BulletBlocks;
import acup.gunfeel.host.DuplexShots;
import acup.gunfeel.host.ArmorSuits;
import acup.gunfeel.host.CapNow;
import acup.gunfeel.host.EntityTypeTable;
import acup.gunfeel.host.EntityViews;
import acup.gunfeel.host.ExplosiveShots;
import acup.gunfeel.host.FinalShots;
import acup.gunfeel.host.GamePause;
import acup.gunfeel.host.GunBalance;
import acup.gunfeel.host.HostVersions;
import acup.gunfeel.host.HurtNow;
import acup.gunfeel.host.Hurts;
import acup.gunfeel.host.ItemTable;
import acup.gunfeel.host.NtmBullets;
import acup.gunfeel.host.NtmFeature;
import acup.gunfeel.host.NtmGuns;
import acup.gunfeel.host.PierceShots;
import acup.gunfeel.host.Ports;
import acup.gunfeel.host.RubberActors;
import acup.gunfeel.host.RoundTable;
import acup.gunfeel.host.ShotEffects;
import acup.gunfeel.host.WorldEdit;
import acup.gunfeel.host.Worlds;
import acup.gunfeel.host.render.RenderPort;
import cpw.mods.fml.relauncher.FMLLaunchHandler;

/**
 * 1.7.10's wiring: the one place that says which of this port's classes core's ports are (26.2's Wiring, the same
 * rules: notes/ports-base/RULES.md). A port with no line here is core's fallback; which ones are still missing is in
 * {@code pending-ports-<part>.txt} (port/1.7.10), and WiringTest holds both against core.
 */
public final class Wiring implements Ports {
    private final Map<Class<?>, Object> ports = new HashMap<>();

    public Wiring() {
        this(client());
    }

    // a client's class is named only past `client`, in a class of its own: the server has none of them
    Wiring(boolean client) {
        // ---- base (foxtrot): folders, versions
        put(GameDirs.class, new PortPaths());
        put(HostVersions.class, new PortVersions());
        // the world: blocks, items, entities, a level's view (Worlds)
        put(BlockTable.class, new BlockStates());
        put(ItemTable.class, new ItemNames());
        put(EntityTypeTable.class, new EntityTypeNames());
        put(Worlds.Port.class, new WorldsPort());
        put(EntityViews.class, (EntityViews) LevelEntities::ofServer);
        put(TestLog.Printer.class, new TestLogPrint());
        put(ReaimTimes.Reload.class, new ServerTablesReload());
        // damage: the hurt, the cap, the final scheme
        put(Hurts.class, new HurtsPort());
        put(HurtNow.class, new HurtNowPort());
        put(CapNow.class, new DamageCap.Reads());
        put(FinalShots.class, new BalanceFinal.Reads());
        put(NtmGuns.class, new NtmGunsPort());
        // the guns' balance, NTM's rounds
        put(GunBalance.class, new BalanceGuns.Reads());
        put(RoundTable.class, new RoundNames());
        // armour
        put(ArmorSuits.class, new ArmorSuitsPort());
        // ---- server side (golf): ballistics, damage, armour, AI, water, gas
        var blocks = new BulletServer.Reads();
        put(WorldEdit.class, blocks);
        put(BulletBlocks.class, blocks);
        put(ShotEffects.class, blocks);
        put(NtmBullets.class, new NtmShots());
        put(PierceShots.class, new PierceSteps.Reads());
        put(ServerSettings.Follow.class, new RemoteShapes());

        // golf: beams

        // golf: blasts, spread, old bullets, hit marker
        put(ExplosiveShots.class, new ExplosiveDamage.Reads());

        // golf: bullet shapes

        // golf: ammunition, recipes
        put(AmmoCatalog.class, new NewAmmo.Reads());
        put(AmmoShelf.class, new AmmoLock.Shelf());
        put(DuplexShots.class, new Duplex.Reads());
        put(RubberActors.class, new RubberServer.Reads());

        // golf: water

        // golf: heat, nuclear, shock

        // golf: GL-54

        // ---- the client's (hotel): arms, HUD, render
        put(MainHand.class, new GameMainHand());
        // the HUD and the ammo menu (K6): NTM's reads, on either side
        put(acup.gunfeel.host.NtmGunHud.class, new NtmGunHudPort());
        // the model hitboxes (K3)
        put(ModelContours.Failures.class, ex -> ModelHitLog.event("client", "contour_failed", null, ex::toString));
        if (client) {
            put(RenderPort.class, RenderPortClient.port());
            put(GunAnimState.class, new NtmAnimState());
            put(GamePause.class, new ClientPause());
            put(Config.Reread.class, new PistolHoldReread());
        }
        // ---- AI and the bots (charlie)
        // a mob's navigation, legs and look, its stance and turn (the mod's legs for an AI mob: ai.AiMoveControl)
        put(acup.gunfeel.host.BodyControl.class, new EntityBodyControl());
        // a block state's voxel for the AI's map (ai.BlockClasses)
        put(acup.gunfeel.ai.AiBlockKindsBase.Staff.class, new acup.gunfeel.ai.AiBlockKinds.Voxels());

        // ---- hitboxes, armour models (delta)

        // ---- fire, smoke, gas (alpha)

        put(acup.gunfeel.host.GasGround.class, new acup.gunfeel.gas.GasPoison.Reads());
        put(acup.gunfeel.host.GasBodies.class, new acup.gunfeel.gas.GasServer.Reads());
        put(acup.gunfeel.host.ChemShots.class, new acup.gunfeel.gas.ChemClouds.Reads());
    }

    // ---- fire, smoke, gas (alpha)
    /** Which cells of a cloud are closed to smoke, read from its level ({@link acup.gunfeel.smoke.SmokeMask}). */
    public static java.util.function.Function<acup.gunfeel.smoke.SmokeClouds.Cloud, acup.gunfeel.smoke.SmokeGrid.Mask> smokeWalls(net.minecraft.world.World level) {
        return c -> acup.gunfeel.smoke.SmokeMask.of(level, c);
    }

    // ---- checks and stands (src/dev: only the dev runs have them), taken at each call, never kept
    private static volatile ClientChecks checks = ClientChecks.NONE;

    /** The client's checks now: {@link ClientChecks#NONE} in the jar and on a dedicated server. */
    public static ClientChecks checks() {
        return checks;
    }

    static void checks(ClientChecks given) {
        checks = java.util.Objects.requireNonNull(given);
    }

    /** The side Forge runs; without Forge (the tests) the server's. */
    static boolean client() {
        try {
            var side = FMLLaunchHandler.side();
            return side != null && side.isClient();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    // one implementation each: a second for the same port is a mistake of this file
    private <T> void put(Class<T> type, T implementation) {
        if (ports.put(type, implementation) != null) throw new IllegalStateException("two implementations of " + type.getName());
    }

    @Override
    public <T> @Nullable T port(Class<T> type) {
        Object p = ports.get(type);
        return p == null ? null : type.cast(p);
    }

    /** NTM 1.7.10 (X5894): its own models drawn at once, no Flywheel; the rest goes in as its system is ported. */
    @Override
    public Set<NtmFeature> ntm() {
        return EnumSet.of(NtmFeature.MK4_BULLETS, NtmFeature.ANIM_BUS);
    }
}
