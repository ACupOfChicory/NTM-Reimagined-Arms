package acup.gunfeel.gl54.frag;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.gl54.GrenadeKind;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// The way into the fragment grenades (airburst, armour-piercing airburst, incendiary) from the grenade's flight
// (Gl54Grenade): a kind that has a FragSpec goes off as a burst of rays, any other is left to the caller. Core's
// (FragBursts); these pass on.
public final class Frag {
    private Frag() {
    }

    // the armed grenade `bullet` hit something: if it is a fragment kind it goes off here (and is gone), true; else false
    public static boolean onImpact(EntityBulletBaseMK4 bullet, HitResult hit) {
        return FragBursts.onImpact(bullet, hit);
    }

    // a grenade of this kind goes off at `point` flying along `dir` (the range fuse's way in); `grenade` is the entity it
    // is (its owner and its id go with the damage). False for a kind that is not a fragment one.
    public static boolean burst(@Nullable GrenadeKind kind, Entity grenade, Vec3 point, Vec3 dir) {
        return FragBursts.burst(kind, grenade, point.x, point.y, point.z, dir.x, dir.y, dir.z);
    }
}
