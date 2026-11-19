package acup.gunfeel.fire;

import java.util.List;

import com.hbm.entity.effect.EntityFireLingering;

import acup.gunfeel.compat.Feature;
import net.minecraft.world.phys.Vec3;

/**
 * NTM's lingering fires laid over one another (the owner 11-19: new fire over a burning one, any fuel on any, the same
 * too, lies over it and burns its own time). NTM's spawnFire lays none where any lingering fire already is, so that a
 * stream does not lay one a bullet; here only fires of the new one's own type stop it: another fuel's always gets its
 * own. Over its own type a Daybreaker's shell (a blast, a few a second at most) still lays its own while fewer than
 * {@link #STACK} of that type are there; anything else (a stream's bullet), or a shell over that many, makes the
 * nearest of them burn on for the new one's time instead (NTM's damage of overlapping fires is the most of them, not
 * their sum: its timers are set up to a value).
 */
public final class FireOver {
    /** Lingering fires of a type a Daybreaker's shells lay over one another at most. */
    static final int STACK = 3;

    private FireOver() {
    }

    /** A Daybreaker's shell. */
    public static boolean shell(com.hbm.entity.projectile.EntityBulletBaseMK4 bullet) {
        return StickyFuel.daybreaker(bullet.config);
    }

    /**
     * Of the lingering fires NTM found where a new one goes ({@code at}; {@code shell}: a Daybreaker's), those that keep
     * it from being laid: none, it is laid; else the nearest of its type has burnt on for {@code duration} more ticks.
     */
    public static List<EntityFireLingering> blocking(List<EntityFireLingering> found, boolean shell, Vec3 at, int duration, int type) {
        if (found.isEmpty() || !Feature.NTM_FIRE.on()) return found;
        EntityFireLingering near = null;
        int same = 0;
        double best = Double.MAX_VALUE;
        for (EntityFireLingering f : found) {
            if (f.getFireType() != type || f.isRemoved()) continue;
            same++;
            double dx = f.getX() - at.x, dz = f.getZ() - at.z;
            if (dx * dx + dz * dz < best) {
                best = dx * dx + dz * dz;
                near = f;
            }
        }
        if (near == null || shell && same < STACK) return List.of();
        near.maxAge = Math.max(near.maxAge, near.tickCount + duration);
        return found;
    }
}
