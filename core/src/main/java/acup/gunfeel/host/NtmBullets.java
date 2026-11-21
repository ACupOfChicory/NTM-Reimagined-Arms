package acup.gunfeel.host;

import org.jspecify.annotations.Nullable;

/** The cap's projectile questions, read live without keeping a round table. */
public interface NtmBullets {
    /** Who fired it, or itself when living (26.2: living, beam getThrower once, throwable twice if present, projectile getOwner). */
    @Nullable Body shooter(@Nullable Object e);

    /** Whether the cap records its shot (26.2: Projectile, then EntityBulletBeamBase). */
    boolean capProjectile(Object e);

    /** Whether its round has several pellets (26.2: MK4 then beam config, projectilesMax > 1). */
    boolean pellet(Object e);

    // The bullet entity's own operations, for every part of core that reads NTM's bullet (the water's tick and impact,
    // the explosive damage, the paid blocks of a pierce, the Duplex pair). Defaults throw like MISSING: the damage
    // cap's fakes do not need them; 26.2 answers them all (DamageCap.Reads).

    /** Its entity id (26.2: Entity.getId). */
    default int id(Object bullet) { throw new UnsupportedOperationException("no NtmBullets here"); }

    /** Its round's config, null when NTM has none yet (26.2: EntityBulletBaseMK4.config, the field). */
    default @Nullable Object config(Object bullet) { throw new UnsupportedOperationException("no NtmBullets here"); }

    /** Its level (26.2: Entity.level). */
    default Object level(Object bullet) { throw new UnsupportedOperationException("no NtmBullets here"); }

    /** It is gone (26.2: Entity.isRemoved). */
    default boolean removed(Object bullet) { throw new UnsupportedOperationException("no NtmBullets here"); }

    /** NTM's gravity a tick, 0 without a config (26.2: config == null ? 0 : EntityBulletBaseMK4.getGravityVelocity). */
    default double gravity(Object bullet) { throw new UnsupportedOperationException("no NtmBullets here"); }

    /** The vertical part of its motion (26.2: getDeltaMovement().y). */
    default double motionY(Object bullet) { throw new UnsupportedOperationException("no NtmBullets here"); }

    /** Set its motion (26.2: Entity.setDeltaMovement(double, double, double)). */
    default void move(Object bullet, double x, double y, double z) { throw new UnsupportedOperationException("no NtmBullets here"); }

    /** Put it at a point (26.2: Entity.setPos(double, double, double)). */
    default void setPos(Object bullet, double x, double y, double z) { throw new UnsupportedOperationException("no NtmBullets here"); }

    /** Stop its motion (26.2: Entity.setDeltaMovement(Vec3.ZERO), no new Vec3). */
    default void stopMotion(Object bullet) { throw new UnsupportedOperationException("no NtmBullets here"); }

    /** The length of its motion (26.2: getDeltaMovement().length()). */
    default double speed(Object bullet) { throw new UnsupportedOperationException("no NtmBullets here"); }

    /** Its damage times m (26.2: EntityBulletBaseMK4.damage *= m). */
    default void scaleDamage(Object bullet, float m) { throw new UnsupportedOperationException("no NtmBullets here"); }

    /** Remove it (26.2: Entity.discard). */
    default void discard(Object bullet) { throw new UnsupportedOperationException("no NtmBullets here"); }

    NtmBullets MISSING = new NtmBullets() {
        @Override public @Nullable Body shooter(@Nullable Object e) { throw new UnsupportedOperationException("no NtmBullets here"); }
        @Override public boolean capProjectile(Object e) { throw new UnsupportedOperationException("no NtmBullets here"); }
        @Override public boolean pellet(Object e) { throw new UnsupportedOperationException("no NtmBullets here"); }
    };
}
