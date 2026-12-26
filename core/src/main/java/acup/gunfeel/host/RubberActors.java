package acup.gunfeel.host;

/** Live actors affected by a rubber slug. */
public interface RubberActors {
    /** The actor's level (26.2: LivingEntity.level). */
    Object level(Object actor);
    /** Whether this is a server level (26.2: instanceof ServerLevel). */
    boolean serverLevel(Object level);
    /** Whether the actor lives (26.2: LivingEntity.isAlive). */
    boolean alive(Object actor);
    /** Whether this is a player (26.2: instanceof Player). */
    boolean player(Object actor);
    /** Whether the player spectates (26.2: Player.isSpectator). */
    boolean spectator(Object actor);
    /** Whether the player is creative (26.2: Player.isCreative). */
    boolean creative(Object actor);
    /** The bullet's shooter (26.2: MK4.getThrower). */
    Object thrower(Object bullet);
    /** Whether the shooter may hurt the player (26.2: Player.canHarmPlayer). */
    boolean mayHarm(Object shooter, Object target);
    /** The level's game tick (26.2: Level.getGameTime). */
    long gameTime(Object level);
    /** Push along the shot (26.2: delta movement, optional distanceTo, knockback). */
    void push(Object bullet, Object target, Object shooter);
    /** Whether the actor is an AI bot (26.2: AiBots.get != null). */
    boolean bot(Object actor);
    /** One random phase sample (26.2: ServerLevel.getRandom().nextFloat). */
    float nextFloat(Object level);
    /** Whether this is a server player (26.2: instanceof ServerPlayer). */
    boolean serverPlayer(Object actor);
    /** Set or remove the slowdown (26.2: movement speed transient modifier). */
    void slow(Object actor, boolean on);
    /** Send confusion to the player (26.2: PacketDistributor.sendToPlayer, RubberPayload). */
    void send(Object actor, int ticks);
    /** Record the effect (26.2: WorldLog.on and WorldLog.at). */
    void log(Object level, Object actor, String what);
    /** Whether the actor takes fright (26.2: UNDEAD and not BOSSES tags). */
    boolean undead(Object actor);
    /** The shooter's position, read once (26.2: LivingEntity.position, Vec3). */
    Object position(Object actor);
    /** Whether this is a mob (26.2: instanceof Mob). */
    boolean mob(Object actor);
    /** Clear the mob's target (26.2: Mob.setTarget(null)). */
    void clearTarget(Object actor);
    /** Flee from the saved position (26.2: PathfinderMob, LandRandomPos, navigation.moveTo). */
    void run(Object actor, Object from);
    /** Whether the actor was removed (26.2: LivingEntity.isRemoved). */
    boolean removed(Object actor);
    /** The mob's current target (26.2: Mob.getTarget). */
    Object target(Object actor);

    // Below: what a version may not have yet, and then it does nothing.

    /** Whether the bullet hit the target's leg (26.2: HeadDamage.last, RubberRule.leg). */
    default boolean leg(Object bullet, Object target) { return false; }
    /** Throw a player or a bot down for the ticks; false: it cannot fall now, or lies already (26.2: Prone.knockDown, AiProne.knockDown). */
    default boolean fall(Object actor, int ticks) { return false; }
    /** Break its aim and its reload off (26.2: RubberGun.interrupt). */
    default void interrupt(Object actor) { }
    /** Whether the actor is dazed by a hit: a mob, neither an undead nor a boss (26.2: Mob, not UNDEAD, not BOSSES). */
    default boolean dazes(Object actor) { return false; }
    /** The daze begins (26.2: a creeper's swelling dies down). */
    default void daze(Object actor) { }
    /** Whether the mob is still on the way of its last run, and that way leads off from there (26.2: its navigation). */
    default boolean running(Object actor, Object from) { return false; }
    /** Forget whom it was after: the target, the anger, who hurt it (26.2: Mob, NeutralMob, Brain). */
    default void forget(Object actor) { }

    RubberActors MISSING = new RubberActors() {
        @Override public Object level(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean serverLevel(Object level) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean alive(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean player(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean spectator(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean creative(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public Object thrower(Object bullet) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean mayHarm(Object shooter, Object target) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public long gameTime(Object level) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public void push(Object bullet, Object target, Object shooter) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean bot(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public float nextFloat(Object level) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean serverPlayer(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public void slow(Object actor, boolean on) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public void send(Object actor, int ticks) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public void log(Object level, Object actor, String what) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean undead(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public Object position(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean mob(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public void clearTarget(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public void run(Object actor, Object from) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean removed(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public Object target(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean leg(Object bullet, Object target) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean fall(Object actor, int ticks) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public void interrupt(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean dazes(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public void daze(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public boolean running(Object actor, Object from) { throw new UnsupportedOperationException("no RubberActors here"); }
        @Override public void forget(Object actor) { throw new UnsupportedOperationException("no RubberActors here"); }
    };
}
