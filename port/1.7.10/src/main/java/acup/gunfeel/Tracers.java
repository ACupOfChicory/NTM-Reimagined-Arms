package acup.gunfeel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix4fc;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;

import acup.gunfeel.ammo.NewAmmoBase;
import acup.gunfeel.host.render.Intent;
import acup.gunfeel.host.render.RenderPort;
import acup.gunfeel.mixins.early.MinecraftTimerAccess;
import acup.gunfeel.render.RenderFrame1710;
import acup.gunfeel.water.LiquidEvents;
import acup.gunfeel.water.LiquidPath;
import acup.gunfeel.water.SunkBullets;
import acup.gunfeel.water.WaterClass;
import acup.gunfeel.water.WaterClasses;
import acup.gunfeel.water.WaterFx;
import acup.gunfeel.water.WaterPath;
import acup.gunfeel.water.WaterTickBase;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

// Client: TaCZ-like bullets. The server announces every NTM bullet (ShotPayload); here it gets a thin tracer in the
// colours of its NTM tracer, flown along the same path through the client's world (from the muzzle for the player's
// own shots), and a bullet hole where it hits a block. NTM's own wide ribbon is then not drawn for those bullets.
public final class Tracers {
    // a hole's texture (kind): one of Decals' (holes by style, a ricochet's scratch, the scorch mark left by bullets
    // that do something on impact), picked by the hit block's decal rule. A scratch lies along the texture's u, at any
    // angle (turn = HoleDecals.SCRATCH_TURN + degrees)
    // A hole's variant (its cell on its style's texture, Decals.cell) rides in the turn's bits from VARIANT_SHIFT up
    private static final int VARIANT_SHIFT = HoleDecals.VARIANT_SHIFT;

    // the texture for a hole on this block: its scorch for explosive and incendiary rounds, else a hole of its style
    private static int holeKind(Placed state, BulletConfig config) {
        Decals.Set set = BulletRules.decal(state.number());
        return ExplosiveAmmo.scorches(config) ? Decals.scorch(set.scorch()) : Decals.hole(set.hole());
    }
    private Tracers() {
    }

    // the flight state and what a later piece carries on: core's (TracerShotState); here its points, round and colours
    static final class Shot extends TracerShotState<BlockAt> implements TracerFlight.Flown<World> {
        final BulletConfig config;
        final Vec3 start;
        final Vec3 v;
        final int dark, light;
        final boolean drawn; // false: NTM draws the round (a 240 mm shell), the path only leaves its holes
        Vec3 muzzleOffset = Vecs.zero();
        Vec3 eye; // the shooter's eyes when the bullet starts near them: its first test starts there
        Vec3 stopPoint;
        private final Vector3d position = new Vector3d(), tailPosition = new Vector3d();
        // where water cuts this piece a new piece goes on from there (slower or turned)
        Shot waterNext;
        // its water events for the effects, each with the tick it happens at, handed over as the head passes it
        ArrayList<Object[]> waterFx;

        Shot(ShotPayload p, BulletConfig config, int[] colors, double born) {
            super(p.id(), p.owner(), p.gravity(), TracerFlight.speed(p.vx(), p.vy(), p.vz()), p.life(), p.damage(), born);
            this.config = config;
            this.start = Vecs.at(p.x(), p.y(), p.z());
            this.v = Vecs.at(p.vx(), p.vy(), p.vz());
            this.drawn = colors != UNDRAWN;
            this.dark = colors[0];
            this.light = colors[1];
        }

        // the same bullet bounced off a block: from there on with the mirrored velocity, `born` = the moment it bounced
        Shot(Shot from, Vec3 start, Vec3 v, double born, long lifeTicks) {
            super(from, TracerFlight.speed(v.xCoord, v.yCoord, v.zCoord), born, lifeTicks);
            this.config = from.config;
            this.start = start;
            this.v = v;
            this.drawn = from.drawn;
            this.dark = from.dark;
            this.light = from.light;
            if (stopped(from)) stopPoint = from.stopPoint;
        }

        // the same bullet after water slowed or turned it: from `start` with `v` (its new speed in it), f, skips
        Shot(Shot from, Vec3 start, Vec3 v, double born, long lifeTicks, double f, int skips, float damage) {
            super(from, TracerFlight.speed(v.xCoord, v.yCoord, v.zCoord), born, lifeTicks, f, skips, damage);
            this.config = from.config;
            this.start = start;
            this.v = v;
            this.drawn = from.drawn;
            this.dark = from.dark;
            this.light = from.light;
            if (stopped(from)) stopPoint = from.stopPoint;
        }

        @Override
        public double checked() {
            return checked;
        }

        @Override
        public double end() {
            return end;
        }

        // one step of the test (TracerFlight.fly)
        @Override
        public void step(World level, double t) {
            try {
                flyStep(this, level, t);
            } finally {
                waterHole = 1F; // not left on the next shot's holes when a step throws
            }
        }

        // where the bullet is after t ticks (as the server moves it), plus the muzzle offset fading out
        Vec3 at(double t) {
            if (stopPoint != null && t >= confirmedEnd - 1e-8) return stopPoint;
            at(t, position);
            return Vecs.at(position.x, position.y, position.z);
        }

        private Vector3d at(double t, Vector3d out) {
            if (stopPoint != null && t >= confirmedEnd - 1e-8) return out.set(stopPoint.xCoord, stopPoint.yCoord, stopPoint.zCoord);
            return TracerGeometry.at(out, start.xCoord, start.yCoord, start.zCoord, v.xCoord, v.yCoord, v.zCoord, g, speed,
                    muzzleOffset.xCoord, muzzleOffset.yCoord, muzzleOffset.zCoord, t);
        }

        void ribbon(TracerRibbons.Batch batch, double head, double tail, Vec3 cam, float pixel) {
            at(head, position);
            at(tail, tailPosition);
            batch.add(position.x, position.y, position.z, tailPosition.x, tailPosition.y, tailPosition.z,
                    cam.xCoord, cam.yCoord, cam.zCoord, light, dark, pixel);
        }
    }

    // rect = the area of the face the hole may cover, {uMin, uMax, vMin, vMax} on the face's two axes
    // mask = which 1/16-block cells of the face show the block's pixels (null = all): cells mask.w x mask.h from
    // cell (u0, v0) on the face's two axes, in 1/16 blocks
    private record Hole(Vec3 pos, int face, int turn, long born, int light, int kind, float size, double[] rect, Mask mask, double plane, boolean late, boolean cull,
            float[] mesh, boolean front, BlockAt block, Placed state, double[] shape, boolean drawn, @Nullable Follow follow, @Nullable Vec3 hit,
            boolean machine, int shot) {
        // drawn as its HoleDecal (in HoleDecals.HOLES, this record its host)
    }

    // the block's boxes where it stands (26.2: its state's shape): 1.7.10 asks them of the world, so a hole keeps those
    // it was made on
    private static double[] shapeAt(World level, BlockAt p) {
        Block b = level.getBlock(p.x(), p.y(), p.z());
        List<AxisAlignedBB> boxes = new ArrayList<>(PassableClip.collision(level, p, b));
        try {
            b.setBlockBoundsBasedOnState(level, p.x(), p.y(), p.z());
            boxes.add(AxisAlignedBB.getBoundingBox(b.getBlockBoundsMinX(), b.getBlockBoundsMinY(), b.getBlockBoundsMinZ(),
                    b.getBlockBoundsMaxX(), b.getBlockBoundsMaxY(), b.getBlockBoundsMaxZ()));
        } catch (RuntimeException e) {
            // a block that cannot tell its outline: by its collision boxes alone
        }
        double[] out = new double[boxes.size() * 6];
        int i = 0;
        for (AxisAlignedBB a : boxes)
            for (double v : new double[] {a.minX, a.minY, a.minZ, a.maxX, a.maxY, a.maxZ}) out[i++] = v;
        return out;
    }

    // a new mark's turn with a random variant in it
    private static int withVariant(int turn) {
        return turn | Decals.variant(Rng.shot(makingShot).nextDouble()) << VARIANT_SHIFT;
    }

    // A hole on a part a renderer moves (a door's leaf, a press head): core's (PartFollow); here the block entity's
    // block, the part's pose as RenderedMesh keeps it and the light
    private static final class Follow extends PartFollow<World, RenderedMesh.PartKey, RenderedMesh.PartPose> {
        final BlockAt be;

        Follow(RenderedMesh.Anchor a, Vector3d world, float[] mesh, int light) {
            super(a.be(), a.be().x(), a.be().y(), a.be().z(), a.key(), a.pose(), world.x, world.y, world.z, mesh, light);
            be = a.be();
        }

        @Override
        protected Matrix4fc matrix(RenderedMesh.PartPose pose) {
            return pose.pose();
        }

        @Override
        protected float[][] planes(RenderedMesh.PartPose pose) {
            return pose.planes();
        }

        @Override
        protected int light(World level, double x, double y, double z) {
            return Tracers.light(level, BlockAt.of(x, y, z));
        }
    }

    // the holes' upkeep each frame (gone by age, by the limits, with their block or what drew them; on moving parts
    // put where their part is): core's (HoleUpkeep)
    private static final HoleUpkeep<World> UPKEEP = new HoleUpkeep<>(new HoleUpkeep.Staff<>() {
        public World level() { return Minecraft.getMinecraft().theWorld; }
        public boolean blockChanged(World lvl, Object host) {
            Hole h = (Hole) host;
            BlockAt p = h.block();
            if (lvl.getBlock(p.x(), p.y(), p.z()) != h.state().block()) return true;
            // on a moving part: it goes with the part, not with the block's shape (a door's open state)
            if (h.follow() != null) return false;
            return !state(lvl, p).equals(h.state()) && !java.util.Arrays.equals(shapeAt(lvl, p), h.shape());
        }
        public boolean undrawn(World lvl, Object host) {
            Hole h = (Hole) host;
            return h.drawn() && h.follow() == null && !stillDrawn(lvl, h);
        }
        public int follow(World level, HoleDecal d, long now) {
            Hole h = (Hole) d.host;
            Follow f = h.follow();
            if (f == null) return -1;
            var poses = RenderedMesh.poses(level, f.be, now);
            if (poses == null) return 0;
            RenderedMesh.PartPose pp = f.pose(poses);
            if (pp == null) return 0;
            // moved: its batch is built again (a door standing still costs nothing)
            if (f.place(level, pp)) {
                d.moved(f.x(), f.y(), f.z(), f.mesh(), f.light());
                HoleDecals.Batch b = d.batch;
                if (b != null) b.dirty = true;
            }
            return 1;
        }
    });

    private static int light(World level, BlockAt p) {
        return level.getLightBrightnessForSkyBlocks(p.x(), p.y(), p.z(), level.getBlock(p.x(), p.y(), p.z()).getLightValue(level, p.x(), p.y(), p.z()));
    }

    // the place HoleMaker moves about (its staff's mutable): no other place is this object
    private static final BlockAt CURSOR = new BlockAt(0, 0, 0);
    private static int cursorX, cursorY, cursorZ;

    private static Placed state(World level, BlockAt p) {
        return p == CURSOR ? Placed.of(level, cursorX, cursorY, cursorZ) : Placed.of(level, p.x(), p.y(), p.z());
    }

    private static String id(Block b) {
        return BlockIds.canonical(Block.blockRegistry.getNameForObject(b));
    }

    // plane = where on the face's axis the block's pixels are (NaN = the hit point's)
    private record Mask(int u0, int v0, int w, int h, boolean[] solid, double plane) {
    }

    // the shots in flight, the server's stops and each frame's pass over them: core's (TracerShots); the holes waiting
    // to be made: core's (HoleQueue)
    private static final HoleQueue<World, Pending, FragHit> QUEUE = new HoleQueue<>(new QueueStaff());
    private static final TracerShots<World, Shot, Vec3, Pending> SHOTS = new TracerShots<>(new ShotsStaff(), QUEUE);

    public static void stop(BulletStopPayload packet) {
        SHOTS.stop(packet.shot(), packet.age(), Vecs.at(packet.x(), packet.y(), packet.z()));
    }

    // the frame's ribbons, camera and pixel while SHOTS.frame asks for ribbons (the render thread's)
    private static TracerRibbons.Batch frameStreaks;
    private static Vec3 frameCam;
    private static float framePixel;

    private static final class ShotsStaff implements TracerShots.Staff<World, Shot, Vec3, Pending> {
        public int id(Shot s) { return s.id; }
        public double born(Shot s) { return s.born; }
        public double rootBorn(Shot s) { return s.rootBorn; }
        public double checked(Shot s) { return s.checked; }
        public double end(Shot s) { return s.end; }
        public long lifeTicks(Shot s) { return s.lifeTicks; }
        public double speed(Shot s) { return s.speed; }
        public boolean drawn(Shot s) { return s.drawn; }
        public Vec3 v(Shot s) { return s.v; }
        public ArrayList<Object[]> waterEvents(Shot s) { return s.waterFx; }
        public void end(Shot s, double value) { s.end = value; }
        public void confirmedEnd(Shot s, double value) { s.confirmedEnd = value; }
        public void stopPoint(Shot s, Vec3 point) { s.stopPoint = point; }
        public void struck(Shot s, boolean value) { s.struck = value; }
        public void gone(Shot s) { s.gone = true; }
        public double x(Vec3 p) { return p.xCoord; }
        public double y(Vec3 p) { return p.yCoord; }
        public double z(Vec3 p) { return p.zCoord; }
        public int shot(Pending p) { return p.shot(); }
        public Vec3 at(Pending p) { return p.hit().hitVec; }
        public int holeShot(Object host) { return ((Hole) host).shot(); }
        public Vec3 holeAt(Object host) { Hole h = (Hole) host; return h.hit() == null ? h.pos() : h.hit(); }
        public void fly(Shot s, World level, double t) {
            long pf = Perf.start();
            Tracers.fly(s, level, t);
            Perf.add(Perf.FLY, pf);
        }
        public void waterEvent(World level, Shot s, Object event) {
            WaterFx.tracerEvent(level, (LiquidEvents.Hit) event, s.config);
        }
        public void segment(double t, boolean expired) { Wiring.checks().tracerSegment(t, expired); }
        public void lifeEnded(Shot s) {
            if (TestLog.client) TestLog.c(s.id, "end", "by", "life", "at", s.at(s.lifeTicks));
            if (s.reports) HitReports.tested(s.id, Double.POSITIVE_INFINITY);
        }
        public void flying(World level, Shot s, double head) {
            Vec3 at = s.at(head);
            double wf = s.waterPath != null ? s.waterPath.fAt(Vecs.of(at)) : s.waterF;
            Vec3 vel = Vecs.at(s.v.xCoord, TracerFlight.vy(s.v.yCoord, s.g, head), s.v.zCoord);
            double k = s.waterF > 0 ? wf / s.waterF : 1;
            SunkBullets.flying(level, s.config, at, vel, wf, vel.lengthVector() * k);
        }
        public boolean tracers() { return Config.tracers; }
        public void ribbon(Shot s, double head, double tail) { s.ribbon(frameStreaks, head, tail, frameCam, framePixel); }
        public void strike(Shot s) { Tracers.strike(s); }
    }

    private static final class QueueStaff implements HoleQueue.Staff<World, Pending, FragHit> {
        public long nanos() { return GunClock.nanos(); }
        public boolean holes() { return Config.bulletHoles; }
        public World level(Pending p) { return p.level(); }
        public World fragmentLevel(FragHit f) { return f.level(); }
        public boolean fx(FragHit f) { return f.fx(); }
        public void make(Pending p) { Tracers.make(p); }
        public void makeFragment(FragHit f) { Tracers.makeFragment(f); }
        public void fragmentFx(FragHit f) { BulletFx.blockHit(f.level(), f.hit(), f.dir(), false); }
    }

    // every hole (core's list, drawn there: HoleDecals), each with its Hole as host
    private static final ArrayDeque<HoleDecal> HOLES = HoleDecals.HOLES;
    private static boolean serverAnnounces;
    private static double lastFrame = Double.NaN;
    private static final BulletClock FLIGHT_CLOCK = new BulletClock();

    private static double flightTime() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null) return FLIGHT_CLOCK.current();
        return Wiring.checks().flightTime(FLIGHT_CLOCK.sample(mc.theWorld.getTotalWorldTime(), ((MinecraftTimerAccess) mc).gunfeel$timer().renderPartialTicks));
    }

    private static double age(Shot shot) { return Math.max(0, flightTime() - shot.born); }

    // NTM tracer colours per bullet type, {dark, light}; NONE = not a plain tracer (grenade, rocket...): NTM draws it
    private static final Map<BulletConfig, int[]> COLORS = new HashMap<>();
    private static final int[] NONE = new int[0];
    // the 240 mm shells of the Jeremy turret: NTM draws them as a model (NONE), but their path is followed here for the
    // holes they leave, as a bullet's (ExplosiveAmmo.shell)
    private static final int[] UNDRAWN = new int[] {0, 0};
    private static boolean probing;
    private static int[] probed;

    public static boolean probing() {
        return probing;
    }

    public static void probed(int dark, int light) {
        probed = new int[] {dark, light};
    }

    // true when a shot of this round comes here from the server and starts a tracer of ours (handle): fast enough for
    // the server to tell (MixinBulletServer), and drawn as a plain tracer or followed for its holes
    public static boolean traced(BulletConfig config) {
        return CHOICE.traced(config);
    }

    // which shots tracers take: core's (TracerChoice); the round's colours as NTM's renderer draws them, its shell
    private static final TracerChoice<BulletConfig> CHOICE = new TracerChoice<>(new TracerChoice.Staff<>() {
        public float velocity(BulletConfig config) { return config.velocity; }
        public boolean colored(BulletConfig config) { return colors(config) != NONE; }
        public boolean shell(BulletConfig config) { return ExplosiveAmmo.shell(config); }
    });

    // true when this bullet type's tracer is drawn here instead of by NTM
    public static boolean replaces(BulletConfig config) {
        return CHOICE.replaces(serverAnnounces, Config.tracers, config);
    }

    private static int[] colors(BulletConfig config) {
        int[] c = COLORS.get(config);
        if (c != null) return c;
        World level = Minecraft.getMinecraft().theWorld;
        // NTM's renderer is given a bullet, and a bullet stands in a world: asked again once there is one
        if (level == null) return NONE;
        c = NONE;
        try {
            // a round of the mod's (a config NTM did not make, so none of its own): its lookalike's, NTM's too (drawn by
            // NTM with ours off)
            if (config.renderer == null && NewAmmoBase.lookalike(config) instanceof BulletConfig like && like != config) config.renderer = like.renderer;
            if (config.renderer != null) {
                EntityBulletBaseMK4 bullet = new EntityBulletBaseMK4(level);
                bullet.config = config;
                bullet.velocity = bullet.prevVelocity = 1.0;
                probed = null;
                probing = true;
                // what it draws besides (a model, a beam) goes nowhere and leaves the game's state as it was
                GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
                GL11.glPushMatrix();
                GL11.glScalef(0F, 0F, 0F);
                try {
                    config.renderer.accept(bullet, 1F);
                } finally {
                    probing = false;
                    GL11.glPopMatrix();
                    GL11.glPopAttrib();
                }
                if (probed != null) c = probed;
            }
        } catch (Throwable e) {
            // a tracer that draws something else: leave it to NTM
        }
        COLORS.put(config, c);
        return c;
    }

    public static void handle(ShotPayload p) {
        Wiring.checks().mobTracer(p.id());
        Rng.announce(p.id());
        serverAnnounces = true;
        if (!TracerChoice.anyOn(Config.tracers, Config.bulletHoles, Config.bulletFx)) {
            HitReports.untracked(p);
            return;
        }
        if (p.config() < 0 || p.config() >= BulletConfig.configs.size()) return;
        BulletConfig config = BulletConfig.configs.get(p.config());
        int[] c;
        switch (CHOICE.kind(config)) {
            case SLOW -> { return; }
            case NONE -> {
                HitReports.untracked(p);
                return;
            }
            case UNDRAWN -> c = UNDRAWN;
            default -> c = colors(config); // DRAWN: kept from kind's ask (a map lookup)
        }
        Wiring.checks().shotPacket();
        Shot s = new Shot(p, config, c, flightTime());
        Minecraft mc = Minecraft.getMinecraft();
        EntityClientPlayerMP pl = mc.thePlayer;
        boolean own = pl != null && p.owner() == pl.getEntityId();
        // the player's own shot leaves the muzzle drawn in their hands
        Vector3d muzzle = own ? GunAtWall.drawnMuzzleWorld() : null;
        if (muzzle != null) {
            s.muzzleOffset = Vecs.at(muzzle.x - s.start.xCoord, muzzle.y - s.start.yCoord, muzzle.z - s.start.zCoord);
            if (TracerFlight.farMuzzle(s.muzzleOffset.xCoord, s.muzzleOffset.yCoord, s.muzzleOffset.zCoord)) s.muzzleOffset = Vecs.zero();
            GunFeel.LOGGER.debug("tracer muzzle {} start {} offset {}", muzzle, s.start, s.muzzleOffset);
        }
        WaterFx.traced(p.id());
        // under water: a gas bubble at the muzzle, no flash
        if (mc.theWorld != null) WaterFx.fired(mc.theWorld, Vecs.add(s.start, s.muzzleOffset), s.v, config);
        // fired from a gun (not spawned somewhere else): the path is tested from the shooter's eyes, as on the
        // server, so a wall right in front of the muzzle still gets its hole
        // the server's own start point (its eyes; this client's eyes of the shooter may be off by centimetres, enough to
        // clip a corner the server's bullet misses)
        if (!Double.isNaN(p.ex())) s.eye = Vecs.at(p.ex(), p.ey(), p.ez());
        if (TestLog.client) {
            if (own) {
                net.minecraft.item.ItemStack held = pl.getHeldItem();
                TestLog.c(s.id, "fire", "ammo", p.config(), "own", true, "at", s.start, "v", s.v, "damage", p.damage(),
                        "gun", held == null ? "none" : GunFeelClient.gunId(held.getItem()),
                        "sneak", pl.isSneaking(), "crawl", Prone.lying(pl), "sprint", pl.isSprinting(), "ground", pl.onGround,
                        "speed", Math.sqrt(pl.motionX * pl.motionX + pl.motionZ * pl.motionZ), "pitch", pl.rotationPitch);
            } else {
                TestLog.c(s.id, "fire", "ammo", p.config(), "own", false, "at", s.start, "v", s.v, "damage", p.damage());
            }
        }
        // this player's own: what it hits on the models drawn here goes to the server (ClientHits)
        s.reports = HitReports.follow(p);
        SHOTS.add(s);
        BulletFx.fly(() -> s.at(Math.min(age(s), Double.isNaN(s.end) ? s.lifeTicks : s.end)),
                () -> !s.gone && Double.isNaN(s.end) && age(s) < s.lifeTicks);
    }

    // /gunfeel clearholes: every hole, scratch and scorch mark in this world, and the ones still to be made; how many
    public static int clearHoles() {
        int n = HOLES.size() + QUEUE.pending();
        HOLES.clear();
        QUEUE.clear();
        HoleDecals.clear();
        return n;
    }

    public static void clear() {
        SHOTS.clear();
        HitReports.clear();
        HOLES.clear();
        QUEUE.clear();
        HoleDecals.clear();
        RenderedMesh.clear();
        FLIGHT_CLOCK.reset();
        lastFrame = Double.NaN;
        serverAnnounces = false;
    }

    /** once a frame, the solid world and the mobs drawn, the camera given (RenderFrame1710.opaque) */
    public static void submit(double camX, double camY, double camZ) {
        if (ribbons != null) ribbons.beginFrame(RenderFrame1710.PORT.frameNumber());
        if (HoleBenchMetrics.ENABLED) Wiring.checks().holeBenchMode();
        Minecraft mc = Minecraft.getMinecraft();
        World level = mc.theWorld;
        if (level == null) return;
        long now = GunClock.nanos();
        // a frame's worth of flight, so a fast bullet's tracer does not break into dashes
        double tickNow = flightTime();
        double frameTicks = TracerGeometry.frameTicks(tickNow, lastFrame);
        lastFrame = tickNow;
        // one screen pixel at one block away, for the tracer's least width
        float pixel = TracerGeometry.pixel((int) mc.gameSettings.fovSetting, mc.displayHeight);
        TracerRibbons.Batch streaks = ribbons().begin();
        frameStreaks = streaks;
        frameCam = Vecs.at(camX, camY, camZ);
        framePixel = pixel;
        try {
            SHOTS.frame(level, tickNow, frameTicks, Config.tracerLength, streaks != null);
        } finally {
            frameStreaks = null;
            frameCam = null;
        }
        if (streaks != null) RenderFrame1710.submitAt(Intent.QUEUE, streaks);
        QUEUE.make(level);
        long pd = Perf.start();
        // the holes are drawn by the port's own drawers, at the places of their intents (HoleDecals)
        decals();
        UPKEEP.frame(now);
        Perf.add(Perf.HOLE_DRAW, pd);
        Perf.frame(SHOTS.size(), HOLES.size());
    }

    // scratch for TracerFlight's points, read at once into a Vec3 (the render thread's)
    private static final double[] VEC = new double[3];

    // test the bullet's path up to t ticks against blocks and entities; stops it at the first thing it meets. A tick
    // at a time, as the server moves it: water changes the speed only at a tick's end (a slow frame spans several)
    private static void fly(Shot s, World level, double t) {
        TracerFlight.fly(s, level, t);
    }

    private static void flyStep(Shot s, World level, double t) {
        STEPS.flyStep(s, level, t);
    }

    private static void strike(Shot s) {
        STEPS.strike(s);
    }

    // a hole's size behind water, × (0.5 + 0.5·f) where it is (the hole code reads it while fly makes one)
    private static float waterHole = 1F;

    // NTM's steel panels: the only blocks the two rules below hold for (any other pair keeps its holes between them:
    // a grate against a scaffold, glass against glass)
    private static final Set<String> PANELS = Set.of("hbm:steel_corner", "hbm:steel_wall");

    private static final TracerSteps<World, Shot, BlockHit, Vec3, BulletConfig, BlockAt, Integer, Integer, HitReports.Met, BulletFx.Pass> STEPS = new TracerSteps<>(new FlightStaff());

    private static final class FlightStaff implements TracerSteps.Staff<World, Shot, BlockHit, Vec3, BulletConfig, BlockAt, Integer, Integer, HitReports.Met, BulletFx.Pass> {
        public int id(Shot s) { return s.id; }
        public BulletConfig config(Shot s) { return s.config; }
        public int owner(Shot s) { return s.owner; }
        public Vec3 v(Shot s) { return s.v; }
        public float g(Shot s) { return s.g; }
        public double speed(Shot s) { return s.speed; }
        public double born(Shot s) { return s.born; }
        public double rootBorn(Shot s) { return s.rootBorn; }
        public long lifeTicks(Shot s) { return s.lifeTicks; }
        public double checked(Shot s) { return s.checked; }
        public double end(Shot s) { return s.end; }
        public double confirmedEnd(Shot s) { return s.confirmedEnd; }
        public boolean reports(Shot s) { return s.reports; }
        public float damage(Shot s) { return s.damage; }
        public int ricochets(Shot s) { return s.ricochets; }
        public double waterF(Shot s) { return s.waterF; }
        public int waterSkips(Shot s) { return s.waterSkips; }
        public int waterTick(Shot s) { return s.waterTick; }
        public double waterCut(Shot s) { return s.waterCut; }
        public LiquidPath.Result waterPath(Shot s) { return s.waterPath; }
        public boolean waterFuzed(Shot s) { return s.waterFuzed; }
        public boolean struck(Shot s) { return s.struck; }
        public boolean whizzed(Shot s) { return s.whizzed; }
        public boolean suppressed(Shot s) { return s.suppressed; }
        public void checked(Shot s, double value) { s.checked = value; }
        public void end(Shot s, double value) { s.end = value; }
        public void damage(Shot s, float value) { s.damage = value; }
        public void waterF(Shot s, double value) { s.waterF = value; }
        public void waterOpened(Shot s, double value) { s.waterOpened = value; }
        public void waterTick(Shot s, int value) { s.waterTick = value; }
        public void waterCut(Shot s, double value) { s.waterCut = value; }
        public void waterPath(Shot s, LiquidPath.Result value) { s.waterPath = value; }
        public void waterFuzed(Shot s, boolean value) { s.waterFuzed = value; }
        public void struck(Shot s, boolean value) { s.struck = value; }
        public void whizzed(Shot s, boolean value) { s.whizzed = value; }
        public void suppressed(Shot s, boolean value) { s.suppressed = value; }
        public boolean trace() { return Trace.ON; }
        public Vec3 point(double x, double y, double z) { return Vecs.at(x, y, z); }
        public Vec3 zero() { return Vecs.zero(); }
        public double x(Vec3 p) { return p.xCoord; }
        public double y(Vec3 p) { return p.yCoord; }
        public double z(Vec3 p) { return p.zCoord; }
        // the point of the tested path at t ticks. The first tick runs straight from the shooter's eyes to where the
        // bullet is after it, as the server tests it (a bend at the muzzle would cut corners the server's bullet passes)
        public Vec3 tested(Shot s, double t) {
            Vec3 e = s.eye;
            TracerFlight.tested(s.start.xCoord, s.start.yCoord, s.start.zCoord, s.v.xCoord, s.v.yCoord, s.v.zCoord, s.g, e != null,
                    e == null ? 0 : e.xCoord, e == null ? 0 : e.yCoord, e == null ? 0 : e.zCoord, t, VEC);
            return Vecs.at(VEC[0], VEC[1], VEC[2]);
        }
        public Vec3 at(Shot s, double t) { return s.at(t); }
        public boolean penetrates(BulletConfig config) { return config.doesPenetrate; }
        public boolean explosive(BulletConfig config) { return config.onImpact != null; }
        public int delay(BulletConfig config) { return config.selfDamageDelay; }
        public int maxRicochets(BulletConfig config) { return config.maxRicochetCount; }
        public boolean heavy(BulletConfig config) { return ExplosiveAmmo.heavy(config); }
        public boolean holes(BulletConfig config) { return Tracers.holes(config); }
        public double entityHit(Shot s, World level, Vec3 ra, Vec3 rb) {
            double hitEntity = Double.NaN;
            AxisAlignedBB area = box(ra, rb).expand(1.0, 1.0, 1.0);
            java.util.function.Predicate<Entity> filter = e -> e.canBeCollidedWith() && e.isEntityAlive() && e.getEntityId() != s.owner
                    && !(e instanceof IProjectile) && !(e instanceof EntityFireball);
            @SuppressWarnings("unchecked")
            List<Entity> there = level.getEntitiesWithinAABBExcludingEntity(null, area, filter::test);
            for (Entity e : ModelHits.candidates(level, null, there, area, filter)) {
                AxisAlignedBB box = e.boundingBox.expand(0.3, 0.3, 0.3);
                // a path that starts in the box does not come into it
                if (box.isVecInside(ra)) continue;
                BlockHit hit = BlockHit.clip(List.of(box), ra, rb, BlockAt.of(e.posX, e.posY, e.posZ));
                if (hit != null && !hit.miss()) {
                    double d = hit.hitVec.distanceTo(ra);
                    if (Double.isNaN(hitEntity) || d < hitEntity) hitEntity = d;
                }
            }
            return hitEntity;
        }
        public List<HitReports.Met> meet(World level, int owner, boolean self, boolean first, Vec3 a, Vec3 b) { return HitReports.meet(level, owner, self, first, a, b); }
        public double distance(HitReports.Met met) { return met.distance(); }
        public void report(int id, HitReports.Met met, double time) { HitReports.hit(id, met, time); }
        public void testedReport(int id, double time) { HitReports.tested(id, time); }
        public BlockHit clip(World level, BulletConfig config, Vec3 a, Vec3 b, java.util.function.Consumer<BlockHit> through) { return BeamLasers.clip(level, config, a, b, through); }
        public boolean miss(BlockHit hit) { return hit.miss(); }
        public Vec3 location(BlockHit hit) { return hit.hitVec; }
        public BlockAt block(BlockHit hit) { return hit.pos; }
        public BlockAt immutable(BlockAt pos) { return pos; }
        public Integer direction(BlockHit hit) { return hit.sideHit; }
        public int axis(Integer face) { return Tracers.axis(face); }
        public int nx(Integer face) { return BlockHit.stepX(face); }
        public int ny(Integer face) { return BlockHit.stepY(face); }
        public int nz(Integer face) { return BlockHit.stepZ(face); }
        public BlockHit miss(Vec3 at, Integer face, BlockAt pos) { return BlockHit.miss(at, face); }
        public BlockAt containing(Vec3 p) { return BlockAt.of(p.xCoord, p.yCoord, p.zCoord); }
        public boolean paidOnce(BlockHit hit) { return PassableClip.paidOnce(hit); }
        public boolean known(Shot s, BlockAt pos) { return s.pierced.contains(pos); }
        public void pierced(Shot s, BlockAt pos) { s.pierced.add(pos); }
        public BlockHit exit(World level, BlockHit hit, Vec3 unit) { return PassableClip.exit(level, hit, unit); }
        public float pierce(World level, BlockHit hit, BlockHit out, float damage, Shot s) { return PassableClip.pierced(level, hit, out, damage, s.config, s.penetration); }
        public void standBlock(Shot s, BlockAt pos) { Tracers.standBlock(s, pos); }
        public void hit(World level, BlockHit hit, BulletConfig config, Vec3 unit, boolean explosive) { Tracers.hit(level, hit, config, unit, explosive); }
        public void addHole(World level, BlockHit hit, BulletConfig config, Vec3 unit) { Tracers.addHole(level, hit, config, unit); }
        public void scratch(Vec3 direction) { scratch = direction; }
        public void waterHole(float value) { waterHole = value; }
        public java.lang.Iterable<Shot> bounced() { return SHOTS.bounced(); }
        public void bounce(Shot s) { SHOTS.bounce(s); }
        public Shot newBounce(Shot s, Vec3 stop, Vec3 v, double born, long left) { return new Shot(s, stop, v, born, left); }
        public Shot newWater(Shot s, Vec3 from, Vec3 v, double born, long left, double f, int skips, float damage) { return new Shot(s, from, v, born, left, f, skips, damage); }
        public BulletFx.Pass pass(int owner, Vec3 a, Vec3 b) { return BulletFx.pass(owner, a, b); }
        public boolean whizz(World level, BulletFx.Pass pass, double speed) { return BulletFx.whizz(level, pass, speed); }
        public double passDistance(BulletFx.Pass pass) { return pass.d(); }
        public boolean suppress(int owner, BulletConfig config, double d, double speed) { return Suppression.pass(owner, config, d, speed); }
        public void impact(int owner, BulletConfig config, Vec3 at, double speed) { Suppression.impact(owner, config, at, speed); }
        public void blockHit(World level, BlockHit hit, Vec3 dir, boolean explosive) { BulletFx.blockHit(level, hit, dir, explosive); }
        public boolean inside(BlockHit hit) { return hit.inside; }
        public Integer state(World level, BlockAt pos) { return WorldLog.state(level, pos); }
        public boolean panel(Integer state) { return PANELS.contains(Tracers.id(BlockStates.block(state))); }
        public boolean covers(Integer state, World level, BlockAt pos, Vec3 p) {
            for (AxisAlignedBB b : PassableClip.collision(level, pos, BlockStates.block(state)))
                if (p.xCoord >= b.minX && p.xCoord < b.maxX && p.yCoord >= b.minY && p.yCoord < b.maxY && p.zCoord >= b.minZ && p.zCoord < b.maxZ) return true;
            return false;
        }
        public void debugAgainst(BlockHit hit, BlockAt n) {
            Tracers.dbg("  no hole at {}: its face lies against {}", hit.hitVec, n);
        }
        public boolean standardRicochet(BulletConfig config) { return config.onRicochet == BulletConfig.LAMBDA_STANDARD_RICOCHET; }
        public boolean air(Integer state) { return BlockStates.block(state).getMaterial() == Material.air; }
        // 26.2 asks for the note block's hat: glass, and of it glowstone
        public boolean hat(Integer state) { return BlockStates.block(state).getMaterial() == Material.glass; }
        public boolean glowstone(Integer state) { return BlockStates.block(state) == Blocks.glowstone; }
        public boolean ricochetRule(World level, BlockHit hit, Integer state) { return BulletRules.ricochet(state); }
        public float angle(BulletConfig config) { return config.ricochetAngle; }
        public LiquidPath.Settings settings() { return LiquidPath.Settings.current(); }
        public WaterClass waterClass(BulletConfig config) { return WaterClasses.of(config); }
        public boolean fuze(BulletConfig config) { return WaterClasses.fuze(config).any(); }
        public LiquidPath.Result waterTrace(World level, Vec3 a, Vec3 b, Shot s, WaterClass cls, LiquidPath.Settings settings) {
            return WaterPath.trace(level, a, b, s.waterF, cls,
                    WaterClasses.expansion(s.config), s.waterOpened, s.waterSkips,
                    WaterTickBase.seed(s.id, s.waterSkips), settings, null);
        }
        public ArrayList<Object[]> waterEvents(Shot s) { return s.waterFx; }
        public void waterEvents(Shot s, ArrayList<Object[]> events) { s.waterFx = events; }
        public void waterFx(World level, LiquidPath.Result path) { WaterFx.tracerTick(level, path); }
        public boolean logging() { return TestLog.client; }
        public void shot(int id) { TestLog.shot(id); }
        public void logPierce(Shot s, World level, BlockHit block, BlockHit out, BlockAt pos, float left) {
            TestLog.c(s.id, "block", "block", WorldLog.block(level, pos), "pos", pos, "at", block.hitVec,
                    "material", WorldLog.material(level, block), "result", "pierce", "damage", s.damage, "left", left,
                    "path", block.hitVec.distanceTo(out.hitVec));
        }
        public void logClientHit(Shot s, HitReports.Met m) {
            TestLog.c(s.id, "client_hit", "target", m.entity().getEntityId(), "zone", m.zone(), "at", m.point());
        }
        public void logEntityEnd(Shot s, Vec3 stop) { TestLog.c(s.id, "end", "by", "entity", "at", stop); }
        public void logBlockEnd(Shot s, World level, BlockHit block, Vec3 stop) { TestLog.c(s.id, "end", "by", "block", "block", WorldLog.block(level, block.pos), "pos", block.pos, "at", stop); }
        public void logRicochet(Shot s, World level, BlockHit block) {
            TestLog.c(s.id, "ricochet", "block", WorldLog.block(level, block.pos), "pos", block.pos,
                        "material", WorldLog.material(level, block.pos), "result", "bounced", "bounce", s.ricochets + 1);
        }
        public void logThrough(Shot s, World level, BlockHit h) { TestLog.c(s.id, "through", "block", WorldLog.block(level, h.pos), "pos", h.pos, "at", h.hitVec); }
        public void logWaterEnd(Shot s) { TestLog.c(s.id, "end", "by", "water", "at", s.at(s.end)); }
        public void logStop(Shot s, World level, BlockHit hit, String why, float path) {
            BlockAt pos = hit.pos;
            TestLog.c(s.id, "block", "block", WorldLog.block(level, pos), "pos", pos, "at", hit.hitVec, "material", WorldLog.material(level, hit),
                    "result", "stop", "why", why, "damage", s.damage, "path", Float.isNaN(path) ? null : path);
        }
        public Vec3d of(Vec3 point) { return Vecs.of(point); }
        public Vec3 mc(Vec3d point) { return Vecs.mc(point); }
        public int face(BlockHit hit) { return hit.sideHit; }
    }

    // set while a ricochet's scratch is made (the bullet's direction): the hole paths lay a scratch along it instead
    private static Vec3 scratch;

    // /gunfeel holedebug: every hit and how its hole was placed, to the log ("[holedebug]")
    public static volatile boolean debugHoles;

    // a polygon with no area or a sliver: core's (FenceSeamTest calls it here)
    static boolean some(List<double[]> r) {
        return HolePieces.some(r);
    }

    private static String ms(long ns) {
        return String.format(java.util.Locale.ROOT, "%.1f", ns / 1e6);
    }

    private static String v(Vec3 p) {
        return String.format(java.util.Locale.ROOT, "(%.4f %.4f %.4f)", p.xCoord, p.yCoord, p.zCoord);
    }

    static void dbg(String fmt, Object... args) {
        if (debugHoles) GunFeel.LOGGER.info("[holedebug] " + fmt, args);
    }

    // a hole waiting to be made (HoleQueue)
    // fx: the hit's sound and particles wait for the hole (a machine: where its model is met, not its hitbox); 0 none,
    // 1 a hit, 2 an explosive round's
    private record Pending(World level, BlockHit hit, BulletConfig config, Vec3 dir, Vec3 scratch, int shot, int fx) {
    }

    private static int makingShot=-1;
    public static void impact(ImpactHolePayload packet) {
        var level=Minecraft.getMinecraft().theWorld;
        if(level==null || packet.config()<0 || packet.config()>=BulletConfig.configs.size())return;
        var config=BulletConfig.configs.get(packet.config());
        Vec3 pt = packet.point(), dir = packet.direction();
        if(!Double.isFinite(pt.xCoord+pt.yCoord+pt.zCoord+dir.xCoord*dir.xCoord+dir.yCoord*dir.yCoord+dir.zCoord*dir.zCoord))return;
        if(packet.face()<0 || packet.face()>5)return;
        var hit=new BlockHit(packet.point(),packet.face(),packet.block(),false);
        // a plain round: a hit of a bullet this client does not fly itself (NTM's old bullet, LegacyBullets), its
        // hole and its particles and sound as a tracer's hit has them
        if(!ExplosiveAmmo.heavy(config)) { hit(level,hit,config,Vecs.normalize(dir),false);return; }
        if(!holes(config))return;
        QUEUE.add(new Pending(level,hit,config,dir,null,packet.shot(),0));
    }
    static int pendingHoles() { return QUEUE.pending(); }
    // the hole frames' stand (HoleFrameStand): a hole as a bullet's, its marks from the shot's number, no particles or sound
    static void standHole(World level, BlockHit hit, BulletConfig config, Vec3 dir, int shot) {
        QUEUE.add(new Pending(level, hit, config, dir, null, shot, 0));
    }
    static int holeCount() { return HOLES.size(); }
    // dev (NpcShotSmoke): the holes on this block
    static int holesOn(BlockAt pos) {
        int n = 0;
        for (HoleDecal d : HOLES) if (pos.equals(((Hole) d.host).block())) n++;
        return n;
    }

    // whether a hit of this round leaves a hole (the rubber slug and the nuclear .50 none: NewAmmo.noHole)
    private static boolean holes(BulletConfig config) {
        return Config.bulletHoles && !NewAmmoBase.noHole(config);
    }

    private static void addHole(World level, BlockHit hit, BulletConfig config, Vec3 dir) {
        QUEUE.add(new Pending(level, hit, config, dir, scratch, TestLog.shot(), 0));
    }

    // a hit's hole and its sound and particles. On a machine (a multiblock's cell, a block a renderer draws) its hitbox
    // is not what is seen: the effects wait for the hole and go where it is made; no hole there (the bullet met the
    // hitbox where nothing is drawn), none. Elsewhere at once.
    private static void hit(World level, BlockHit hit, BulletConfig config, Vec3 dir, boolean explosive) {
        Block block = level.getBlock(hit.pos.x(), hit.pos.y(), hit.pos.z());
        boolean machine = Cells.machine(block) || !BlockQuads.model(block);
        if (holes(config) && machine) {
            QUEUE.add(new Pending(level, hit, config, dir, scratch, TestLog.shot(), explosive ? 2 : 1));
            return;
        }
        if (holes(config)) addHole(level, hit, config, dir);
        long px = Perf.start();
        BulletFx.blockHit(level, hit, dir, explosive);
        Perf.add(Perf.FX, px);
    }

    // A fragment grenade's holes (FragFx): small ones, made by the same code as a bullet's. All the holes of one burst
    // are born together, so they count as one hit against holeMax; they wait their turn in a queue of their own under
    // the same time budget as the others (HoleQueue). `fx`: the hit's particles and sound as well.
    private record FragHit(World level, BlockHit hit, Vec3 dir, BulletConfig config, long born, float scale, boolean fx) {
    }

    // the size scale and the birth time of the fragment hole being made (1 and 0: a bullet's)
    private static float fragScale = 1F;
    private static long fragBorn;

    private static long holeBorn() {
        return fragBorn != 0 ? fragBorn : GunClock.nanos();
    }

    public static long fragmentBurstTime() {
        return GunClock.nanos();
    }

    public static void fragmentHit(World level, BlockHit hit, Vec3 dir, BulletConfig config, long born, float scale, boolean fx) {
        // a flood of bursts (a stand, a crowd) does not pile up holes the budget cannot make for minutes (HoleQueue)
        if (QUEUE.takes(fx)) QUEUE.addFragment(new FragHit(level, hit, dir, config, born, scale, fx));
    }

    static int pendingFragmentHits() { return QUEUE.fragments(); }

    static void clearFragmentQueue() { QUEUE.clearFragments(); }

    // dev (FragStand): holes made so far, kept ones or not (at the limit, a new hit's holes push the oldest's out)
    static int holesMadeTotal() { return holesMade; }

    // a fragment's hole, with the fragment's size scale and birth time (QueueStaff.makeFragment)
    private static void makeFragment(FragHit f) {
        fragScale = f.scale();
        fragBorn = f.born();
        makingShot = -1;
        try {
            makeHole(f.level(), f.hit(), f.config(), f.dir());
        } finally {
            fragScale = 1F;
            fragBorn = 0;
        }
    }

    // a bullet's hole, its test log and the hit's effects where the hole was made (QueueStaff.make)
    private static void make(Pending p) {
        long ph = Perf.start();
        scratch = p.scratch();
        int before = holesMade;
        metWindow = false;
        try {
            makingShot=p.shot();
            makeHole(p.level(), p.hit(), p.config(), p.dir());
        } finally {
            makingShot=-1;
            scratch = null;
        }
        if (TestLog.client) logHole(p, holesMade != before);
        if(holesMade!=before)Wiring.checks().explosiveHole(p.config(),((Hole) HOLES.peekLast().host).size());
        if (p.fx() != 0) {
            Hole h = holesMade != before ? (Hole) HOLES.peekLast().host : null;
            if (h != null) {
                Vec3 at = h.hit() != null ? h.hit() : h.pos();
                // where the bullet went into the drawn model, flying off the hitbox's face (off the model's they
                // would stick inside the machine's box)
                BlockHit fxAt = metWindow ? new ModelSurface.GlassHit(at, p.hit().sideHit, p.hit().pos)
                        : new BlockHit(at, p.hit().sideHit, p.hit().pos, false);
                BulletFx.blockHit(p.level(), fxAt, p.dir(), p.fx() == 2);
            }
        }
        Perf.add(Perf.HOLE_MAKE, ph);
    }

    // holes made so far (the test log tells a made hole from one given up)
    private static int holesMade;
    // the last hole made went on a machine's window (MachineGlass): its sound and crumbs are glass's
    private static boolean metWindow;

    // the blast stand's bullets (BlastStand): the blocks each shot went through or stopped in, as its holes are made
    static @Nullable Map<Integer, Set<BlockAt>> standHoles;

    private static void standBlock(Shot s, BlockAt pos) {
        if (standHoles != null && s.id >= 0) standHoles.computeIfAbsent(s.id, k -> new java.util.HashSet<>()).add(pos);
    }

    private static void addMade(Hole h) {
        holesMade++;
        HOLES.addLast(decal(h));
        if (h.follow() != null) UPKEEP.following();
    }

    // the hole as core draws it (HoleDecals), this record its host
    private static HoleDecal decal(Hole h) {
        Mask m = h.mask();
        int f = h.face();
        Follow follow = h.follow();
        HoleDecal d = new HoleDecal(h.pos().xCoord, h.pos().yCoord, h.pos().zCoord, axis(f), step(f), h.turn(), h.born(),
                h.light(), h.kind(), h.size(), h.rect(), m == null ? 0 : m.u0(), m == null ? 0 : m.v0(), m == null ? 0 : m.w(), m == null ? 0 : m.h(),
                m == null ? null : m.solid(), h.plane(), h.late(), h.cull(), h.mesh(), h.front(), h.drawn(), h.machine(), follow != null, h);
        if (follow != null) d.moved(follow.x(), follow.y(), follow.z(), follow.mesh(), follow.light());
        return d;
    }

    // the test log: a hole made or given up, its style by the rules, whether it lies on a drawn board of NTM's wooden
    // trench blocks (WoodBoxes), and the holes kept on blocks and on machines against their limits
    private static void logHole(Pending p, boolean placed) {
        World level = p.level();
        BlockAt pos = p.hit().pos;
        Placed state = state(level, pos);
        Hole h = placed ? (Hole) HOLES.peekLast().host : null;
        Vec3 at = h != null ? h.pos() : p.hit().hitVec;
        Object onBoard = "-";
        long[] boards = WoodBoxes.cells(level, pos.x(), pos.y(), pos.z(), state);
        if (boards != null && h != null) {
            Vec3 in = Vecs.add(at, Vecs.scale(Vecs.normalize(p.dir()), 1.0 / 64.0)); // just inside, along the bullet
            int x = Math.clamp((int) Math.floor((in.xCoord - pos.x()) * 16), 0, 15), y = Math.clamp((int) Math.floor((in.yCoord - pos.y()) * 16), 0, 15),
                    z = Math.clamp((int) Math.floor((in.zCoord - pos.z()) * 16), 0, 15);
            onBoard = ShapeCells.cell(boards, x, y, z);
        }
        int machines = 0;
        for (HoleDecal o : HOLES) if (o.machine) machines++;
        String[] style = BulletRules.hole(state.number());
        TestLog.c(p.shot(), "hole", "block", BlockStates.state(state.number()), "pos", pos, "at", at, "placed", placed, "drawn", style[0], "how", style[1],
                "glass", glassLike(state),
                "under", h != null && under(h), "scratch", p.scratch() != null, "onBoard", onBoard, "machine", h != null && h.machine(),
                "holes", HOLES.size() - machines, "machineHoles", machines, "max", Config.holeMax, "maxMachines", Config.holeMaxMachines);
        if (Trace.ON && h != null) TestLog.c(p.shot(), "hole_made", "pos", pos, "at", h.pos(), "face", h.face(), "kind", h.kind(),
                "turn", h.turn(), "size", h.size(), "plane", h.plane(), "rect", h.rect());
    }

    // One staff and two decision objects for the render thread; game objects cross unchanged.
    private static final HoleStaff HOLE_STAFF = new HoleStaff();
    private static final HoleFaces<BlockQuad> HOLE_FACES = new HoleFaces<>(HOLE_STAFF);
    private static final HoleMaker<World, BlockAt, Placed, BlockQuad, RenderedMesh.Tri> HOLE_MAKER = new HoleMaker<>(HOLE_STAFF, HOLE_FACES);
    private static final Object[] SIDES = {0, 1, 2, 3, 4, 5};

    private static final class HoleStaff implements HoleMaker.Staff<World, BlockAt, Placed, BlockQuad, RenderedMesh.Tri> {
        public float coordinate(BlockQuad q, int corner, int axis) { return q.at[corner * 3 + axis]; }
        public float u(BlockQuad q, int corner) { return q.uv[corner * 2]; }
        public float v(BlockQuad q, int corner) { return q.uv[corner * 2 + 1]; }
        public float u0(BlockQuad q) { return q.sprite == null ? 0F : q.sprite.getMinU(); }
        public float u1(BlockQuad q) { return q.sprite == null ? 1F : q.sprite.getMaxU(); }
        public float v0(BlockQuad q) { return q.sprite == null ? 0F : q.sprite.getMinV(); }
        public float v1(BlockQuad q) { return q.sprite == null ? 1F : q.sprite.getMaxV(); }
        public int width(BlockQuad q) { return q.sprite == null ? 16 : BlockSprites.pixels(q.sprite).width(); }
        public int height(BlockQuad q) { return q.sprite == null ? 16 : BlockSprites.pixels(q.sprite).height(); }
        public boolean transparent(BlockQuad q, int x, int y) { return q.sprite != null && BlockSprites.pixels(q.sprite).transparent(x, y); }
        public boolean opaque(BlockQuad q, float u, float v) { return q.sprite == null || MeshShapes.opaque(q.sprite, u, v); }
        public boolean seeThrough(BlockQuad q) { return q.sprite != null && BlockSprites.pixels(q.sprite).seeThrough(); }
        public int axis(Object face) { return Tracers.axis((Integer) face); }
        public int step(Object face) { return Tracers.step((Integer) face); }
        public Object[] directions() { return SIDES; }
        public Object face(Object hit) { return ((BlockHit) hit).sideHit; }
        public BlockAt block(Object hit) { return ((BlockHit) hit).pos; }
        public Object location(Object hit) { return ((BlockHit) hit).hitVec; }
        public Object hit(Object point, Object face, BlockAt block, boolean inside) { return new BlockHit((Vec3) point, (Integer) face, block, inside); }
        public double coordinate(Object p, int axis) { return comp((Vec3) p, axis); }
        public Object point(double x, double y, double z) { return Vecs.at(x, y, z); }
        public Object zero() { return Vecs.zero(); }
        public int blockCoordinate(BlockAt p, int axis) {
            if (p == CURSOR) return axis == 0 ? cursorX : axis == 1 ? cursorY : cursorZ;
            return axis == 0 ? p.x() : axis == 1 ? p.y() : p.z();
        }
        public BlockAt block(int x, int y, int z) { return new BlockAt(x, y, z); }
        public BlockAt relative(BlockAt p, Object face) { return p.relative((Integer) face); }
        public Placed state(World l, BlockAt p) { return Tracers.state(l, p); }
        public boolean hitboxOnly(Placed st) { return Tracers.hitboxOnly(st); }
        public List<BlockQuad> quads(World l, BlockAt p, Map<BlockAt, List<BlockQuad>> cache, int axis) { return quadsOf(l, p, cache, axis); }
        public Object noPixels() { return NO_PIXELS; }
        public Object mask(int i, int j, int w, int h, boolean[] solid, double plane) { return new Mask(i, j, w, h, solid, plane); }
        public Object bounds(World l, BlockAt p) { return Tracers.bounds(l, p); }
        public double bound(Object box, boolean max, int axis) {
            AxisAlignedBB b = (AxisAlignedBB) box;
            return axis == 0 ? max ? b.maxX : b.minX : axis == 1 ? max ? b.maxY : b.minY : max ? b.maxZ : b.minZ;
        }
        public boolean empty(World l, BlockAt p) { return PassableClip.collision(l, p, l.getBlock(p.x(), p.y(), p.z())).isEmpty(); }
        public boolean full(Placed st, World l, BlockAt p) { return BlockStates.factsOf(st.number()).fullCollision(); }
        public boolean debug() { return debugHoles; }
        public void debugHit(World level, Object object, Object direction) {
            BlockHit hit = (BlockHit) object;
            Vec3 dir = (Vec3) direction;
            Placed hs = Tracers.state(level, hit.pos);
            Tracers.dbg("HIT {} {} face={} at={} inside={} dir={} shape={} structureCells={} hitboxOnly={}", hit.pos, hs.key(), hit.sideHit,
                    Tracers.v(hit.hitVec), hit.inside, Tracers.v(dir), PassableClip.shape(hs) != null, Structures.cells(level, hit.pos, hs) != null, Tracers.hitboxOnly(hs));
        }
        public void dbg(String format, Object... args) { Tracers.dbg(format, args); }
        public long nanoTime() { return System.nanoTime(); }
        public long born() { return holeBorn(); }
        public long[] shape(Placed st) { return PassableClip.shape(st); }
        public boolean shell(Placed st) {
            long[] shape = PassableClip.shape(st);
            return shape != null && ShapeCells.shell(shape);
        }
        // 1.7.10's machines are blocks of their own: the rules of the block are the machine's (Cells)
        public Placed ruleState(World l, BlockAt p, Placed st) { return st; }
        public boolean scorch(Object config) { return ExplosiveAmmo.scorches((BulletConfig) config); }
        public float holeScale(Object config) { return ExplosiveAmmo.holeScale((BulletConfig) config); }
        public int kind(Placed st, Object config) { return holeKind(st, (BulletConfig) config); }
        public float holeSize() { return Config.holeSize; }
        public float scorchSize() { return Config.scorchSize; }
        public float fragScale() { return fragScale; }
        public float waterHole() { return waterHole; }
        public int shot() { return makingShot; }
        public Object scratch() { return scratch; }
        public int scratchKind(Placed st) { return Decals.scratch(BulletRules.decal(st.number()).scratch()); }
        public int variant(int turn) { return withVariant(turn); }
        public int light(World l, BlockAt p) { return Tracers.light(l, p); }
        public boolean glassLike(Placed st) { return Tracers.glassLike(st); }
        public boolean translucent(Placed st) { return Tracers.translucent(st); }
        public BlockAt immutable(BlockAt p) { return p == CURSOR ? new BlockAt(cursorX, cursorY, cursorZ) : p; }
        public BlockAt offset(BlockAt p, int x, int y, int z) { return new BlockAt(p.x() + x, p.y() + y, p.z() + z); }
        public BlockAt containing(double x, double y, double z) { return BlockAt.of(x, y, z); }
        public boolean model(Placed st) { return BlockQuads.model(st.block()); }
        public Map<BlockQuad, Boolean> drawnQuads(World l, BlockAt p, Placed st) { return BlockQuads.all(l, p); }
        public MeshTex texture(BlockQuad q) { return RenderedMesh.atlasSprite(q.sprite); }
        public RenderedMesh.Tri triangle(double[] points, float[] uv, MeshTex tex) { return new RenderedMesh.Tri(points, uv, (RenderedMesh.Tex) tex, true, false, null, null); }
        public Object cell(BlockAt p) { return AxisAlignedBB.getBoundingBox(p.x(), p.y(), p.z(), p.x() + 1, p.y() + 1, p.z() + 1); }
        public Object box(Object a, Object b) { return Tracers.box((Vec3) a, (Vec3) b); }
        public Object box(double x0, double y0, double z0, double x1, double y1, double z1) { return AxisAlignedBB.getBoundingBox(x0, y0, z0, x1, y1, z1); }
        public Object inflate(Object b, double by) { return ((AxisAlignedBB) b).expand(by, by, by); }
        public Object union(Object a, Object b) { return ((AxisAlignedBB) a).func_111270_a((AxisAlignedBB) b); }
        public boolean meets(RenderedMesh.Tri t, Object box) { return t.meets((AxisAlignedBB) box); }
        public List<RenderedMesh.Tri> within(World l, Object box) { return RenderedMesh.within(l, (AxisAlignedBB) box); }
        public List<RenderedMesh.Tri> models(World l, Object around, BlockAt p, Object cell, boolean[] reaches, Set<RenderedMesh.Tri> plain) { return RenderedMesh.models(l, (AxisAlignedBB) around, p, (AxisAlignedBB) cell, reaches, plain); }
        public BlockAt triBlock(RenderedMesh.Tri t) { return t.block(); }
        public boolean anchored(RenderedMesh.Tri t) { return t.anchor() != null; }
        public Object owner(RenderedMesh.Tri t) { return t.anchor() != null ? List.of(t.anchor().be(), t.anchor().key()) : t.block() != null ? t.block() : ""; }
        public boolean moving(RenderedMesh.Tri t) { return t.moving(); }
        public boolean window(MeshTex tex) { return tex instanceof RenderedMesh.Window; }
        public boolean windows() { return MachineGlass.on(); }
        public RenderedMesh.Tri whole(RenderedMesh.Tri t) { return new RenderedMesh.Tri(t.p(), t.uv(), RenderedMesh.GLASS_TEX, t.oneSided(), t.moving(), t.anchor(), t.block()); }
        public void metWindow(boolean value) { metWindow = value; }
        public boolean metWindow() { return metWindow; }
        public Placed glass() { return new Placed(BlockStates.number(Blocks.glass, 0), 0); }
        public Object follow(RenderedMesh.Tri t, Vector3d at, float[] mesh, int light) { return new Follow(t.anchor(), at, mesh, light); }
        public String texName(MeshTex tex) { return RenderedMesh.texName((RenderedMesh.Tex) tex); }
        public String partName(RenderedMesh.Tri t) { return t.anchor() == null ? "-" : t.anchor().key().code().getSimpleName() + "#" + t.anchor().key().n(); }
        public double maskPlane(Object mask) { return ((Mask) mask).plane(); }
        public boolean[] maskSolid(Object mask) { return ((Mask) mask).solid(); }
        public void addMade(Object at, Object face, int turn, long born, int light, int kind, float size, double[] rect,
                Object mask, double plane, boolean late, boolean cull, float[] mesh, boolean front, BlockAt block, Placed state,
                boolean drawn, Object follow, Object hitAt, boolean machine, int shot) {
            Tracers.addMade(new Hole((Vec3) at, (Integer) face, turn, born, light, kind, size, rect, (Mask) mask, plane,
                    late, cull, mesh, front, block, state, shapeAt(Minecraft.getMinecraft().theWorld, block), drawn, (Follow) follow, (Vec3) hitAt,
                    machine, shot));
        }
        public void trim() { trimHoles(); }
        public String namespace(Placed st) {
            String id = Tracers.id(st.block());
            return id.substring(0, id.indexOf(':'));
        }
        public boolean air(Placed st) { return st.air(); }
        public BlockAt mutable() { return CURSOR; }
        public void set(BlockAt p, int x, int y, int z) {
            cursorX = x;
            cursorY = y;
            cursorZ = z;
        }
        public void slow(World level, BlockAt pos, long took, long renderers, long models, long hit, long pieces, long hide,
                long shade, long cells, long meshesStarted, int tris, int near, int count, int polys) {
            GunFeel.LOGGER.info("Bullet hole on {} took {} ms: renderers {}, block models {}, hit point {}, pieces {}, hidden test {}, shadow {}, cells {}, meshes {} ({} triangles, {} near, {} pieces, {} polygons)",
                    Tracers.state(level, pos).key(), took / 1_000_000L, ms(renderers), ms(models), ms(hit), ms(pieces), ms(hide), ms(shade),
                    ms(cells), ms(System.nanoTime() - meshesStarted), tris, near, count, polys);
        }
    }

    private static void makeHole(World level, BlockHit hit, BulletConfig config, Vec3 dir) {
        HOLE_MAKER.makeHole(level, hit, config, dir);
    }

    private static boolean stillDrawn(World level, Hole h) {
        float[] m = h.mesh();
        Vector3d n = new Vector3d(m[0], m[1], m[2]);
        Vector3d at = new Vector3d(h.pos().xCoord, h.pos().yCoord, h.pos().zCoord);
        for (RenderedMesh.Tri t : RenderedMesh.within(level, box(h.pos(), h.pos()).expand(0.01, 0.01, 0.01))) {
            Vector3d tn = t.normal();
            if (tn == null || Math.abs(tn.dot(n)) < 0.99) continue;
            if (Math.abs(new Vector3d(at).sub(t.corner(0)).dot(tn)) > 3e-3) continue;
            if (t.weights(at, 1e-3) != null) return true;
        }
        return false;
    }

    // at most holeMax hits' holes on blocks and holeMaxMachines hits' on what a renderer draws (NTM machines and
    // doors), each limit on its own (HoleUpkeep, HoleLimits, HoleLimitsTest)
    private static void trimHoles() {
        UPKEEP.trim();
    }

    // glass: by the block's material, as its piercing, hit sounds and decals (a copper grate is metal: its holes
    // follow its pixels instead)
    private static boolean glassLike(Placed state) {
        String drawn = BulletRules.hole(state.number())[0];
        if (drawn != null) return drawn.equals("glass");
        return BulletRules.material(state.number()).material().glass();
    }

    // a block drawn with the translucent terrain (glass): its holes are drawn after it
    private static final Map<Block, Boolean> TRANSLUCENT = new java.util.IdentityHashMap<>();

    private static boolean translucent(Placed state) {
        return TRANSLUCENT.computeIfAbsent(state.block(), b -> BlockQuads.model(b) && b.canRenderInPass(1));
    }

    private static final Mask NO_PIXELS = new Mask(0, 0, 0, 0, new boolean[0], Double.NaN);
    // a "hole ... hitbox" bullet rule (the mod's: glass): the hole follows only the hitbox, not the see-through pixels
    private static boolean hitboxOnly(Placed state) {
        return "hitbox".equals(BulletRules.hole(state.number())[1]);
    }

    // The block's faces along the axis that are drawn (a face hidden by its neighbour, such as the end of iron bars
    // joined to more bars, is left out); none for a block not drawn into the chunk.
    private static List<BlockQuad> quadsOf(World level, BlockAt pos, Map<BlockAt, List<BlockQuad>> cache, int axis) {
        return cache.computeIfAbsent(pos, at -> {
            List<BlockQuad> out = new ArrayList<>();
            for (BlockQuad q : BlockQuads.shown(level, at)) if (q.axis() == axis) out.add(q);
            return out;
        });
    }

    private static TracerRibbons ribbons;

    private static TracerRibbons ribbons() {
        if (ribbons == null) ribbons = new TracerRibbons(RenderFrame1710.PORT, new TracerRibbons.Host() {
            public float width() { return Config.tracerWidth; }
            public long start() { return Perf.start(); }
            public void drawn(int count, long started) {
                Wiring.checks().tracersDrawn(count);
                Perf.add(Perf.TRACERS, started);
            }
            public void overflow() {
                GunFeel.LOGGER.warn("All 256 tracer Part slots are busy; skipping tracer submission");
            }
        });
        return ribbons;
    }

    // a late hole on a block of the translucent terrain: drawn under the glass as well (HolePasses)
    private static boolean under(Hole h) {
        return h.late() && h.block() != null && translucent(h.state());
    }

    // the drawing of the holes: core's (HoleDecals), through the render port, once before the first frame drawn
    private static boolean decalsReady;

    private static void decals() {
        if (decalsReady) return;
        decalsReady = true;
        HoleDecals.init(CoreServices.load(RenderPort.class, RenderPort.MISSING), new HoleDecals.Host() {
            @Override
            public boolean under(HoleDecal d) {
                return Tracers.under((Hole) d.host);
            }

            @Override
            public void batchDrawn() {
                Wiring.checks().holesDrawn();
            }

            @Override
            public boolean wantProbe() {
                return Wiring.checks().holePixelProbe();
            }

            @Override
            public void probe(Runnable reference, Runnable cached) {
                Wiring.checks().holeProbe(reference, cached);
            }
        });
    }

    private static double comp(Vec3 v, int axis) {
        return axis == 0 ? v.xCoord : axis == 1 ? v.yCoord : v.zCoord;
    }

    // a side's axis (0 x, 1 y, 2 z) and which way along it
    private static int axis(int face) {
        return face < 2 ? 1 : face < 4 ? 2 : 0;
    }

    private static int step(int face) {
        return (face & 1) == 0 ? -1 : 1;
    }

    private static AxisAlignedBB box(Vec3 a, Vec3 b) {
        return AxisAlignedBB.getBoundingBox(Math.min(a.xCoord, b.xCoord), Math.min(a.yCoord, b.yCoord), Math.min(a.zCoord, b.zCoord),
                Math.max(a.xCoord, b.xCoord), Math.max(a.yCoord, b.yCoord), Math.max(a.zCoord, b.zCoord));
    }

    private static AxisAlignedBB bounds(World level, BlockAt pos) {
        AxisAlignedBB all = null;
        for (AxisAlignedBB b : PassableClip.collision(level, pos, level.getBlock(pos.x(), pos.y(), pos.z()))) all = all == null ? b : all.func_111270_a(b);
        return all == null ? AxisAlignedBB.getBoundingBox(pos.x(), pos.y(), pos.z(), pos.x() + 1, pos.y() + 1, pos.z() + 1) : all;
    }
}
