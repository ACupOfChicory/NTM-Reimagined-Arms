package acup.gunfeel;

import java.util.Set;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;

import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * NTM's lasers go through glass (laserGlass, server, on; 26.2: BeamLasers, the steps core's LaserSteps): glass of any
 * kind the bullet rules know is gone through as air. Lasers are the capacitor rounds of the Laser Pistol, Pew Pew and
 * Laser Rifle, the Morning Glory's emerald rounds, Lacunae's, the laser grenade's beams and the Shredder's plasma beam.
 * 1.7.10's mobs fire none of them.
 */
public final class BeamLasers {
    private BeamLasers() {
    }

    public static final String KEY = "laserGlass";

    public static boolean on() {
        return ReaimTimes.flag(KEY, true);
    }

    // by name: a field another NTM has not leaves out only its laser
    static final String[][] FIELDS = {
            {"com.hbm.items.weapon.sedna.factory.XFactoryEnergy", "energy_las", "energy_las_overcharge", "energy_las_ir", "energy_emerald",
                    "energy_emerald_overcharge", "energy_emerald_ir"},
            {"com.hbm.items.weapon.sedna.factory.XFactory762mm", "energy_lacunae", "energy_lacunae_overcharge", "energy_lacunae_ir"},
            {"com.hbm.items.weapon.grenade.ItemGrenadeFilling", "laser"},
            {"com.hbm.items.weapon.sedna.factory.XFactory12ga", "g12_shredder", "g12_shredder_slug", "g12_shredder_flechette", "g12_shredder_magnum",
                    "g12_shredder_explosive", "g12_shredder_phosphorus", "g12_shredder_anthrax"}};

    private static final LaserSteps<World, BulletConfig, Vec3, BlockHit> LASERS = new LaserSteps<>(new LaserSteps.Access<>() {
        @Override public BulletConfig field(String owner, String name) { return BeamLasers.field(owner, name) instanceof BulletConfig c ? c : null; }
        @Override public boolean throughGlass(BulletConfig round) { return BeamLasers.throughGlass(round); }
        @Override public Consumer<BlockHit> told(World level, Consumer<BlockHit> passed) {
            return h -> {
                if (!BeamLasers.glass(level, h)) passed.accept(h);
            };
        }
        @Override public BlockHit clip(World level, Vec3 from, Vec3 to, Consumer<BlockHit> passed) { return PassableClip.clip(level, from, to, passed); }
        @Override public BlockHit clip(World level, Vec3 from, Vec3 to) { return PassableClip.clip(level, from, to); }
        @Override public boolean block(BlockHit hit) { return !hit.miss(); }
        @Override public boolean glass(World level, BlockHit hit) { return BeamLasers.glass(level, hit); }
        @Override public Vec3 subtractNormalize(Vec3 to, Vec3 from) {
            return Vec3.createVectorHelper(to.xCoord - from.xCoord, to.yCoord - from.yCoord, to.zCoord - from.zCoord).normalize();
        }
        @Override public double distanceSqr(Vec3 from, Vec3 to) { return from.squareDistanceTo(to); }
        @Override public BlockHit exit(World level, BlockHit hit, Vec3 dir) { return PassableClip.exit(level, hit, dir); }
        @Override public Vec3 location(BlockHit hit) { return hit.hitVec; }
        @Override public Vec3 addScaled(Vec3 at, Vec3 dir, double s) {
            return Vec3.createVectorHelper(at.xCoord + dir.xCoord * s, at.yCoord + dir.yCoord * s, at.zCoord + dir.zCoord * s);
        }
        @Override public BlockHit miss(Vec3 to, BlockHit hit) { return BlockHit.miss(to, hit.sideHit); }
    });

    private static @Nullable Object field(String owner, String name) {
        try {
            return Class.forName(owner, true, BulletConfig.class.getClassLoader()).getField(name).get(null);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }

    /** the round is one of NTM's lasers */
    public static boolean laser(@Nullable BulletConfig round) {
        return round != null && LASERS.lasers(FIELDS).contains(round);
    }

    /** a beam of this round goes through glass now */
    public static boolean throughGlass(@Nullable BulletConfig round) {
        return laser(round) && on();
    }

    /**
     * the first block that stops a shot of {@code round} going from {@code from} to {@code to} ({@code passed} told of the
     * blocks it flies through); a laser goes on through the glass on its way, the glass not told of
     */
    public static BlockHit clip(World level, @Nullable BulletConfig round, Vec3 from, Vec3 to, Consumer<BlockHit> passed) {
        return LASERS.clip(level, round, from, to, passed);
    }

    /** the same with no blocks to tell of (a client's bullet) */
    public static BlockHit clip(World level, @Nullable BulletConfig round, Vec3 from, Vec3 to) {
        return throughGlass(round) ? clip(level, round, from, to, h -> {
        }) : PassableClip.clip(level, from, to);
    }

    /** the most glass a shot goes through in one look (BeamServer) */
    static final int STEPS = 64;

    /** just past the block it hit, going along {@code dir} (unit): out of its shape, else a little on */
    static Vec3 past(World level, BlockHit hit, Vec3 dir) {
        return LASERS.past(level, hit, dir);
    }

    /** the block hit is glass by the bullet rules */
    public static boolean glass(World level, BlockHit hit) {
        if (hit instanceof ModelSurface.GlassHit) return true;
        int state = WorldLog.state(level, hit.pos);
        return !Placed.AIR.equals(new Placed(state, 0)) && BulletRules.material(state).material().glass();
    }
}
