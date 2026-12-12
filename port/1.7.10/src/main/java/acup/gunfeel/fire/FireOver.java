package acup.gunfeel.fire;

import java.util.Collections;
import java.util.List;

import com.hbm.entity.effect.EntityFireLingering;
import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.compat.Feature;
import net.minecraft.util.Vec3;

/**
 * A bullet's lingering fire laid over burning ones (the server's; 26.2's FireOver). NTM's spawnFire lays none where any
 * lingering fire is: of a stream, the nearest of its own type burns on longer (NTM lays no new one); a shell's (the
 * Daybreaker's) is laid beside others, and goes into one of its own size only where {@link #STACK} of them lie within
 * {@link #SPOT}. Fires of other types do not count.
 */
public final class FireOver {
    static final int STACK = 3;
    static final double SPOT = 1.0;

    private FireOver() {
    }

    public static boolean shell(EntityBulletBaseMK4 bullet) {
        return StickyFuel.daybreaker(bullet.config);
    }

    /** NTM's list of the lingering fires near: as found when it is to lay none, empty when it is to lay its own. */
    public static List<?> blocking(List<?> found, boolean shell, Vec3 at, int duration, int type, float width) {
        if (found.isEmpty() || !Feature.NTM_FIRE.on()) return found;
        int n = 0;
        EntityFireLingering[] fires = new EntityFireLingering[found.size()];
        double[] d2 = new double[fires.length];
        float[] w = new float[fires.length];
        for (Object o : found) {
            if (!(o instanceof EntityFireLingering f) || f.getType() != type || f.isDead) continue;
            double dx = f.posX - at.xCoord, dz = f.posZ - at.zCoord;
            fires[n] = f;
            d2[n] = dx * dx + dz * dz;
            w[n] = width(f);
            n++;
        }
        int k = over(d2, w, n, shell, width);
        if (k < 0) return Collections.emptyList();
        fires[k].maxAge = Math.max(fires[k].maxAge, fires[k].ticksExisted + duration);
        return found;
    }

    // NTM's lingering fire's square: its data watcher's 11 (width) and 12 (height)
    static float width(EntityFireLingering f) {
        return f.getDataWatcher().getWatchableObjectFloat(11);
    }

    static float height(EntityFireLingering f) {
        return f.getDataWatcher().getWatchableObjectFloat(12);
    }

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
