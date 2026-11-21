package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.TestLog;
import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// One tick of an NTM bullet in water, on both sides (MixinThrowableHit): the path is walked through liquid before NTM
// tests it against blocks and mobs, cut where water stops or skips the bullet, and at the end of the tick the bullet
// takes its new f, stops or turns. The bullet's damage stays in the units of the tick's starting f while the tick
// runs; a hit at a point takes (f there / f at the start)² of it (k), and the end of the tick moves it to the new f.
// The numbers are core's (WaterTickBase).
public final class WaterTick extends WaterTickBase {
    private WaterTick() {
    }

    // the tick's path: the point to test blocks up to (the stop or the skip, else `to`)
    @Hook(HookPoint.WATER_BULLET_TICK)
    public static Vec3 path(EntityBulletBaseMK4 bullet, Level level, Vec3 from, Vec3 to) {
        WaterBullet w = (WaterBullet) bullet;
        w.gunfeel$waterTick(null);
        if (w.gunfeel$waterStopped()) return to; // a stopped explosive sinks (sink) and goes off where it touches
        WaterPath.Settings s = WaterPath.Settings.current();
        if (!s.on()) return to;
        long seed = seed(bullet.getId(), w.gunfeel$waterSkips());
        WaterClass cls = w.gunfeel$waterClass();
        // an impact fuze skips by the fuze's angle (waterFuzeSkipAngle), an explosive bullet of a rifle too
        if (WaterClasses.fuze(bullet.config).any()) s = s.fuzed();
        LiquidPath.Result r = WaterPath.trace(level, from, to, w.gunfeel$waterF(), cls, w.gunfeel$waterExpansion(), w.gunfeel$waterOpened(),
                w.gunfeel$waterSkips(), seed, s, bullet);
        if (r.events.isEmpty() && r.water <= 0) return to;
        w.gunfeel$waterTick(r);
        // not cut, the path ends at `to` itself; cut, at a Vec3 made once for the tick (mobsTo gives the same)
        if (!r.cut()) return to;
        Vec3 end = acup.gunfeel.Vecs.mc(r.end());
        r.versionEnd = end;
        return end;
    }

    // a stopped bullet that sinks rather than goes: one with an impact fuze
    public static boolean sinks(EntityBulletBaseMK4 bullet) {
        return WaterClasses.fuze(bullet.config).any();
    }

    // sinking: straight down by NTM's gravity (at least MIN_G a tick), no faster than SINK (1 block a second); its
    // motionMult is 1 meanwhile (MixinWaterBullet), so the motion is the path a tick (WaterTickBase.SINK, MIN_G)
    static void sink(EntityBulletBaseMK4 bullet) {
        double g = bullet.config == null ? 0 : bullet.getGravityVelocity();
        double vy = bullet.getDeltaMovement().y;
        bullet.setDeltaMovement(0, sinkSpeed(sinkVy(g, vy)), 0);
    }

    // the level part of a motion, of length 1; null when there is next to none (straight down or up)
    static @Nullable Vec3 flat(Vec3 v) {
        double h = flatLength(v.x, v.z);
        return h < FLAT_MIN ? null : new Vec3(v.x / h, 0, v.z / h);
    }

    // sinkSpeed and the skip's seed: WaterTickBase

    // the block NTM's path test found (or a miss): a hit under the liquid's surface is the bottom of shallow water. An
    // impact fuze coming from the air goes off on the surface (waterFuze): the hit NTM gets is the surface's
    @Hook(HookPoint.WATER_BULLET_TICK)
    public static BlockHitResult blocks(EntityBulletBaseMK4 bullet, BlockHitResult hit) {
        LiquidPath.Result r = ((WaterBullet) bullet).gunfeel$waterTick();
        if (r == null) return hit;
        BlockHitResult fuze = fuze(bullet, r, hit);
        if (fuze != null) {
            cut(r, fuze, false);
            r.fuzeHit = fuze;
            return fuze;
        }
        if (hit.getType() == HitResult.Type.MISS) return hit;
        cut(r, hit, true);
        return hit;
    }

    // the surface an impact fuze meets before the block NTM found: the first entry from the air into liquid (where
    // lava, or water for the Daybreaker's flame, stops it at once, the stop there)
    static @Nullable BlockHitResult fuze(EntityBulletBaseMK4 bullet, LiquidPath.Result r, BlockHitResult hit) {
        if (!WaterSettings.fuze() || !WaterClasses.fuze(bullet.config).any()) return null;
        double block = hit.getType() == HitResult.Type.MISS ? Double.POSITIVE_INFINITY : r.t(acup.gunfeel.Vecs.of(hit.getLocation()));
        for (LiquidEvents.Hit e : r.events) {
            boolean entry = e.type() == WaterEvents.Type.ENTER || e.type() == WaterEvents.Type.STOP
                    && (e.liquid() == WaterEvents.Liquid.LAVA || r.cls().length <= 0) && r.events.indexOf(e) == 0 && !r.startsIn();
            if (!entry) continue;
            if (r.t(e.at()) > block + 1e-7) return null;
            return new BlockHitResult(acup.gunfeel.Vecs.mc(e.at()), net.minecraft.core.Direction.from3DDataValue(e.face()),
                    new net.minecraft.core.BlockPos(e.x(), e.y(), e.z()), false);
        }
        return null;
    }

    // a hit is this tick's surface fuze (WaterImpact, ExplosiveDamage: no hole on water)
    public static boolean surfaceHit(Entity bullet, HitResult hit) {
        if (!(bullet instanceof WaterBullet w)) return false;
        LiquidPath.Result r = w.gunfeel$waterTick();
        return r != null && r.fuzeHit != null && r.fuzeHit == hit;
    }

    private static void cut(LiquidPath.Result r, BlockHitResult hit, boolean block) {
        double t = r.t(acup.gunfeel.Vecs.of(hit.getLocation()));
        r.blockT = t;
        // what lies past the block on the path does not happen
        r.events.removeIf(e -> r.t(e.at()) > t + 1e-7);
        if (!block) return;
        LiquidEvents.Hit bottom = r.bottom(acup.gunfeel.Vecs.of(hit.getLocation()), hit.getDirection().get3DDataValue());
        if (bottom != null) r.events.add(bottom);
    }

    // NTM's test of a mob's hitbox: not past where water stopped or turned the bullet
    @Hook(HookPoint.WATER_BULLET_TICK)
    public static Vec3 mobsTo(Entity bullet, Vec3 to) {
        if (!(bullet instanceof WaterBullet w)) return to;
        LiquidPath.Result r = w.gunfeel$waterTick();
        if (r == null || !r.cut()) return to;
        acup.gunfeel.Vec3d end = r.end();
        return distanceToSqr(end.x(), end.y(), end.z(), r.from) < distanceToSqr(to.x, to.y, to.z, r.from) ? (Vec3) r.versionEnd : to;
    }

    // what is left of the bullet's damage at a point of its path: (f there / f the damage is counted at)²
    public static float k(Entity bullet, @Nullable Vec3 at) {
        if (at == null || !(bullet instanceof WaterBullet w)) return 1F;
        LiquidPath.Result r = w.gunfeel$waterTick();
        if (r == null || r.unit <= 0) return 1F;
        return kOf(r.fAt(acup.gunfeel.Vecs.of(at)), r.unit);
    }

    // the end of the tick (after NTM moved the bullet and hit what it hit)
    @Hook(HookPoint.WATER_BULLET_TICK)
    public static void end(EntityBulletBaseMK4 bullet) {
        WaterBullet w = (WaterBullet) bullet;
        // the level way it goes while it flies (its motion is of length 1, NTM's speed is motionMult): kept for its
        // model once it sinks (SunkBullets.headingOf). On the client this also holds when the server stopped it and
        // only its motion came here (0, at most 0.05 down, 0)
        Vec3 d = bullet.getDeltaMovement();
        if (d.x * d.x + d.z * d.z > 0.01) w.gunfeel$sunkHeading(flat(d));
        LiquidPath.Result r = w.gunfeel$waterTick();
        if (r == null) {
            if (w.gunfeel$waterStopped() && !bullet.isRemoved()) sink(bullet);
            return;
        }
        w.gunfeel$waterMet(true);
        Level level = bullet.level();
        boolean server = !level.isClientSide();
        double f0 = r.startF();
        double hitT = r.blockT;
        boolean blocked = inPath(hitT) && before(hitT, r.t(r.end()));
        double f1 = blocked ? r.fAt(hitT) : r.f;
        if (server && f0 > 0) bullet.damage *= damageMult(f0, f1);
        w.gunfeel$waterF(f1);
        w.gunfeel$waterOpened(blocked ? r.openedAt(hitT) : r.opened);
        r.unit = f1;
        if (server && TestLog.server) for (LiquidEvents.Hit e : r.events)
            TestLog.s(bullet.getId(), "water", "event", e.type(), "at", acup.gunfeel.Vecs.mc(e.at()), "f", e.f(), "kind", e.kind(), "liquid", e.liquid(),
                    "class", e.cls(), "depth", e.depth(), "under", e.under(), "path", r.water);
        WaterEvents.fire(level, r.events);
        WaterEvents.tick(level, bullet, r);
        if (blocked || bullet.isRemoved()) return;
        if (r.stop != null) {
            bullet.setPos(r.stop.x(), r.stop.y(), r.stop.z());
            w.gunfeel$waterStopped(true);
            // a bullet is gone where water stopped it; one with an impact fuze sinks and goes off where it touches,
            // or is gone without a blast when NTM's life of the round (BulletConfig.expires) ends first, as in the air
            if (!sinks(bullet)) {
                if (server && TestLog.server) TestLog.s(bullet.getId(), "end", "by", "water", "at", acup.gunfeel.Vecs.mc(r.stop), "path", r.water);
                bullet.discard();
            } else {
                if (server && TestLog.server) TestLog.s(bullet.getId(), "water", "sinks", "at", acup.gunfeel.Vecs.mc(r.stop), "path", r.water);
                bullet.setDeltaMovement(Vec3.ZERO);
            }
        } else if (r.skip != null) {
            LiquidPath.Skip k = r.skip;
            bullet.setPos(k.at().x(), k.at().y(), k.at().z());
            // Vec3.scale on core's dir: (x·len, y·len, z·len)
            double len = bullet.getDeltaMovement().length();
            bullet.setDeltaMovement(k.dir().x() * len, k.dir().y() * len, k.dir().z() * len);
            w.gunfeel$waterSkips(w.gunfeel$waterSkips() + 1);
        }
    }
}
