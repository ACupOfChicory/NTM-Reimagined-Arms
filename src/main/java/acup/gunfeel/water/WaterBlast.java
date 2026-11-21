package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.explosion.vanillant.ExplosionVNT;
import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.host.WaterShots;
import acup.gunfeel.water.LiquidEvents.Liquid;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.EntityHitResult;
import com.hbm.items.weapon.sedna.BulletConfig;
import acup.gunfeel.TestLog;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.network.PacketDistributor;

/** Typed entry points and live reads for water explosions on 26.2. */
public final class WaterBlast extends WaterBlastBase {
    private WaterBlast() {}

    // where a point stands to liquid: inWater = in it or at most GAP over its surface; above = how far over the
    // surface (0 in it); surface = the surface over it (null: none within DEPTH blocks)
    public record Place(boolean inWater, double above, @Nullable Vec3 surface, Liquid liquid) implements Found {}

    private static final class Places {
        static final Factory<Place> FACTORY = new Factory<>() {
            @Override public Object surface(double x, double y, double z) { return new Vec3(x, y, z); }
            @Override public Place place(boolean inWater, double above, @Nullable Object surface, Liquid liquid) {
                return new Place(inWater, above, (Vec3) surface, liquid);
            }
        };
    }

    public static @Nullable Place place(WaterPath.Fluids w, Vec3 p) {
        return WaterBlastBase.place(w, p.x, p.y, p.z, Places.FACTORY);
    }
    public static @Nullable Place place(Level level, Vec3 p) { return place(WaterPath.of(level), p); }

    @Hook(HookPoint.WATER_BLAST)
    public static void begin(ExplosionVNT e, Level world, double x, double y, double z) { WaterBlastBase.begin(world, x, y, z); }
    @Hook(HookPoint.WATER_BLAST)
    public static void end() { WaterBlastBase.end(); }
    @Hook(HookPoint.WATER_BLAST)
    public static float size(float size) { return WaterBlastBase.size(size); }
    public static boolean inWater(Entity e) { return WaterBlastBase.inWater(e); }
    @Hook(HookPoint.WATER_BLAST)
    public static double distance(double scaled, Entity e) { return WaterBlastBase.distance(scaled, e); }
    @Hook(HookPoint.WATER_BLAST)
    public static double knockback(double knockback, Entity e) { return WaterBlastBase.knockback(knockback, e); }

    public interface Damage extends WaterBlastBase.Damage {}

    @Hook(HookPoint.WATER_BLAST)
    public static float damage(float size, double knockback, Entity e, Damage calc) { return WaterBlastBase.damage(size, knockback, e, calc); }

    // The same core ThreadLocal, typed for the unchanged WaterImpact call sites; no second context is created.
    @SuppressWarnings("unchecked")
    static final ThreadLocal<@Nullable EntityBulletBaseMK4> BULLET = (ThreadLocal<@Nullable EntityBulletBaseMK4>) (ThreadLocal<?>) WaterBlastBase.BULLET;

    // the stand's (ExplosiveCheck): every NTM explosion as it starts
    public static volatile java.util.function.@Nullable Consumer<ExplosionVNT> watch;

    @Hook(HookPoint.WATER_BLAST)
    public static void announce(ExplosionVNT e) { WaterBlastBase.announce(e); }

    /** The version's live access; registered by Wiring at integration. */
    public static final class Reads implements WaterShots {
        @Override public @Nullable Object goneAt(Object bullet) { return ((WaterBullet) bullet).gunfeel$goneAt(); }
        @Override public void goneAt(Object bullet, Object point) { ((WaterBullet) bullet).gunfeel$goneAt((Vec3) point); }
        @Override public long shot(Object bullet) { return ((WaterBullet) bullet).gunfeel$shot(); }
        @Override public boolean met(Object bullet) { return WaterBullet.met((Entity) bullet); }
        @Override public WaterClass.Fuze fuze(Object config) { return WaterClasses.fuze((BulletConfig) config); }
        @Override public boolean incendiaryConfig(Object savedConfig) { return WaterClasses.incendiary((BulletConfig) savedConfig); }
        @Override public Object position(Object bullet) { return ((EntityBulletBaseMK4) bullet).position(); }
        @Override public void discard(Object bullet) { ((EntityBulletBaseMK4) bullet).discard(); }
        @Override public boolean surfaceHit(Object bullet, Object hit) { return WaterTick.surfaceHit((EntityBulletBaseMK4) bullet, (HitResult) hit); }
        @Override public Object touchArea(Object from, Object to) { return new AABB((Vec3) from, (Vec3) to).inflate(1.0); }
        @Override public List<?> candidates(Object level, Object bullet, Object area) {
            var b = (EntityBulletBaseMK4) bullet;
            return ((Level) level).getEntitiesOfClass(EntityBulletBaseMK4.class, (AABB) area,
                    o -> o != b && o.isAlive() && o.config != null && WaterBullet.met(o));
        }
        @Override public @Nullable Object touchPoint(Object other, Object start, Object end) {
            var o = (EntityBulletBaseMK4) other;
            var from = (Vec3) start;
            var to = (Vec3) end;
            AABB box = o.getBoundingBox().inflate(WaterImpact.TOUCH);
            Vec3 at = box.contains(from) ? from : box.clip(from, to).orElse(box.contains(to) ? to : null);
            return at;
        }
        @Override public void touchImpact(Object bullet, Object other, Object point) {
            ((WaterImpact.Hits) bullet).gunfeel$impact(new EntityHitResult((Entity) other, (Vec3) point));
        }
        @Override public void weakBlast(Object bullet, Object hit) { WaterImpact.weakBlast((EntityBulletBaseMK4) bullet, (HitResult) hit); }
        @Override public void logWeak(Object bullet, Object hit) {
            TestLog.s(((EntityBulletBaseMK4) bullet).getId(), "water", "weak", "at", ((HitResult) hit).getLocation());
        }
        @Override public void logDoused(Object bullet, Object hit) {
            TestLog.s(((EntityBulletBaseMK4) bullet).getId(), "water", "doused", "at", ((HitResult) hit).getLocation());
        }
        @Override public void logTouch(Object bullet, Object other, Object point, boolean mine, boolean theirs) {
            TestLog.s(((EntityBulletBaseMK4) bullet).getId(), "water", "touch", "other", ((EntityBulletBaseMK4) other).getId(),
                    "at", point, "mine", mine, "theirs", theirs);
        }
        @Override public boolean clientLevel(Object level) { return ((Level) level).isClientSide(); }
        @Override public boolean serverLevel(Object level) { return level instanceof ServerLevel; }
        @Override public Object location(Object hit) { return ((net.minecraft.world.phys.HitResult) hit).getLocation(); }
        @Override public boolean inWater(Object entity) { return ((Entity) entity).isInWater(); }
        @Override public Object point(double x, double y, double z) { return new Vec3(x, y, z); }
        // the bullet's tick in water (WaterTickBase)
        @Override public LiquidPath.Fluids liquids(Object level) { return WaterPath.of((net.minecraft.world.level.BlockGetter) level); }
        @Override public acup.gunfeel.Vec3d of(Object point) { return acup.gunfeel.Vecs.of((Vec3) point); }
        @Override public boolean miss(Object hit) { return ((net.minecraft.world.phys.BlockHitResult) hit).getType() == HitResult.Type.MISS; }
        @Override public int face(Object hit) { return ((net.minecraft.world.phys.BlockHitResult) hit).getDirection().get3DDataValue(); }
        @Override public Object blockHit(double x, double y, double z, int face, int bx, int by, int bz) {
            return new net.minecraft.world.phys.BlockHitResult(new Vec3(x, y, z), net.minecraft.core.Direction.from3DDataValue(face),
                    new net.minecraft.core.BlockPos(bx, by, bz), false);
        }
        @Override public void effects(Object level, Object bullet, LiquidPath.Result r) {
            WaterEvents.fire((Level) level, r.events);
            WaterEvents.tick((Level) level, (Entity) bullet, r);
        }
        @Override public @Nullable Place place(Object level, Object point) { return WaterBlast.place((Level) level, (Vec3) point); }
        @Override public void watch(Object explosion) {
            var w = watch;
            if (w != null) w.accept((ExplosionVNT) explosion);
        }
        @Override public Object origin(Object explosion) {
            var e = (ExplosionVNT) explosion;
            return new Vec3(e.posX, e.posY, e.posZ);
        }
        @Override public boolean incendiary(Object bullet) { return WaterClasses.incendiary(((EntityBulletBaseMK4) bullet).config); }
        @Override public void send(Object explosion, Object world, Object point, Found place, boolean incendiary) {
            var e = (ExplosionVNT) explosion;
            var level = (ServerLevel) world;
            var at = (Vec3) point;
            var p = (Place) place;
            var packet = new WaterBlastPayload(at, e.size, incendiary, p.inWater(), p.surface(), p.liquid());
            PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, 128 + e.size * 2, packet);
        }
    }
}
