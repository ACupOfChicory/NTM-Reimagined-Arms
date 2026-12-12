package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.hbm.entity.projectile.EntityCoin;
import com.hbm.items.weapon.sedna.BulletConfig;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * NTM's beams (EntityBulletBeamBase; not the spectral ones, which NTM sends through blocks) on the server go through
 * blocks as a bullet of the same damage would (26.2: BeamServer, MixinBeamBlocks; the way is core's BeamPath): through a
 * fence's gap and a machine's empty cell, piercing glass and thin wood with the same loss, wearing and breaking what a
 * bullet does. It leaves no hole. The beam's end (beamLength) is where it stops here. A creature behind a pierced block
 * gets the damage the beam has there; what is behind the creature or the coin that takes the beam is not touched. With
 * beamRules off (server settings) it is NTM's beam as it is.
 */
public final class BeamServer {
    private BeamServer() {
    }

    private static final BeamPath<World, BlockAt, Vec3, BlockHit, BulletConfig, Entity, EntityBulletBeamBase, BeamWater, Path> BEAMS =
            new BeamPath<>(new BeamPath.Access<>() {
        @Override public double distance(Vec3 a, Vec3 b) { return a.distanceTo(b); }
        @Override public double distanceSqr(Vec3 a, Vec3 b) { return a.squareDistanceTo(b); }
        @Override public Vec3 subtract(Vec3 a, Vec3 b) { return less(a, b); }
        @Override public Vec3 normalize(Vec3 v) { return v.normalize(); }
        @Override public Vec3 scale(Vec3 v, double k) { return Vec3.createVectorHelper(v.xCoord * k, v.yCoord * k, v.zCoord * k); }
        @Override public Vec3 add(Vec3 a, Vec3 b) { return a.addVector(b.xCoord, b.yCoord, b.zCoord); }
        @Override public double length(Vec3 v) { return v.lengthVector(); }
        @Override public Vec3 location(BlockHit h) { return h.hitVec; }
        @Override public BlockAt pos(BlockHit h) { return h.pos; }
        @Override public BlockAt immutable(BlockAt p) { return p; }
        @Override public boolean miss(BlockHit h) { return h.miss(); }
        @Override public boolean block(BlockHit h) { return !h.miss(); }
        @Override public BlockHit miss(Vec3 to, BlockHit h) { return BlockHit.miss(to, h.sideHit); }
        @Override public BlockHit stop(Vec3 end, BlockHit h) { return new BlockHit(end, h.sideHit, BlockAt.of(end.xCoord, end.yCoord, end.zCoord), false); }
        @Override public BlockHit clip(World l, Vec3 from, Vec3 to, Consumer<BlockHit> through) { return PassableClip.clip(l, from, to, through); }
        @Override public BlockHit clip(World l, Vec3 from, Vec3 to) { return PassableClip.clip(l, from, to); }
        @Override public BlockHit laserClip(World l, BulletConfig c, Vec3 from, Vec3 to, Consumer<BlockHit> through) { return BeamLasers.clip(l, c, from, to, through); }
        @Override public BlockHit exit(World l, BlockHit h, Vec3 dir) { return PassableClip.exit(l, h, dir); }
        @Override public boolean paidOnce(BlockHit h) { return PassableClip.paidOnce(h); }
        @Override public boolean glass(World l, BlockHit h) { return BeamLasers.glass(l, h); }
        @Override public boolean laser(BulletConfig c) { return BeamLasers.throughGlass(c); }
        @Override public boolean lasersOn() { return BeamLasers.on(); }
        @Override public boolean plain(BulletConfig c) { return BeamServer.plain(c); }
        @Override public Materials.Penetration penetration() { return new Materials.Penetration(); }
        @Override public float pierced(World l, BlockHit h, BlockHit out, float d, BulletConfig c, Materials.Penetration p) { return PassableClip.pierced(l, h, out, d, c, p); }
        @Override public void wear(World l, int id, Entity owner, float d, BlockHit h) { BulletServer.wearBy(l, id, owner, d, h); }
        @Override public int blockHit(World l, int id, Entity owner, float d, BlockHit h) { return BulletServer.blockHit(l, id, owner, d, h); }
        @Override public void blockHit(EntityBulletBeamBase b, Entity owner, float d, BlockHit h) { BulletServer.blockHit(b, owner, d, h); }
        @Override public void log(World l, int id, boolean apply, BlockHit hit, float has, float left, int result) {
            if (!TestLog.server || result == -1 && !apply) return;
            if (result == -1) TestLog.s(id, "beam_block", "block", WorldLog.block(l, hit.pos), "pos", hit.pos, "at", hit.hitVec,
                    "result", "pierce", "damage", has, "left", left);
            else TestLog.s(id, "beam_block", "block", WorldLog.block(l, hit.pos), "pos", hit.pos, "at", hit.hitVec,
                    "result", result == 2 ? "broke_pass" : result == 1 ? "broke" : "stop", "damage", has);
        }
        @Override public BeamWater water(World l, Vec3 from, Vec3 to) { return BeamWater.along(l, from, to); }
        @Override public double k(BeamWater w, double d) { return w.k(d); }
        @Override public double gone(BeamWater w) { return w.gone(); }
        @Override public Path path(Vec3 from, float damage, BeamWater w) { return new Path(from, damage, w); }
        @Override public void path(EntityBulletBeamBase b, Path p) { ((Holder) b).gunfeel$path(p); }
        @Override public float damage(EntityBulletBeamBase b) { return b.damage; }
        @Override public BulletConfig config(EntityBulletBeamBase b) { return b.config; }
        @Override public int id(EntityBulletBeamBase b) { return b.getEntityId(); }
        @Override public Entity owner(EntityBulletBeamBase b) { return b.getThrower(); }
        @Override public boolean impactEntities(EntityBulletBeamBase b) { return b.doesImpactEntities(); }
        @Override public boolean penetrate(EntityBulletBeamBase b) { return b.doesPenetrate(); }
        @Override public Object area(EntityBulletBeamBase b, Vec3 from, Vec3 to) {
            return b.boundingBox.addCoord(to.xCoord - from.xCoord, to.yCoord - from.yCoord, to.zCoord - from.zCoord).expand(1, 1, 1);
        }
        @Override @SuppressWarnings("unchecked") public Iterable<Entity> candidates(EntityBulletBeamBase b, World l, Object box) {
            AxisAlignedBB area = (AxisAlignedBB) box;
            return ModelHits.candidates(l, b, l.getEntitiesWithinAABBExcludingEntity(b, area), area, e -> true);
        }
        @Override public boolean alive(Entity e) { return e.isEntityAlive(); }
        @Override public boolean coin(Entity e) { return e instanceof EntityCoin; }
        @Override public boolean pickable(Entity e) { return e.canBeCollidedWith(); }
        @Override public boolean thrower(EntityBulletBeamBase b, Entity e) { return e == b.thrower; }
        // as NTM's own search meets it (MixinBeamModelQuery)
        @Override public Vec3 entityClip(Entity e, Vec3 from, Vec3 to) {
            MovingObjectPosition hit = new ModelAABB(e, e.boundingBox).expand(0.3, 0.3, 0.3).calculateIntercept(from, to);
            return hit == null ? null : hit.hitVec;
        }
    });

    // a - b: the game's own Vec3.subtract is the other way round
    static Vec3 less(Vec3 a, Vec3 b) {
        return Vec3.createVectorHelper(a.xCoord - b.xCoord, a.yCoord - b.yCoord, a.zCoord - b.zCoord);
    }

    public static final String KEY = "beamRules";

    public static boolean on() {
        return ReaimTimes.flag(KEY, true);
    }

    /** the beam's way this shot: where it entered each block it pierced and its damage after it, and the water on it */
    public static final class Path implements BeamPath.Path<World, Entity, Vec3, BlockHit, BeamWater> {
        final Vec3 from;
        final float damage;
        final BeamWater water;
        /** where it went out in the water: the beam ends there and hits nothing */
        @Nullable BlockHit gone;
        // where it entered each block it pierced, and its damage after it as if there were no water on the way
        private final List<double[]> steps = new ArrayList<>();

        Path(Vec3 from, float damage, BeamWater water) {
            this.from = from;
            this.damage = damage;
            this.water = water;
        }

        @Override public Vec3 from() { return from; }
        @Override public float damage() { return damage; }
        @Override public BeamWater water() { return water; }
        @Override public List<double[]> steps() { return steps; }
        @Override public void setGone(BlockHit hit) { gone = hit; }
        @Override public boolean isGlass(World level, BlockHit hit) { return BeamLasers.glass(level, hit); }
        @Override public float damageAtHit(BlockHit hit) { return at(hit.hitVec); }
        @Override public void wearBlock(World level, int id, Entity owner, float damage, BlockHit hit) {
            BulletServer.wearBy(level, id, owner, damage, hit);
        }

        /** the damage the beam has {@code d} blocks on its way */
        float at(double d) {
            return BEAMS.at(this, d);
        }

        /** the damage the beam has at that point of its way */
        public float at(Vec3 at) {
            return at(at.distanceTo(from));
        }

        /** the stop where it went out in the water (no impact there) */
        public boolean gone(@Nullable MovingObjectPosition hit) {
            return gone != null && hit == gone;
        }
    }

    /** the beam entity (MixinBeamBlocks) */
    public interface Holder {
        @Nullable Path gunfeel$path();

        void gunfeel$path(@Nullable Path path);
    }

    // a beam with an impact of its own (the Tesla Cannon's blast, the infrared's fire, the shredder's burst) goes off on
    // the first block that stops it and pierces nothing, as an explosive bullet
    static boolean plain(@Nullable BulletConfig config) {
        return config != null && (config.onImpactBeam == BulletConfig.LAMBDA_STANDARD_BEAM_HIT || config.onImpactBeam == BulletConfig.LAMBDA_BEAM_HIT);
    }

    /**
     * the first block that stops the beam on its way, else a miss at {@code to}. Blocks pierced on the way are paid for at
     * once and worn; their places are kept in the beam's Path. The way ends at the first creature or coin NTM will give
     * the beam to
     */
    public static BlockHit clip(EntityBulletBeamBase beam, World level, Vec3 from, Vec3 to) {
        return BEAMS.clip(beam, level, from, to);
    }

    /**
     * a beam with no entity of its own (a turret's, a Tesla coil's arc): the damage it has at {@code to}, or -1 when a
     * block stops it on the way or it is gone in water. round: its threshold negation and armour piercing, null: none.
     * apply: the shot (blocks are worn and broken), else only whether the target is in sight. own: blocks of the shooter
     * itself, gone through as air
     */
    public static float reach(World level, @Nullable Entity owner, Vec3 from, Vec3 to, float damage, @Nullable BulletConfig round, boolean apply,
            @Nullable Predicate<BlockAt> own) {
        return reach(level, owner, from, to, damage, round, apply, own, false);
    }

    /** laser: the beam goes through glass (a Maxwell's maser, BeamLasers) */
    public static float reach(World level, @Nullable Entity owner, Vec3 from, Vec3 to, float damage, @Nullable BulletConfig round, boolean apply,
            @Nullable Predicate<BlockAt> own, boolean laser) {
        return BEAMS.reach(level, owner, from, to, damage, round, apply, own, laser);
    }

    /** the beam a coin sends on (NTM: x1.25 of this one's damage): x1.25 of what this one has at the coin */
    public static void reflected(EntityBulletBeamBase beam, EntityBulletBeamBase next, Vec3 coin) {
        Path path = ((Holder) beam).gunfeel$path();
        if (path != null) next.damage = path.at(coin) * 1.25F;
    }

    /** the damage the beam has where it meets {@code at}, else its own (no way kept: NTM's beam) */
    public static float damageAt(EntityBulletBeamBase beam, Vec3 at) {
        Path path = ((Holder) beam).gunfeel$path();
        return path == null ? beam.damage : path.at(at);
    }
}
