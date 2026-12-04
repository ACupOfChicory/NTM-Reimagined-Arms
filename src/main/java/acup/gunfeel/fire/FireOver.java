package acup.gunfeel.fire;

import java.util.List;

import com.hbm.entity.effect.EntityFireLingering;

import acup.gunfeel.compat.Feature;
import net.minecraft.world.phys.Vec3;

/**
 * NTM's lingering fires laid over one another (the owner 11-19: new fire over a burning one, any fuel on any, the same
 * too, lies over it and burns its own time). NTM's spawnFire lays none where any lingering fire already is, so that a
 * stream does not lay one a bullet; here only fires of the new one's own type stop it: another fuel's always gets its
 * own. A Daybreaker's shell (a blast, a few a second at most) lays its own over its type's too: only {@link #STACK} as
 * wide as its own on the very spot it hits ({@link #SPOT}) stop it (the owner 11-20: a shell into ground a stream set
 * burning laid none, its box, 7 to 8.5 blocks across, holding three of the stream's small fires). Anything else (a
 * stream's bullet), or a shell over that many, makes the nearest of them burn on for the new one's time instead (NTM's
 * damage of overlapping fires is the most of them, not their sum: its timers are set up to a value); the client shows
 * a shell's hit on burning ground all the same (VoxelFire.flare).
 */
public final class FireOver {
    /** Lingering fires of a type as wide as a Daybreaker shell's own its shells lay on one spot at most. */
    static final int STACK = 3;
    /** Blocks from a shell's hit a fire's middle is on its spot within. */
    static final double SPOT = 1.0;

    private FireOver() {
    }

    /** A Daybreaker's shell. */
    public static boolean shell(com.hbm.entity.projectile.EntityBulletBaseMK4 bullet) {
        return StickyFuel.daybreaker(bullet.config);
    }

    /**
     * Of the lingering fires NTM found where a new one goes ({@code at}, {@code width} across; {@code shell}: a
     * Daybreaker's), those that keep it from being laid: none, it is laid; else one of its type has burnt on for
     * {@code duration} more ticks.
     */
    public static List<EntityFireLingering> blocking(List<EntityFireLingering> found, boolean shell, Vec3 at, int duration, int type, float width) {
        if (found.isEmpty() || !Feature.NTM_FIRE.on()) return found;
        int n = 0;
        EntityFireLingering[] fires = new EntityFireLingering[found.size()];
        double[] d2 = new double[fires.length];
        float[] w = new float[fires.length];
        for (EntityFireLingering f : found) {
            if (f.getFireType() != type || f.isRemoved()) continue;
            double dx = f.getX() - at.x, dz = f.getZ() - at.z;
            fires[n] = f;
            d2[n] = dx * dx + dz * dz;
            w[n] = f.getEntityData().get(acup.gunfeel.mixin.FireLingerAccess.gunfeel$width());
            n++;
        }
        int k = over(d2, w, n, shell, width);
        if (k < 0) return List.of();
        fires[k].maxAge = Math.max(fires[k].maxAge, fires[k].tickCount + duration);
        return found;
    }

    /**
     * The choice over fires of the new one's type ({@code n} of them: squared distances of their middles from where it
     * goes, their widths): -1 it is laid, else the one that burns on instead. A stream's bullet: the nearest, if any.
     * A shell: laid unless {@link #STACK} as wide as its own are on its spot, then the nearest of those.
     */
    static int over(double[] d2, float[] w, int n, boolean shell, float width) {
        int near = -1, spotNear = -1, spot = 0;
        for (int k = 0; k < n; k++) {
            if (near < 0 || d2[k] < d2[near]) near = k;
            if (shell && w[k] >= width - 0.01F && d2[k] < SPOT * SPOT) {
                spot++;
                if (spotNear < 0 || d2[k] < d2[spotNear]) spotNear = k;
            }
        }
        if (near < 0) return -1;
        if (!shell) return near;
        return spot < STACK ? -1 : spotNear;
    }
}
