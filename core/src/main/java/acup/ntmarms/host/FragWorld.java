package acup.ntmarms.host;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.gl54.GrenadeKind;

/**
 * The GL-54's fragment grenades in the game, as {@code gl54.frag.FragBursts} asks for them. Each method is one thing
 * the 26.2 {@code FragBurst} and {@code Frag} did in the game itself, named after it, with the same arguments and
 * effect; the rays, how far each flies, whom it crosses, where the fire goes and the order and number of the calls are
 * core's. The blocks of the floor and the air cells are read through {@link WorldView} (the level's {@link Worlds}),
 * the level's dice there too ({@link WorldView#random}); a creature is hurt through {@link ExplosiveShots#alive} and
 * {@link ExplosiveShots#attack}. Opaque: a level is the version's server level, an entity, a hit and a damage source
 * the version's own.
 */
public interface FragWorld {
    // ---- the burst

    /**
     * The living near (26.2: getEntitiesOfClass(LivingEntity, new AABB(x0, y0, z0, x1, y1, z1), alive and not a
     * spectator)), in the game's order; the same list goes to {@link #watch}.
     */
    List<?> near(Object level, double x0, double y0, double z0, double x1, double y1, double z1);

    /** Its box into out at o: min x, y, z, max x, y, z (26.2: getBoundingBox). */
    void box(Object entity, double[] out, int o);

    /** The fragments' damage source (26.2: new DamageSourceSedna of NTM's physical damage type, projectile, owner). */
    Object source(Object level, @Nullable Object projectile, @Nullable Object owner);

    /** (26.2: Entity.getId) */
    int id(Object projectile);

    /** The bullets' ray from (fx, fy, fz) to (tx, ty, tz), what bullets fly through passed by (26.2: PassableClip.clip, nothing told of them). */
    Object clip(Object level, double fx, double fy, double fz, double tx, double ty, double tz);

    /** (26.2: hit.getType() == MISS) */
    boolean miss(Object hit);

    /** The hit's point into out (26.2: HitResult.getLocation). */
    void location(Object hit, double[] out);

    /** A fragment of that damage wears the block hit: 0 nothing, 1 broke and stops, 2 broke and flies on (26.2: BulletServer.blockHit(level, id, owner, damage, hit)). */
    int blockHit(Object level, int id, @Nullable Object owner, float damage, Object hit);

    /** (26.2: igniteForSeconds) */
    void ignite(Object entity, float seconds);

    /** The burst's bang (26.2: playSound(null, x, y, z, FIREWORK_ROCKET_BLAST, PLAYERS, 1.6, 1.5)). */
    void sound(Object level, double x, double y, double z);

    /** The tracers to the players near (26.2: sendToPlayersNear(level, null, x, y, z, 128, new FragPayload(kind, point, dir, seed, forward))); forward: FragSpec.forward. */
    void send(Object level, GrenadeKind kind, double x, double y, double z, double dx, double dy, double dz, long seed, boolean forward);

    /**
     * The dev stand told of the burst, when it watches (26.2: FragBurst.watch: kind, the point, System.nanoTime() - t0,
     * the living near as an array, the hits on each, the rays); nothing when none does.
     */
    void watch(GrenadeKind kind, double x, double y, double z, long t0, List<?> near, int[] hits, int rays);

    // ---- the incendiary's fire on the floor

    /** NTM's lingering fire over a patch, at that point (26.2: new EntityFireLingering(level), setArea, setDuration, setType(0), setPos, addFreshEntity). */
    void lingering(Object level, double x, double y, double z, float width, float height, int ticks);

    /** (26.2: owner instanceof ServerPlayer) */
    boolean serverPlayer(@Nullable Object owner);

    /** (26.2: getGameRules().get(MOB_GRIEFING)) */
    boolean mobGriefing(Object level);

    /** The block at the place burns on its face (26.2: getBlockState(pos).isFlammable(level, pos, the face by its ordinal)). */
    boolean flammable(Object level, int x, int y, int z, int face);

    /** (26.2: setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState())) */
    void fire(Object level, int x, int y, int z);

    // ---- a grenade that goes off

    /** Its grenade kind, null for another round (26.2: bullet.config instanceof GrenadeType t ? t.grenade() : null). */
    @Nullable GrenadeKind kind(Object bullet);

    /** Its level when that is a server's, else null (26.2: entity.level() instanceof ServerLevel). */
    @Nullable Object serverLevel(Object entity);

    /** (26.2: getDeltaMovement) */
    void motion(Object entity, double[] out);

    /** (26.2: getLookAngle) */
    void look(Object entity, double[] out);

    /** (26.2: hit instanceof EntityHitResult) */
    boolean entityHit(Object hit);

    /** A bullet's owner, null for another entity (26.2: entity instanceof EntityBulletBaseMK4 b ? b.getOwner() : null). */
    @Nullable Object owner(Object entity);

    /** (26.2: Entity.discard) */
    void discard(Object entity);

    /** No version: every call throws. */
    FragWorld MISSING = new FragWorld() {
        private UnsupportedOperationException none() {
            return new UnsupportedOperationException("no FragWorld here");
        }

        @Override public List<?> near(Object level, double x0, double y0, double z0, double x1, double y1, double z1) { throw none(); }
        @Override public void box(Object entity, double[] out, int o) { throw none(); }
        @Override public Object source(Object level, @Nullable Object projectile, @Nullable Object owner) { throw none(); }
        @Override public int id(Object projectile) { throw none(); }
        @Override public Object clip(Object level, double fx, double fy, double fz, double tx, double ty, double tz) { throw none(); }
        @Override public boolean miss(Object hit) { throw none(); }
        @Override public void location(Object hit, double[] out) { throw none(); }
        @Override public int blockHit(Object level, int id, @Nullable Object owner, float damage, Object hit) { throw none(); }
        @Override public void ignite(Object entity, float seconds) { throw none(); }
        @Override public void sound(Object level, double x, double y, double z) { throw none(); }
        @Override public void send(Object level, GrenadeKind kind, double x, double y, double z, double dx, double dy, double dz, long seed, boolean forward) { throw none(); }
        @Override public void watch(GrenadeKind kind, double x, double y, double z, long t0, List<?> near, int[] hits, int rays) { throw none(); }
        @Override public void lingering(Object level, double x, double y, double z, float width, float height, int ticks) { throw none(); }
        @Override public boolean serverPlayer(@Nullable Object owner) { throw none(); }
        @Override public boolean mobGriefing(Object level) { throw none(); }
        @Override public boolean flammable(Object level, int x, int y, int z, int face) { throw none(); }
        @Override public void fire(Object level, int x, int y, int z) { throw none(); }
        @Override public @Nullable GrenadeKind kind(Object bullet) { throw none(); }
        @Override public @Nullable Object serverLevel(Object entity) { throw none(); }
        @Override public void motion(Object entity, double[] out) { throw none(); }
        @Override public void look(Object entity, double[] out) { throw none(); }
        @Override public boolean entityHit(Object hit) { throw none(); }
        @Override public @Nullable Object owner(Object entity) { throw none(); }
        @Override public void discard(Object entity) { throw none(); }
    };
}
