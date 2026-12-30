package acup.gunfeel;

import java.util.Set;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// NTM's lasers go through glass (laserGlass, server, on): glass of any kind the bullet rules know (Materials: vanilla
// glass and panes, NTM's glass, wired glass, laminate; a machine's window) is gone through as air, not worn, broken,
// paid for or holed. Lasers are the beams of light (with beamRules, BeamServer): the capacitor rounds of the Laser
// Pistol, Pew Pew and Laser Rifle (the infrared ones too: NTM gives them fire damage, they are the same red laser), the
// Morning Glory's emerald rounds, Lacunae's, the laser grenade's beams, the Shredder's plasma beam (its slow drops are
// bullets and meet glass as bullets do; they come out where the beam stops), and the Maxwell turret's maser; and the
// flying laser shots of NTM's mobs (bullets, BulletServer, Tracers): the masked man's bolt, tracer and orb, BOT Prime's
// and the UFO's bolt and laser (worm_bolt, worm_laser). Not the Tesla Cannon or the Tesla arcs, Tau, the Tauon turret,
// the N.I.4.N.I., the Aberrator, the Laser Gun (XFactoryRocket.laser: its damage is subatomic and it goes off where it
// hits): they meet glass as bullets do.
public final class BeamLasers {
    private BeamLasers() {
    }

    public static final String KEY = "laserGlass";

    public static boolean on() {
        return ReaimTimes.flag(KEY, true);
    }

    // the lasers' rounds by their fields, looked up by name: a field another NTM has not leaves out only its laser
    // (Compat would turn the whole core off for a missing direct reference)
    static final String[][] FIELDS = {
            {"com.hbm.items.weapon.sedna.factory.XFactoryEnergy", "energy_las", "energy_las_overcharge", "energy_las_ir", "energy_emerald",
                    "energy_emerald_overcharge", "energy_emerald_ir"},
            {"com.hbm.items.weapon.sedna.factory.XFactory762mm", "energy_lacunae", "energy_lacunae_overcharge", "energy_lacunae_ir"},
            {"com.hbm.items.weapon.grenade.GrenadeFillingItem", "laser"},
            {"com.hbm.items.weapon.sedna.factory.XFactory12ga", "g12_shredder", "g12_shredder_slug", "g12_shredder_flechette", "g12_shredder_magnum",
                    "g12_shredder_explosive", "g12_shredder_phosphorus", "g12_shredder_anthrax"},
            // the mobs' laser shots: bullets (BulletBaseMK4Entity), NTM's laser damage
            {"com.hbm.items.weapon.sedna.factory.XFactoryNPC", "maskman_bolt", "maskman_tracer", "maskman_orb", "worm_bolt", "worm_laser"}};

    private static final LaserSteps<Level,BulletConfig,Vec3,BlockHitResult> LASERS = new LaserSteps<>(new LaserSteps.Access<>() {
        public BulletConfig field(String owner, String name) { return BeamLasers.field(owner,name) instanceof BulletConfig c ? c : null; }
        public boolean throughGlass(BulletConfig round) { return BeamLasers.throughGlass(round); }
        public Consumer<BlockHitResult> told(Level level, Consumer<BlockHitResult> passed) {
            return h -> {
                if (!BeamLasers.glass(level, h)) passed.accept(h);
            };
        }
        public BlockHitResult clip(Level level, Vec3 from, Vec3 to, Consumer<BlockHitResult> passed) {
            return TurretHulls.clip(level, from, to, (a, b) -> PassableClip.clip(level, a, b, passed));
        }
        public BlockHitResult clip(Level level, Vec3 from, Vec3 to) { return TurretHulls.clip(level, from, to, (a, b) -> PassableClip.clip(level, a, b)); }
        public boolean block(BlockHitResult hit) { return hit.getType() == HitResult.Type.BLOCK; }
        public boolean glass(Level level, BlockHitResult hit) { return BeamLasers.glass(level,hit); }
        public Vec3 subtractNormalize(Vec3 to, Vec3 from) { return to.subtract(from).normalize(); }
        public double distanceSqr(Vec3 from, Vec3 to) { return from.distanceToSqr(to); }
        public BlockHitResult exit(Level level, BlockHitResult hit, Vec3 dir) { return PassableClip.exit(level,hit,dir); }
        public Vec3 location(BlockHitResult hit) { return hit.getLocation(); }
        public Vec3 addScaled(Vec3 at, Vec3 dir, double scale) { return at.add(dir.scale(scale)); }
        public BlockHitResult miss(Vec3 to, BlockHitResult hit) { return BlockHitResult.miss(to,hit.getDirection(),BlockPos.containing(to)); }
    });

    private static Set<BulletConfig> lasers() { return LASERS.lasers(FIELDS); }

    private static @Nullable Object field(String owner, String name) {
        try {
            return Class.forName(owner, true, BulletConfig.class.getClassLoader()).getField(name).get(null);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }

    // the round is one of NTM's lasers
    public static boolean laser(@Nullable BulletConfig round) {
        return round != null && lasers().contains(round);
    }

    // a beam of this round goes through glass now
    public static boolean throughGlass(@Nullable BulletConfig round) {
        return laser(round) && on();
    }

    // the first block that stops a shot of `round` going from `from` to `to` (PassableClip.clip, `passed` told of the
    // blocks it flies through); a laser goes on through the glass on its way, the glass not told of
    public static BlockHitResult clip(Level level, @Nullable BulletConfig round, Vec3 from, Vec3 to, Consumer<BlockHitResult> passed) {
        return LASERS.clip(level, round, from, to, passed);
    }

    // the same with no blocks to tell of (a client's bullet): a plain shot takes PassableClip's short way
    public static BlockHitResult clip(Level level, @Nullable BulletConfig round, Vec3 from, Vec3 to) {
        return throughGlass(round) ? clip(level, round, from, to, h -> {
        }) : TurretHulls.clip(level, from, to, (a, b) -> PassableClip.clip(level, a, b));
    }

    // the most glass a shot goes through in one look (BeamServer.STEPS)
    static final int STEPS = 64;

    // just past the block it hit, going along `dir` (unit): out of its shape, else a little on
    static Vec3 past(Level level, BlockHitResult hit, Vec3 dir) {
        return LASERS.past(level, hit, dir);
    }

    // the block hit is glass by the bullet rules (what a bullet pierces and holes as glass)
    public static boolean glass(Level level, BlockHitResult hit) {
        if (hit instanceof ModelSurface.GlassHit) return true;
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return false;
        return BulletRules.material(Cells.ruleState(level, hit, state)).material().glass();
    }
}
