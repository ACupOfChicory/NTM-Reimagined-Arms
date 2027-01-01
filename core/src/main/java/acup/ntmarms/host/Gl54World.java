package acup.ntmarms.host;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.gl54.GrenadeKind;

/**
 * The GL-54's grenade in flight and its rangefinder in the game, as {@code gl54.Gl54Grenades} and {@code gl54.RangeFinder}
 * ask for them. Each method is one thing the 26.2 {@code Gl54Grenade}, {@code Gl54Fuse} and {@code Gl54Range.measure}
 * did in the game itself, named after it, with the same arguments and effect; where the grenade began, the fuse, the
 * blast's glass, the ray's walk and the order and number of the calls are core's. The blocks and the rays are read
 * through {@link WorldView} (the level's {@link Worlds}), a block's break rule through {@link BulletBlocks#rule}.
 * Opaque: a level is the version's, an entity, a stack, a hit and a point (the version's Vec3) the version's own.
 */
public interface Gl54World {
    // ---- the flight

    /** (26.2: entity.level().isClientSide()) */
    boolean clientSide(Object entity);

    /** Where it was a tick ago, as a point (26.2: new Vec3(xo, yo, zo)). */
    Object oldPos(Object entity);

    /** (26.2: entity instanceof EntityBulletBaseMK4) */
    boolean bullet(Object entity);

    /** A point's x (26.2: Vec3.x). */
    double px(Object point);

    /** (26.2: Vec3.y) */
    double py(Object point);

    /** (26.2: Vec3.z) */
    double pz(Object point);

    /** (26.2: Entity.xo) */
    double xo(Object entity);

    /** (26.2: Entity.yo) */
    double yo(Object entity);

    /** (26.2: Entity.zo) */
    double zo(Object entity);

    /** (26.2: Entity.getX) */
    double x(Object entity);

    /** (26.2: Entity.getY) */
    double y(Object entity);

    /** (26.2: Entity.getZ) */
    double z(Object entity);

    /** (26.2: Entity.isRemoved) */
    boolean removed(Object entity);

    // ---- the fuse

    /** The gun in its shooter's main hand: null when the thrower is not a living one (26.2: getThrower() instanceof LivingEntity s ? s.getMainHandItem() : null). */
    @Nullable Object hand(Object bullet);

    /** The gun's rangefinder sets the fuse: false while its shooter has it switched off (Gl54Range.smart, the OFF component). */
    default boolean smart(Object stack) { return true; }

    /** The point the rangefinder found, kept on the gun; null for none (26.2: Gl54Range.target, the TARGET component). */
    @Nullable Object target(Object stack);

    /** The range on the gun, NaN for none (26.2: Gl54Range.get, the RANGE component). */
    float range(Object stack);

    /** The burst's shift on the gun (26.2: Gl54Range.offset, the OFFSET component). */
    int offset(Object stack);

    /** The fuse's burst as a hit at that point (26.2: new BlockHitResult(at, UP, BlockPos.containing(at), false)). */
    Object fuseHit(double x, double y, double z);

    /** Its grenade's kind, null for another round (26.2: bullet.config instanceof GrenadeType t ? t.grenade() : null). */
    default @Nullable GrenadeKind kind(Object bullet) { return null; }

    /**
     * The living in that box it may go off at by itself, each as its box (min x, y, z, max x, y, z): its shooter's
     * enemies, never the shooter, who rides with them, their side or pets, nor one they may not harm.
     */
    default List<double[]> foes(Object bullet, double x0, double y0, double z0, double x1, double y1, double z1) { return List.of(); }

    // ---- the impact

    /** Its level when that is a server's, else null (26.2: entity.level() instanceof ServerLevel). */
    @Nullable Object serverLevel(Object entity);

    /** The hit's point into out (26.2: HitResult.getLocation). */
    void location(Object hit, double[] out);

    /** Does the dev stand watch (26.2: Gl54Grenade.watch != null). */
    boolean watching();

    /** The dev stand told (26.2: Gl54Grenade.watch: the hit's point, blocks flown, went off, where it was fired from); nothing when none watches. */
    void watch(Object hit, double flown, boolean armed, @Nullable Object start);

    /** (26.2: hit instanceof EntityHitResult) */
    boolean entityHit(Object hit);

    /** A dud's hit on a creature: NTM's own hit with this damage (26.2: bullet.damage = damage). */
    void dud(Object bullet, float damage);

    /** (26.2: Entity.discard) */
    void discard(Object entity);

    /** A smoke or gas grenade lets its cloud out: true if it was one (26.2: GasGrenades.burst(level, bullet, hit)). */
    boolean gas(Object level, Object bullet, Object hit);

    /** The living creature the grenade struck, if the hit is one, takes its blow of this damage as of NTM's bullet (26.2: ExplosiveDamage.attack). */
    default void strike(Object bullet, Object hit, float damage) { }

    /** NTM's blast of that size (26.2: Lego.standardExplode(bullet, hit, size)). */
    void explode(Object bullet, Object hit, float size);

    /** The block counts as glass by its tags or its id (26.2: is #c:glass_blocks or #c:glass_panes, or the id's path contains "glass"). */
    boolean glassNamed(int state);

    /**
     * The blast wears the glass at the place by the bullet rules (26.2: BulletServer.blockHit(bullet, bullet.getOwner(),
     * damage, new BlockHitResult(Vec3.atCenterOf(pos), UP, pos, false))).
     */
    void glassHit(Object bullet, int x, int y, int z, float damage);

    // ---- the rangefinder

    /** (26.2: getEyePosition) */
    void eye(Object shooter, double[] out);

    /** (26.2: getLookAngle) */
    void look(Object shooter, double[] out);

    /** The shooter as a body, for the ray's collision context (26.2: EntityBody.of). */
    Body body(Object shooter);

    /** The grenade flies through the block (26.2: BulletRules.through(state)). */
    boolean through(int state);

    /** The ones the ray may pick in that box (26.2: level.getEntities(shooter, new AABB(...), pickable, alive, not a spectator)). */
    List<?> pickable(Object level, Object shooter, double x0, double y0, double z0, double x1, double y1, double z1);

    /**
     * Where the ray from (ex, ey, ez) to (sx, sy, sz) goes into its box grown by its pick radius, into out; false when it
     * misses it (26.2: getBoundingBox().inflate(getPickRadius()).clip(eye, stop)).
     */
    boolean pick(Object entity, double ex, double ey, double ez, double sx, double sy, double sz, double[] out);

    /** No version: every call throws. */
    Gl54World MISSING = new Gl54World() {
        private UnsupportedOperationException none() {
            return new UnsupportedOperationException("no Gl54World here");
        }

        @Override public boolean clientSide(Object entity) { throw none(); }
        @Override public Object oldPos(Object entity) { throw none(); }
        @Override public boolean bullet(Object entity) { throw none(); }
        @Override public double px(Object point) { throw none(); }
        @Override public double py(Object point) { throw none(); }
        @Override public double pz(Object point) { throw none(); }
        @Override public double xo(Object entity) { throw none(); }
        @Override public double yo(Object entity) { throw none(); }
        @Override public double zo(Object entity) { throw none(); }
        @Override public double x(Object entity) { throw none(); }
        @Override public double y(Object entity) { throw none(); }
        @Override public double z(Object entity) { throw none(); }
        @Override public boolean removed(Object entity) { throw none(); }
        @Override public @Nullable Object hand(Object bullet) { throw none(); }
        @Override public @Nullable Object target(Object stack) { throw none(); }
        @Override public float range(Object stack) { throw none(); }
        @Override public int offset(Object stack) { throw none(); }
        @Override public Object fuseHit(double x, double y, double z) { throw none(); }
        @Override public @Nullable Object serverLevel(Object entity) { throw none(); }
        @Override public void location(Object hit, double[] out) { throw none(); }
        @Override public boolean watching() { throw none(); }
        @Override public void watch(Object hit, double flown, boolean armed, @Nullable Object start) { throw none(); }
        @Override public boolean entityHit(Object hit) { throw none(); }
        @Override public void dud(Object bullet, float damage) { throw none(); }
        @Override public void discard(Object entity) { throw none(); }
        @Override public boolean gas(Object level, Object bullet, Object hit) { throw none(); }
        @Override public void explode(Object bullet, Object hit, float size) { throw none(); }
        @Override public boolean glassNamed(int state) { throw none(); }
        @Override public void glassHit(Object bullet, int x, int y, int z, float damage) { throw none(); }
        @Override public void eye(Object shooter, double[] out) { throw none(); }
        @Override public void look(Object shooter, double[] out) { throw none(); }
        @Override public Body body(Object shooter) { throw none(); }
        @Override public boolean through(int state) { throw none(); }
        @Override public List<?> pickable(Object level, Object shooter, double x0, double y0, double z0, double x1, double y1, double z1) { throw none(); }
        @Override public boolean pick(Object entity, double ex, double ey, double ez, double sx, double sy, double sz, double[] out) { throw none(); }
    };
}
