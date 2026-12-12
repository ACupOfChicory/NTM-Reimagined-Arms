package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.hbm.entity.effect.EntityFireLingering;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.extprop.HbmLivingProps;

import acup.gunfeel.compat.Feature;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.event.world.WorldEvent;

/**
 * Lumps of thick fuel (napalm, balefire) off a flamethrower's stream, the server's (26.2's FireLumps). A lump is where a
 * piece of NTM's bullet really fell or stuck:
 * <ul>
 * <li>where a bullet of the stream hits a block: two on a floor, one on a wall ({@link #impact});
 * <li>a drop breaking off a bullet in flight, past its first two blocks: falling as the bullet does, it sticks to the
 * living thing it falls on (StickyFuel) or lies where it lands ({@link #flight}).
 * </ul>
 * A living thing standing in a lump lying burns as in NTM's lingering fire of its fuel. A lump lying lives its fuel's
 * time (StickyFuel.LIFE) and never longer than the lingering fire of NTM's it lies in, if any. It goes the moment the
 * block it lies on or in changes (FireBlockWatch). Players are told, a tick's all in one ({@link FireLumpsPayload}), of
 * the lumps in the chunks they see. Nothing is saved: lumps live seconds.
 */
public final class FireLumps {
    /** Lumps a level keeps at most, including falling drops (the oldest lying go for impacts only). */
    public static final int MOST = 256;
    /** A bullet of the stream sheds a drop a tick this likely past {@link #SHED_AFTER} blocks flown. */
    static final float SHED = 9F * 0.06F / 20F;
    static final double SHED_AFTER = 2.0;
    /** Ticks a drop falls at most. */
    static final int FALL_TICKS = 60;
    /** A piece lands this close to a lump of its kind lying: that one is new again. */
    static final double SAME = 0.06;
    /** Ticks between a lump's looks for the lingering fire it lies in and for what stands in it. */
    static final int LOOK = 10, BURN = 4;
    /** NTM's lingering fire's numbers for a living thing in it: napalm's (TYPE_DIESEL) fire, balefire's. */
    static final int NTM_FIRE = 60, NTM_BALEFIRE = 100;
    // the faces as 26.2's Direction's order, the same as 1.7.10's sides: down, up, north, south, west, east
    private static final int[] STEP_X = {0, 0, 0, 0, -1, 1}, STEP_Z = {0, 0, -1, 1, 0, 0};

    static final class Lump extends FireLumpsMotion.Body {
        int id;
        byte kind;
        boolean falling, drop;
        int wallAge, drips;
        int life, age;
        // lying: the block it lies on (against), the block it is in, its chunk
        long on, in, chunk;
        EntityFireLingering fire;
        boolean hadFire;
        // the one whose stream shed it (a drop falls past them)
        int owner = -1;
    }

    static final class State {
        final Int2ObjectOpenHashMap<Lump> lumps = new Int2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<IntArrayList> byChunk = new Long2ObjectOpenHashMap<>();
        // this tick's: what happened, its chunk
        final List<FireLumpsPayload.Event> events = new ArrayList<>();
        final List<Long> eventChunks = new ArrayList<>();
        // players who began to see a chunk this tick: its lumps owed them
        final Map<EntityPlayerMP, List<FireLumpsPayload.Event>> owed = new IdentityHashMap<>();
        int lying;
    }

    private static final Map<WorldServer, State> STATES = new IdentityHashMap<>();
    private static int nextId = 1;
    /** Lumps lying on all the server's levels: 0 while none, and a block's change then costs nothing. */
    public static int lyingAll;

    private FireLumps() {
    }

    /** Queries of the real world. */
    interface Ground {
        MovingObjectPosition clip(double fx, double fy, double fz, double tx, double ty, double tz);

        boolean wet(double x, double y, double z, boolean rain);

        List<EntityLivingBase> mobs(AxisAlignedBB box, int owner);

        EntityFireLingering fire(Lump l);

        void burn(AxisAlignedBB box, int fire, int balefire, int owner);
    }

    private static Ground ground(WorldServer level) {
        return new Ground() {
            public MovingObjectPosition clip(double fx, double fy, double fz, double tx, double ty, double tz) {
                return level.func_147447_a(Vec3.createVectorHelper(fx, fy, fz), Vec3.createVectorHelper(tx, ty, tz), false, true, false);
            }

            public boolean wet(double x, double y, double z, boolean rain) {
                int bx = MathHelper.floor_double(x), by = MathHelper.floor_double(y), bz = MathHelper.floor_double(z);
                return level.getBlock(bx, by, bz).getMaterial() == Material.water || rain && level.canLightningStrikeAt(bx, by, bz);
            }

            public List<EntityLivingBase> mobs(AxisAlignedBB box, int owner) {
                List<EntityLivingBase> out = new ArrayList<>();
                for (Object o : level.getEntitiesWithinAABB(EntityLivingBase.class, box))
                    if (o instanceof EntityLivingBase e && e.isEntityAlive() && e.getEntityId() != owner) out.add(e);
                return out;
            }

            public EntityFireLingering fire(Lump l) {
                return fireOver(level, l);
            }

            public void burn(AxisAlignedBB box, int fire, int balefire, int owner) {
                for (EntityLivingBase e : mobs(box, -1)) {
                    HbmLivingProps props = HbmLivingProps.getData(e);
                    props.fire = Math.max(props.fire, fire);
                    props.balefire = Math.max(props.balefire, balefire);
                    FlamerHits.lump(e, owner);
                }
            }
        };
    }

    // core's walls for the drop's motion: 1.7.10's clip by the blocks' collision boxes, the last one kept
    static final class Recorded implements FireCubes.Walls {
        private final Ground g;
        MovingObjectPosition last;

        Recorded(Ground g) {
            this.g = g;
        }

        @Override
        public boolean clip(double fx, double fy, double fz, double tx, double ty, double tz, FireCubes.Hit hit) {
            last = g.clip(fx, fy, fz, tx, ty, tz);
            if (!block(last)) return false;
            hit.x = last.hitVec.xCoord;
            hit.y = last.hitVec.yCoord;
            hit.z = last.hitVec.zCoord;
            int s = last.sideHit;
            hit.stepX = STEP_X[s];
            hit.stepY = s == 0 ? -1 : s == 1 ? 1 : 0;
            hit.stepZ = STEP_Z[s];
            hit.inside = false;
            return true;
        }
    }

    static boolean block(MovingObjectPosition m) {
        return m != null && m.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK && m.sideHit >= 0 && m.sideHit < 6;
    }

    /** The server's side: the lumps' tick, chunks first seen, levels gone. */
    public static void register() {
        Events e = new Events();
        MinecraftForge.EVENT_BUS.register(e);
        FMLCommonHandler.instance().bus().register(e);
    }

    public static final class Events {
        @SubscribeEvent
        public void tick(TickEvent.ServerTickEvent e) {
            if (e.phase == TickEvent.Phase.END) FireLumps.tick();
        }

        @SubscribeEvent
        public void watch(ChunkWatchEvent.Watch e) {
            if (e.player.worldObj instanceof WorldServer level) watched(e.player, e.chunk, level);
        }

        @SubscribeEvent
        public void unload(WorldEvent.Unload e) {
            if (e.world instanceof WorldServer l) {
                State st = STATES.remove(l);
                if (st != null) lyingAll -= st.lying;
            }
        }
    }

    private static boolean on() {
        return Feature.STICKY_FUEL.on() && Feature.NTM_FIRE.on();
    }

    /** The server: a bullet of the stream of thick fuel hit a block (before NTM's own onImpact): its lumps lie there. */
    public static void impact(EntityBulletBaseMK4 bullet, MovingObjectPosition hit) {
        if (!(bullet.worldObj instanceof WorldServer level) || !block(hit) || !on()) return;
        int kind = StickyFuel.kind(bullet.config);
        if (kind < 0 || StickyFuel.daybreaker(bullet.config)) return;
        int face = hit.sideHit;
        if (face == 0) return;
        Vec3 at = hit.hitVec;
        int n = face == 1 ? 2 : 1;
        java.util.Random r = level.rand;
        for (int k = 0; k < n; k++) {
            double ox = face == 1 ? (r.nextDouble() - 0.5) * 0.16 : 0, oz = face == 1 ? (r.nextDouble() - 0.5) * 0.16 : 0;
            lie(ground(level), state(level), null, kind, at.xCoord + ox + STEP_X[face] * 0.03, at.yCoord, at.zCoord + oz + STEP_Z[face] * 0.03,
                    hit.blockX, hit.blockY, hit.blockZ, face);
        }
    }

    /** The server: a bullet of the stream of thick fuel flew a tick: a drop may break off it. */
    public static void flight(EntityBulletBaseMK4 bullet) {
        if (!(bullet.worldObj instanceof WorldServer level) || bullet.isDead || !on()) return;
        int kind = StickyFuel.kind(bullet.config);
        if (kind < 0 || StickyFuel.daybreaker(bullet.config)) return;
        double speed = Math.sqrt(bullet.motionX * bullet.motionX + bullet.motionY * bullet.motionY + bullet.motionZ * bullet.motionZ);
        if (bullet.ticksExisted * speed < SHED_AFTER || level.rand.nextFloat() >= SHED) return;
        State st = state(level);
        if (st.lumps.size() >= MOST) return;
        Lump l = new Lump();
        l.id = nextId++;
        l.kind = (byte) kind;
        l.x = bullet.posX;
        l.y = bullet.posY;
        l.z = bullet.posZ;
        l.vx = bullet.motionX * 0.6;
        l.vy = bullet.motionY * 0.6;
        l.vz = bullet.motionZ * 0.6;
        l.falling = true;
        l.owner = bullet.getThrower() != null ? bullet.getThrower().getEntityId() : -1;
        st.lumps.put(l.id, l);
        event(st, l, FireLumpsPayload.BORN);
    }

    /** A block of a server level changed its shape (FireBlockWatch, while a lump lies): a lump lying on or in it goes. */
    public static void changing(WorldServer level, int bx, int by, int bz) {
        State st = STATES.get(level);
        if (st == null) return;
        long at = pos(bx, by, bz);
        // a lump just past its support's face or edge may lie in the next chunk
        int cx = bx >> 4, cz = bz >> 4;
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) {
            IntArrayList ids = st.byChunk.get(ChunkCoordIntPair.chunkXZ2Int(x, z));
            if (ids == null) continue;
            for (int i = ids.size() - 1; i >= 0; i--) {
                Lump l = st.lumps.get(ids.getInt(i));
                if (l != null && (l.on == at || l.in == at)) gone(st, l);
            }
        }
    }

    private static State state(WorldServer level) {
        return STATES.computeIfAbsent(level, k -> new State());
    }

    // a block's key (26.2's BlockPos.asLong's packing)
    static long pos(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (long) y & 0xFFFL;
    }

    private static long chunkOf(double x, double z) {
        return ChunkCoordIntPair.chunkXZ2Int(MathHelper.floor_double(x) >> 4, MathHelper.floor_double(z) >> 4);
    }

    // a lump lies down there (falling one landed, or new where a bullet hit): one of its kind lying close is new again
    static void lie(Ground world, State st, Lump l, int kind, double x, double y, double z, int onX, int onY, int onZ, int face) {
        IntArrayList near = st.byChunk.get(chunkOf(x, z));
        if (near != null) for (int i = 0; i < near.size(); i++) {
            Lump o = st.lumps.get(near.getInt(i));
            if (o == null || o.kind != kind || o.face != face) continue;
            double dx = o.x - x, dy = o.y - y, dz = o.z - z;
            if (dx * dx + dy * dy + dz * dz < SAME * SAME) {
                o.life = Math.max(o.life, StickyFuel.LIFE[kind]);
                o.age = 0;
                if (l != null) gone(st, l);
                return;
            }
        }
        boolean fresh = l == null;
        if (fresh && st.lumps.size() >= MOST) {
            Lump oldest = null;
            for (Lump o : st.lumps.values()) if (!o.falling && (oldest == null || o.age > oldest.age)) oldest = o;
            if (oldest != null) gone(st, oldest);
            else return;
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
        l.face = face;
        l.on = pos(onX, onY, onZ);
        l.in = pos(MathHelper.floor_double(x), MathHelper.floor_double(y + 0.01), MathHelper.floor_double(z));
        l.chunk = chunkOf(x, z);
        l.life = StickyFuel.LIFE[kind];
        st.byChunk.computeIfAbsent(l.chunk, k -> new IntArrayList()).add(l.id);
        st.lying++;
        lyingAll++;
        // the lingering fire it lies in: looked for next tick (NTM lays its own after this hit's onImpact)
        l.age = LOOK - 1 - (l.id % LOOK);
        l.fire = null;
        l.hadFire = false;
        event(st, l, fresh ? FireLumpsPayload.BORN : FireLumpsPayload.LANDED);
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
            lyingAll--;
        }
        st.events.add(FireLumpsPayload.Event.gone(l.id));
        st.eventChunks.add(l.falling ? chunkOf(l.x, l.z) : l.chunk);
    }

    private static void event(State st, Lump l, byte type) {
        st.events.add(eventOf(l, type));
        st.eventChunks.add(chunkOf(l.x, l.z));
    }

    private static FireLumpsPayload.Event eventOf(Lump l, byte type) {
        return new FireLumpsPayload.Event(l.sliding ? FireLumpsPayload.SLIDING : type, l.id, l.kind, l.x, l.y, l.z,
                (float) l.vx, (float) l.vy, (float) l.vz, (byte) (l.falling && !l.sliding ? -1 : l.face));
    }

    // a player began to see a chunk: the lumps lying in it, with this tick's
    private static void watched(EntityPlayerMP player, ChunkCoordIntPair pos, WorldServer level) {
        State st = STATES.get(level);
        if (st == null) return;
        long key = ChunkCoordIntPair.chunkXZ2Int(pos.chunkXPos, pos.chunkZPos);
        IntArrayList ids = st.byChunk.get(key);
        List<FireLumpsPayload.Event> owed = st.owed.computeIfAbsent(player, k -> new ArrayList<>());
        if (ids != null) for (int i = 0; i < ids.size(); i++) {
            Lump l = st.lumps.get(ids.getInt(i));
            if (l != null) owed.add(eventOf(l, FireLumpsPayload.BORN));
        }
        for (Lump l : st.lumps.values()) if (l.falling && chunkOf(l.x, l.z) == key) owed.add(eventOf(l, FireLumpsPayload.BORN));
    }

    /** The server's tick: lumps fall, lie, burn what stands in them, go out; the players told, each once. */
    static void tick() {
        if (STATES.isEmpty()) return;
        for (Map.Entry<WorldServer, State> en : STATES.entrySet()) {
            WorldServer level = en.getKey();
            State st = en.getValue();
            if (!st.lumps.isEmpty()) {
                Ground world = ground(level);
                for (Lump l : new ArrayList<>(st.lumps.values())) {
                    if (!st.lumps.containsKey(l.id)) continue;
                    if (l.falling) fall(world, st, l);
                    else lying(world, st, l);
                }
            }
            send(level, st);
        }
    }

    // a falling drop's tick: on as NTM's bullet falls; the living thing it meets first gets it stuck on (StickyFuel),
    // else the block it meets it lies on (a ceiling's: it falls straight on); water puts napalm out
    static void fall(Ground world, State st, Lump l) {
        if (++l.age > (l.sliding ? StickyFuel.LIFE[l.kind] : FALL_TICKS) || l.sliding && --l.life <= 0) {
            gone(st, l);
            return;
        }
        boolean sliding = l.sliding;
        double fx = l.x, fy = l.y, fz = l.z;
        Recorded walls = new Recorded(world);
        FireLumpsMotion.step(l, walls, new FireCubes.Hit());
        MovingObjectPosition block = walls.last;
        double ex = l.x, ey = l.y, ez = l.z;
        if (block(block)) {
            ex = block.hitVec.xCoord;
            ey = block.hitVec.yCoord;
            ez = block.hitVec.zCoord;
        }
        if (sliding && !l.sliding) l.age = 0;
        EntityLivingBase mob = null;
        double best = Double.MAX_VALUE;
        Vec3 at = null;
        AxisAlignedBB way = AxisAlignedBB.getBoundingBox(Math.min(fx, ex), Math.min(fy, ey), Math.min(fz, ez), Math.max(fx, ex), Math.max(fy, ey), Math.max(fz, ez))
                .expand(0.15, 0.15, 0.15);
        for (EntityLivingBase e : world.mobs(way, l.owner)) {
            MovingObjectPosition hit = e.boundingBox.expand(0.1, 0.1, 0.1).calculateIntercept(Vec3.createVectorHelper(fx, fy, fz), Vec3.createVectorHelper(ex, ey, ez));
            if (hit == null) continue;
            double d = hit.hitVec.squareDistanceTo(fx, fy, fz);
            if (d < best) {
                best = d;
                mob = e;
                at = hit.hitVec;
            }
        }
        if (mob != null) {
            if (StickyFuel.takes(mob, l.kind)) {
                StickyFuel.stick(mob, at, l.kind);
                FlamerHits.lump(mob, l.owner);
            }
            gone(st, l);
            return;
        }
        if (l.kind == StickyFuel.NAPALM && world.wet(ex, ey, ez, false)) {
            gone(st, l);
            return;
        }
        if (block(block)) {
            int face = block.sideHit;
            if (face == 0) {
                // A ceiling stops a rising drop; the next tick's gravity takes it away.
                event(st, l, FireLumpsPayload.FALLING);
                return;
            }
            l.age = 0;
            lie(world, st, l, l.kind, l.x, l.y, l.z, block.blockX, block.blockY, block.blockZ, face);
            return;
        }
        if (sliding && !l.sliding) event(st, l, FireLumpsPayload.FALLING);
    }

    // a lying lump's tick: it goes out with the lingering fire it lies in (looked for every LOOK ticks), at its own time
    // at the latest; what stands in it burns as in NTM's lingering fire of its fuel (every BURN ticks)
    static void lying(Ground world, State st, Lump l) {
        l.age++;
        if (l.kind == StickyFuel.NAPALM && world.wet(l.x, l.y, l.z, true)) {
            gone(st, l);
            return;
        }
        if (l.fire != null && l.fire.isDead) {
            gone(st, l);
            return;
        }
        if (l.age % LOOK == 0) {
            if (l.fire == null) l.fire = world.fire(l);
            if (l.fire != null) {
                l.hadFire = true;
                l.life = Math.min(l.life, l.fire.maxAge - l.fire.ticksExisted);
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
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(l.x - 0.35, l.y - 0.2, l.z - 0.35, l.x + 0.35, l.y + 0.6, l.z + 0.35);
        world.burn(box, l.kind == StickyFuel.NAPALM ? NTM_FIRE : 0, l.kind == StickyFuel.BALEFIRE ? NTM_BALEFIRE : 0, l.owner);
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
        d.x = wall.x;
        d.y = wall.y;
        d.z = wall.z;
        d.face = wall.face;
        d.vy = FireLumpsMotion.SLIDE_START;
        d.falling = d.sliding = d.drop = true;
        d.life = StickyFuel.LIFE[d.kind];
        d.owner = wall.owner;
        st.lumps.put(d.id, d);
        wall.drips++;
        event(st, d, FireLumpsPayload.SLIDING);
    }

    // the lingering fire of NTM's of the lump's fuel it lies in (the most time left), or null
    private static EntityFireLingering fireOver(WorldServer level, Lump l) {
        int type = l.kind == StickyFuel.BALEFIRE ? EntityFireLingering.TYPE_BALEFIRE : EntityFireLingering.TYPE_DIESEL;
        EntityFireLingering best = null;
        for (Object o : level.getEntitiesWithinAABB(EntityFireLingering.class, AxisAlignedBB.getBoundingBox(l.x - 4, l.y - 2, l.z - 4, l.x + 4, l.y + 2, l.z + 4))) {
            EntityFireLingering f = (EntityFireLingering) o;
            if (f.isDead || f.getType() != type) continue;
            float w = FireOver.width(f), h = FireOver.height(f);
            double r = w / 2.0 + 0.25;
            if (Math.abs(f.posX - l.x) > r || Math.abs(f.posZ - l.z) > r || Math.abs(f.posY - l.y) > Math.max(1.0, h)) continue;
            if (best == null || f.maxAge - f.ticksExisted > best.maxAge - best.ticksExisted) best = f;
        }
        return best;
    }

    // each player of the level the tick's events in the chunks it sees, and what it is owed, in one payload
    private static void send(WorldServer level, State st) {
        if (st.events.isEmpty() && st.owed.isEmpty()) return;
        for (Object o : level.playerEntities) {
            if (!(o instanceof EntityPlayerMP p)) continue;
            List<FireLumpsPayload.Event> mine = st.owed.remove(p);
            for (int i = 0; i < st.events.size(); i++) {
                long c = st.eventChunks.get(i);
                if (!level.getPlayerManager().isPlayerWatchingChunk(p, (int) c, (int) (c >> 32))) continue;
                if (mine == null) mine = new ArrayList<>();
                mine.add(st.events.get(i));
            }
            if (mine == null || mine.isEmpty()) continue;
            for (int from = 0; from < mine.size(); from += FireLumpsPayload.MOST)
                FireLumpsPayload.KIND.to(p, new FireLumpsPayload(new ArrayList<>(mine.subList(from, Math.min(mine.size(), from + FireLumpsPayload.MOST)))));
        }
        st.events.clear();
        st.eventChunks.clear();
        st.owed.clear();
    }

    /** The checks: of the lumps on a level, {lying, those that found a lingering fire to lie in, those alone, falling}. */
    public static int[] counts(WorldServer level) {
        State st = STATES.get(level);
        int[] n = new int[4];
        if (st == null) return n;
        for (Lump l : st.lumps.values()) {
            if (l.falling) {
                n[3]++;
                continue;
            }
            n[0]++;
            if (l.hadFire) n[1]++;
            else n[2]++;
        }
        return n;
    }

    /** The checks: a lump lying there, as a bullet's hit on a block's face would leave it. */
    public static void lieForCheck(WorldServer level, int kind, double x, double y, double z, int onX, int onY, int onZ, int face) {
        lie(ground(level), state(level), null, kind, x, y, z, onX, onY, onZ, face);
    }

    /** Every lump gone at once (the checks, between runs). */
    public static void clear() {
        for (State st : STATES.values()) for (Lump l : new ArrayList<>(st.lumps.values())) gone(st, l);
    }
}
