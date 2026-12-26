package acup.gunfeel;

import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.hbm.blockentity.machine.TeslaCoilBlockEntity;
import com.hbm.blockentity.turret.TurretBaseNTBlockEntity;
import com.hbm.blockentity.turret.TurretMaxwellBlockEntity;
import com.hbm.blockentity.turret.TurretTauonBlockEntity;
import com.hbm.blocks.multiblock.MultiblockCellBlock;
import com.hbm.blocks.multiblock.MultiblockSurface;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

// NTM's beams with no beam entity: the Tauon and Maxwell turrets and the Tesla arcs (the coil, the Tesla and taint
// crabs, the Tesla armor). With beamRules (BeamServer) they see and hit through blocks as a bullet of their damage
// would (BeamServer.reach), not by NTM's look along the blocks' boxes: through a fence's gap, through glass they pierce.
// The shot wears and breaks blocks on its way by the bullet rules and the target gets what is left of the damage; a
// turret's shot at a player counts where it meets the model (head x1.75, limbs x0.5), an arc does not (NTM splits it between all
// it reaches). In water they lose damage and go out (BeamWater); a Maxwell's maser goes through glass (BeamLasers).
// MixinBeamTurretSight, MixinBeamTauon, MixinBeamMaxwell, MixinBeamTesla
public final class BeamTurrets {
    private BeamTurrets() {
    }

    public static boolean beam(TurretBaseNTBlockEntity turret) {
        return turret instanceof TurretTauonBlockEntity || turret instanceof TurretMaxwellBlockEntity;
    }

    // NTM's damage of a Tauon's shot is 30 to 40; whether a target is in sight is judged by the least
    static final float TAUON_LEAST = BeamTurretMath.TAUON_LEAST;

    // the damage the turret's beam has: a Maxwell's by its upgrades (NTM's updateFiringTick)
    public static float damage(TurretBaseNTBlockEntity turret, int red, int black) {
        return MATH.damage(turret, red, black);
    }

    // NTM's isObstructedOpaque(target's middle, pivot) for a beam turret: true when the beam does not get there
    public static boolean blocked(TurretBaseNTBlockEntity turret, Vec3 target, Vec3 pivot, float damage) {
        Level level = turret.getLevel();
        return level == null || BeamServer.reach(level, null, pivot, target, damage, round(turret), false, own(turret), laser(turret)) < 0F;
    }

    // the zone's multiplier of the place the last shot met on the model (1: none), for HeadDamage.attack: after the armour
    private static final BeamTurretMath<Level,TurretBaseNTBlockEntity,Entity,Vec3,HeadDamage.Hurt> MATH =
            new BeamTurretMath<>(new BeamTurretMath.Access<>() {
        public boolean maxwell(TurretBaseNTBlockEntity t) { return t instanceof TurretMaxwellBlockEntity; }
        public Level level(TurretBaseNTBlockEntity t) { return t.getLevel(); }
        public Vec3 pivot(TurretBaseNTBlockEntity t) { return t.getTurretPos(); }
        public Vec3 middle(TurretBaseNTBlockEntity t, Entity e) { return t.getEntityPos(e); }
        public Vec3 subtract(Vec3 a, Vec3 b) { return a.subtract(b); }
        public Vec3 normalize(Vec3 v) { return v.normalize(); }
        public Vec3 scale(Vec3 v, double k) { return v.scale(k); }
        public Vec3 add(Vec3 a, Vec3 b) { return a.add(b); }
        public float width(Entity e) { return e.getBbWidth(); }
        public float height(Entity e) { return e.getBbHeight(); }
        public java.util.Optional<Vec3> met(Entity e, Vec3 from, Vec3 to) { return ModelHits.clip(e,from,to,e.getBoundingBox()); }
        public float reach(TurretBaseNTBlockEntity t, Level l, Vec3 from, Vec3 to, float damage) {
            return BeamServer.reach(l,null,from,to,damage,round(t),true,own(t),laser(t));
        }
        public boolean living(Entity e) { return e instanceof LivingEntity; }
        // a mob takes NTM's whole beam, wherever it meets it
        public float multiplier(Entity e, Vec3 at) { return e instanceof Player ? HeadDamage.beamMultiplier((LivingEntity) e,new EntityHitResult(e,at)) : 1F; }
        public boolean attack(Entity e, float left, float multiplier, HeadDamage.Hurt hurt) { return HeadDamage.attack((LivingEntity) e,left,multiplier,hurt); }
        public boolean hurt(HeadDamage.Hurt hurt, float left) { return hurt.hurt(left); }
    });

    // the turret's shot at its target: the damage that gets there, or -1 when blocks stop it; then {@link #hurt}
    public static float hit(TurretBaseNTBlockEntity turret, Entity target, float damage) {
        return MATH.hit(turret, target, damage);
    }

    // NTM's hurt of the shot {@link #hit} worked out, its zone's multiplier after the armour
    public static boolean hurt(Entity target, float left, HeadDamage.Hurt hurt) {
        return MATH.hurt(target, left, hurt);
    }

    // a Maxwell's maser is a laser (BeamLasers): through glass; a Tauon's tau is not
    static boolean laser(TurretBaseNTBlockEntity turret) {
        return turret instanceof TurretMaxwellBlockEntity;
    }

    // the round a Tauon fires (its threshold negation and armour piercing go into the piercing), a Maxwell none
    private static com.hbm.items.weapon.sedna.@Nullable BulletConfig round(TurretBaseNTBlockEntity turret) {
        return turret instanceof TurretTauonBlockEntity ? turret.getFirstConfigLoaded() : null;
    }

    // the turret's own blocks: its core and the cells that belong to it
    private static Predicate<BlockPos> own(TurretBaseNTBlockEntity turret) {
        Level level = turret.getLevel();
        BlockPos core = turret.getBlockPos();
        return pos -> pos.equals(core) || core.equals(coreOf(level, pos));
    }

    private static @Nullable BlockPos coreOf(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof MultiblockCellBlock)) return null;
        try {
            return MultiblockSurface.coreOfAny(level, pos, state);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // NTM's damage of an arc to `e` when `count` creatures are in reach (TeslaCoilBlockEntity.zap)
    public static float arc(LivingEntity e, int count) {
        return BeamTurretMath.arc(e.getMaxHealth(), count);
    }

    // NTM's isObstructed(from, to) in TeslaCoilBlockEntity.zap: true when the arc does not get there
    public static boolean arcBlocked(Level level, Vec3 from, Vec3 to, float damage) {
        return BeamServer.reach(level, null, from, to, damage, null, false, coil(level, from)) < 0F;
    }

    // the arc's hit: the damage that gets to `e`, or -1 when blocks stop it
    public static float arcHit(Level level, @Nullable Entity source, Vec3 from, LivingEntity e, float damage) {
        Vec3 to = new Vec3(e.getX(), e.getY() + e.getBbHeight() / 2.0, e.getZ());
        return BeamServer.reach(level, source, from, to, damage, null, true, coil(level, from));
    }

    // the coil the arc comes from (NTM: 1.75 over the coil's block), gone through as air
    private static @Nullable Predicate<BlockPos> coil(Level level, Vec3 from) {
        BlockPos below = BlockPos.containing(from.x, from.y - 1.75, from.z);
        if (!(level.getBlockEntity(below) instanceof TeslaCoilBlockEntity)) return null;
        return below::equals;
    }
}
