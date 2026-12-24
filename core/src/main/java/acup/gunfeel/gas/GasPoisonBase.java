package acup.gunfeel.gas;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import acup.gunfeel.CoreServices;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.GasGround;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;
import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeCloudSet;
import acup.gunfeel.smoke.SmokeGrid;

/**
 * The sums that turn the ground under the gas into the poisoned biome ({@link GasSoil}: what each gas weighs, the
 * threshold, the half life), kept by biome cell for each level while the server runs. Ground that is poisoned already
 * takes no more in: whether it is, the biome itself says, at the height the gas lies (a cave under it or a floor over
 * it is ground of its own, and so is ground whose biome was put back). The level's time is its
 * {@link WorldView}'s; the version reads the floor's water and paints the biome ({@link GasGround}; 26.2: {@code GasPoison}, which tells what it looks like in the game).
 */
public class GasPoisonBase {
    public static final String KEY = "gasPoison";
    /** Density times ticks, averaged over a biome cell's floor, at which it turns ({@link GasSoil}, as the rest here). */
    public static final float THRESHOLD = GasSoil.THRESHOLD;
    public static final int HALF_LIFE = GasSoil.HALF_LIFE;
    /** Ticks between two sums. */
    public static final int EVERY = GasSoil.EVERY;
    /** A floor cell with less in it adds nothing. */
    public static final float LEAST = GasSoil.LEAST;

    // one biome cell's sum: where the floor was last, when it was last added to, what it holds; what lies under gas at
    // two heights adds up until it turns
    private static final class Dose {
        float sum;
        long at;
        int floorY;
    }

    private static final Map<Object, Map<Long, Dose>> LEVELS = new WeakHashMap<>();

    private static final class Ports {
        static final GasGround GROUND = CoreServices.load(GasGround.class, GasGround.MISSING);
    }

    protected GasPoisonBase() {
    }

    public static boolean enabled() {
        return ReaimTimes.flag(KEY, true);
    }

    /** Every server tick; the sums every {@link #EVERY}. */
    public static void tick(Object level) {
        tick(level, Worlds.of(level), Ports.GROUND);
    }

    static void tick(Object level, WorldView world, GasGround ground) {
        if (world.gameTime() % EVERY != 0 || !enabled()) return;
        SmokeCloudSet<?> all = ground.clouds(level);
        Map<Long, Dose> doses = LEVELS.get(level);
        if (all != null && !all.isEmpty()) {
            long now = world.gameTime();
            Map<Long, Dose> turned = null;
            for (SmokeCloud c : all.clouds()) {
                GasKind g = GasKind.of(c.kind());
                if (g == null) continue;
                float w = GasSoil.weight(g);
                // the biome cell asked about last: the floor's cells come four in a row out of one
                boolean asked = false, poisoned = false;
                long askedCell = 0L;
                int askedY = 0;
                for (int i : c.grid.floorCells(LEAST)) {
                    int x = c.baseX() + i % SmokeGrid.SX, z = c.baseZ() + i / SmokeGrid.SX % SmokeGrid.SZ, y = c.baseY() + i / (SmokeGrid.SX * SmokeGrid.SZ);
                    // gas on water soaks nothing
                    if (!ground.dry(level, x, y - 1, z)) continue;
                    long k = GasSoil.key(quart(x), quart(z));
                    if (!asked || k != askedCell || quart(y) != askedY) {
                        asked = true;
                        askedCell = k;
                        askedY = quart(y);
                        poisoned = ground.poisoned(level, k, y);
                    }
                    if (poisoned) continue;
                    if (doses == null) LEVELS.put(level, doses = new HashMap<>());
                    Dose d = doses.computeIfAbsent(k, q -> new Dose());
                    add(d, Math.min(1F, c.grid.density(i)) * w * EVERY / 16F, now);
                    d.floorY = y;
                    if (d.sum >= THRESHOLD) {
                        if (turned == null) turned = new HashMap<>();
                        turned.put(k, d);
                    }
                }
            }
            // a cell that turned starts over, for the ground at another height; one whose chunk could not be painted now is
            // tried again with the next sum
            if (turned != null) for (Map.Entry<Long, Dose> e : turned.entrySet()) if (ground.paint(level, e.getKey(), e.getValue().floorY)) e.getValue().sum = 0F;
        }
        // the ones that faded out are dropped now and then
        if (doses != null && world.gameTime() % 1200 == 0) {
            long now = world.gameTime();
            doses.values().removeIf(d -> GasSoil.decayed(d.sum, now - d.at) < 1F);
            if (doses.isEmpty()) LEVELS.remove(level);
        }
    }

    /** A block's coordinate in biome cells (26.2: QuartPos.fromBlock). */
    public static int quart(int block) {
        return block >> 2;
    }

    private static void add(Dose d, float amount, long now) {
        d.sum = GasSoil.decayed(d.sum, now - d.at) + amount;
        d.at = now;
    }

    public static void forget(Object level) {
        LEVELS.remove(level);
    }

    // dev and tests: the sum of the biome cell a block is in, now
    public static float sumAt(Object level, int x, int z) {
        return sumAt(level, x, z, Worlds.of(level));
    }

    static float sumAt(Object level, int x, int z, WorldView world) {
        Map<Long, Dose> doses = LEVELS.get(level);
        Dose d = doses == null ? null : doses.get(GasSoil.key(quart(x), quart(z)));
        return d == null ? 0F : GasSoil.decayed(d.sum, world.gameTime() - d.at);
    }
}
