package acup.ntmarms;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.compat.CompatVersions;
import acup.ntmarms.host.BlockTable;
import acup.ntmarms.host.HostVersions;
import acup.ntmarms.host.NtmFeature;
import acup.ntmarms.host.Ports;
import acup.ntmarms.host.WorldView;
import acup.ntmarms.smoke.SmokeClouds;
import acup.ntmarms.smoke.SmokeGrid;
import acup.ntmarms.smoke.SmokeMask;
import acup.ntmarms.water.LiquidPath;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;

// 1.21.1-de's copy of the shared Wiring (echo): the same, less what the node does not build yet. A line marked //~
// waits for its class: the part that ports it takes the mark off in its commit (the node's compiler says which). When
// none is left, this copy goes and the shared file is built. Otherwise 1.21.1's own: client() by FMLEnvironment.dist.
/**
 * 26.2's wiring: the one place that says which of 26.2's classes core's ports are. Core finds it as its root
 * (META-INF/services/acup.ntmarms.host.Ports, {@link CoreServices}) and takes each port from it once; a system built
 * per level or per player gets its ports here, into its constructor. Nothing here does anything itself: making an
 * implementation loads none of the game's classes, so core may ask while its own classes are still being set up.
 */
public final class Wiring implements Ports {
    private final Map<Class<?>, Object> ports = new HashMap<>();

    // Each system's ports in its own block: a new port is a line in its system's block (notes/ports-base/RULES.md).
    public Wiring() {
        this(client());
    }

    /**
     * The ports of a client ({@code client}: its classes there) or of a dedicated server. A port of the client's is
     * named through a holder of its own called only on the client (RenderPortClient): a class of the client's named
     * here would be loaded on the server too, which has none of them, and the server would not start (ServerLoadTest).
     */
    Wiring(boolean client) {
        // ---- core's nodes: folders, the test log, the settings' rereads, the versions
        put(GameDirs.class, new FmlGameDirs());
        put(TestLog.Printer.class, new TestLogPrint());
        put(ModelContours.Failures.class, ex -> ModelHitLog.event("client","contour_failed",null,ex::toString));
        put(Config.Reread.class, new PistolHoldReread());
        put(ReaimTimes.Reload.class, new ServerTablesReload());
        put(ServerSettings.Follow.class, new RemoteShapes());
        put(HostVersions.class, new CompatVersions());
        // ---- arms and recoil
        put(MainHand.class, new GameMainHand());
        put(acup.ntmarms.host.BotVoice.class, new acup.ntmarms.ai.AiVoice.Play());
        put(acup.ntmarms.host.ShotLines.class, new acup.ntmarms.ai.AiBots.Lines());
        put(acup.ntmarms.ai.AiBlockKindsBase.Staff.class, new acup.ntmarms.ai.AiBlockKinds.Voxels());
        put(acup.ntmarms.host.EntityViews.class, (acup.ntmarms.host.EntityViews) LevelEntities::ofServer);
        put(GunAnimState.class, new NtmAnimState());
        // ---- ballistics and balance (the world comes per level: world below)
        put(BlockTable.class, new BlockStates());
        put(acup.ntmarms.host.BodyControl.class, new EntityBodyControl());
        // ---- water (its world comes per level: liquids below)
        put(acup.ntmarms.host.WaterShots.class, new acup.ntmarms.water.WaterBlast.Reads());
        // ---- gas (the poisoned ground: GasPoisonBase's sums, the biome painted here; the living: GasServerBase's tick, done here)
        put(acup.ntmarms.host.GasGround.class, new acup.ntmarms.gas.GasPoison.Reads());
        put(acup.ntmarms.host.GasBodies.class, new acup.ntmarms.gas.GasServer.Reads());
        put(acup.ntmarms.host.ChemShots.class, new acup.ntmarms.gas.ChemClouds.Reads());
        // ---- other: hitboxes, GL-54, HUD, tacz, NTM's guns, items
        put(acup.ntmarms.host.GamePause.class, new ClientPause());
        put(acup.ntmarms.host.NtmGuns.class, new NtmGunsPort());
        put(acup.ntmarms.host.NtmGunHud.class, new NtmGunHudPort());
        put(acup.ntmarms.host.NtmGrenades.class, new acup.ntmarms.ai.AiGunner.Grenades());
        put(acup.ntmarms.host.AmmoShelf.class, new AmmoLock.Shelf());
        put(acup.ntmarms.host.MagShelf.class, new acup.ntmarms.gl54.GrenadeMagazine.Shelf());
        put(acup.ntmarms.host.FragWorld.class, new acup.ntmarms.gl54.frag.FragBurst.World());
        put(acup.ntmarms.host.Gl54World.class, new acup.ntmarms.gl54.Gl54Grenade.World());
        put(acup.ntmarms.host.ItemTable.class, new ItemNames());
        put(acup.ntmarms.host.EntityTypeTable.class, new EntityTypeNames());
        put(acup.ntmarms.host.Hurts.class, new HurtsPort());
        put(acup.ntmarms.host.CapNow.class, new DamageCap.Reads());
        put(acup.ntmarms.host.NtmBullets.class, new DamageCap.Reads());
        put(acup.ntmarms.host.ArmorSuits.class, new ArmorSuitsPort());
        put(acup.ntmarms.host.HurtNow.class, new HurtNowPort());
        put(acup.ntmarms.host.FinalShots.class, new BalanceFinal.Reads());
        put(acup.ntmarms.host.Worlds.Port.class, new WorldsPort());
        put(acup.ntmarms.host.RoundTable.class, new RoundNames());
        put(acup.ntmarms.host.PierceShots.class, new PierceSteps.Reads());
        put(acup.ntmarms.host.AmmoCatalog.class, new acup.ntmarms.ammo.NewAmmo.Reads());
        put(acup.ntmarms.host.GunBalance.class, new BalanceGuns.Reads());
        var bulletBlocks = new BulletServer.Reads();
        put(acup.ntmarms.host.WorldEdit.class, bulletBlocks);
        put(acup.ntmarms.host.BulletBlocks.class, bulletBlocks);
        put(acup.ntmarms.host.ShotEffects.class, bulletBlocks);
        put(acup.ntmarms.host.DuplexShots.class, new acup.ntmarms.ammo.Duplex.Reads());
        put(acup.ntmarms.host.ExplosiveShots.class, new acup.ntmarms.ExplosiveDamage.Reads());
        put(acup.ntmarms.host.RubberActors.class, new acup.ntmarms.ammo.RubberServer.Reads());
        // ---- the client's only (render: the bullet holes)
        if (client) put(acup.ntmarms.host.render.RenderPort.class, RenderPortClient.port());
    }

    // ---- checks and stands (src/dev: only the dev runs have them, the jar none). The client's port of them is the
    // empty one till the check runs' own @Mod (CheckModClient) gives its own here while the mod is made: so it is a slot,
    // not a port in the map, and the game takes it at each call (checks()), never keeps it
    private static volatile ClientChecks checks = ClientChecks.NONE;

    /** The client's checks now: {@link ClientChecks#NONE} in the jar and on a dedicated server. */
    public static ClientChecks checks() {
        return checks;
    }

    /** The check runs' @Mod on the client gives its checks, while the mod is made. */
    static void checks(ClientChecks given) {
        checks = java.util.Objects.requireNonNull(given);
    }

    // the side FML runs: a client, unless it is a dedicated server; no FML (the tests) a client's, whose classes the
    // tests have
    static boolean client() {
        var dist = net.neoforged.fml.loading.FMLEnvironment.dist;
        return dist == null || dist.isClient();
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

    /** NTM NEXT on 26.2 has all of it but the motion in blocks a tick. */
    @Override
    public Set<NtmFeature> ntm() {
        return EnumSet.complementOf(EnumSet.of(NtmFeature.BULLET_SPEED));
    }

    // ---- the systems' ports per level or per player, given into their constructors

    // smoke
    /** The smoke's walls in a level: which cells of a cloud are closed to smoke ({@link SmokeMask}). */
    public static Function<SmokeClouds.Cloud, SmokeGrid.Mask> smokeWalls(Level level) {
        return c -> SmokeMask.of(level, c);
    }

    // ballistics and balance
    /** A level for core: its blocks by the game's one table ({@link BlockStates}), its tick, side, ray, shapes and room. */
    public static WorldView world(Level level) {
        return new LevelWorld(level);
    }

    // water
    /** The liquids of a level (or of any blocks) for the water's path ({@link LiquidPath#trace}). */
    public static LiquidPath.Fluids liquids(BlockGetter level) {
        return acup.ntmarms.water.LevelFluids.of(level);
    }
}
