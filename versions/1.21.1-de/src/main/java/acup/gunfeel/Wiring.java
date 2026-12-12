package acup.gunfeel;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.NtmFeature;
import acup.gunfeel.host.Ports;
import acup.gunfeel.host.WorldView;

/**
 * 1.21.1's wiring (the shared one is 26.2's, src/main/java/acup/gunfeel/Wiring.java): the same calls, the ports of the
 * systems ported to 1.21.1 so far. A part that ports a system adds its lines here, in the system's block as 26.2's
 * has them, and the per-level calls (world, liquids, smokeWalls) as their classes come (echo merges these lines).
 */
public final class Wiring implements Ports {
    private final Map<Class<?>, Object> ports = new HashMap<>();

    public Wiring() {
        this(client());
    }

    Wiring(boolean client) {
        // ---- core's nodes
        // ---- the systems' blocks come here as they are ported (26.2's Wiring, the same order)
    }

    // ballistics and balance
    /** A level for core: its blocks by the game's one table ({@link BlockStates}), its tick, side, ray, shapes and room. */
    public static WorldView world(net.minecraft.world.level.Level level) {
        return new LevelWorld(level);
    }

    // ---- checks and stands: as on 26.2 (the jar has none)
    private static volatile ClientChecks checks = ClientChecks.NONE;

    /** The client's checks now: {@link ClientChecks#NONE} in the jar and on a dedicated server. */
    public static ClientChecks checks() {
        return checks;
    }

    /** The check runs' @Mod on the client gives its checks, while the mod is made. */
    static void checks(ClientChecks given) {
        checks = java.util.Objects.requireNonNull(given);
    }

    // the side FML runs: a client, unless it is a dedicated server; no FML (the tests) a client's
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

    // ---- the per-level calls, as on 26.2
    // smoke
    /** A cloud's walls: the blocks around it as the smoke's grid sees them (SmokeMask). */
    public static java.util.function.Function<acup.gunfeel.smoke.SmokeClouds.Cloud, acup.gunfeel.smoke.SmokeGrid.Mask> smokeWalls(net.minecraft.world.level.Level level) {
        return c -> acup.gunfeel.smoke.SmokeMask.of(level, c);
    }

    // water
    /** The liquids of a level (or of any blocks) for the water's path ({@link acup.gunfeel.water.LiquidPath#trace}). */
    public static acup.gunfeel.water.LiquidPath.Fluids liquids(net.minecraft.world.level.BlockGetter level) {
        return acup.gunfeel.water.LevelFluids.of(level);
    }

    /** NTM: Decentralized Edition: what of NTM's the systems ask for (the compat part sets this from DE's classes). */
    @Override
    public Set<NtmFeature> ntm() {
        return EnumSet.allOf(NtmFeature.class);
    }
}
