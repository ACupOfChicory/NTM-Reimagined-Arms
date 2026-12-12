package acup.gunfeel.gas;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.GasGround;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeKind;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * Ground the mustard soaked ({@link GasPoisonBase}, core: the sums over the ground and when a cell turns), as 1.7.10
 * runs it (26.2: GasPoison). The sums run as on 26.2; the poisoned biome a turned cell is painted with, its withered
 * plants and the random tick and bone meal it stops are 26.2's alone yet (not-ported.txt): 1.7.10 has no biome of
 * ours to paint with.
 */
public final class GasPoison extends GasPoisonBase {
    private GasPoison() {
    }

    public static void tick(WorldServer level) {
        GasPoisonBase.tick(level);
    }

    public static void forget(World level) {
        GasPoisonBase.forget(level);
    }

    public static final class Reads implements GasGround {
        @Override public @Nullable SmokeClouds clouds(Object level) { return SmokeClouds.get((World) level); }

        @Override public boolean dry(Object level, int x, int y, int z) {
            return !((World) level).getBlock(x, y, z).getMaterial().isLiquid();
        }

        // no biome to paint with on 1.7.10: a cell that turns stays as it is
        @Override public boolean paint(Object level, long cell, int floorY) { return false; }

        // the gas clouds (GasStir's rule) or the smoke (SmokeHole's)
        @Override public int stir(Object level, boolean gas, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b) {
            return SmokeClouds.stir((WorldServer) level, new SmokeClouds.Stir(0, blast, x0, y0, z0, x1, y1, z1, a, b),
                    gas ? GasKind::gas : k -> !GasKind.gas(k));
        }

        @Override public int spawn(Object level, double x, double y, double z, double dx, double dy, double dz, SmokeKind kind, float scale) {
            return SmokeClouds.spawn((WorldServer) level, x, y, z, dx, dy, dz, kind, scale);
        }
    }

    // dev and tests: the sum of the biome cell a block is in, now
    public static float sumAt(World level, int x, int z) {
        return GasPoisonBase.sumAt(level, x, z);
    }
}
