package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.BulletBeamBaseEntity;
import com.hbm.entity.projectile.CoinEntity;
import com.hbm.items.weapon.sedna.BulletConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// NTM's beams (BulletBeamBaseEntity: the laser guns, the Tesla Cannon, Lacunae, Tau, the N.I.4.N.I., the Aberrator,
// shredder shells, the laser grenade; not the spectral ones, Folly and Tau's charged shot, which NTM sends through
// blocks) on the server go through blocks as a bullet of the same damage would (MixinBeamBlocks): what a bullet flies
// through (a fence's gap, a machine's empty cell) the beam does, what it pierces (glass, thin wood) the beam pierces
// with the same loss, what a bullet wears and breaks the beam wears and breaks. It leaves no hole. NTM stops it on the
// first block with a box. The beam's end (BEAM_LENGTH) is where it stops here, and the client draws it to there. A
// creature behind a pierced block gets the damage the beam has there; blocks behind the creature or the coin that
// takes the beam are not touched. In water it loses damage and is gone after a few blocks (BeamWater); a laser goes
// through glass as through air (BeamLasers). With beamRules off (server settings) it is NTM's beam as it is.
public final class BeamServer {
    private BeamServer() {
    }

    private static final BeamPath<Level,BlockPos,Vec3,BlockHitResult,BulletConfig,Entity,BulletBeamBaseEntity,BeamWater,Path> BEAMS =
            new BeamPath<>(new BeamPath.Access<>() {
        public double distance(Vec3 a, Vec3 b) { return a.distanceTo(b); }
        public double distanceSqr(Vec3 a, Vec3 b) { return a.distanceToSqr(b); }
        public Vec3 subtract(Vec3 a, Vec3 b) { return a.subtract(b); }
        public Vec3 normalize(Vec3 v) { return v.normalize(); }
        public Vec3 scale(Vec3 v, double k) { return v.scale(k); }
        public Vec3 add(Vec3 a, Vec3 b) { return a.add(b); }
        public double length(Vec3 v) { return v.length(); }
        public Vec3 location(BlockHitResult h) { return h.getLocation(); }
        public BlockPos pos(BlockHitResult h) { return h.getBlockPos(); }
        public BlockPos immutable(BlockPos p) { return p.immutable(); }
        public boolean miss(BlockHitResult h) { return h.getType() == HitResult.Type.MISS; }
        public boolean block(BlockHitResult h) { return h.getType() == HitResult.Type.BLOCK; }
        public BlockHitResult miss(Vec3 to, BlockHitResult h) { return BlockHitResult.miss(to,h.getDirection(),BlockPos.containing(to)); }
        public BlockHitResult stop(Vec3 end, BlockHitResult h) { return new BlockHitResult(end,h.getDirection(),BlockPos.containing(end),false); }
        public BlockHitResult clip(Level l, Vec3 from, Vec3 to, java.util.function.Consumer<BlockHitResult> through) {
            return TurretHulls.clip(l, from, to, (a, b) -> PassableClip.clip(l, a, b, through));
        }
        public BlockHitResult clip(Level l, Vec3 from, Vec3 to) { return TurretHulls.clip(l, from, to, (a, b) -> PassableClip.clip(l, a, b)); }
        public BlockHitResult laserClip(Level l, BulletConfig c, Vec3 from, Vec3 to, java.util.function.Consumer<BlockHitResult> through) { return BeamLasers.clip(l,c,from,to,through); }
        public BlockHitResult exit(Level l, BlockHitResult h, Vec3 dir) { return PassableClip.exit(l,h,dir); }
        public boolean paidOnce(BlockHitResult h) { return PassableClip.paidOnce(h); }
        public boolean glass(Level l, BlockHitResult h) { return BeamLasers.glass(l,h); }
        public boolean laser(BulletConfig c) { return BeamLasers.throughGlass(c); }
        public boolean lasersOn() { return BeamLasers.on(); }
        public boolean plain(BulletConfig c) { return BeamServer.plain(c); }
        public Materials.Penetration penetration() { return new Materials.Penetration(); }
        public float pierced(Level l, BlockHitResult h, BlockHitResult out, float d, BulletConfig c, Materials.Penetration p) { return PassableClip.pierced(l,h,out,d,c,p); }
        public void wear(Level l, int id, Entity owner, float d, BlockHitResult h) { BulletServer.wearBy(l,id,owner,d,h); }
        public int blockHit(Level l, int id, Entity owner, float d, BlockHitResult h) { return BulletServer.blockHit(l,id,owner,d,h); }
        public void blockHit(BulletBeamBaseEntity b, Entity owner, float d, BlockHitResult h) { BulletServer.blockHit(b,owner,d,h); }
        public void log(Level l, int id, boolean apply, BlockHitResult hit, float has, float left, int result) {
            if (result == -1) {
                if (TestLog.server && apply) TestLog.s(id, "beam_block", "block", l.getBlockState(hit.getBlockPos()), "pos", hit.getBlockPos(),
                        "at", hit.getLocation(), "result", "pierce", "damage", has, "left", left);
            } else {
                if (TestLog.server) TestLog.s(id, "beam_block", "block", l.getBlockState(hit.getBlockPos()), "pos", hit.getBlockPos(),
                        "at", hit.getLocation(), "result", result == 2 ? "broke_pass" : result == 1 ? "broke" : "stop", "damage", has);
            }
        }
        public BeamWater water(Level l, Vec3 from, Vec3 to) { return BeamWater.along(l,from,to); }
        public double k(BeamWater w, double d) { return w.k(d); }
        public double gone(BeamWater w) { return w.gone(); }
        public Path path(Vec3 from, float damage, BeamWater w) { return new Path(from,damage,w); }
        public void path(BulletBeamBaseEntity b, Path p) { ((Holder) b).gunfeel$path(p); }
        public float damage(BulletBeamBaseEntity b) { return b.damage; }
        public BulletConfig config(BulletBeamBaseEntity b) { return b.config; }
        public int id(BulletBeamBaseEntity b) { return b.getId(); }
        public Entity owner(BulletBeamBaseEntity b) { return b.getThrower(); }
        public boolean impactEntities(BulletBeamBaseEntity b) { return b.doesImpactEntities(); }
        public boolean penetrate(BulletBeamBaseEntity b) { return b.doesPenetrate(); }
        public Object area(BulletBeamBaseEntity b, Vec3 from, Vec3 to) {
            Vec3 h = to.subtract(from);
            return b.getBoundingBox().expandTowards(h.x,h.y,h.z).inflate(1.0);
        }
        public Iterable<Entity> candidates(BulletBeamBaseEntity b, Level l, Object box) {
            AABB area = (AABB) box;
            return ModelHits.candidates(l,b,l.getEntities(b,area),area,x -> true);
        }
        public boolean alive(Entity e) { return e.isAlive(); }
        public boolean coin(Entity e) { return e instanceof CoinEntity; }
        public boolean pickable(Entity e) { return e.isPickable(); }
        public boolean thrower(BulletBeamBaseEntity b, Entity e) { return e == b.getThrower(); }
        public Vec3 entityClip(Entity e, Vec3 from, Vec3 to) { return e.getBoundingBox().inflate(0.3).clip(from,to).orElse(null); }
    });

    public static final String KEY = "beamRules";

    public static boolean on() {
        return ReaimTimes.flag(KEY, true);
    }

    // the beam's way this shot: where it entered each block it pierced and its damage after it, and the water on it
    public static final class Path implements BeamPath.Path<Level,Entity,Vec3,BlockHitResult,BeamWater> {
        final Vec3 from;
        final float damage;
        final BeamWater water;
        // where it went out in the water: NTM's stop there, which hits nothing (MixinBeamBlocks), else null
        @Nullable BlockHitResult gone;
        // where it entered each block it pierced, and its damage after it as if there were no water on the way (the
        // water's share is put on where it is asked)
        private final List<double[]> steps = new ArrayList<>();

        Path(Vec3 from, float damage, BeamWater water) {
            this.from = from;
            this.damage = damage;
            this.water = water;
        }

        public Vec3 from() { return from; }
        public float damage() { return damage; }
        public BeamWater water() { return water; }
        public List<double[]> steps() { return steps; }
        public void setGone(BlockHitResult hit) { gone = hit; }
        public boolean isGlass(Level level, BlockHitResult hit) { return BeamLasers.glass(level, hit); }
        public float damageAtHit(BlockHitResult hit) { return at(hit.getLocation()); }
        public void wearBlock(Level level, int id, Entity owner, float damage, BlockHitResult hit) {
            BulletServer.wearBy(level, id, owner, damage, hit);
        }

        // the damage the beam has `d` blocks on its way: what it had less what the blocks before took, times what the
        // water before leaves
        float at(double d) {
            return BEAMS.at(this, d);
        }

        // the damage the beam has at `at` (on its way)
        public float at(Vec3 at) {
            return at(at.distanceTo(from));
        }

        // the stop where it went out in the water (no impact there)
        public boolean gone(HitResult hit) {
            return gone != null && hit == gone;
        }
    }

    public interface Holder {
        @Nullable Path gunfeel$path();

        void gunfeel$path(@Nullable Path path);
    }

    // a beam with an impact of its own (the Tesla Cannon's blast, the infrared's fire, the shredder's burst) goes off on
    // the first block that stops it and pierces nothing, as an explosive bullet (BulletServer.clip, MixinBulletServer)
    static boolean plain(@Nullable BulletConfig config) {
        return config != null && (config.onImpactBeam == BulletConfig.LAMBDA_STANDARD_BEAM_HIT || config.onImpactBeam == BulletConfig.LAMBDA_BEAM_HIT);
    }

    // the first block that stops the beam on its way from `from` to `to`, else a miss at `to` (NTM's level.clip in
    // performHitscan). Blocks pierced on the way are paid for at once and worn; their places are kept in the beam's Path.
    // The way ends at the first creature or coin NTM will give the beam to (its own search after this one, the same
    // boxes): what lies behind it is not worn, broken or paid for. Gone in water before anything: a stop there (NTM
    // ends the beam and looks for creatures no further), with no impact (Path.gone)
    public static BlockHitResult clip(BulletBeamBaseEntity beam, Level level, Vec3 from, Vec3 to) {
        return BEAMS.clip(beam, level, from, to);
    }

    // how far the beam goes to the first creature or coin that takes it (NTM's search in performHitscan: the coin
    // always, a creature when the beam does not go through creatures), else infinity
    private static double met(BulletBeamBaseEntity beam, Level level, Vec3 from, Vec3 to) {
        return BEAMS.met(beam, level, from, to);
    }

    private static BlockHitResult blocks(BulletBeamBaseEntity beam, Level level, Vec3 from, Vec3 to, Path path) {
        return BEAMS.blocks(beam, level, from, to, path);
    }

    // what it wears of the blocks it flies through (bullet rules "through"), with the damage it has there; a laser
    // leaves glass alone
    private static java.util.function.Consumer<BlockHitResult> through(Level level, int id, @Nullable Entity owner, Path path, boolean laser) {
        return BEAMS.through(level, id, owner, path, laser);
    }

    // a beam's way through blocks from `from` to `to` by the bullet rules, with the damage the path starts with: the
    // block that stops it, else a miss. The blocks it pierces go into the path with the damage left after each.
    // apply: blocks are worn and broken (the shot), else only looked at (who is in sight: a block that would break
    // under it stops it). own: blocks of the shooter itself (a turret's), gone through as air. laser: glass is gone
    // through as air too (BeamLasers). The damage it meets a block with is less what the water before took (BeamWater)
    private static BlockHitResult walk(Level level, int id, @Nullable Entity owner, Vec3 from, Vec3 to, @Nullable BulletConfig config, Path path,
            boolean apply, java.util.function.@Nullable Predicate<BlockPos> own, boolean laser) {
        return BEAMS.walk(level, id, owner, from, to, config, path, apply, own, laser);
    }

    // the most times a beam meets a block on its way (pierced, its shooter's own, broken and gone through; a fence's
    // post and rail are two)
    static final int STEPS = 64;

    // a beam with no entity of its own, straight from `from` to its target's point `to` (a turret's, a Tesla coil's
    // arc): the damage it has there, or -1 when a block stops it on the way or it is gone in water before it gets there
    // (BeamWater). round: its threshold negation and armour piercing (a Tauon's tau round), null: none. apply: the shot
    // (blocks on the way are worn and broken), else only whether the target is in sight
    public static float reach(Level level, @Nullable Entity owner, Vec3 from, Vec3 to, float damage, @Nullable BulletConfig round, boolean apply,
            java.util.function.@Nullable Predicate<BlockPos> own) {
        return reach(level, owner, from, to, damage, round, apply, own, false);
    }

    // laser: the beam goes through glass (a Maxwell's maser, BeamLasers)
    public static float reach(Level level, @Nullable Entity owner, Vec3 from, Vec3 to, float damage, @Nullable BulletConfig round, boolean apply,
            java.util.function.@Nullable Predicate<BlockPos> own, boolean laser) {
        return BEAMS.reach(level, owner, from, to, damage, round, apply, own, laser);
    }

    // the beam a coin sends on (NTM: x1.25 of this one's damage): x1.25 of what this one has at the coin
    public static void reflected(BulletBeamBaseEntity beam, BulletBeamBaseEntity next, Vec3 coin) {
        Path path = ((Holder) beam).gunfeel$path();
        if (path != null) next.damage = path.at(coin) * 1.25F;
    }

    // the damage the beam has where it meets `at`, else its own (no way kept: NTM's beam)
    public static float damageAt(BulletBeamBaseEntity beam, Vec3 at) {
        Path path = ((Holder) beam).gunfeel$path();
        return path == null ? beam.damage : path.at(at);
    }
}
