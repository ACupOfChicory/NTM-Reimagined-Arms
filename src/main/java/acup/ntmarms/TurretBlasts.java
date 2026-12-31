package acup.ntmarms;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.ProjectileEntity;
import com.hbm.explosion.vanillant.ComposableExplosion;

import acup.ntmarms.mixin.BlastRangeAccess;
import acup.ntmarms.mixin.BlastSweepAccess;
import acup.ntmarms.mixin.WeaponBlastAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.AbstractWindCharge;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * What a blast takes of the turrets round it (TurretHealth), before it breaks any block: NTM's own and the game's, each
 * by its own count on a creature, once a blast. One strong enough for the turret's block still breaks it, as NTM has it;
 * one that touches no creature (a digging charge) takes nothing here either.
 */
public final class TurretBlasts {
    private TurretBlasts() {
    }

    // 1.21.1's NTM counts with the 8 of the older game's blasts
    //? if >=26 {
    private static final double NTM = TurretBody.GAME;
    //?} else {
    /*private static final double NTM = 8;
    *///?}

    /** NTM's {@code blast} goes off */
    public static void ntm(ComposableExplosion blast) {
        if (!(NtmBlast.level(blast) instanceof ServerLevel level) || !HurtDoorBase.on() || TurretHulls.of(level).isEmpty()) return;
        var sweep = ((BlastSweepAccess) blast).ntmarms$sweep();
        if (sweep == null || acup.ntmarms.nuke.WastePass.is(blast)) return;
        //? if >=26 {
        double range = blast.radius() * 2 * ((BlastRangeAccess) (Object) sweep).ntmarms$range();
        //?} else {
        /*if (!(sweep instanceof BlastRangeAccess reach)) return;
        double range = reach.ntmarms$range() == null ? blast.size * 2 : reach.ntmarms$range().mutateRange(blast, blast.size * 2);
        *///?}
        Entity by = blast.getIndirectSourceEntity();
        if (by == null && NtmBlast.source(blast) instanceof ProjectileEntity shot) by = shot.getThrower();
        hurt(level, NtmBlast.at(blast), range, sweep instanceof WeaponBlastAccess weapon ? weapon.ntmarms$damage() : -1, NTM, by);
    }

    /** the game's blast (ExplosionEvent.Detonate); NTM's own have been told of at their start */
    static void game(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate e) {
        var blast = e.getExplosion();
        if (NtmBlast.own(blast) || !(e.getLevel() instanceof ServerLevel level) || !HurtDoorBase.on()
                || blast.getDirectSourceEntity() instanceof AbstractWindCharge) return;
        hurt(level, blast.center(), blast.radius() * 2, -1, TurretBody.GAME, blast.getIndirectSourceEntity());
    }

    // damage: a weapon's at its middle, -1: by the game's count with its factor
    private static void hurt(ServerLevel level, Vec3 at, double range, double damage, double factor, @Nullable Entity by) {
        for (TurretHulls.Hull hull : List.copyOf(TurretHulls.of(level))) {
            BlockEntity turret = hull.turret();
            if (turret.isRemoved() || !(TurretHits.whole(turret) > 0)) continue;
            BlockPos pos = turret.getBlockPos();
            TurretBody body = hull.body(), plate = body.plate(pos.getY());
            double distance = Math.min(body.distance(at.x, at.y, at.z), plate.distance(at.x, at.y, at.z));
            if (distance > range || !seen(level, at, turret, body, plate)) continue;
            double arrives = damage >= 0 ? TurretBody.weaponBlast(damage, distance, range) : TurretBody.plainBlast(distance, range, factor);
            TurretHits.take(level, turret, by, TurretHealth.How.BLAST, arrives, 0);
        }
    }

    // a wall between shields it: by its nearest point, its middle and its top
    private static boolean seen(ServerLevel level, Vec3 at, BlockEntity turret, TurretBody body, TurretBody plate) {
        double x = (body.x0() + body.x1()) / 2, z = (body.z0() + body.z1()) / 2;
        return open(level, at, near(body, at), turret) || open(level, at, near(plate, at), turret)
                || open(level, at, new Vec3(x, (body.y0() + body.y1()) / 2, z), turret) || open(level, at, new Vec3(x, body.y1(), z), turret);
    }

    private static Vec3 near(TurretBody box, Vec3 at) {
        return new Vec3(Math.clamp(at.x, box.x0(), box.x1()), Math.clamp(at.y, box.y0(), box.y1()), Math.clamp(at.z, box.z0(), box.z1()));
    }

    private static boolean open(ServerLevel level, Vec3 from, Vec3 to, BlockEntity turret) {
        if (from.distanceToSqr(to) < 1e-6) return true;
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS || turret.getBlockPos().equals(Cells.core(level, hit.getBlockPos(), level.getBlockState(hit.getBlockPos())));
    }
}
