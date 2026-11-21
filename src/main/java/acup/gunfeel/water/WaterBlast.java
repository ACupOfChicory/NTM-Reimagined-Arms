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
        @Override public boolean clientLevel(Object level) { return ((Level) level).isClientSide(); }
        @Override public boolean serverLevel(Object level) { return level instanceof ServerLevel; }
        @Override public boolean inWater(Object entity) { return ((Entity) entity).isInWater(); }
        @Override public Object point(double x, double y, double z) { return new Vec3(x, y, z); }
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
