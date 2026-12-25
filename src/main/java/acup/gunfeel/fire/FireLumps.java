package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.hbm.entity.effect.FireLingeringEntity;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.extprop.LivingHazards;

import acup.gunfeel.NtmApi;
import acup.gunfeel.ParticleStandHooks;
import acup.gunfeel.compat.Feature;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Lumps of thick fuel (napalm, balefire) off a flamethrower's stream, the server's (the owner 11-20: the lumps hurt
 * nothing falling on a mob, did not burn, outlived the fire, stayed on a broken block; they were the client's picture
 * only). A lump is where a piece of NTM's bullet really fell or stuck:
 * <ul>
 * <li>where a bullet of the stream hits a block: two on a floor, one on a wall ({@link #impact});
 * <li>a drop breaking off a bullet in flight, past its first two blocks (as the client's stream drew them: nine drops
 * a block, each 0.06 a second): falling as the bullet does, it sticks to the living thing it falls on (StickyFuel, its
 * burning NTM's) or lies where it lands ({@link #flight}).
 * </ul>
 * A living thing standing in a lump lying burns as in NTM's lingering fire of its fuel (NTM's numbers: napalm's fire 60
 * ticks at least, balefire's 100). A lump lying lives its fuel's time (StickyFuel.LIFE) and never longer than the
 * lingering fire of NTM's it lies in, if any: it goes out with it. It goes the moment the block it lies on or in changes
 * (FireBlockWatch, from every block change of a loaded chunk: one look at a count while no lump lies anywhere).
 * Players are told, a tick's all in one ({@link FireLumpsPayload}), of the lumps in the chunks they see; the client
 * draws each with its fire. Nothing is saved: lumps live seconds.
 */
public final class FireLumps {
    /** Lumps a level keeps at most, including falling drops (the oldest lying go for impacts only). */
    public static final int MOST = 256;
    /** A bullet of the stream sheds a drop a tick this likely past {@link #SHED_AFTER} blocks flown. */
    static final float SHED = 9F * 0.06F / 20F;
    static final double SHED_AFTER = 2.0;
    /** Ticks a drop falls at most. */
    static final int FALL_TICKS = 60;
    /**
     * A piece lands this close to a lump of its kind lying: that one is new again (the client's lumps', 11-19: a still
     * stream's hits lie in a cluster of some, not one).
     */
    static final double SAME = 0.06;
    /** Ticks between a lump's looks for the lingering fire it lies in and for what stands in it. */
    static final int LOOK = 10, BURN = 4;
    /** NTM's lingering fire's numbers for a living thing in it: napalm's (TYPE_DIESEL) fire, balefire's. */
    static final int NTM_FIRE = 60, NTM_BALEFIRE = 100;
    static final class Lump extends FireLumpsMotion.Body {
        int id;
        byte kind;
        boolean falling, drop;
        int wallAge, drips;
        int life, age;
        // lying: the block it lies on (against), the block it is in, its chunk, the face (out of the block it lies on)
        long on, in, chunk;
        FireLingeringEntity fire;
        boolean hadFire;
        // the one whose stream shed it (a drop falls past them)
        int owner = -1;
        // whose fuel it is: the flamer's pair and the shooter (an id), for the burning it puts on (FlamerHits.stand)
        String pair;
        int shooter = -1;

        // fuel of another's on it: the last pair's; fuel of no pair leaves it the pair's it was
        void fuelOf(String pair, int shooter) {
            if (pair == null) return;
            this.pair = pair;
            this.shooter = shooter;
        }
    }

    static final class State {
        final Int2ObjectOpenHashMap<Lump> lumps = new Int2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<IntArrayList> byChunk = new Long2ObjectOpenHashMap<>();
        // this tick's: what happened, its chunk
        final List<FireLumpsPayload.Event> events = new ArrayList<>();
        final List<Long> eventChunks = new ArrayList<>();
        // players who began to see a chunk this tick: its lumps owed them
        final Map<ServerPlayer, List<FireLumpsPayload.Event>> owed = new IdentityHashMap<>();
        int lying;
    }

    private static final Map<ServerLevel, State> STATES = new IdentityHashMap<>();
    private static int nextId = 1;
    /**
     * The stand: the lumps' server time in all (ns); drops shed, landed, stuck to a body; times one burnt a living thing
     * standing in it; the lumps off (fire-lu-cost0: what the server's tick costs without them).
     */
    public static long standNanos;
    public static int standShed, standLanded, standStuck, standBurnt;
    public static boolean standOff;

    private FireLumps() {
    }

    /** Queries of the real world; the probe supplies a wall, a floor and a target to burn. */
    interface World {
        long time();
        BlockHitResult clip(Vec3 from, Vec3 to);
        boolean wet(Vec3 at, boolean rain);
        List<LivingEntity> mobs(AABB box, int owner);
        FireLingeringEntity fire(Lump l);
        void burn(AABB box, int fire, int balefire);
        /** the same by a lump of the pair {@code pair}, {@code shooter}'s (its id): the pair's burning (FlamerHits.stand) */
        default void burn(AABB box, int fire, int balefire, String pair, int shooter) {
            burn(box, fire, balefire);
        }
    }

    private static World world(ServerLevel level) {
        return new World() {
            public long time() { return level.getGameTime(); }
            public BlockHitResult clip(Vec3 from, Vec3 to) {
                return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            }
            public boolean wet(Vec3 at, boolean rain) {
                BlockPos p = BlockPos.containing(at);
                return level.getFluidState(p).is(FluidTags.WATER) || rain && level.isRainingAt(p);
            }
            public List<LivingEntity> mobs(AABB box, int owner) {
                return level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator() && e.getId() != owner);
            }
            public FireLingeringEntity fire(Lump l) { return fireOver(level, l); }
            public void burn(AABB box, int fire, int balefire) {
                burn(box, fire, balefire, null, -1);
            }
            public void burn(AABB box, int fire, int balefire, String pair, int shooter) {
                for (LivingEntity e : mobs(box, -1)) {
                    LivingHazards props = NtmApi.hazards(e);
                    props.fire = Math.max(props.fire, fire);
                    props.balefire = Math.max(props.balefire, balefire);
                    FlamerHits.stand(e, pair, shooter, Math.max(fire, balefire));
                    if (ParticleStandHooks.ON) standBurnt++;
                }
            }
        };
    }

    /** The server's side: the lumps' tick, chunks first seen, levels gone. */
    public static void register() {
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        FireBlockWatch.onServer = FireLumps::changing;
        bus.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> tick());
        bus.addListener(net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent.class, e -> watched(e.getPlayer(), e.getPos(), e.getLevel()));
        bus.addListener(net.neoforged.neoforge.event.level.LevelEvent.Unload.class, e -> {
            if (e.getLevel() instanceof ServerLevel l) {
                State st = STATES.remove(l);
                if (st != null) FireBlockWatch.server -= st.lying;
            }
        });
    }

    private static boolean on() {
        return Feature.STICKY_FUEL.on() && Feature.NTM_FIRE.on() && !standOff;
    }

    /** The server: a bullet of the stream of thick fuel hit a block (before NTM's own onImpact): its lumps lie there. */
    public static void impact(BulletBaseMK4Entity bullet, BlockHitResult hit) {
        if (!(bullet.level() instanceof ServerLevel level) || hit.getType() != HitResult.Type.BLOCK || !on()) return;
        if (acup.gunfeel.PassableClip.moving(hit)) return; // off a ship: it would stay behind in the air
        int kind = StickyFuel.kind(bullet.config);
        if (kind < 0 || StickyFuel.daybreaker(bullet.config)) return;
        Direction face = hit.getDirection();
        if (face == Direction.DOWN) return;
        Vec3 at = hit.getLocation();
        int n = face == Direction.UP ? 2 : 1;
        var r = level.getRandom();
        for (int k = 0; k < n; k++) {
            double ox = face == Direction.UP ? (r.nextDouble() - 0.5) * 0.16 : 0, oz = face == Direction.UP ? (r.nextDouble() - 0.5) * 0.16 : 0;
            Lump l = lie(level, state(level), null, kind, at.x + ox + face.getStepX() * 0.03, at.y, at.z + oz + face.getStepZ() * 0.03,
                    hit.getBlockPos(), face);
            if (l != null) l.fuelOf(acup.gunfeel.BalanceFinal.puddlePairOf(bullet), bullet.getOwner() != null ? bullet.getOwner().getId() : -1);
        }
    }

    /** The server: a bullet of the stream of thick fuel flew a tick: a drop may break off it. */
    public static void flight(BulletBaseMK4Entity bullet) {
        if (!(bullet.level() instanceof ServerLevel level) || bullet.isRemoved() || !on()) return;
        int kind = StickyFuel.kind(bullet.config);
        if (kind < 0 || StickyFuel.daybreaker(bullet.config)) return;
        Vec3 v = acup.gunfeel.BulletWay.heading(bullet);
        if (bullet.tickCount * v.length() < SHED_AFTER || level.getRandom().nextFloat() >= SHED) return;
        State st = state(level);
        if (st.lumps.size() >= MOST) return;
        Lump l = new Lump();
        l.id = nextId++;
        l.kind = (byte) kind;
        l.x = bullet.getX();
        l.y = bullet.getY();
        l.z = bullet.getZ();
        l.vx = v.x * 0.6;
        l.vy = v.y * 0.6;
        l.vz = v.z * 0.6;
        l.falling = true;
        l.owner = bullet.getOwner() != null ? bullet.getOwner().getId() : -1;
        l.fuelOf(acup.gunfeel.BalanceFinal.puddlePairOf(bullet), l.owner);
        st.lumps.put(l.id, l);
        if (ParticleStandHooks.ON) standShed++;
        event(st, l, FireLumpsPayload.BORN);
    }

    // a block about to change (FireBlockWatch, while a lump lies on the server): a lump lying on or in it goes
    private static void changing(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.state.BlockState was, net.minecraft.world.level.block.state.BlockState now) {
        State st = STATES.get(level);
        if (st == null) return;
        long at = pos.asLong();
        // a lump just past its support's face or edge may lie in the next chunk
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) {
            IntArrayList ids = st.byChunk.get(chunkKey(x, z));
            if (ids == null) continue;
            for (int i = ids.size() - 1; i >= 0; i--) {
                Lump l = st.lumps.get(ids.getInt(i));
                if (l != null && (l.on == at || l.in == at)) gone(st, l);
            }
        }
    }

    private static State state(ServerLevel level) {
        return STATES.computeIfAbsent(level, k -> new State());
    }

    // a lump lies down there (falling one landed, or new where a bullet hit): one of its kind lying close is new again
    private static Lump lie(ServerLevel level, State st, Lump l, int kind, double x, double y, double z, BlockPos on, Direction face) {
        return lie(world(level), st, l, kind, x, y, z, on, face);
    }

    /** The lump lying there after it (the one near made new again, {@code l} landed or a new one), or null: no room. */
    static Lump lie(World world, State st, Lump l, int kind, double x, double y, double z, BlockPos on, Direction face) {
        IntArrayList near = st.byChunk.get(chunkKey(net.minecraft.util.Mth.floor(x) >> 4, net.minecraft.util.Mth.floor(z) >> 4));
        if (near != null) for (int i = 0; i < near.size(); i++) {
            Lump o = st.lumps.get(near.getInt(i));
            if (o == null || o.kind != kind || o.face != face.ordinal()) continue;
            double dx = o.x - x, dy = o.y - y, dz = o.z - z;
            if (dx * dx + dy * dy + dz * dz < SAME * SAME) {
                o.life = Math.max(o.life, StickyFuel.LIFE[kind]);
                o.age = 0;
                if (l != null) {
                    o.fuelOf(l.pair, l.shooter);
                    gone(st, l);
                }
                return o;
            }
        }
        boolean fresh = l == null;
        if (fresh && st.lumps.size() >= MOST) {
            Lump oldest = null;
            for (Lump o : st.lumps.values()) if (!o.falling && (oldest == null || o.age > oldest.age)) oldest = o;
            if (oldest != null) gone(st, oldest);
            else return null;
        }
        if (fresh) {
            l = new Lump();
            l.id = nextId++;
            l.kind = (byte) kind;
            st.lumps.put(l.id, l);
        }
        l.x = x;
        l.y = y;
        l.z = z;
        l.vx = l.vy = l.vz = 0;
        l.falling = false;
        l.sliding = false;
        // Refreshing an impact never resets its lifetime allowance of one or two drops.
        if (fresh) l.wallAge = l.drips = 0;
        l.face = (byte) face.ordinal();
        l.on = on.asLong();
        l.in = BlockPos.containing(x, y + 0.01, z).asLong();
        l.chunk = chunkKey(net.minecraft.util.Mth.floor(x) >> 4, net.minecraft.util.Mth.floor(z) >> 4);
        l.life = StickyFuel.LIFE[kind];
        l.age = 0;
        st.byChunk.computeIfAbsent(l.chunk, k -> new IntArrayList()).add(l.id);
        st.lying++;
        FireBlockWatch.server++;
        // the lingering fire it lies in: looked for next tick (NTM lays its own after this hit's onImpact)
        l.age = LOOK - 1 - (l.id % LOOK);
        l.fire = null;
        l.hadFire = false;
        event(st, l, fresh ? FireLumpsPayload.BORN : FireLumpsPayload.LANDED);
        return l;
    }

    private static void gone(State st, Lump l) {
        if (st.lumps.remove(l.id) == null) return;
        if (!l.falling) {
            IntArrayList ids = st.byChunk.get(l.chunk);
            if (ids != null) {
                ids.rem(l.id);
                if (ids.isEmpty()) st.byChunk.remove(l.chunk);
            }
            st.lying--;
            FireBlockWatch.server--;
        }
        st.events.add(FireLumpsPayload.Event.gone(l.id));
        st.eventChunks.add(l.falling ? chunkKey(net.minecraft.util.Mth.floor(l.x) >> 4, net.minecraft.util.Mth.floor(l.z) >> 4) : l.chunk);
    }

    private static void event(State st, Lump l, byte type) {
        st.events.add(eventOf(l, type));
        st.eventChunks.add(chunkKey(net.minecraft.util.Mth.floor(l.x) >> 4, net.minecraft.util.Mth.floor(l.z) >> 4));
    }

    private static FireLumpsPayload.Event eventOf(Lump l, byte type) {
        return new FireLumpsPayload.Event(l.sliding ? FireLumpsPayload.SLIDING : type, l.id, l.kind, l.x, l.y, l.z,
                (float) l.vx, (float) l.vy, (float) l.vz, (byte) (l.falling && !l.sliding ? -1 : l.face));
    }

    // a player began to see a chunk: the lumps lying in it, with this tick's
    private static void watched(ServerPlayer player, ChunkPos pos, ServerLevel level) {
        State st = STATES.get(level);
        if (st == null) return;
        IntArrayList ids = st.byChunk.get(chunkKey(acup.gunfeel.McApi.chunkX(pos), acup.gunfeel.McApi.chunkZ(pos)));
        List<FireLumpsPayload.Event> owed = st.owed.computeIfAbsent(player, k -> new ArrayList<>());
        if (ids != null) for (int i = 0; i < ids.size(); i++) {
            Lump l = st.lumps.get(ids.getInt(i));
            if (l != null) owed.add(eventOf(l, FireLumpsPayload.BORN));
        }
        for (Lump l : st.lumps.values()) if (l.falling
                && chunkKey(net.minecraft.util.Mth.floor(l.x) >> 4, net.minecraft.util.Mth.floor(l.z) >> 4) == chunkKey(acup.gunfeel.McApi.chunkX(pos), acup.gunfeel.McApi.chunkZ(pos)))
            owed.add(eventOf(l, FireLumpsPayload.BORN));
    }

    /** The server's tick: lumps fall, lie, burn what stands in them, go out; the players told, each once. */
    static void tick() {
        if (STATES.isEmpty()) return;
        long t0 = ParticleStandHooks.ON ? System.nanoTime() : 0;
        for (var en : STATES.entrySet()) {
            ServerLevel level = en.getKey();
            State st = en.getValue();
            if (!st.lumps.isEmpty()) {
                World world = world(level);
                for (Lump l : new ArrayList<>(st.lumps.values())) {
                    if (!st.lumps.containsKey(l.id)) continue;
                    if (l.falling) fall(world, st, l);
                    else lying(world, st, l);
                }
            }
            send(level, st);
        }
        if (ParticleStandHooks.ON) standNanos += System.nanoTime() - t0;
    }

    // a falling drop's tick: on as NTM's bullet falls; the living thing it meets first gets it stuck on (StickyFuel),
    // else the block it meets it lies on (a ceiling's: it falls straight on); water puts napalm out
    static void fall(World world, State st, Lump l) {
        if (++l.age > (l.sliding ? StickyFuel.LIFE[l.kind] : FALL_TICKS) || l.sliding && --l.life <= 0) {
            gone(st, l);
            return;
        }
        boolean sliding = l.sliding;
        Vec3 from = new Vec3(l.x, l.y, l.z);
        var walls = new FireWalls.Recorded(world::clip);
        FireLumpsMotion.step(l, walls, new FireCubes.Hit());
        BlockHitResult block = walls.last;
        Vec3 end = block.getType() == HitResult.Type.BLOCK ? block.getLocation() : new Vec3(l.x, l.y, l.z);
        if (sliding && !l.sliding) l.age = 0;
        LivingEntity mob = null;
        double best = Double.MAX_VALUE;
        Vec3 at = null;
        for (LivingEntity e : world.mobs(new AABB(from, end).inflate(0.15), l.owner)) {
            var hit = e.getBoundingBox().inflate(0.1).clip(from, end);
            if (hit.isEmpty()) continue;
            double d = hit.get().distanceToSqr(from);
            if (d < best) {
                best = d;
                mob = e;
                at = hit.get();
            }
        }
        if (mob != null) {
            if (StickyFuel.takes(mob, l.kind)) {
                StickyFuel.stick(mob, at, l.kind, l.pair, l.shooter);
                if (ParticleStandHooks.ON) standStuck++;
            }
            gone(st, l);
            return;
        }
        if (l.kind == StickyFuel.NAPALM && world.wet(end, false)) {
            gone(st, l);
            return;
        }
        if (block.getType() == HitResult.Type.BLOCK && !block.isInside()) {
            Direction face = block.getDirection();
            if (face == Direction.DOWN) {
                // A ceiling stops a rising drop; the next tick's gravity takes it away.
                event(st, l, FireLumpsPayload.FALLING);
                return;
            }
            l.age = 0;
            if (ParticleStandHooks.ON) standLanded++;
            lie(world, st, l, l.kind, l.x, l.y, l.z, block.getBlockPos(), face);
            return;
        }
        if (sliding && !l.sliding) event(st, l, FireLumpsPayload.FALLING);
    }

    // a lying lump's tick: it goes out with the lingering fire it lies in (looked for every LOOK ticks), at its own time
    // at the latest; what stands in it burns as in NTM's lingering fire of its fuel (every BURN ticks)
    static void lying(World world, State st, Lump l) {
        l.age++;
        if (l.kind == StickyFuel.NAPALM) {
            if (world.wet(new Vec3(l.x, l.y, l.z), true)) {
                gone(st, l);
                return;
            }
        }
        if (l.fire != null && l.fire.isRemoved()) {
            gone(st, l);
            return;
        }
        if (l.age % LOOK == 0) {
            if (l.fire == null) l.fire = world.fire(l);
            if (l.fire != null) {
                l.hadFire = true;
                l.life = Math.min(l.life, l.fire.maxAge - l.fire.tickCount);
            } else if (l.hadFire) {
                gone(st, l);
                return;
            }
        }
        if (--l.life <= 0) {
            gone(st, l);
            return;
        }
        if (l.face >= 2 && !l.drop && ++l.wallAge >= dripAt(l.id, l.drips)) drip(st, l);
        if ((l.age + l.id) % BURN != 0) return;
        AABB box = new AABB(l.x - 0.35, l.y - 0.2, l.z - 0.35, l.x + 0.35, l.y + 0.6, l.z + 0.35);
        world.burn(box, l.kind == StickyFuel.NAPALM ? NTM_FIRE : 0, l.kind == StickyFuel.BALEFIRE ? NTM_BALEFIRE : 0, l.pair, l.shooter);
    }

    // A stable hash gives each impact its own delay and lifetime allowance, without the level's random stream.
    static int dripAt(int id, int drips) {
        int hash = id * 0x9e3779b9;
        hash ^= hash >>> 16;
        int count = 1 + (hash & 1);
        return drips >= count ? Integer.MAX_VALUE : 10 + Math.floorMod(hash, 31) + drips * 40;
    }

    private static void drip(State st, Lump wall) {
        if (st.lumps.size() >= MOST) return;
        Lump d = new Lump();
        d.id = nextId++;
        d.kind = wall.kind;
        d.x = wall.x; d.y = wall.y; d.z = wall.z;
        d.face = wall.face;
        d.vy = FireLumpsMotion.SLIDE_START;
        d.falling = d.sliding = d.drop = true;
        d.life = StickyFuel.LIFE[d.kind];
        d.owner = wall.owner;
        d.pair = wall.pair;
        d.shooter = wall.shooter;
        st.lumps.put(d.id, d);
        wall.drips++;
        if (ParticleStandHooks.ON) standShed++;
        event(st, d, FireLumpsPayload.SLIDING);
    }

    // the lingering fire of NTM's of the lump's fuel it lies in (the most time left), or null
    private static FireLingeringEntity fireOver(ServerLevel level, Lump l) {
        int type = l.kind == StickyFuel.BALEFIRE ? FireLingeringEntity.TYPE_BALEFIRE : FireLingeringEntity.TYPE_DIESEL;
        FireLingeringEntity best = null;
        for (FireLingeringEntity f : level.getEntitiesOfClass(FireLingeringEntity.class, new AABB(l.x - 4, l.y - 2, l.z - 4, l.x + 4, l.y + 2, l.z + 4))) {
            if (f.isRemoved() || f.getFireType() != type) continue;
            float w = f.getEntityData().get(acup.gunfeel.mixin.FireLingerAccess.gunfeel$width()), h = f.getEntityData().get(acup.gunfeel.mixin.FireLingerAccess.gunfeel$height());
            double r = w / 2.0 + 0.25;
            if (Math.abs(f.getX() - l.x) > r || Math.abs(f.getZ() - l.z) > r || Math.abs(f.getY() - l.y) > Math.max(1.0, h)) continue;
            if (best == null || f.maxAge - f.tickCount > best.maxAge - best.tickCount) best = f;
        }
        return best;
    }

    // each player of the level the tick's events in the chunks it sees, and what it is owed, in one payload
    private static void send(ServerLevel level, State st) {
        if (st.events.isEmpty() && st.owed.isEmpty()) return;
        for (ServerPlayer p : level.players()) {
            List<FireLumpsPayload.Event> mine = st.owed.remove(p);
            var view = p.getChunkTrackingView();
            for (int i = 0; i < st.events.size(); i++) {
                long c = st.eventChunks.get(i);
                if (!view.contains(ChunkPos.getX(c), ChunkPos.getZ(c), false)) continue;
                if (mine == null) mine = new ArrayList<>();
                mine.add(st.events.get(i));
            }
            if (mine == null || mine.isEmpty()) continue;
            for (int from = 0; from < mine.size(); from += FireLumpsPayload.MOST)
                PacketDistributor.sendToPlayer(p, new FireLumpsPayload(List.copyOf(mine.subList(from, Math.min(mine.size(), from + FireLumpsPayload.MOST)))));
        }
        st.events.clear();
        st.eventChunks.clear();
        st.owed.clear();
    }

    /**
     * The stand: of the lumps lying on a level (in a box, if one), {all, those that found a lingering fire to lie in,
     * those alone (none found: their own small fire only)}; falling.
     */
    public static int[] standLying(ServerLevel level, AABB box) {
        State st = STATES.get(level);
        int[] n = new int[4];
        if (st == null) return n;
        for (Lump l : st.lumps.values()) {
            if (l.falling) {
                n[3]++;
                continue;
            }
            if (box != null && !box.contains(l.x, l.y, l.z)) continue;
            n[0]++;
            if (l.hadFire) n[1]++;
            else n[2]++;
        }
        return n;
    }

    /** The stand: where a lump lies alone (no lingering fire found over it), or null. */
    public static Vec3 standLone(ServerLevel level) {
        State st = STATES.get(level);
        if (st != null) for (Lump l : st.lumps.values()) if (!l.falling && !l.hadFire && l.fire == null) return new Vec3(l.x, l.y, l.z);
        return null;
    }

    /** The stand: every lump gone at once, its counts from nothing (between runs). */
    public static void clear() {
        for (State st : STATES.values()) {
            for (Lump l : new ArrayList<>(st.lumps.values())) gone(st, l);
        }
        standNanos = 0;
        standShed = standLanded = standStuck = standBurnt = 0;
    }

    // a chunk's key in the maps (26.2's ChunkPos.pack, 1.21.1's asLong: the same long)
    private static long chunkKey(int x, int z) {
        //? if >=26 {
        return ChunkPos.pack(x, z);
        //?} else {
        /*return ChunkPos.asLong(x, z);
        *///?}
    }
}
