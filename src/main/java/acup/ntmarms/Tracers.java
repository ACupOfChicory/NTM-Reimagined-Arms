package acup.ntmarms;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import acup.ntmarms.HolePieces.Group;
import acup.ntmarms.HolePieces.Piece;

import static acup.ntmarms.HolePieces.addPoly;
import static acup.ntmarms.HolePieces.cellShown;
import static acup.ntmarms.HolePieces.centroid;
import static acup.ntmarms.HolePieces.clip;
import static acup.ntmarms.HolePieces.connectedPieces;
import static acup.ntmarms.HolePieces.lerp;
import static acup.ntmarms.HolePieces.overSolid;
import static acup.ntmarms.HolePieces.square;
import static acup.ntmarms.HolePieces.texels;
import static acup.ntmarms.HoleShade.backed;
import static acup.ntmarms.HoleShade.blastPoints;
import static acup.ntmarms.HoleShade.hidden;
import static acup.ntmarms.HoleShade.hiddenBy;
import static acup.ntmarms.HoleShade.oneSidedFaces;
import static acup.ntmarms.HoleShade.shade;

import com.hbm.client.render.BulletMK4Renderer;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
//? if >=26 {
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
//?}
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client: TaCZ-like bullets. The server announces every NTM bullet (ShotPayload); here it gets a thin tracer in the
// colours of its NTM tracer, flown along the same path through the client's world (from the muzzle for the player's
// own shots), and a bullet hole where it hits a block. NTM's own wide ribbon is then not drawn for those bullets.
public final class Tracers {
    // a hole's texture (kind): one of Decals' (holes by style, a ricochet's scratch, the scorch mark left by bullets
    // that do something on impact), picked by the hit block's decal rule. A scratch lies along the texture's u, at any
    // angle (turn = SCRATCH_TURN + degrees)
    // A hole's variant (its cell on its style's texture, Decals.cell) rides in the turn's bits from VARIANT_SHIFT up
    private static final int KINDS = HoleDecals.KINDS, SCRATCH_TURN = HoleDecals.SCRATCH_TURN, VARIANT_SHIFT = HoleDecals.VARIANT_SHIFT,
            TURN_MASK = HoleDecals.TURN_MASK;

    // the texture for a hole on this block: its scorch for explosive and incendiary rounds, else a hole of its style
    private static int holeKind(BlockState state, BulletConfig config) {
        Decals.Set set = BulletRules.decal(state);
        return ExplosiveAmmo.scorches(config) ? Decals.scorch(set.scorch()) : Decals.hole(set.hole());
    }
    private Tracers() {
    }

    // the flight state and what a later piece carries on: core's (TracerShotState); here its points, round and colours
    static final class Shot extends TracerShotState<BlockPos> implements TracerFlight.Flown<ClientLevel> {
        final BulletConfig config;
        final Vec3 start;
        final Vec3 v;
        final int dark, light;
        final boolean drawn; // false: NTM draws the round (a 240 mm shell), the path only leaves its holes
        Vec3 muzzleOffset = Vec3.ZERO;
        Vec3 eye; // the shooter's eyes when the bullet starts near them: its first test starts there
        Vec3 stopPoint;
        private final Vector3d position = new Vector3d(), tailPosition = new Vector3d();
        // where water cuts this piece a new piece goes on from there (slower or turned)
        Shot waterNext;
        // its water events for the effects, each with the tick it happens at, handed over as the head passes it
        java.util.ArrayList<Object[]> waterFx;

        Shot(ShotPayload p, BulletConfig config, int[] colors, double born) {
            super(p.id(), p.owner(), p.gravity(), TracerFlight.speed(p.vx(), p.vy(), p.vz()), p.life(), p.damage(), born);
            this.config = config;
            this.start = new Vec3(p.x(), p.y(), p.z());
            this.v = new Vec3(p.vx(), p.vy(), p.vz());
            this.drawn = colors != UNDRAWN;
            this.dark = colors[0];
            this.light = colors[1];
        }

        // the same bullet bounced off a block: from there on with the mirrored velocity, `born` = the moment it bounced
        Shot(Shot from, Vec3 start, Vec3 v, double born, long lifeTicks) {
            super(from, TracerFlight.speed(v.x, v.y, v.z), born, lifeTicks);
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
            super(from, TracerFlight.speed(v.x, v.y, v.z), born, lifeTicks, f, skips, damage);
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
        public void step(ClientLevel level, double t) {
            try {
                flyStep(this, level, t);
            } finally {
                waterHole = 1F; // not left on the next shot's holes when a step throws
            }
        }

        // the same bullet going on from a block its piece had stopped at, by the server's word
        Shot(Shot from, Vec3 start, double born, long lifeTicks, BulletStopPayload.On on) {
            super(from, TracerFlight.speed(on.v().x, on.v().y, on.v().z), born, lifeTicks, on.damage(), on.ricochets(), on.through());
            this.config = from.config;
            this.start = start;
            this.v = on.v();
            this.drawn = from.drawn;
            this.dark = from.dark;
            this.light = from.light;
        }

        // where the bullet is after t ticks (as the server moves it), plus the muzzle offset fading out
        Vec3 at(double t) {
            if (stopPoint != null && t >= confirmedEnd - 1e-8) return stopPoint;
            at(t, position);
            return new Vec3(position.x, position.y, position.z);
        }

        private Vector3d at(double t, Vector3d out) {
            if (stopPoint != null && t >= confirmedEnd - 1e-8) return out.set(stopPoint.x, stopPoint.y, stopPoint.z);
            return TracerGeometry.at(out, start.x, start.y, start.z, v.x, v.y, v.z, g, speed,
                    muzzleOffset.x, muzzleOffset.y, muzzleOffset.z, t);
        }

        void ribbon(TracerRibbons.Batch batch, double head, double tail, Vec3 cam, float pixel) {
            at(head, position);
            at(tail, tailPosition);
            batch.add(position.x, position.y, position.z, tailPosition.x, tailPosition.y, tailPosition.z,
                    cam.x, cam.y, cam.z, light, dark, pixel);
        }
    }

    // rect = the area of the face the hole may cover, {uMin, uMax, vMin, vMax} on the face's two axes
    // mask = which 1/16-block cells of the face show the block's pixels (null = all): cells mask.w x mask.h from
    // cell (u0, v0) on the face's two axes, in 1/16 blocks
    private record Hole(Vec3 pos, Direction face, int turn, long born, int light, int kind, float size, double[] rect, Mask mask, double plane, boolean late, boolean cull,
            float[] mesh, boolean front, BlockPos block, BlockState state, boolean drawn, Follow follow, Vec3 hit, boolean machine,int shot) {
        // drawn as its HoleDecal (in HoleDecals.HOLES, this record its host)
    }

    // a new mark's turn with a random variant in it
    private static int withVariant(int turn) {
        return turn | Decals.variant(Rng.shot(makingShot).nextDouble()) << VARIANT_SHIFT;
    }

    // A hole on a part a renderer moves (a door's leaf, a press head): core's (PartFollow); here the block entity's
    // block, the part's pose as RenderedMesh keeps it and the light
    private static final class Follow extends PartFollow<ClientLevel, RenderedMesh.PartKey, RenderedMesh.PartPose> {
        final BlockPos be;

        Follow(RenderedMesh.Anchor a, Vector3d world, float[] mesh, int light) {
            super(a.be(), a.be().getX(), a.be().getY(), a.be().getZ(), a.key(), a.pose(), world.x, world.y, world.z, mesh, light);
            be = a.be();
        }

        @Override
        protected org.joml.Matrix4fc matrix(RenderedMesh.PartPose pose) {
            return pose.pose();
        }

        @Override
        protected float[][] planes(RenderedMesh.PartPose pose) {
            return pose.planes();
        }

        @Override
        protected int light(ClientLevel level, double x, double y, double z) {
            //? if >=26 {
            return LightCoordsUtil.getLightCoords(level, BlockPos.containing(x, y, z));
            //?} else {
            /*return LightCoordsUtil.getLightColor(level, BlockPos.containing(x, y, z));
            *///?}
        }
    }

    // the holes' upkeep each frame (gone by age, by the limits, with their block or what drew them; on moving parts
    // put where their part is): core's (HoleUpkeep)
    private static final HoleUpkeep<ClientLevel> UPKEEP = new HoleUpkeep<>(new HoleUpkeep.Staff<>() {
        public ClientLevel level() { return Minecraft.getInstance().level; }
        public boolean blockChanged(ClientLevel lvl, Object host) {
            Hole h = (Hole) host;
            BlockState st = lvl.getBlockState(h.block());
            if (st == h.state()) return false;
            if (st.getBlock() != h.state().getBlock()) return true;
            // on a moving part: it goes with the part, not with the block's shape (a door's open state)
            if (h.follow() != null) return false;
            return net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(st.getShape(lvl, h.block()), h.state().getShape(lvl, h.block()),
                    net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME);
        }
        public boolean undrawn(ClientLevel lvl, Object host) {
            Hole h = (Hole) host;
            return h.drawn() && h.follow() == null && !stillDrawn(lvl, h);
        }
        public int follow(ClientLevel level, HoleDecal d, long now) {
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

    // plane = where on the face's axis the block's pixels are (NaN = the hit point's)
    private record Mask(int u0, int v0, int w, int h, boolean[] solid, double plane) {
    }

    // the shots in flight, the server's stops and each frame's pass over them: core's (TracerShots); the holes waiting
    // to be made: core's (HoleQueue)
    private static final HoleQueue<ClientLevel, Pending, FragHit> QUEUE = new HoleQueue<>(new QueueStaff());
    private static final TracerShots<ClientLevel, Shot, Vec3, Pending> SHOTS = new TracerShots<>(new ShotsStaff(), QUEUE);

    public static void stop(BulletStopPayload packet) {
        if (packet.on() == null) SHOTS.stop(packet.shot(), packet.age(), packet.point());
        else if (Double.isFinite(packet.on().v().lengthSqr())) SHOTS.goOn(packet.shot(), packet.age(), packet.point(), packet.on());
    }

    // the frame's ribbons, camera and pixel while SHOTS.frame asks for ribbons (the render thread's)
    private static TracerRibbons.Batch frameStreaks;
    private static Vec3 frameCam;
    private static float framePixel;

    private static final class ShotsStaff implements TracerShots.Staff<ClientLevel, Shot, Vec3, Pending> {
        public int id(Shot s) { return s.id; }
        public double born(Shot s) { return s.born; }
        public double rootBorn(Shot s) { return s.rootBorn; }
        public double checked(Shot s) { return s.checked; }
        public double end(Shot s) { return s.end; }
        public long lifeTicks(Shot s) { return s.lifeTicks; }
        public double speed(Shot s) { return s.speed; }
        public boolean drawn(Shot s) { return s.drawn; }
        public Vec3 v(Shot s) { return s.v; }
        public java.util.ArrayList<Object[]> waterEvents(Shot s) { return s.waterFx; }
        public void end(Shot s, double value) { s.end = value; }
        public void confirmedEnd(Shot s, double value) { s.confirmedEnd = value; }
        public void stopPoint(Shot s, Vec3 point) { s.stopPoint = point; }
        public void struck(Shot s, boolean value) { s.struck = value; }
        public void gone(Shot s) { s.gone = true; }
        public double x(Vec3 p) { return p.x; }
        public double y(Vec3 p) { return p.y; }
        public double z(Vec3 p) { return p.z; }
        public int shot(Pending p) { return p.shot(); }
        public Vec3 at(Pending p) { return p.hit().getLocation(); }
        public int holeShot(Object host) { return ((Hole) host).shot(); }
        public Vec3 holeAt(Object host) { Hole h = (Hole) host; return h.hit() == null ? h.pos() : h.hit(); }
        public void fly(Shot s, ClientLevel level, double t) {
            long pf = Perf.start();
            Tracers.fly(s, level, t);
            Perf.add(Perf.FLY, pf);
        }
        public void waterEvent(ClientLevel level, Shot s, Object event) {
            acup.ntmarms.water.WaterFx.tracerEvent(level, (acup.ntmarms.water.LiquidEvents.Hit) event, s.config);
        }
        public void segment(double t, boolean expired) { Wiring.checks().tracerSegment(t, expired); }
        public void lifeEnded(Shot s) {
            if (TestLog.client) TestLog.c(s.id, "end", "by", "life", "at", s.at(s.lifeTicks));
            if (s.reports) HitReports.tested(s.id, Double.POSITIVE_INFINITY);
        }
        public void flying(ClientLevel level, Shot s, double head) {
            Vec3 at = s.at(head);
            double wf = s.waterPath != null ? s.waterPath.fAt(Vecs.of(at)) : s.waterF;
            Vec3 vel = new Vec3(s.v.x, TracerFlight.vy(s.v.y, s.g, head), s.v.z);
            double k = s.waterF > 0 ? wf / s.waterF : 1;
            acup.ntmarms.water.SunkBullets.flying(level, s.config, at, vel, wf, vel.length() * k);
        }
        public boolean tracers() { return Config.tracers; }
        public void ribbon(Shot s, double head, double tail) { s.ribbon(frameStreaks, head, tail, frameCam, framePixel); }
        public void strike(Shot s) { Tracers.strike(s); }
        public Shot goesOn(Shot piece, Vec3 point, double born, long left, Object on) { return new Shot(piece, point, born, left, (BulletStopPayload.On) on); }
    }

    private static final class QueueStaff implements HoleQueue.Staff<ClientLevel, Pending, FragHit> {
        public long nanos() { return GunClock.nanos(); }
        public boolean holes() { return Config.bulletHoles; }
        public ClientLevel level(Pending p) { return p.level(); }
        public ClientLevel fragmentLevel(FragHit f) { return f.level(); }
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
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return FLIGHT_CLOCK.current();
        //? if >=26 {
        return Wiring.checks().flightTime(FLIGHT_CLOCK.sample(FlightTicks.CLIENT.now(),
                mc.getDeltaTracker().getGameTimeDeltaPartialTick(!mc.level.tickRateManager().isFrozen())));
        //?} else {
        /*return Wiring.checks().flightTime(FLIGHT_CLOCK.sample(FlightTicks.CLIENT.now(),
                mc.getTimer().getGameTimeDeltaPartialTick(!mc.level.tickRateManager().isFrozen())));
        *///?}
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

    // muzzle of the gun in the player's hands, in view space, as last drawn (MixinItemRenderWeaponBase)
    private static final Vector3f MUZZLE = new Vector3f();
    private static long muzzleTime;

    // NTM draws the gun with pose = (model view)^-1 * gun, so the pose alone is in world axes; times the model view
    // set while the hands are drawn it is in view space, where the hands' projection applies. The hands are drawn
    // with their own field of view (70, or NTM's model FOV), the world with the player's (zoomed while aiming): the
    // muzzle is moved to where it shows on screen in the world's view.
    public static void muzzle(PoseStack pose) {
        MUZZLE.set(view(pose));
        muzzleTime = GunClock.nanos();
    }

    // the pose's origin while the hands are drawn, in the world's view space (see muzzle)
    public static Vector3f view(PoseStack pose) {
        Vector3f p = pose.last().pose().transformPosition(0F, 0F, 0F, new Vector3f());
        Matrix4f view = new Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewStack());
        view.transformPosition(p);
        //? if >=26 {
        Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        // (1 outside the fields' range: x * 1F is x, bit for bit)
        float k = TracerGeometry.fovScale(camera.getFov(), hudFov(camera));
        //?} else {
        /*Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        // (1 outside the fields' range: x * 1F is x, bit for bit)
        float k = TracerGeometry.fovScale(worldFov(), hudFov(camera));
        *///?}
        p.x *= k;
        p.y *= k;
        return p;
    }

    private static java.lang.reflect.Field hudFovField;
    private static boolean hudFovMissing;

    //? if <26 {
    /*// 1.21.1: the camera keeps no field of view; GameRenderer.getFov gives the world's (with the setting) and the
    // hands' (without it: 70 and the same modifiers), at the hands' partial tick, as GunAtWall takes them
    public static float worldFov() {
        return fov(true);
    }

    private static float fov(boolean world) {
        Minecraft mc = Minecraft.getInstance();
        var gr = (acup.ntmarms.mixin.mc.GameRendererAccess) mc.gameRenderer;
        return (float) gr.ntmarms$fov(mc.gameRenderer.getMainCamera(), NtmClient.partial(), world);
    }
    *///?}

    public static float hudFov(Camera camera) {
        //? if <26 {
        /*if (camera != null) return fov(false);
        *///?}
        if (hudFovMissing) return 70F;
        try {
            if (hudFovField == null) {
                hudFovField = Camera.class.getDeclaredField("hudFov");
                hudFovField.setAccessible(true);
            }
            return hudFovField.getFloat(camera);
        } catch (ReflectiveOperationException | RuntimeException e) {
            hudFovMissing = true;
            NtmArms.LOGGER.warn("No Camera.hudFov, tracers assume 70", e);
            return 70F;
        }
    }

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

    // the muzzle of the gun in this player's hands, in the world, while it is drawn in first person (in the last half
    // second), or null
    public static @org.jspecify.annotations.Nullable Vec3 drawnMuzzle() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || GunClock.nanos() - muzzleTime >= 500_000_000L || !mc.options.getCameraType().isFirstPerson()) return null;
        return inWorld(MUZZLE);
    }

    // a point of the world's view space (view) in the world
    public static Vec3 inWorld(Vector3f view) {
        //? if >=26 {
        Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        Vector3f w = camera.rotation().transform(new Vector3f(view));
        return camera.position().add(w.x, w.y, w.z);
        //?} else {
        /*Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vector3f w = camera.rotation().transform(new Vector3f(view));
        return camera.getPosition().add(w.x, w.y, w.z);
        *///?}
    }

    // true when this bullet type's tracer is drawn here instead of by NTM
    public static boolean replaces(BulletConfig config) {
        return CHOICE.replaces(serverAnnounces, Config.tracers, config);
    }

    @SuppressWarnings("unchecked")
    private static int[] colors(BulletConfig config) {
        int[] c = COLORS.get(config);
        if (c != null) return c;
        c = NONE;
        try {
            Field f = BulletMK4Renderer.class.getDeclaredField("RENDERERS");
            f.setAccessible(true);
            Map<BulletConfig, BulletMK4Renderer.Tracer> renderers = (Map<BulletConfig, BulletMK4Renderer.Tracer>) f.get(null);
            BulletMK4Renderer.Tracer tracer = renderers.get(config);
            // a round of the mod's (a config NTM did not make, so none of its own): its lookalike's, NTM's too (drawn by
            // NTM with ours off)
            BulletConfig like = acup.ntmarms.ammo.NewAmmo.lookalike(config);
            if (tracer == null && like != config && (tracer = renderers.get(like)) != null) BulletMK4Renderer.setRenderer(config, tracer);
            if (tracer != null) {
                BulletMK4Renderer.State state = new BulletMK4Renderer.State();
                state.config = config;
                state.length = 1.0;
                probed = null;
                probing = true;
                try {
                    tracer.draw(state, new PoseStack(), null);
                } finally {
                    probing = false;
                }
                if (probed != null) c = probed;
            }
        } catch (Throwable e) {
            // a tracer that draws something else: leave it to NTM
        }
        COLORS.put(config, c);
        return c;
    }

    public static void handle(ShotPayload p, IPayloadContext context) {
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
        Minecraft mc = Minecraft.getInstance();
        // the player's own shot leaves the muzzle drawn in their hands
        Vec3 muzzle = mc.player != null && p.owner() == mc.player.getId() ? drawnMuzzle() : null;
        if (muzzle != null) {
            s.muzzleOffset = muzzle.subtract(s.start);
            if (TracerFlight.farMuzzle(s.muzzleOffset.x, s.muzzleOffset.y, s.muzzleOffset.z)) s.muzzleOffset = Vec3.ZERO;
            if (NtmArms.LOGGER.isDebugEnabled()) {
                //? if >=26 {
                Camera camera = mc.gameRenderer.mainCamera();
                // both points in view space (x right, y up, -z forward), for debug.log
                Vector3f st = new Vector3f((float) (s.start.x - camera.position().x), (float) (s.start.y - camera.position().y), (float) (s.start.z - camera.position().z));
                camera.rotation().conjugate(new org.joml.Quaternionf()).transform(st);
                NtmArms.LOGGER.debug("tracer muzzle view {} start view {} fov {} hud {} offset {}", MUZZLE, st, camera.getFov(), hudFov(camera), s.muzzleOffset);
                //?} else {
                /*Camera camera = mc.gameRenderer.getMainCamera();
                // both points in view space (x right, y up, -z forward), for debug.log
                Vector3f st = new Vector3f((float) (s.start.x - camera.getPosition().x), (float) (s.start.y - camera.getPosition().y), (float) (s.start.z - camera.getPosition().z));
                camera.rotation().conjugate(new org.joml.Quaternionf()).transform(st);
                NtmArms.LOGGER.debug("tracer muzzle view {} start view {} fov {} hud {} offset {}", MUZZLE, st, worldFov(), hudFov(camera), s.muzzleOffset);
                *///?}
            }
        }
        acup.ntmarms.water.WaterFx.traced(p.id());
        // under water: a gas bubble at the muzzle, no flash
        if (mc.level != null) acup.ntmarms.water.WaterFx.fired(mc.level, s.start.add(s.muzzleOffset), s.v, config);
        // fired from a gun (not spawned somewhere else): the path is tested from the shooter's eyes, as on the
        // server, so a wall right in front of the muzzle still gets its hole
        // the server's own start point (its eyes; this client's eyes of the shooter may be off by centimetres, enough to
        // clip a corner the server's bullet misses)
        if (!Double.isNaN(p.ex())) s.eye = new Vec3(p.ex(), p.ey(), p.ez());
        if (TestLog.client) {
            boolean own = mc.player != null && p.owner() == mc.player.getId();
            if (own) {
                var pl = mc.player;
                var mv = pl.getDeltaMovement();
                TestLog.c(s.id, "fire", "ammo", p.config(), "own", true, "at", s.start, "v", s.v, "damage", p.damage(),
                        "gun", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(pl.getMainHandItem().getItem()),
                        "sneak", pl.isCrouching(), "crawl", pl.isVisuallyCrawling(), "sprint", pl.isSprinting(), "ground", pl.onGround(),
                        "speed", Math.sqrt(mv.x * mv.x + mv.z * mv.z), "pitch", pl.getXRot());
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

    // /ntmarms clearholes: every hole, scratch and scorch mark in this world, and the ones still to be made; how many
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

    //? if >=26 {
    public static void submit(SubmitCustomGeometryEvent event) {
        if (ribbons != null) ribbons.beginFrame(RenderPort26.frameNumber());
    //?} else {
    /*// 1.21.1: at AFTER_BLOCK_ENTITIES (RenderPort1211's SUBMIT), the camera given
    public static void submit(Vec3 cam) {
        if (ribbons != null) ribbons.beginFrame(RenderPort1211.frameNumber());
    *///?}
        if(HoleBenchMetrics.ENABLED) Wiring.checks().holeBenchMode();
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        //? if >=26 {
        Vec3 cam = event.getLevelRenderState().cameraRenderState.pos;
        //?}
        long now = GunClock.nanos();
        // a frame's worth of flight, so a fast bullet's tracer does not break into dashes
        double tickNow = flightTime();
        double frameTicks = TracerGeometry.frameTicks(tickNow, lastFrame);
        lastFrame = tickNow;
        // one screen pixel at one block away, for the tracer's least width
        Minecraft m = Minecraft.getInstance();
        float pixel = TracerGeometry.pixel(m.options.fov().get(), m.getWindow().getHeight());
        TracerRibbons.Batch streaks = ribbons().begin();
        frameStreaks = streaks;
        frameCam = cam;
        framePixel = pixel;
        try {
            SHOTS.frame(level, tickNow, frameTicks, Config.tracerLength, streaks != null);
        } finally {
            frameStreaks = null;
            frameCam = null;
        }
        //? if >=26 {
        if (streaks != null) RenderPort26.submitAt(event, cam, now, acup.ntmarms.host.render.Intent.QUEUE, streaks);
        //?} else {
        /*if (streaks != null) RenderPort1211.submitAt(cam, now, acup.ntmarms.host.render.Intent.QUEUE, streaks);
        *///?}
        QUEUE.make(Minecraft.getInstance().level);
        long pd = Perf.start();
        //? if >=26 {
        holes(event, cam, now);
        //?} else {
        /*holes(cam, now);
        *///?}
        Perf.add(Perf.HOLE_DRAW, pd);
        Perf.frame(SHOTS.size(), HOLES.size());
    }

    // scratch for TracerFlight's points, read at once into a Vec3 (the render thread's)
    private static final double[] VEC = new double[3];

    // test the bullet's path up to t ticks against blocks and entities; stops it at the first thing it meets. A tick
    // at a time, as the server moves it: water changes the speed only at a tick's end (a slow frame spans several)
    private static void fly(Shot s, ClientLevel level, double t) {
        TracerFlight.fly(s, level, t);
    }

    private static void flyStep(Shot s, ClientLevel level, double t) {
        STEPS.flyStep(s, level, t);
    }

    private static void strike(Shot s) {
        STEPS.strike(s);
    }

    // a hole's size behind water, × (0.5 + 0.5·f) where it is (the hole code reads it while fly makes one)
    private static float waterHole = 1F;

    // NTM's steel panels: the only blocks the two rules below hold for (any other pair keeps its holes between them:
    // a grate against a scaffold, glass against glass)
    private static final java.util.Set<String> PANELS = java.util.Set.of("hbm:steel_corner", "hbm:steel_wall");

    private static final TracerSteps<ClientLevel, Shot, BlockHitResult, Vec3, BulletConfig, BlockPos, Direction, BlockState, HitReports.Met, BulletFx.Pass> STEPS = new TracerSteps<>(new FlightStaff());

    private static final class FlightStaff implements TracerSteps.Staff<ClientLevel, Shot, BlockHitResult, Vec3, BulletConfig, BlockPos, Direction, BlockState, HitReports.Met, BulletFx.Pass> {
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
        public acup.ntmarms.water.LiquidPath.Result waterPath(Shot s) { return s.waterPath; }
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
        public void waterPath(Shot s, acup.ntmarms.water.LiquidPath.Result value) { s.waterPath = value; }
        public void waterFuzed(Shot s, boolean value) { s.waterFuzed = value; }
        public void struck(Shot s, boolean value) { s.struck = value; }
        public void whizzed(Shot s, boolean value) { s.whizzed = value; }
        public void suppressed(Shot s, boolean value) { s.suppressed = value; }
        public boolean trace() { return Trace.ON; }
        public Vec3 point(double x, double y, double z) { return new Vec3(x, y, z); }
        public Vec3 zero() { return Vec3.ZERO; }
        public double x(Vec3 p) { return p.x; }
        public double y(Vec3 p) { return p.y; }
        public double z(Vec3 p) { return p.z; }
        // the point of the tested path at t ticks. The first tick runs straight from the shooter's eyes to where the
        // bullet is after it, as the server tests it (a bend at the muzzle would cut corners the server's bullet passes)
        public Vec3 tested(Shot s, double t) {
            Vec3 e = s.eye;
            TracerFlight.tested(s.start.x, s.start.y, s.start.z, s.v.x, s.v.y, s.v.z, s.g, e != null,
                    e == null ? 0 : e.x, e == null ? 0 : e.y, e == null ? 0 : e.z, t, VEC);
            return new Vec3(VEC[0], VEC[1], VEC[2]);
        }
        public Vec3 at(Shot s, double t) { return s.at(t); }
        public boolean penetrates(BulletConfig config) { return config.doesPenetrate; }
        public boolean explosive(BulletConfig config) { return config.onImpact != null; }
        public int delay(BulletConfig config) { return config.selfDamageDelay; }
        public int maxRicochets(BulletConfig config) { return config.maxRicochetCount; }
        public boolean heavy(BulletConfig config) { return ExplosiveAmmo.heavy(config); }
        public boolean holes(BulletConfig config) { return Tracers.holes(config); }
        public double entityHit(Shot s, ClientLevel level, Vec3 ra, Vec3 rb) {
            double hitEntity = Double.NaN;
            AABB area = new AABB(ra, rb).inflate(1.0);
            java.util.function.Predicate<Entity> filter = e -> e.isPickable() && e.isAlive() && e.getId() != s.owner && !(e instanceof net.minecraft.world.entity.projectile.Projectile);
            for (Entity e : ModelHits.candidates(level, null, level.getEntities((Entity) null, area, filter), area, filter)) {
                var hit = e.getBoundingBox().inflate(0.3).clip(ra, rb);
                if (hit.isPresent()) {
                    double d = hit.get().distanceTo(ra);
                    if (Double.isNaN(hitEntity) || d < hitEntity) hitEntity = d;
                }
            }
            return hitEntity;
        }
        public java.util.List<HitReports.Met> meet(ClientLevel level, int owner, boolean self, boolean first, Vec3 a, Vec3 b) { return HitReports.meet(level, owner, self, first, a, b); }
        public double distance(HitReports.Met met) { return met.distance(); }
        public void report(int id, HitReports.Met met, double time) { HitReports.hit(id, met, time); }
        public void testedReport(int id, double time) { HitReports.tested(id, time); }
        public BlockHitResult clip(ClientLevel level, BulletConfig config, Vec3 a, Vec3 b, java.util.function.Consumer<BlockHitResult> through) { return BeamLasers.clip(level, config, a, b, through); }
        public boolean miss(BlockHitResult hit) { return hit.getType() == HitResult.Type.MISS; }
        public Vec3 location(BlockHitResult hit) { return hit.getLocation(); }
        public BlockPos block(BlockHitResult hit) { return hit.getBlockPos(); }
        public BlockPos immutable(BlockPos pos) { return pos.immutable(); }
        public Direction direction(BlockHitResult hit) { return hit.getDirection(); }
        public int axis(Direction face) { return face.getAxis().ordinal(); }
        public int nx(Direction face) { return face.getStepX(); }
        public int ny(Direction face) { return face.getStepY(); }
        public int nz(Direction face) { return face.getStepZ(); }
        public BlockHitResult miss(Vec3 at, Direction face, BlockPos pos) { return BlockHitResult.miss(at, face, pos); }
        public BlockPos containing(Vec3 p) { return BlockPos.containing(p); }
        public boolean paidOnce(BlockHitResult hit) { return PassableClip.paidOnce(hit); }
        public boolean known(Shot s, BlockPos pos) { return s.pierced.contains(pos); }
        public void pierced(Shot s, BlockPos pos) { s.pierced.add(pos); }
        public BlockHitResult exit(ClientLevel level, BlockHitResult hit, Vec3 unit) { return PassableClip.exit(level, hit, unit); }
        public float pierce(ClientLevel level, BlockHitResult hit, BlockHitResult out, float damage, Shot s) { return PassableClip.pierced(level, hit, out, damage, s.config, s.penetration); }
        public void standBlock(Shot s, BlockPos pos) { Tracers.standBlock(s, pos); }
        public void hit(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 unit, boolean explosive) { Tracers.hit(level, hit, config, unit, explosive); }
        public void addHole(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 unit) { Tracers.addHole(level, hit, config, unit); }
        public void scratch(Vec3 direction) { scratch = direction; }
        public void waterHole(float value) { waterHole = value; }
        public java.lang.Iterable<Shot> bounced() { return SHOTS.bounced(); }
        public void bounce(Shot s) { SHOTS.bounce(s); }
        public Shot newBounce(Shot s, Vec3 stop, Vec3 v, double born, long left) { return new Shot(s, stop, v, born, left); }
        public Shot newWater(Shot s, Vec3 from, Vec3 v, double born, long left, double f, int skips, float damage) { return new Shot(s, from, v, born, left, f, skips, damage); }
        public BulletFx.Pass pass(int owner, Vec3 a, Vec3 b) { return BulletFx.pass(owner, a, b); }
        public boolean whizz(ClientLevel level, BulletFx.Pass pass, double speed) { return BulletFx.whizz(level, pass, speed); }
        public double passDistance(BulletFx.Pass pass) { return pass.d(); }
        public boolean suppress(int owner, BulletConfig config, double d, double speed) { return Suppression.pass(owner, config, d, speed); }
        public void impact(int owner, BulletConfig config, Vec3 at, double speed) { Suppression.impact(owner, config, at, speed); }
        public void blockHit(ClientLevel level, BlockHitResult hit, Vec3 dir, boolean explosive) { BulletFx.blockHit(level, hit, dir, explosive); }
        public boolean inside(BlockHitResult hit) { return hit.isInside(); }
        public BlockState state(ClientLevel level, BlockPos pos) { return level.getBlockState(pos); }
        public boolean panel(BlockState state) { return PANELS.contains(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()); }
        public boolean covers(BlockState state, ClientLevel level, BlockPos pos, Vec3 p) {
            net.minecraft.world.phys.shapes.VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) return false;
            Vec3 local = p.subtract(pos.getX(), pos.getY(), pos.getZ());
            for (AABB b : shape.toAabbs()) if (b.contains(local)) return true;
            return false;
        }
        public void debugAgainst(BlockHitResult hit, BlockPos n) {
            Tracers.dbg("  no hole at {}: its face lies against {}", hit.getLocation(), n);
        }
        public boolean standardRicochet(BulletConfig config) { return config.onRicochet == BulletConfig.LAMBDA_STANDARD_RICOCHET; }
        public boolean air(BlockState state) { return state.isAir(); }
        public boolean hat(BlockState state) { return state.instrument() == net.minecraft.world.level.block.state.properties.NoteBlockInstrument.HAT; }
        public boolean glowstone(BlockState state) { return state.is(net.minecraft.world.level.block.Blocks.GLOWSTONE); }
        public boolean ricochetRule(ClientLevel level, BlockHitResult hit, BlockState state) { return !PassableClip.moving(hit) && BulletRules.ricochet(Cells.ruleState(level, hit, state)); }
        public @org.jspecify.annotations.Nullable Slope slope(BlockHitResult hit) { return PassableClip.slope(hit); }
        public float angle(BulletConfig config) { return config.ricochetAngle; }
        public acup.ntmarms.water.LiquidPath.Settings settings() { return acup.ntmarms.water.WaterPath.Settings.current(); }
        public acup.ntmarms.water.WaterClass waterClass(BulletConfig config) { return acup.ntmarms.water.WaterClasses.of(config); }
        public boolean fuze(BulletConfig config) { return acup.ntmarms.water.WaterClasses.fuze(config).any(); }
        public acup.ntmarms.water.LiquidPath.Result waterTrace(ClientLevel level, Vec3 a, Vec3 b, Shot s, acup.ntmarms.water.WaterClass cls, acup.ntmarms.water.LiquidPath.Settings settings) {
            return acup.ntmarms.water.WaterPath.trace(level, a, b, s.waterF, cls,
                    acup.ntmarms.water.WaterClasses.expansion(s.config), s.waterOpened, s.waterSkips,
                    acup.ntmarms.water.WaterTick.seed(s.id, s.waterSkips), settings, null);
        }
        public java.util.ArrayList<Object[]> waterEvents(Shot s) { return s.waterFx; }
        public void waterEvents(Shot s, java.util.ArrayList<Object[]> events) { s.waterFx = events; }
        public void waterFx(ClientLevel level, acup.ntmarms.water.LiquidPath.Result path) { acup.ntmarms.water.WaterFx.tracerTick(level, path); }
        public boolean logging() { return TestLog.client; }
        public void shot(int id) { TestLog.shot(id); }
        public void logPierce(Shot s, ClientLevel level, BlockHitResult block, BlockHitResult out, BlockPos pos, float left) {
            TestLog.c(s.id, "block", "block", level.getBlockState(pos), "pos", pos, "at", block.getLocation(),
                    "material", WorldLog.material(level, block), "result", "pierce", "damage", s.damage, "left", left,
                    "path", block.getLocation().distanceTo(out.getLocation()));
        }
        public void logClientHit(Shot s, HitReports.Met m) {
            TestLog.c(s.id, "client_hit", "target", m.entity().getId(), "zone", m.zone(), "at", m.point());
        }
        public void logEntityEnd(Shot s, Vec3 stop) { TestLog.c(s.id, "end", "by", "entity", "at", stop); }
        public void logBlockEnd(Shot s, ClientLevel level, BlockHitResult block, Vec3 stop) { TestLog.c(s.id, "end", "by", "block", "block", level.getBlockState(block.getBlockPos()), "pos", block.getBlockPos(), "at", stop); }
        public void logRicochet(Shot s, ClientLevel level, BlockHitResult block) {
            TestLog.c(s.id, "ricochet", "block", level.getBlockState(block.getBlockPos()), "pos", block.getBlockPos(),
                        "material", WorldLog.material(level, block.getBlockPos()), "result", "bounced", "bounce", s.ricochets + 1);
        }
        public void logThrough(Shot s, ClientLevel level, BlockHitResult h) { TestLog.c(s.id, "through", "block", level.getBlockState(h.getBlockPos()), "pos", h.getBlockPos(), "at", h.getLocation()); }
        public void logWaterEnd(Shot s) { TestLog.c(s.id, "end", "by", "water", "at", s.at(s.end)); }
        public void logStop(Shot s, ClientLevel level, BlockHitResult hit, String why, float path) {
            BlockPos pos = hit.getBlockPos();
            TestLog.c(s.id, "block", "block", level.getBlockState(pos), "pos", pos, "at", hit.getLocation(), "material", WorldLog.material(level, hit),
                    "result", "stop", "why", why, "damage", s.damage, "path", Float.isNaN(path) ? null : path);
        }
        public Vec3d of(Vec3 point) { return Vecs.of(point); }
        public Vec3 mc(Vec3d point) { return Vecs.mc(point); }
        public int face(BlockHitResult hit) { return hit.getDirection().get3DDataValue(); }
    }

    // set while a ricochet's scratch is made (the bullet's direction): the hole paths lay a scratch along it instead
    private static Vec3 scratch;

    // /ntmarms holedebug: every hit and how its hole was placed, to the log ("[holedebug]")
    public static volatile boolean debugHoles;

    // a polygon with no area or a sliver: core's (FenceSeamTest calls it here)
    static boolean some(List<double[]> r) {
        return HolePieces.some(r);
    }

    private static String ms(long ns) {
        return String.format(java.util.Locale.ROOT, "%.1f", ns / 1e6);
    }

    private static String v(Vec3 p) {
        return String.format(java.util.Locale.ROOT, "(%.4f %.4f %.4f)", p.x, p.y, p.z);
    }

    static void dbg(String fmt, Object... args) {
        if (debugHoles) NtmArms.LOGGER.info("[holedebug] " + fmt, args);
    }

    // a hole waiting to be made (HoleQueue)
    // fx: the hit's sound and particles wait for the hole (a machine: where its model is met, not its hitbox); 0 none,
    // 1 a hit, 2 an explosive round's
    private record Pending(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir, Vec3 scratch, int shot, int fx) {
    }

    private static int makingShot=-1;
    public static void impact(ImpactHolePayload packet) {
        var level=Minecraft.getInstance().level;
        if(level==null || packet.config()<0 || packet.config()>=BulletConfig.configs.size())return;
        var config=BulletConfig.configs.get(packet.config());
        if(!Double.isFinite(packet.point().x+packet.point().y+packet.point().z+packet.direction().lengthSqr()))return;
        var hit=new BlockHitResult(packet.point(),packet.face(),packet.block(),false);
        // a plain round: a hit of a bullet this client does not fly itself (NTM's old bullet, LegacyBullets), its
        // hole and its particles and sound as a tracer's hit has them
        if(!ExplosiveAmmo.heavy(config)) { hit(level,hit,config,packet.direction().normalize(),false);return; }
        if(!holes(config) || PassableClip.moving(hit))return;
        QUEUE.add(new Pending(level,hit,config,packet.direction(),null,packet.shot(),0));
    }
    static int pendingHoles() { return QUEUE.pending(); }
    // the hole frames' stand (HoleFrameStand): a hole as a bullet's, its marks from the shot's number, no particles or sound
    static void standHole(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir, int shot) {
        QUEUE.add(new Pending(level, hit, config, dir, null, shot, 0));
    }
    static int holeCount() { return HOLES.size(); }
    // dev (NpcShotSmoke): the holes on this block
    static int holesOn(BlockPos pos) {
        int n = 0;
        for (HoleDecal d : HOLES) if (pos.equals(((Hole) d.host).block())) n++;
        return n;
    }

    // dev (FenceSeamCheck): every hole as drawn, its polygons in world space (null: a hole with no mesh of its own),
    // with the block it goes with and that block's state when the hole was made
    record HoleView(BlockPos block, BlockState state, @org.jspecify.annotations.Nullable Vec3 hit, @org.jspecify.annotations.Nullable Vec3 normal,
            @org.jspecify.annotations.Nullable List<List<Vec3>> polys) {
    }

    // dev (GlassBackCheck): the holes by the face they lie on, and how they are drawn: late (after the translucent
    // terrain), under (once more under the glass), batched, batched under. The block's layer: translucent
    static Map<Direction, int[]> holeFaces() {
        Map<Direction, int[]> out = new java.util.EnumMap<>(Direction.class);
        for (HoleDecal d : HOLES) {
            Hole h = (Hole) d.host;
            int[] c = out.computeIfAbsent(h.face(), x -> new int[5]);
            HoleDecals.Batch b = d.batch;
            c[0]++;
            if (h.late()) c[1]++;
            if (under(h)) c[2]++;
            if (b != null) c[3]++;
            if (b != null && b.under) c[4]++;
        }
        return out;
    }

    static boolean translucentLayer(BlockState state) {
        return translucent(state);
    }

    // dev (FenceSeamCheck): a block whose holes cover its whole face (glass), as drawnHole has it
    static boolean wholeFaces(BlockState state) {
        return hitboxOnly(state);
    }

    static List<HoleView> holeViews() {
        List<HoleView> out = new ArrayList<>();
        for (HoleDecal d : HOLES) {
            Hole h = (Hole) d.host;
            List<List<Vec3>> polys = null;
            float[] m = h.mesh();
            if (m != null) {
                polys = new ArrayList<>();
                for (int k = 3; k < m.length; ) {
                    int n = (int) m[k++];
                    List<Vec3> pl = new ArrayList<>(n);
                    for (int i = 0; i < n; i++, k += 6) pl.add(h.pos().add(m[k], m[k + 1], m[k + 2]));
                    polys.add(pl);
                }
            }
            out.add(new HoleView(h.block(), h.state(), h.hit(), m == null ? null : new Vec3(m[0], m[1], m[2]), polys));
        }
        return out;
    }

    // whether a hit of this round leaves a hole (the rubber slug and the nuclear .50 none: NewAmmo.noHole)
    private static boolean holes(BulletConfig config) {
        return Config.bulletHoles && !acup.ntmarms.ammo.NewAmmo.noHole(config);
    }

    private static void addHole(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir) {
        QUEUE.add(new Pending(level, hit, config, dir, scratch, TestLog.shot(), 0));
    }

    // a hit's hole and its sound and particles. On a machine (a multiblock's cell, a block a renderer draws) its hitbox
    // is not what is seen: the effects wait for the hole and go where it is made; no hole there (the bullet met the
    // hitbox where nothing is drawn), none. Elsewhere at once.
    private static void hit(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir, boolean explosive) {
        // a moving build (Sable's ship): a hole would stay behind in the air
        if (PassableClip.moving(hit)) {
            BulletFx.blockHit(level, hit, dir, explosive);
            return;
        }
        BlockState state = level.getBlockState(hit.getBlockPos());
        boolean machine = Cells.machineState(level, hit.getBlockPos(), state) != state
                || state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL;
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
    private record FragHit(ClientLevel level, BlockHitResult hit, Vec3 dir, BulletConfig config, long born, float scale, boolean fx) {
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

    public static void fragmentHit(ClientLevel level, BlockHitResult hit, Vec3 dir, BulletConfig config, long born, float scale, boolean fx) {
        if (PassableClip.moving(hit)) {
            if (fx) BulletFx.blockHit(level, hit, dir, false);
            return;
        }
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
                BlockHitResult fxAt = metWindow ? new ModelSurface.GlassHit(at, p.hit().getDirection(), p.hit().getBlockPos())
                        : new BlockHitResult(at, p.hit().getDirection(), p.hit().getBlockPos(), false);
                BulletFx.blockHit(p.level(), fxAt, p.dir(), p.fx() == 2);
            }
        }
        Perf.add(Perf.HOLE_MAKE, ph);
    }

    // holes made so far (the test log tells a made hole from one given up)
    private static int holesMade;
    // the last hole made went on a machine's window (MachineGlass): its sound and crumbs are glass's
    private static boolean metWindow;
    // the hit whose hole is being made: which part of a copycat it is on
    private static @org.jspecify.annotations.Nullable BlockHitResult holeHit;

    // the blast stand's bullets (BlastStand): the blocks each shot went through or stopped in, as its holes are made
    static java.util.Map<Integer, java.util.Set<BlockPos>> standHoles;

    private static void standBlock(Shot s, BlockPos pos) {
        if (standHoles != null && s.id >= 0) standHoles.computeIfAbsent(s.id, k -> new java.util.HashSet<>()).add(pos.immutable());
    }

    private static void addMade(Hole h) {
        holesMade++;
        HOLES.addLast(decal(h));
        if (h.follow() != null) UPKEEP.following();
    }

    // the hole as core draws it (HoleDecals), this record its host
    private static HoleDecal decal(Hole h) {
        Mask m = h.mask();
        Direction f = h.face();
        Follow follow = h.follow();
        HoleDecal d = new HoleDecal(h.pos().x, h.pos().y, h.pos().z, f.getAxis().ordinal(), f.getAxisDirection().getStep(), h.turn(), h.born(),
                h.light(), h.kind(), h.size(), h.rect(), m == null ? 0 : m.u0(), m == null ? 0 : m.v0(), m == null ? 0 : m.w(), m == null ? 0 : m.h(),
                m == null ? null : m.solid(), h.plane(), h.late(), h.cull(), h.mesh(), h.front(), h.drawn(), h.machine(), follow != null, h);
        if (follow != null) d.moved(follow.x(), follow.y(), follow.z(), follow.mesh(), follow.light());
        return d;
    }

    // the test log: a hole made or given up, its style by the rules, whether it lies on a drawn board of NTM's wooden
    // trench blocks (WoodBoxes), and the holes kept on blocks and on machines against their limits
    private static void logHole(Pending p, boolean placed) {
        ClientLevel level = p.level();
        BlockPos pos = p.hit().getBlockPos();
        BlockState state = level.getBlockState(pos);
        Hole h = placed ? (Hole) HOLES.peekLast().host : null;
        Vec3 at = h != null ? h.pos() : p.hit().getLocation();
        Object onBoard = "-";
        long[] boards = WoodBoxes.cells(level, pos, state);
        if (boards != null && h != null) {
            Vec3 in = at.add(p.dir().normalize().scale(1.0 / 64.0)); // just inside, along the bullet
            int x = Math.clamp((int) Math.floor((in.x - pos.getX()) * 16), 0, 15), y = Math.clamp((int) Math.floor((in.y - pos.getY()) * 16), 0, 15),
                    z = Math.clamp((int) Math.floor((in.z - pos.getZ()) * 16), 0, 15);
            onBoard = ShapeCells.cell(boards, x, y, z);
        }
        int machines = 0;
        for (HoleDecal o : HOLES) if (o.machine) machines++;
        String[] style = BulletRules.hole(state);
        TestLog.c(p.shot(), "hole", "block", state, "pos", pos, "at", at, "placed", placed, "drawn", style[0], "how", style[1],
                "glass", glassLike(state),
                "under", h != null && under(h), "scratch", p.scratch() != null, "onBoard", onBoard, "machine", h != null && h.machine(),
                "holes", HOLES.size() - machines, "machineHoles", machines, "max", Config.holeMax, "maxMachines", Config.holeMaxMachines);
        if (Trace.ON && h != null) TestLog.c(p.shot(), "hole_made", "pos", pos, "at", h.pos(), "face", h.face(), "kind", h.kind(),
                "turn", h.turn(), "size", h.size(), "plane", h.plane(), "rect", h.rect());
    }

    // One staff and two decision objects for the render thread; game objects cross unchanged.
    private static final HoleStaff HOLE_STAFF = new HoleStaff();
    private static final HoleFaces<BakedQuad> HOLE_FACES = new HoleFaces<>(HOLE_STAFF);
    private static final HoleMaker<ClientLevel, BlockPos, BlockState, BakedQuad, RenderedMesh.Tri> HOLE_MAKER = new HoleMaker<>(HOLE_STAFF, HOLE_FACES);

    private static final class HoleStaff implements HoleMaker.Staff<ClientLevel, BlockPos, BlockState, BakedQuad, RenderedMesh.Tri> {
        public float coordinate(BakedQuad q, int corner, int axis) { return q.position(corner).get(axis); }
        public float u(BakedQuad q, int corner) { return UVPair.unpackU(q.packedUV(corner)); }
        public float v(BakedQuad q, int corner) { return UVPair.unpackV(q.packedUV(corner)); }
        public float u0(BakedQuad q) { return q.materialInfo().sprite().getU0(); }
        public float u1(BakedQuad q) { return q.materialInfo().sprite().getU1(); }
        public float v0(BakedQuad q) { return q.materialInfo().sprite().getV0(); }
        public float v1(BakedQuad q) { return q.materialInfo().sprite().getV1(); }
        public int width(BakedQuad q) { return q.materialInfo().sprite().contents().width(); }
        public int height(BakedQuad q) { return q.materialInfo().sprite().contents().height(); }
        public boolean transparent(BakedQuad q, int x, int y) { return MeshShapes.clear(q.materialInfo().sprite().contents(), x, y); }
        public boolean opaque(BakedQuad q, float u, float v) { return MeshShapes.opaque(q.materialInfo().sprite(), u, v); }
        public boolean seeThrough(BakedQuad q) { return Tracers.seeThrough(q.materialInfo().sprite()); }
        public int axis(Object face) { return ((Direction) face).getAxis().ordinal(); }
        public int step(Object face) { return ((Direction) face).getAxisDirection().getStep(); }
        public Object[] directions() { return Direction.values(); }
        public Object face(Object hit) { return ((BlockHitResult) hit).getDirection(); }
        public BlockPos block(Object hit) { return ((BlockHitResult) hit).getBlockPos(); }
        public Object location(Object hit) { return ((BlockHitResult) hit).getLocation(); }
        public Object hit(Object point, Object face, BlockPos block, boolean inside) { return new BlockHitResult((Vec3) point, (Direction) face, block, inside); }
        public double coordinate(Object p, int axis) { return comp((Vec3) p, axis); }
        public Object point(double x, double y, double z) { return new Vec3(x, y, z); }
        public Object zero() { return Vec3.ZERO; }
        public int blockCoordinate(BlockPos p, int axis) { return axis == 0 ? p.getX() : axis == 1 ? p.getY() : p.getZ(); }
        public BlockPos block(int x, int y, int z) { return new BlockPos(x, y, z); }
        public BlockPos relative(BlockPos p, Object face) { return p.relative((Direction) face); }
        public BlockState state(ClientLevel l, BlockPos p) { return l.getBlockState(p); }
        public boolean hitboxOnly(BlockState st) { return Tracers.hitboxOnly(st); }
        public List<BakedQuad> quads(ClientLevel l, BlockPos p, Map<BlockPos, List<BakedQuad>> cache, int axis) { return quadsOf(l, p, cache, axis == 0 ? Direction.Axis.X : axis == 1 ? Direction.Axis.Y : Direction.Axis.Z); }
        public Object noPixels() { return NO_PIXELS; }
        public Object mask(int i, int j, int w, int h, boolean[] solid, double plane) { return new Mask(i, j, w, h, solid, plane); }
        public Object bounds(ClientLevel l, BlockPos p) { return Tracers.bounds(l, p); }
        public double bound(Object box, boolean max, int axis) { return comp(max ? ((AABB) box).getMaxPosition() : ((AABB) box).getMinPosition(), axis); }
        public boolean empty(ClientLevel l, BlockPos p) { return l.getBlockState(p).getCollisionShape(l, p).isEmpty(); }
        public boolean full(BlockState st, ClientLevel l, BlockPos p) { return st.isCollisionShapeFullBlock(l, p); }
        public boolean debug() { return debugHoles; }
        public void debugHit(ClientLevel level, Object object, Object direction) {
            BlockHitResult hit = (BlockHitResult) object;
            Vec3 dir = (Vec3) direction;
            BlockState hs = level.getBlockState(hit.getBlockPos());
            Tracers.dbg("HIT {} {} face={} at={} inside={} dir={} shape={} structureCells={} hitboxOnly={}", hit.getBlockPos(), PassableClip.key(hs), hit.getDirection(),
                    Tracers.v(hit.getLocation()), hit.isInside(), Tracers.v(dir), PassableClip.shape(hs) != null, Structures.cells(level, hit.getBlockPos(), hs) != null, hitboxOnly(hs));
        }
        public void dbg(String format, Object... args) { Tracers.dbg(format, args); }
        public long nanoTime() { return System.nanoTime(); }
        public long born() { return holeBorn(); }
        public long[] shape(BlockState st) {
            var level = Minecraft.getInstance().level;
            // a copycat's is its place's
            return holeHit != null && level != null && level.getBlockState(holeHit.getBlockPos()) == st ? PassableClip.shape(level, holeHit.getBlockPos(), st) : PassableClip.shape(st);
        }
        public boolean shell(BlockState st) {
            long[] v = shape(st);
            return v != null && ShapeCells.shell(v);
        }
        public BlockState ruleState(ClientLevel l, BlockPos p, BlockState st) {
            return holeHit != null && holeHit.getBlockPos().equals(p) ? Cells.ruleState(l, holeHit, st) : Cells.ruleState(l, p, st);
        }
        public boolean scorch(Object config) { return ExplosiveAmmo.scorches((BulletConfig) config); }
        public float holeScale(Object config) { return ExplosiveAmmo.holeScale((BulletConfig) config); }
        public int kind(BlockState st, Object config) { return holeKind(st, (BulletConfig) config); }
        public float holeSize() { return Config.holeSize; }
        public float scorchSize() { return Config.scorchSize; }
        public float fragScale() { return fragScale; }
        public float waterHole() { return waterHole; }
        public int shot() { return makingShot; }
        public Object scratch() { return scratch; }
        public int scratchKind(BlockState st) { return Decals.scratch(BulletRules.decal(st).scratch()); }
        public int variant(int turn) { return withVariant(turn); }
        //? if >=26 {
        public int light(ClientLevel l, BlockPos p) { return LightCoordsUtil.getLightCoords(l, p); }
        //?} else {
        /*public int light(ClientLevel l, BlockPos p) { return LightCoordsUtil.getLightColor(l, p); }
        *///?}
        public boolean glassLike(BlockState st) { return Tracers.glassLike(st); }
        public boolean translucent(BlockState st) { return Tracers.translucent(st); }
        public BlockPos immutable(BlockPos p) { return p.immutable(); }
        public BlockPos offset(BlockPos p, int x, int y, int z) { return p.offset(x, y, z); }
        public BlockPos containing(double x, double y, double z) { return BlockPos.containing(x, y, z); }
        public boolean model(BlockState st) { return st.getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL; }
        public Map<BakedQuad, Boolean> drawnQuads(ClientLevel l, BlockPos p, BlockState st) { return Tracers.drawnQuads(l, p, st); }
        public MeshTex texture(BakedQuad q) { return RenderedMesh.atlasSprite(q.materialInfo().sprite()); }
        public RenderedMesh.Tri triangle(double[] points, float[] uv, MeshTex tex) { return new RenderedMesh.Tri(points, uv, (RenderedMesh.Tex) tex, true, false, null, null); }
        public Object cell(BlockPos p) { return new AABB(p); }
        public Object box(Object a, Object b) { return new AABB((Vec3) a, (Vec3) b); }
        public Object box(double x0, double y0, double z0, double x1, double y1, double z1) { return new AABB(x0, y0, z0, x1, y1, z1); }
        public Object inflate(Object b, double by) { return ((AABB) b).inflate(by); }
        public Object union(Object a, Object b) { return ((AABB) a).minmax((AABB) b); }
        public boolean meets(RenderedMesh.Tri t, Object box) { return t.meets((AABB) box); }
        public List<RenderedMesh.Tri> within(ClientLevel l, Object box) { return RenderedMesh.within(l, (AABB) box); }
        public List<RenderedMesh.Tri> models(ClientLevel l, Object around, BlockPos p, Object cell, boolean[] reaches, java.util.Set<RenderedMesh.Tri> plain) { return RenderedMesh.models(l, (AABB) around, p, (AABB) cell, reaches, plain); }
        public BlockPos triBlock(RenderedMesh.Tri t) { return t.block(); }
        public boolean anchored(RenderedMesh.Tri t) { return t.anchor() != null; }
        public Object owner(RenderedMesh.Tri t) { return t.anchor() != null ? List.of(t.anchor().be(), t.anchor().key()) : t.block() != null ? t.block() : ""; }
        public boolean moving(RenderedMesh.Tri t) { return t.moving(); }
        public boolean window(MeshTex tex) { return tex instanceof RenderedMesh.Window; }
        public boolean windows() { return MachineGlass.on(); }
        public RenderedMesh.Tri whole(RenderedMesh.Tri t) { return new RenderedMesh.Tri(t.p(), t.uv(), RenderedMesh.GLASS_TEX, t.oneSided(), t.moving(), t.anchor(), t.block()); }
        public void metWindow(boolean value) { metWindow = value; }
        public boolean metWindow() { return metWindow; }
        public BlockState glass() { return net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState(); }
        public Object follow(RenderedMesh.Tri t, Vector3d at, float[] mesh, int light) { return new Follow(t.anchor(), at, mesh, light); }
        public String texName(MeshTex tex) { return RenderedMesh.texName((RenderedMesh.Tex) tex); }
        public String partName(RenderedMesh.Tri t) { return t.anchor() == null ? "-" : t.anchor().key().code().getSimpleName() + "#" + t.anchor().key().n(); }
        public double maskPlane(Object mask) { return ((Mask) mask).plane(); }
        public boolean[] maskSolid(Object mask) { return ((Mask) mask).solid(); }
        public void addMade(Object at, Object face, int turn, long born, int light, int kind, float size, double[] rect,
                Object mask, double plane, boolean late, boolean cull, float[] mesh, boolean front, BlockPos block, BlockState state,
                boolean drawn, Object follow, Object hitAt, boolean machine, int shot) {
            //? if <26 {
            /*// a copycat of stained glass: its state does not tell of the glass
            var world = Minecraft.getInstance().level;
            late |= world != null && block != null && state != null && PlacedModel.translucent(world, block, state);
            *///?}
            Tracers.addMade(new Hole((Vec3) at, (Direction) face, turn, born, light, kind, size, rect, (Mask) mask, plane,
                    late, cull, mesh, front, block, state, drawn, (Follow) follow, (Vec3) hitAt, machine, shot));
        }
        public void trim() { trimHoles(); }
        public String namespace(BlockState st) { return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()).getNamespace(); }
        public boolean air(BlockState st) { return st.isAir(); }
        public BlockPos mutable() { return new BlockPos.MutableBlockPos(); }
        public void set(BlockPos p, int x, int y, int z) { ((BlockPos.MutableBlockPos) p).set(x, y, z); }
        public void slow(ClientLevel level, BlockPos pos, long took, long renderers, long models, long hit, long pieces, long hide,
                long shade, long cells, long meshesStarted, int tris, int near, int count, int polys) {
            NtmArms.LOGGER.info("Bullet hole on {} took {} ms: renderers {}, block models {}, hit point {}, pieces {}, hidden test {}, shadow {}, cells {}, meshes {} ({} triangles, {} near, {} pieces, {} polygons)",
                    level.getBlockState(pos), took / 1_000_000L, ms(renderers), ms(models), ms(hit), ms(pieces), ms(hide), ms(shade),
                    ms(cells), ms(System.nanoTime() - meshesStarted), tris, near, count, polys);
        }
    }

    private static void makeHole(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir) {
        holeHit = hit;
        HOLE_MAKER.makeHole(level, hit, config, dir);
    }

    // The block's model quads, each with whether the game draws it there: a quad with a cull face the neighbour covers
    // (Block.shouldRenderFace, as the chunk mesh and RenderedMesh.models) is not drawn.
    private static Map<BakedQuad, Boolean> drawnQuads(ClientLevel level, BlockPos at, BlockState st) {
        Map<BakedQuad, Boolean> out = new java.util.LinkedHashMap<>();
        List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> parts = new ArrayList<>();
        //? if >=26 {
        Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(st).collectParts(net.minecraft.util.RandomSource.create(42L), parts);
        //?} else {
        /*PlacedModel.collect(level, at, st, net.minecraft.util.RandomSource.create(42L), parts);
        *///?}
        for (var part : parts) {
            for (Direction d : Direction.values()) {
                //? if >=26 {
                boolean shown = net.minecraft.world.level.block.Block.shouldRenderFace(st, level.getBlockState(at.relative(d)), d);
                //?} else {
                /*boolean shown = net.minecraft.world.level.block.Block.shouldRenderFace(st, level, at, d, at.relative(d));
                *///?}
                for (BakedQuad q : part.getQuads(d)) out.merge(q, shown, Boolean::logicalOr);
            }
            for (BakedQuad q : part.getQuads(null)) out.put(q, true);
        }
        return out;
    }

    private static boolean stillDrawn(ClientLevel level, Hole h) {
        float[] m = h.mesh();
        Vector3d n = new Vector3d(m[0], m[1], m[2]);
        Vector3d at = new Vector3d(h.pos().x, h.pos().y, h.pos().z);
        for (RenderedMesh.Tri t : RenderedMesh.within(level, new AABB(h.pos(), h.pos()).inflate(0.01))) {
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
    private static boolean glassLike(BlockState state) {
        String drawn = BulletRules.hole(state)[0];
        if (drawn != null) return drawn.equals("glass");
        return BulletRules.material(state).material().glass();
    }

    // ---- the decal. Positions u, v on the hole's two axes from the hit point, in the hit face's plane (a face turned
    // from it is unfolded into it first), with the point in the world: {u, v, x, y, z}

    private static final Map<TextureAtlasSprite, Boolean> SEE_THROUGH = new HashMap<>();

    // the game loaded its resources anew: a sprite's answer goes with it
    static void reloaded() {
        SEE_THROUGH.clear();
    }

    private static boolean seeThrough(TextureAtlasSprite sprite) {
        return SEE_THROUGH.computeIfAbsent(sprite, sp -> {
            var c = sp.contents();
            for (int y = 0; y < c.height(); y++) for (int x = 0; x < c.width(); x++) if (MeshShapes.clear(c, x, y)) return true;
            return false;
        });
    }

    // a block drawn with the translucent terrain (glass): its holes are drawn after it
    private static final Map<BlockState, Boolean> TRANSLUCENT = new java.util.IdentityHashMap<>();
    private static Object translucentOf;

    private static boolean translucent(BlockState state) {
        if (state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) return false;
        // kept per state until the models are loaded anew
        //? if >=26 {
        Object models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        //?} else {
        /*Object models = com.hbm.backport.client.blockmodel.BlockStateModelSet.current();
        *///?}
        if (models != translucentOf) {
            TRANSLUCENT.clear();
            translucentOf = models;
        }
        return TRANSLUCENT.computeIfAbsent(state, Tracers::translucentModel);
    }

    private static boolean translucentModel(BlockState state) {
        //? if >=26 {
        var model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
        //?} else {
        /*var model = com.hbm.backport.client.blockmodel.BlockStateModelSet.current().get(state);
        *///?}
        List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(net.minecraft.util.RandomSource.create(42L), parts);
        for (var part : parts) {
            for (Direction d : Direction.values())
                for (BakedQuad q : part.getQuads(d)) if (q.materialInfo().layer() == net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT) return true;
            for (BakedQuad q : part.getQuads(null)) if (q.materialInfo().layer() == net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT) return true;
        }
        return false;
    }

    private static final Mask NO_PIXELS = new Mask(0, 0, 0, 0, new boolean[0], Double.NaN);
    // a "hole ... hitbox" bullet rule (the mod's: glass): the hole follows only the hitbox, not the see-through pixels
    private static boolean hitboxOnly(BlockState state) {
        return "hitbox".equals(BulletRules.hole(state)[1]);
    }

    // The block model's faces along the axis that are drawn (a face hidden by its neighbour, such as the end of
    // iron bars joined to more bars, is left out); none for a block drawn without a block model.
    private static List<BakedQuad> quadsOf(ClientLevel level, BlockPos pos, Map<BlockPos, List<BakedQuad>> cache, Direction.Axis axis) {
        return cache.computeIfAbsent(pos.immutable(), at -> {
            List<BakedQuad> out = new ArrayList<>();
            BlockState st = level.getBlockState(at);
            if (st.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) return out;
            List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> parts = new ArrayList<>();
            //? if >=26 {
            Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(st).collectParts(net.minecraft.util.RandomSource.create(42L), parts);
            //?} else {
            /*PlacedModel.collect(level, at, st, net.minecraft.util.RandomSource.create(42L), parts);
            *///?}
            for (var part : parts) {
                for (Direction d : Direction.values()) {
                    //? if >=26 {
                    if (!net.minecraft.world.level.block.Block.shouldRenderFace(st, level.getBlockState(at.relative(d)), d)) continue;
                    //?} else {
                    /*if (!net.minecraft.world.level.block.Block.shouldRenderFace(st, level, at, d, at.relative(d))) continue;
                    *///?}
                    for (BakedQuad q : part.getQuads(d)) if (q.direction().getAxis() == axis) out.add(q);
                }
                for (BakedQuad q : part.getQuads(null)) if (q.direction().getAxis() == axis) out.add(q);
            }
            return out;
        });
    }

    private static TracerRibbons ribbons;

    private static TracerRibbons ribbons() {
        //? if >=26 {
        if (ribbons == null) ribbons = new TracerRibbons(RenderPort26.INSTANCE, new TracerRibbons.Host() {
        //?} else {
        /*if (ribbons == null) ribbons = new TracerRibbons(RenderPort1211.INSTANCE, new TracerRibbons.Host() {
        *///?}
            public float width() { return Config.tracerWidth; }
            public long start() { return Perf.start(); }
            public void drawn(int count, long started) {
                Wiring.checks().tracersDrawn(count);
                Perf.add(Perf.TRACERS, started);
            }
            public void overflow() {
                NtmArms.LOGGER.warn("All 256 tracer Part slots are busy; skipping tracer submission");
            }
        });
        return ribbons;
    }

    //? if >=26 {
    private static void holes(SubmitCustomGeometryEvent event, Vec3 cam, long now) {
    //?} else {
    /*private static void holes(Vec3 cam, long now) {
    *///?}
        decals();
        if (!UPKEEP.frame(now)) return;
        // which holes are in which batch, and the ones sent this frame (HoleDecals, at the place for QUEUE: here; and
        // under the transparency chain for OVER_GLASS: here as well, after them)
        //? if >=26 {
        RenderPort26.submit(event, cam, now);
        //?} else {
        /*RenderPort1211.submit(cam, now);
        *///?}
    }

    // a late hole on a block of the translucent terrain: drawn under the glass as well (HolePasses). 1.21.1: on plain glass
    // too, solid terrain there, when such copies are drawn only behind water and glass
    private static boolean under(Hole h) {
        //? if <26 {
        /*if (h.late() && h.block() != null && GlassAhead.on()) return true;
        *///?}
        return h.late() && h.block() != null && translucent(h.state());
    }

    // holes on glass without the transparency chain: drawn after the clouds and rain (RenderLevelStageEvent.AfterWeather),
    // which show through the glass behind them (HoleDecals, at the place for OVER_GLASS)
    //? if >=26 {
    public static void afterWeather(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterWeather event) {
        decals();
        RenderPort26.afterWeather(event);
    //?} else {
    /*// 1.21.1: the stage AFTER_WEATHER of the one event
    public static void afterWeather(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        decals();
        RenderPort1211.afterWeather(event);
    *///?}
    }

    // the drawing of the holes: core's (HoleDecals), through the render port, once before the first frame drawn
    private static boolean decalsReady;

    private static void decals() {
        if (decalsReady) return;
        decalsReady = true;
        HoleDecals.init(CoreServices.load(acup.ntmarms.host.render.RenderPort.class, acup.ntmarms.host.render.RenderPort.MISSING), new HoleDecals.Host() {
            @Override
            public boolean under(HoleDecal d) {
                return Tracers.under((Hole) d.host);
            }

            //? if >=26 {
            @Override
            public boolean batches() {
                return !HoleRender.packed();
            }
            //?} else {
            /*@Override
            public boolean batches() {
                return !RenderPort1211.irisPack();
            }

            @Override
            public boolean underStops() {
                return true;
            }

            @Override
            public boolean underApart() {
                return GlassAhead.on();
            }
            *///?}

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
        return axis == 0 ? v.x : axis == 1 ? v.y : v.z;
    }

    private static AABB bounds(ClientLevel level, BlockPos pos) {
        net.minecraft.world.phys.shapes.VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
    }

    // the batches, drawn after the solid features (HoleDecals, at the place for AFTER_OPAQUE)
    //? if >=26 {
    public static void afterOpaqueFeatures(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueFeatures event) {
        decals();
        RenderPort26.afterOpaque(event);
    //?} else {
    /*// 1.21.1: the stage AFTER_BLOCK_ENTITIES of the one event, after submit
    public static void afterOpaqueFeatures(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        decals();
        RenderPort1211.afterOpaque(event);
    *///?}
    }
}
