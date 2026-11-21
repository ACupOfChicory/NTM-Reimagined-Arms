package acup.gunfeel.host;

import org.jspecify.annotations.Nullable;
import acup.gunfeel.water.WaterBlastBase.Found;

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

    WaterShots MISSING = new WaterShots() {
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
