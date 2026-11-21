package acup.gunfeel.host;

import org.jspecify.annotations.Nullable;
import acup.gunfeel.water.WaterBlastBase.Found;
import acup.gunfeel.water.WaterClass.Fuze;
import java.util.List;
import acup.gunfeel.Vec3d;
import acup.gunfeel.water.LiquidPath;

/** Live water explosion reads; points and explosions belong to the version. */
public interface WaterShots {
    /** The level's side (26.2: Level.isClientSide); general, move to BodyControl at the second consumer. */
    boolean clientLevel(Object level);
    /** A server level (26.2: instanceof ServerLevel); general, move to BodyControl at the second consumer. */
    boolean serverLevel(Object level);
    /** The entity is in water (26.2: Entity.isInWater); general, move to BodyControl at the second consumer. */
    boolean inWater(Object entity);
    /** Make the blast centre (26.2: new Vec3). */
    Object point(double x, double y, double z);
    /** Locate water after the guards (26.2: WaterBlast.place, WaterPath.of). */
    @Nullable Found place(Object level, Object point);
    /** Notify the observer, reading it once (26.2: WaterBlast.watch, Consumer.accept). */
    void watch(Object explosion);
    /** Read each centre coordinate once (26.2: new Vec3(VNT.posX, posY, posZ)). */
    Object origin(Object explosion);
    /** The impact bullet starts fire (26.2: WaterClasses.incendiary(MK4.config)). */
    boolean incendiary(Object bullet);
    /** Send the plume, reading size twice (26.2: WaterBlastPayload, PacketDistributor.sendToPlayersNear). */
    void send(Object explosion, Object level, Object point, Found place, boolean incendiary);

    /** Where any hit is, block or entity (26.2: HitResult.getLocation; PierceShots.location is a block hit only). */
    Object location(Object hit);
    /** The saved impact point (26.2: WaterBullet.gunfeel$goneAt). */
    @Nullable Object goneAt(Object bullet);
    /** Save the impact point (26.2: WaterBullet.gunfeel$goneAt). */
    void goneAt(Object bullet, Object point);
    /** The shot tick (26.2: WaterBullet.gunfeel$shot). */
    long shot(Object bullet);
    /** The bullet has met water (26.2: WaterBullet.met). */
    boolean met(Object bullet);
    /** The config's fuze (26.2: WaterClasses.fuze). */
    Fuze fuze(Object config);
    /** The saved config starts fire (26.2: WaterClasses.incendiary). */
    boolean incendiaryConfig(Object savedConfig);
    /** Current point (26.2: MK4.position); general, move to BodyControl at the second consumer. */
    Object position(Object bullet);
    /** Remove the bullet (26.2: MK4.discard); general, move to BodyControl at the second consumer. */
    void discard(Object bullet);
    /** The water fuze's own hit (26.2: WaterTick.surfaceHit). */
    boolean surfaceHit(Object bullet, Object hit);
    /** The swept search box (26.2: new AABB(from, to).inflate(1)). */
    Object touchArea(Object from, Object to);
    /** The original eager selection, without a copy (26.2: Level.getEntitiesOfClass with MK4 predicate). */
    List<?> candidates(Object level, Object bullet, Object area);
    /** The first touching point, with eager fallback (26.2: AABB.contains, clip, orElse). */
    @Nullable Object touchPoint(Object other, Object from, Object to);
    /** Call the bullet's impact (26.2: new EntityHitResult, Hits.gunfeel$impact). */
    void touchImpact(Object bullet, Object other, Object point);
    /** Build and explode the weak blast (26.2: WaterImpact.weakBlast). */
    void weakBlast(Object bullet, Object hit);
    /** Log a weak hit after the flag guard (26.2: getId, getLocation, TestLog.s). */
    void logWeak(Object bullet, Object hit);
    /** Log an extinguished hit after the flag guard (26.2: getId, getLocation, TestLog.s). */
    void logDoused(Object bullet, Object hit);
    /** Log a touch after the flag guard (26.2: getId twice, TestLog.s). */
    void logTouch(Object bullet, Object other, Object point, boolean mine, boolean theirs);

    // ---- the bullet's tick in water (WaterTickBase)
    /** The liquids of a level for the path (26.2: Wiring.liquids(level), as WaterPath.of). */
    LiquidPath.Fluids liquids(Object level);
    /** A game point in core's terms (26.2: Vecs.of(Vec3)). */
    Vec3d of(Object point);
    /** The block test missed (26.2: BlockHitResult.getType() == MISS). */
    boolean miss(Object hit);
    /** The face it hit, as LiquidPath's index (26.2: BlockHitResult.getDirection().get3DDataValue()). */
    int face(Object hit);
    /** A block hit on a liquid's surface (26.2: new BlockHitResult(new Vec3(x, y, z), Direction.from3DDataValue(face),
     * new BlockPos(bx, by, bz), false)). */
    Object blockHit(double x, double y, double z, int face, int bx, int by, int bz);
    /** The tick's events and path to the client's effects (26.2: WaterEvents.fire(level, r.events), then
     * WaterEvents.tick(level, bullet, r)). */
    void effects(Object level, Object bullet, LiquidPath.Result r);

    WaterShots MISSING = new WaterShots() {
        @Override public LiquidPath.Fluids liquids(Object level) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public Vec3d of(Object point) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public boolean miss(Object hit) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public int face(Object hit) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public Object blockHit(double x, double y, double z, int face, int bx, int by, int bz) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public void effects(Object level, Object bullet, LiquidPath.Result r) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public Object location(Object hit) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public Object goneAt(Object bullet) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public void goneAt(Object bullet, Object point) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public long shot(Object bullet) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public boolean met(Object bullet) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public Fuze fuze(Object config) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public boolean incendiaryConfig(Object config) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public Object position(Object bullet) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public void discard(Object bullet) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public boolean surfaceHit(Object bullet, Object hit) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public Object touchArea(Object from, Object to) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public List<?> candidates(Object level, Object bullet, Object area) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public Object touchPoint(Object other, Object from, Object to) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public void touchImpact(Object bullet, Object other, Object point) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public void weakBlast(Object bullet, Object hit) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public void logWeak(Object bullet, Object hit) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public void logDoused(Object bullet, Object hit) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public void logTouch(Object bullet, Object other, Object point, boolean mine, boolean theirs) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public boolean clientLevel(Object level) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public boolean serverLevel(Object level) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public boolean inWater(Object entity) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public Object point(double x, double y, double z) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public Found place(Object level, Object point) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public void watch(Object explosion) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public Object origin(Object explosion) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public boolean incendiary(Object bullet) { throw new UnsupportedOperationException("no WaterShots here"); }
        @Override public void send(Object explosion, Object level, Object point, Found place, boolean incendiary) { throw new UnsupportedOperationException("no WaterShots here"); }
    };
}
