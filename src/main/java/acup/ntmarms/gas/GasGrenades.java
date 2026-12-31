package acup.ntmarms.gas;

import com.hbm.entity.projectile.BulletBaseMK4Entity;

import acup.ntmarms.gl54.GrenadeKind;
import acup.ntmarms.gl54.GrenadeType;
import acup.ntmarms.smoke.SmokeKind;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The GL-54's smoke and gas grenades going off: the rules are core's ({@link GasGrenadesBase}); this reads the grenade
 * and its hit for Gl54Grenade's burst and keeps GasStand's spawn.
 */
public final class GasGrenades extends GasGrenadesBase {
    private GasGrenades() {
    }

    /**
     * An armed grenade burst at {@code hit}: a smoke or gas grenade lets its cloud out. Returns whether it was one
     * (the grenade is then spent); false leaves the burst to the other kinds.
     */
    public static boolean burst(ServerLevel level, BulletBaseMK4Entity bullet, HitResult hit) {
        GrenadeKind kind = bullet.config instanceof GrenadeType t ? t.grenade() : null;
        SmokeKind cloud = cloudOf(kind);
        if (cloud == null) return false;
        Vec3 at = hit.getLocation();
        Direction face = hit instanceof BlockHitResult b ? b.getDirection() : null;
        Vec3 d = acup.ntmarms.BulletWay.heading(bullet);
        if (face != null) burst(level, cloud, at.x, at.y, at.z, true, face.getStepX(), face.getStepY(), face.getStepZ(), d.x, d.y, d.z);
        else burst(level, cloud, at.x, at.y, at.z, false, 0, 0, 0, d.x, d.y, d.z);
        return true;
    }

    /** Lets one grenade's cloud out; the cloud's id, or -1 when none came out (off, or shut in). */
    public static int spawn(ServerLevel level, SmokeKind cloud, Vec3 at, Vec3 direction) {
        return spawn(level, cloud, at.x, at.y, at.z, direction.x, direction.y, direction.z);
    }
}
