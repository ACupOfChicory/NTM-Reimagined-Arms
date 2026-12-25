package acup.gunfeel;

import acup.gunfeel.guard.Floods;
import java.util.List;
import java.util.Set;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Server: a player's bullet hits the mobs and players its shooter's client saw it hit (clientHits in
 * ntm-gunfeel-server.properties, on by default). The client tests its own bullet's path against the models it draws
 * and reports each hit: the mob, the part, the point, the bullet's age there (HitReportPayload). The server takes the
 * hit there, on that part, and no other mob on the way: no test of its own by the poses it has. It checks that the mob
 * is alive and in the bullet's world, that the bullet is this player's and still flies, that the point lies on the way
 * the server's own bullet flew, not behind a wall, that the mob was there when the shooter may have seen it, and that a bullet hits a mob once, and only one mob unless it goes
 * through (buckshot: each pellet is its own bullet). A hit refused leaves the bullet to the server's poses. The damage,
 * the armour, the part's multiplier, piercing and flying on are NTM's and the mod's as with any hit.
 * <p>
 * The report comes a ping after the bullet is there. A bullet near mobs waits for it, up to the ping and five ticks
 * (at most a second); a bullet whose report has not come by then takes that tick by the server's poses, as before, and so does the rest of its way
 * (and as every bullet does with clientHits off, and every bullet not a player's: the AI bots' among them).
 */
public final class ClientHits {
    private ClientHits() {
    }

    /** the switch; read on both sides (the client follows the server's settings) */
    public static boolean on() {
        return ReaimTimes.flag("clientHits", true);
    }

    /** what a player's bullet has from its client, kept on the bullet (MixinBulletServer) */
    public interface Holder {
        ClientHitsBase.State gunfeel$hits();
    }

    // ---------------------------------------------------------------- counts (the stand, the test log)

    /** the stand: the blocks each player's bullet stopped in or went through */
    static final java.util.Map<Integer, Set<net.minecraft.core.BlockPos>> STAND_BLOCKS = new java.util.concurrent.ConcurrentHashMap<>();

    /** the stand: a block this tick's path went through, kept if it lies before what the bullet hit this tick */
    public static void standPierced(EntityBulletBaseMK4 b, net.minecraft.core.BlockPos pos, Vec3 from) {
        if (b instanceof Holder && state(b).client) state(b).standPierced.put(pos.immutable(), from.distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(pos)));
    }

    public static void standBlock(EntityBulletBaseMK4 b, net.minecraft.core.BlockPos pos) {
        if (b instanceof Holder && state(b).client) STAND_BLOCKS.computeIfAbsent(b.getId(), k -> java.util.concurrent.ConcurrentHashMap.newKeySet()).add(pos.immutable());
    }

    static ClientHitsBase.State state(EntityBulletBaseMK4 b) {
        return ((Holder) b).gunfeel$hits();
    }

    /** the bullet was just announced: a player's fast bullet is the client's to decide while the switch is on */
    public static void announced(EntityBulletBaseMK4 b, @org.jspecify.annotations.Nullable Vec3 eye) {
        ClientHitsBase.State s = state(b);
        if (!(b.getOwner() instanceof ServerPlayer p) || p instanceof net.neoforged.neoforge.common.util.FakePlayer || b instanceof CollisionProbe
                || !on()) return;
        s.client = true;
        s.shooter = p;
        s.told = ClientHitsBase.SIGHT.places.clock(GAME.now());
        s.start = Vecs.of(b.position());
        s.eye = eye == null ? null : Vecs.of(eye);
        s.fall = b.config.gravity * motionOf(b);
        // the farthest it can be: its speed a tick for its life, and a margin
        s.reach = ClientHitRules.reach(b.getDeltaMovement().length(), motionOf(b), b.config.expires);
    }

    // ---------------------------------------------------------------- where the others were

    /** the world's tick is over: where its mobs and players near players are now */
    public static void remember(net.minecraft.server.level.ServerLevel level) {
        var places = ClientHitsBase.SIGHT.places;
        places.begin(level, GAME.now());
        var players = level.players();
        if (!players.isEmpty() && on() && acup.gunfeel.guard.GuardSettings.get().checks()) for (Entity e : level.getAllEntities()) {
            if (!(e instanceof LivingEntity living) || !living.isAlive() || !seen(living, players)) continue;
            places.put(e.getId(), body(e));
            // the dragon's parts are hit by ids of their own
            if (e.isMultipartEntity() && e.getParts() != null) for (var part : e.getParts()) places.put(part.getId(), body(part));
        }
        places.end();
    }

    // near enough to a player to be drawn by them, as the game sends its entities
    private static boolean seen(LivingEntity e, List<ServerPlayer> players) {
        double far = e.getType().clientTrackingRange() * 16 + 16;
        for (int i = 0; i < players.size(); i++) {
            double x = players.get(i).getX() - e.getX(), z = players.get(i).getZ() - e.getZ();
            if (x * x + z * z <= far * far) return true;
        }
        return false;
    }

    /** the entity's box and how far past it the body a client draws may reach */
    static acup.gunfeel.guard.Body body(Entity e) {
        AABB box = e.getBoundingBox();
        double reach;
        if (e instanceof net.minecraft.world.entity.player.Player p) reach = acup.gunfeel.guard.Body.player(lying(p));
        else if (!(e instanceof LivingEntity)) reach = acup.gunfeel.guard.Body.unknown(e.getBbWidth(), e.getBbHeight());
        else {
            double grown = e instanceof LivingEntity living ? living.getScale() : 1;
            reach = acup.gunfeel.guard.Body.mob(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(),
                    e instanceof LivingEntity living && living.isBaby(), grown, sized(e),
                    e.getBbWidth(), e.getBbHeight(), lying(e));
        }
        return new acup.gunfeel.guard.Body(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, reach);
    }

    /** its width against its kind's */
    static double sized(Entity e) {
        return e.getBbWidth() / (double) Math.max(0.01F, e.getType().getWidth());
    }

    static boolean lying(Entity e) {
        return switch (e.getPose()) {
            case SWIMMING, SLEEPING, FALL_FLYING, SPIN_ATTACK -> true;
            default -> false;
        };
    }

    // ---------------------------------------------------------------- the report comes in

    public static void receive(ServerPlayer player, HitReportPayload report) {
        if (allow(player, Floods.What.REPORT)) ClientHitsBase.receive(GAME, player, report.entries());
    }

    /** the player's client does not say this too often (Floods) */
    static boolean allow(ServerPlayer player, Floods.What what) {
        return ClientHitsBase.FLOODS.allow(player, what, System.nanoTime() / 1_000_000L, acup.gunfeel.guard.GuardSettings.get());
    }

    /** a mob, a player or a part of one (the dragon's) by its id */
    private static Entity entity(EntityBulletBaseMK4 b, int id) {
        return b.level() instanceof net.minecraft.server.level.ServerLevel level ? level.getEntityOrPart(id) : b.level().getEntity(id);
    }

    // ---------------------------------------------------------------- the bullet's tick

    /** at the start of the bullet's tick: true holds it there this tick, its report to come */
    public static boolean hold(EntityBulletBaseMK4 b) {
        return ClientHitsBase.hold(GAME, b);
    }

    /** where a player's bullet starts its way, as its client was told: the shooter may have walked on while it waited */
    public static @org.jspecify.annotations.Nullable Vec3 eye(EntityBulletBaseMK4 b) {
        return b instanceof Holder && state(b).client && state(b).eye != null ? Vecs.mc(state(b).eye) : null;
    }

    /** the way this tick takes the bullet, found by blocks and water: up to {@code hit}, or to {@code to} */
    public static void flew(EntityBulletBaseMK4 b, Vec3 from, Vec3 to, net.minecraft.world.phys.BlockHitResult hit) {
        if (!(b instanceof Holder) || !state(b).client) return;
        boolean cut = hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK;
        ClientHitsBase.flew(GAME, b, Vecs.of(from), Vecs.of(cut ? hit.getLocation() : to), cut);
    }

    /** a mob near this tick's path (NTM's area and a lag's margin) */
    private static boolean near(EntityBulletBaseMK4 b) {
        AABB area = b.getBoundingBox().expandTowards(b.getDeltaMovement().scale(motionOf(b))).inflate(4);
        LivingEntity thrower = b.getThrower();
        return !b.level().getEntities(b, area, e -> e.isPickable() && e.isAlive() && e != thrower).isEmpty();
    }

    private static double motionOf(EntityBulletBaseMK4 b) {
        return ((MotionMult) b).gunfeel$motionMult();
    }

    /** MixinBulletServer: NTM's motionMult with the mod's speed */
    public interface MotionMult {
        double gunfeel$motionMult();
    }

    /** this tick goes by the client's hits */
    public static boolean decides(Object bullet) {
        return bullet instanceof EntityBulletBaseMK4 b && bullet instanceof Holder && state(b).decides;
    }

    /** the mobs the client hit by this tick and not taken yet, added to NTM's list (a mob a ping on from where it was seen) */
    public static List<Entity> candidates(EntityBulletBaseMK4 b, List<Entity> list, Vec3 from, Vec3 to) {
        return ClientHitsBase.candidates(GAME, b, list, Vecs.of(from), Vecs.of(to));
    }

    /** where the client saw this tick's path meet {@code target}: its reported point; none: no hit */
    public static java.util.Optional<Vec3> clip(EntityBulletBaseMK4 b, Entity target) {
        var c = ClientHitsBase.claim(state(b), target.getId(), b.ticksInAir);
        return c == null ? java.util.Optional.empty() : java.util.Optional.of(Vecs.mc(c.point()));
    }

    /** the impact on {@code target} begins: the hit it is (its part), and the mob is hit */
    public static void impact(EntityBulletBaseMK4 b, Entity target) {
        if (b instanceof Holder) ClientHitsBase.impact(GAME, b, target);
    }

    /** the tick is over: an impact from outside it is not the client's */
    public static void tickEnd(EntityBulletBaseMK4 b) {
        if (b instanceof Holder) ClientHitsBase.tickEnd(GAME, b);
    }

    public static void impactEnd(EntityBulletBaseMK4 b) {
        if (b instanceof Holder) state(b).current = null;
    }

    /** the part the client saw the bullet under way hit on {@code target}, or null: the server's poses decide */
    public static ModelHeads.Hit part(EntityBulletBaseMK4 b, Entity target) {
        if (!(b instanceof Holder) || !ModelHits.enabled()) return null;
        return ClientHitsBase.part(state(b), target.getId());
    }

    /** the game for ClientHitsBase: the reads ClientHits had inline */
    static final ClientHitsBase.Game<EntityBulletBaseMK4, Entity, ServerPlayer> GAME = new ClientHitsBase.Game<>() {
        @Override
        public EntityBulletBaseMK4 bullet(ServerPlayer player, int id) {
            Entity found = player.level().getEntity(id);
            return found instanceof EntityBulletBaseMK4 b && b.getOwner() == player && b instanceof Holder ? b : null;
        }

        @Override
        public ClientHitsBase.State state(EntityBulletBaseMK4 b) {
            return ClientHits.state(b);
        }

        @Override
        public Entity entity(EntityBulletBaseMK4 b, int id) {
            return ClientHits.entity(b, id);
        }

        @Override
        public int id(Entity e) {
            return e.getId();
        }

        @Override
        public int bulletId(EntityBulletBaseMK4 b) {
            return b.getId();
        }

        @Override
        public boolean alive(Entity e) {
            return e.isAlive();
        }

        @Override
        public boolean sameLevel(Entity e, EntityBulletBaseMK4 b) {
            return e.level() == b.level();
        }

        @Override
        public int expires(EntityBulletBaseMK4 b) {
            return b.config.expires;
        }

        @Override
        public int selfDamageDelay(EntityBulletBaseMK4 b) {
            return b.config.selfDamageDelay;
        }

        @Override
        public int ticksInAir(EntityBulletBaseMK4 b) {
            return b.ticksInAir;
        }

        @Override
        public boolean within(Entity e, Vec3d p) {
            // a plain box: a mob's own (ModelAABB) tests points against its model
            AABB box = e.getBoundingBox();
            return new AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ).inflate(ModelHits.radius(e) + 8).contains(p.x(), p.y(), p.z());
        }

        @Override
        public acup.gunfeel.guard.Body body(Entity e) {
            return ClientHits.body(e);
        }

        @Override
        public acup.gunfeel.guard.HeadShape head(Entity e) {
            return ModelHits.headShape(e);
        }

        @Override
        public String kind(Entity e) {
            if (e instanceof net.minecraft.world.entity.player.Player) return "player";
            if (e instanceof LivingEntity living && acup.gunfeel.ai.AiBots.get(living) != null) return "bot";
            return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
        }

        @Override
        public Object world(Entity e) {
            return e.level();
        }

        @Override
        public int playerId(ServerPlayer player) {
            return player.getId();
        }

        @Override
        public int ping(ServerPlayer player) {
            return player.connection.latency();
        }

        @Override
        public long now() {
            return System.nanoTime() / 1_000_000L;
        }

        @Override
        public boolean shooterGone(EntityBulletBaseMK4 b, Object shooter) {
            ServerPlayer p = (ServerPlayer) shooter;
            return p.isRemoved() || p.level() != b.level();
        }

        @Override
        public int patience(Object shooter) {
            return ClientHitRules.patience(((ServerPlayer) shooter).connection.latency());
        }

        @Override
        public boolean penetrates(EntityBulletBaseMK4 b) {
            return b.config.doesPenetrate;
        }

        @Override
        public boolean throughBlocks(EntityBulletBaseMK4 b) {
            return b.isSpectral();
        }

        @Override
        public boolean gone(EntityBulletBaseMK4 b) {
            return b.isRemoved();
        }

        @Override
        public boolean near(EntityBulletBaseMK4 b) {
            return ClientHits.near(b);
        }

        @Override
        public Vec3d position(EntityBulletBaseMK4 b) {
            return Vecs.of(b.position());
        }

        @Override
        public Vec3d entityPosition(Entity e) {
            return Vecs.of(e.position());
        }

        @Override
        public void standBlock(EntityBulletBaseMK4 b, Object pos) {
            ClientHits.standBlock(b, (net.minecraft.core.BlockPos) pos);
        }

        @Override
        public void refusedTarget(EntityBulletBaseMK4 b, HitReport.Claim c, Entity e) {
            DebugLog.LOGGER.info("[client-hits] refused target {} on {}: {}", c, b.getId(), e == null ? "none" : e + " alive " + e.isAlive());
        }

        @Override
        public void timedOutLog(EntityBulletBaseMK4 b, ClientHitsBase.State s) {
            DebugLog.LOGGER.info("[client-hits] timeout bullet {} tick {} tested {} game {}", b.getId(), b.ticksInAir, s.tested, b.level().getGameTime());
        }
    };
}
