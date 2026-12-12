package acup.gunfeel;

import java.util.Optional;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.hbm.blocks.BlockDummyable;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.tileentity.machine.TileEntityTesla;
import com.hbm.tileentity.turret.TileEntityTurretBaseNT;
import com.hbm.tileentity.turret.TileEntityTurretMaxwell;
import com.hbm.tileentity.turret.TileEntityTurretTauon;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * NTM's beams with no beam entity (26.2: BeamTurrets): the Tauon and Maxwell turrets and the Tesla arcs (the coil, the
 * Tesla and taint crabs, the Tesla armour). With beamRules they see and hit through blocks as a bullet of their damage
 * would (BeamServer.reach). The shot wears and breaks blocks on its way and the target gets what is left of the damage;
 * a Maxwell's maser goes through glass (BeamLasers). MixinBeamTurretSight, MixinBeamTauon, MixinBeamMaxwell,
 * MixinBeamTesla
 */
public final class BeamTurrets {
    private BeamTurrets() {
    }

    /** NTM's own hurt of the target with that damage */
    @FunctionalInterface
    public interface Hurt {
        boolean hurt(float damage);
    }

    public static boolean beam(TileEntityTurretBaseNT turret) {
        return turret instanceof TileEntityTurretTauon || turret instanceof TileEntityTurretMaxwell;
    }

    /** the damage the turret's beam has: a Maxwell's by its upgrades */
    public static float damage(TileEntityTurretBaseNT turret, int red, int black) {
        return MATH.damage(turret, red, black);
    }

    /** NTM's look at its target for a beam turret: true when the beam does not get there */
    public static boolean blocked(TileEntityTurretBaseNT turret, Vec3 target, Vec3 pivot, float damage) {
        World level = turret.getWorldObj();
        return level == null || BeamServer.reach(level, null, pivot, target, damage, round(turret), false, own(turret), laser(turret)) < 0F;
    }

    private static final BeamTurretMath<World, TileEntityTurretBaseNT, Entity, Vec3, Hurt> MATH = new BeamTurretMath<>(new BeamTurretMath.Access<>() {
        @Override public boolean maxwell(TileEntityTurretBaseNT t) { return t instanceof TileEntityTurretMaxwell; }
        @Override public World level(TileEntityTurretBaseNT t) { return t.getWorldObj(); }
        @Override public Vec3 pivot(TileEntityTurretBaseNT t) { return t.getTurretPos(); }
        @Override public Vec3 middle(TileEntityTurretBaseNT t, Entity e) { return t.getEntityPos(e); }
        @Override public Vec3 subtract(Vec3 a, Vec3 b) { return BeamServer.less(a, b); }
        @Override public Vec3 normalize(Vec3 v) { return v.normalize(); }
        @Override public Vec3 scale(Vec3 v, double k) { return Vec3.createVectorHelper(v.xCoord * k, v.yCoord * k, v.zCoord * k); }
        @Override public Vec3 add(Vec3 a, Vec3 b) { return a.addVector(b.xCoord, b.yCoord, b.zCoord); }
        @Override public float width(Entity e) { return e.width; }
        @Override public float height(Entity e) { return e.height; }
        @Override public Optional<Vec3> met(Entity e, Vec3 from, Vec3 to) { return ModelHits.clip(e, from, to, e.boundingBox); }
        @Override public float reach(TileEntityTurretBaseNT t, World l, Vec3 from, Vec3 to, float damage) {
            return BeamServer.reach(l, null, from, to, damage, round(t), true, own(t), laser(t));
        }
        @Override public boolean living(Entity e) { return e instanceof EntityLivingBase; }
        // the zone the shot met (head, limbs) waits for HeadDamage (foxtrot, F2), as in BulletServer.entityHit
        @Override public float multiplier(Entity e, Vec3 at) { return 1F; }
        @Override public boolean attack(Entity e, float left, float multiplier, Hurt hurt) { return hurt.hurt(left * multiplier); }
        @Override public boolean hurt(Hurt hurt, float left) { return hurt.hurt(left); }
    });

    /** the turret's shot at its target: the damage that gets there, or -1 when blocks stop it; then {@link #hurt} */
    public static float hit(TileEntityTurretBaseNT turret, Entity target, float damage) {
        return MATH.hit(turret, target, damage);
    }

    /** NTM's hurt of the shot {@link #hit} worked out */
    public static boolean hurt(Entity target, float left, Hurt hurt) {
        return MATH.hurt(target, left, hurt);
    }

    // a Maxwell's maser is a laser, through glass; a Tauon's tau is not
    private static boolean laser(TileEntityTurretBaseNT turret) {
        return turret instanceof TileEntityTurretMaxwell;
    }

    // the round a Tauon fires (its threshold negation and armour piercing go into the piercing), a Maxwell none
    private static @Nullable BulletConfig round(TileEntityTurretBaseNT turret) {
        return turret instanceof TileEntityTurretTauon ? turret.getFirstConfigLoaded() : null;
    }

    // the turret's own blocks
    private static Predicate<BlockAt> own(TileEntityTurretBaseNT turret) {
        World level = turret.getWorldObj();
        int x = turret.xCoord, y = turret.yCoord, z = turret.zCoord;
        return pos -> {
            if (pos.x() == x && pos.y() == y && pos.z() == z) return true;
            if (!(level.getBlock(pos.x(), pos.y(), pos.z()) instanceof BlockDummyable b) || b != turret.getBlockType()) return false;
            int[] core = b.findCore(level, pos.x(), pos.y(), pos.z());
            return core != null && core[0] == x && core[1] == y && core[2] == z;
        };
    }

    /** NTM's damage of an arc to {@code e} when {@code count} creatures are in reach (TileEntityTesla.zap) */
    public static float arc(EntityLivingBase e, int count) {
        return BeamTurretMath.arc(e.getMaxHealth(), count);
    }

    /** NTM's look from the arc's start to a creature: true when the arc does not get there */
    public static boolean arcBlocked(World level, Vec3 from, Vec3 to, float damage) {
        return BeamServer.reach(level, null, from, to, damage, null, false, coil(level, from)) < 0F;
    }

    /** the arc's hit: the damage that gets to {@code e}, or -1 when blocks stop it */
    public static float arcHit(World level, @Nullable Entity source, Vec3 from, EntityLivingBase e, float damage) {
        Vec3 to = Vec3.createVectorHelper(e.posX, e.posY + e.height / 2F, e.posZ);
        return BeamServer.reach(level, source, from, to, damage, null, true, coil(level, from));
    }

    // the coil the arc comes from (NTM: 1.75 over the coil's block), gone through as air
    private static @Nullable Predicate<BlockAt> coil(World level, Vec3 from) {
        BlockAt below = BlockAt.of(from.xCoord, from.yCoord - 1.75, from.zCoord);
        return level.getTileEntity(below.x(), below.y(), below.z()) instanceof TileEntityTesla ? below::equals : null;
    }
}
