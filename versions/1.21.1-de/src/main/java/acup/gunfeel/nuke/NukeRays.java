package acup.gunfeel.nuke;

import java.util.HashSet;

import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.standard.BlockAllocatorStandard;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * NTM's own big blasts (the mini nukes, at resolution {@link #NTM_FROM}: MixinNukeRays) with their rays worked out
 * cheaper ({@link WasteRaysBase}): the same blocks in the same order. 1.21.1 only: NTM NEXT 1.0.5 works its rays out
 * this way itself.
 */
public final class NukeRays {
    /** NTM's blasts with rays this fine or finer (the mini nukes, the det charge, the shuttle) get them worked out here */
    public static final int NTM_FROM = 64;
    private static volatile Boolean alone;

    private NukeRays() {
    }

    /**
     * whether a ship or another moving build of Sable's is within the blast's reach: DE's allocator takes its blocks too
     * (SubLevelBlast, the same reach), the rays worked out here only the world's
     */
    public static boolean besideBuilt(Level world, double x, double y, double z, float size) {
        return !com.hbm.backport.SubLevelBlast.around(world, x, y, z, size * 1.75 + 1).isEmpty();
    }

    /**
     * whether NTM's {@code allocator}'s rays go here (MixinNukeRays): NTM's own allocator, no exploder (whose rules
     * may hang on the power left), {@link #NTM_FROM} or finer, and no other mod's mixin in that class (then NTM's rays
     * are left as they are, and one line says so)
     */
    public static boolean forNtm(Object allocator, ExplosionVNT explosion, int resolution) {
        if (WasteRays.STAND_NTM || resolution < NTM_FROM || explosion.exploder != null || allocator.getClass() != BlockAllocatorStandard.class) return false;
        Boolean a = alone;
        if (a == null) alone = a = alone();
        return a;
    }

    private static boolean alone() {
        try {
            var info = org.spongepowered.asm.mixin.transformer.ClassInfo.forName("com/hbm/explosion/vanillant/standard/BlockAllocatorStandard");
            if (info != null) for (var m : info.getAppliedMixins()) {
                if (m.getClassName().startsWith("acup.gunfeel.")) continue;
                acup.gunfeel.DebugLog.LOGGER.info("[nuke] NTM's blast rays are changed by {} as well: left to NTM", m.getClassName());
                return false;
            }
            acup.gunfeel.DebugLog.LOGGER.info("[nuke] NTM's big blasts' rays worked out here (resolution {} and finer)", NTM_FROM);
        } catch (Throwable t) {
            // the check itself not there (another Mixin): the rays go here, as with no other mod
        }
        return true;
    }

    /** NTM's rays in {@code world}, as its allocator would give them (no exploder) */
    public static HashSet<BlockPos> inWorld(ExplosionVNT explosion, Level world, double x, double y, double z, float size, int resolution) {
        return WasteRays.set(WasteRaysBase.rays(resolution, size, x, y, z, () -> world.getRandom().nextFloat(),
                (bx, by, bz) -> WasteRays.resistance(explosion, world, new BlockPos(bx, by, bz))));
    }
}
