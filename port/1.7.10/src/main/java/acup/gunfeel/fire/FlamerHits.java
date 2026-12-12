package acup.gunfeel.fire;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

import acup.gunfeel.FlamerScheme;
import acup.gunfeel.Vec3d;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/**
 * The hand flamethrowers' stream on the server (26.2's FlamerHits): the plain flamer's and Topaz's bullets hit a mob
 * where the stream seen touches its box (core's FireTube: the edge's ellipse, the drops' cube; not past a block
 * between), not by NTM's box 0.3 wider; where on the stream it was is the hit's share (FlamerScheme.share).
 *
 * <p>The burning a flamer pair's stream, its puddle or its lump puts on (the scheme's, from BalanceFinal's pairs) is
 * not here yet: it waits for 1.7.10's BalanceFinal (the balance's part); till then NTM's own burning stays.
 */
public final class FlamerHits {
    private FlamerHits() {
    }

    /** A stream bullet's fuel (FireStreamWidth's numbers), -1 for any other bullet (Daybreaker's, Fritz's, the chemical thrower's). */
    public static int fuel(BulletConfig c) {
        if (c == null) return -1;
        if (c == XFactoryFlamer.flame_diesel || c == XFactoryFlamer.flame_topaz_diesel) return FireStreamWidth.DIESEL;
        if (c == XFactoryFlamer.flame_gas || c == XFactoryFlamer.flame_topaz_gas) return FireStreamWidth.GAS;
        if (c == XFactoryFlamer.flame_napalm || c == XFactoryFlamer.flame_topaz_napalm) return FireStreamWidth.NAPALM;
        if (c == XFactoryFlamer.flame_balefire || c == XFactoryFlamer.flame_topaz_balefire) return FireStreamWidth.BALEFIRE;
        return -1;
    }

    static boolean topaz(BulletConfig c) {
        return c == XFactoryFlamer.flame_topaz_diesel || c == XFactoryFlamer.flame_topaz_gas || c == XFactoryFlamer.flame_topaz_napalm
                || c == XFactoryFlamer.flame_topaz_balefire;
    }

    /** A stream's bullet: it flies on the aim and hits by the stream's touch. */
    public static boolean stream(Object e) {
        return e instanceof EntityBulletBaseMK4 b && fuel(b.config) >= 0;
    }

    /** The Daybreaker's bullet. */
    public static boolean daybreaker(Object e) {
        return e instanceof EntityBulletBaseMK4 b && StickyFuel.daybreaker(b.config);
    }

    /** A flamer pair's bullet: a hand flamer's stream or the Daybreaker's. */
    public static boolean pairs(Object e) {
        return stream(e) || daybreaker(e);
    }

    // a bullet's way: where its stream starts, this tick's way the touches were tested on
    private static final class Way {
        Vec3d start, from, to;
    }

    private static final Map<EntityBulletBaseMK4, Way> WAYS = Collections.synchronizedMap(new WeakHashMap<>());

    private static Way way(EntityBulletBaseMK4 b, Vec3d from) {
        Way w = WAYS.computeIfAbsent(b, k -> new Way());
        if (w.start == null) w.start = from;
        return w;
    }

    // the stream's half axes about the middle of this tick's way
    private static double[] radius(EntityBulletBaseMK4 b, Way w, Vec3d from, Vec3d to) {
        double mx = (from.x() + to.x()) / 2 - w.start.x(), my = (from.y() + to.y()) / 2 - w.start.y(), mz = (from.z() + to.z()) / 2 - w.start.z();
        return FireTube.radius(fuel(b.config), topaz(b.config), Math.sqrt(mx * mx + my * my + mz * mz));
    }

    private static Vec3d of(Vec3 v) {
        return new Vec3d(v.xCoord, v.yCoord, v.zCoord);
    }

    /** How much wider than NTM's box (1 block about its way) the mobs are looked for this tick: the stream's widest. */
    public static double reach(EntityBulletBaseMK4 b, Vec3 from, Vec3 to) {
        Vec3d f = of(from);
        Way w = way(b, f);
        double[] r = radius(b, w, f, of(to));
        return Math.max(0, Math.max(r[0], r[1]) - 1.0);
    }

    /**
     * NTM's test of a mob's box against this tick's way ({@code from}→{@code to}, cut by the blocks already): the
     * stream's touch of the mob's own box instead, not through a block; the point on the box it touches, or null.
     */
    public static Vec3 clip(EntityBulletBaseMK4 b, AxisAlignedBB box, Vec3 from, Vec3 to) {
        Vec3d f = of(from);
        Way w = way(b, f);
        w.from = f;
        w.to = of(to);
        FireTube.Touch t = touch(b, w, box);
        if (t == null) return null;
        Vec3 axis = Vec3.createVectorHelper(t.onAxis().x(), t.onAxis().y(), t.onAxis().z()),
                on = Vec3.createVectorHelper(t.onBox().x(), t.onBox().y(), t.onBox().z());
        // a block between the stream and the box: not through it
        double whole = axis.squareDistanceTo(on);
        if (whole > 1e-8) {
            MovingObjectPosition hit = b.worldObj.func_147447_a(Vec3.createVectorHelper(axis.xCoord, axis.yCoord, axis.zCoord),
                    Vec3.createVectorHelper(on.xCoord, on.yCoord, on.zCoord), false, true, false);
            if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK && hit.hitVec.squareDistanceTo(axis) < whole - 1e-6) return null;
        }
        return on;
    }

    private static FireTube.Touch touch(EntityBulletBaseMK4 b, Way w, AxisAlignedBB box) {
        double[] r = radius(b, w, w.from, w.to);
        return FireTube.touch(w.from, w.to, r[0], r[1], box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    /** The server: a stream's bullet hit a living thing (before NTM's onImpact): where on the stream it was. */
    public static void impact(EntityBulletBaseMK4 b, EntityLivingBase living) {
        if (living.worldObj.isRemote) return;
        // where on the stream: its touch of this tick, tested again on the mob hit
        Way w = WAYS.get(b);
        FireTube.Touch t = w == null || w.from == null ? null : touch(b, w, living.boundingBox);
        if (t != null) FlamerScheme.rho(b, t.rho());
    }

    /** NTM's lingering fire a stream's bullet let out (XFactoryFlamer.spawnFire): its pair's, once the pairs are here. */
    public static void puddle(Entity fire, EntityBulletBaseMK4 b) {
    }

    /** A lump of a shooter's stream (its id) lights {@code living} (FireLumps): its pair's, once the pairs are here. */
    public static void lump(EntityLivingBase living, int shooter) {
    }
}
