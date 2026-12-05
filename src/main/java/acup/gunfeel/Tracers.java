package acup.gunfeel;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import acup.gunfeel.HolePieces.Group;
import acup.gunfeel.HolePieces.Piece;

import static acup.gunfeel.HolePieces.addPoly;
import static acup.gunfeel.HolePieces.cellShown;
import static acup.gunfeel.HolePieces.centroid;
import static acup.gunfeel.HolePieces.clip;
import static acup.gunfeel.HolePieces.connectedPieces;
import static acup.gunfeel.HolePieces.lerp;
import static acup.gunfeel.HolePieces.overSolid;
import static acup.gunfeel.HolePieces.square;
import static acup.gunfeel.HolePieces.texels;
import static acup.gunfeel.HoleShade.backed;
import static acup.gunfeel.HoleShade.blastPoints;
import static acup.gunfeel.HoleShade.hidden;
import static acup.gunfeel.HoleShade.hiddenBy;
import static acup.gunfeel.HoleShade.oneSidedFaces;
import static acup.gunfeel.HoleShade.shade;

import com.hbm.client.render.RenderBulletMK4;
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
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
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
        return config.onImpact != null ? Decals.scorch(set.scorch()) : Decals.hole(set.hole());
    }
    private Tracers() {
    }

    static final class Shot implements TracerFlight.Flown<ClientLevel> {
        final int id; // the server's entity id of the bullet (TestLog)
        final BulletConfig config;
        final int owner;
        final Vec3 start;
        final Vec3 v;
        final float g;
        final double speed;
        final int dark, light;
        final boolean drawn; // false: NTM draws the round (a 240 mm shell), the path only leaves its holes
        final double born;
        final double rootBorn;
        final long lifeTicks;
        Vec3 muzzleOffset = Vec3.ZERO;
        double checked; // ticks of path already tested against the world
        Vec3 eye; // the shooter's eyes when the bullet starts near them: its first test starts there
        double end = Double.NaN; // ticks at which it hit something
        double confirmedEnd=Double.NaN;
        Vec3 stopPoint;
        private final Vector3d position = new Vector3d(), tailPosition = new Vector3d();
        boolean whizzed; // already whizzed past the player
        boolean suppressed; // already counted as passing the player (Suppression)
        boolean struck; // its stop already counted near the player (Suppression)
        boolean reports; // this player's own: its hits on the drawn models go to the server (HitReports)
        volatile boolean gone; // no longer flown (its in-flight sound stops)
        float damage; // what is left of its damage (bullet rules "pierce")
        final Materials.Penetration penetration = new Materials.Penetration();
        final java.util.Set<BlockPos> pierced = new java.util.HashSet<>(); // blocks it went through
        int ricochets; // times it bounced off so far (NTM's standard ricochet)
        // water (acup.gunfeel.water): the speed fraction this piece flies at (v already has it), skips so far, the tick
        // of the path tested against liquid last, and where water cuts this piece (NaN: nowhere): it stops there, or a
        // new piece goes on from there (`next`, slower or turned)
        double waterF = 1;
        int waterSkips;
        // how far an expanding bullet has opened (WaterPath.Result.opened)
        double waterOpened;
        int waterTick = -1;
        double waterCut = Double.NaN;
        acup.gunfeel.water.LiquidPath.Result waterPath;
        // an impact fuze went off on the water's surface (waterFuze): the shot ends at waterCut
        boolean waterFuzed;
        Shot waterNext;
        // its water events for the effects, each with the tick it happens at, handed over as the head passes it
        java.util.ArrayList<Object[]> waterFx;

        Shot(ShotPayload p, BulletConfig config, int[] colors, double born) {
            this.id = p.id();
            this.config = config;
            this.owner = p.owner();
            this.start = new Vec3(p.x(), p.y(), p.z());
            this.v = new Vec3(p.vx(), p.vy(), p.vz());
            this.g = p.gravity();
            this.speed = TracerFlight.speed(v.x, v.y, v.z);
            this.drawn = colors != UNDRAWN;
            this.dark = colors[0];
            this.light = colors[1];
            this.lifeTicks = p.life();
            this.damage = p.damage();
            this.born = born;
            this.rootBorn=this.born;
        }

        // the same bullet bounced off a block: from there on with the mirrored velocity, `born` = the moment it bounced
        Shot(Shot from, Vec3 start, Vec3 v, double born, long lifeTicks) {
            this.id = from.id;
            this.config = from.config;
            this.owner = from.owner;
            this.start = start;
            this.v = v;
            this.g = from.g;
            this.speed = TracerFlight.speed(v.x, v.y, v.z);
            this.drawn = from.drawn;
            this.dark = from.dark;
            this.light = from.light;
            this.lifeTicks = lifeTicks;
            this.damage = from.damage;
            this.penetration.restore(from.penetration.spent());
            this.born = born;
            this.rootBorn=from.rootBorn;
            this.pierced.addAll(from.pierced);
            this.ricochets = from.ricochets + 1;
            this.whizzed = from.whizzed;
            this.suppressed = from.suppressed;
            this.reports = from.reports;
            this.checked = TracerFlight.BOUNCED_CHECKED; // not at the very face it left
            this.waterF = from.waterF;
            this.waterSkips = from.waterSkips;
            this.waterOpened = from.waterOpened;
            stopFrom(from);
        }

        // the same bullet after water slowed or turned it: from `start` with `v` (its new speed in it), f, skips
        Shot(Shot from, Vec3 start, Vec3 v, double born, long lifeTicks, double f, int skips, float damage) {
            this.id = from.id;
            this.config = from.config;
            this.owner = from.owner;
            this.start = start;
            this.v = v;
            this.g = from.g;
            this.speed = TracerFlight.speed(v.x, v.y, v.z);
            this.drawn = from.drawn;
            this.dark = from.dark;
            this.light = from.light;
            this.lifeTicks = lifeTicks;
            this.damage = damage;
            this.penetration.restore(from.penetration.spent());
            this.born = born;
            this.rootBorn = from.rootBorn;
            this.pierced.addAll(from.pierced);
            this.ricochets = from.ricochets;
            this.whizzed = from.whizzed;
            this.suppressed = from.suppressed;
            this.reports = from.reports;
            this.waterF = f;
            this.waterSkips = skips;
            this.waterOpened = from.waterPath != null ? from.waterPath.opened : from.waterOpened;
            stopFrom(from);
        }

        // the server's stop came before the client began this piece: it fell on the piece before, past that one's
        // end, and this one ends there in turn (TracerStops.left)
        private void stopFrom(Shot from) {
            if (Double.isNaN(from.confirmedEnd)) return;
            confirmedEnd = TracerStops.left(from.confirmedEnd, born - from.born);
            stopPoint = from.stopPoint;
            end = TracerFlight.endFrom(checked, confirmedEnd, end);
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

    // A hole on a part a renderer moves (a door's leaf, a press head): kept in the part's own space and put where the
    // part is each frame, cut where NTM cuts the part (a leaf sliding into its frame). model = as Hole.mesh, but
    // positions in the part's space; mesh, pos, light = where it is now (mesh null: cut away whole)
    private static final class Follow {
        final BlockPos be;
        final RenderedMesh.PartKey key;
        final float[] model;
        final Vector3f center;
        Vec3 pos;
        float[] mesh;
        int light;
        private org.joml.Matrix4f placed;
        private float[][] cut;
        // the block entity's poses stay the same map while none of its parts moves: the part is looked up again
        // only when it changes, not every frame (the key hashes a list of model objects)
        private Map<RenderedMesh.PartKey, RenderedMesh.PartPose> lastPoses;
        private RenderedMesh.PartPose lastFound;

        RenderedMesh.PartPose pose(Map<RenderedMesh.PartKey, RenderedMesh.PartPose> poses) {
            if (poses != lastPoses || HoleBenchMetrics.legacy()) {
                lastFound = poses.get(key);
                lastPoses = poses;
            }
            return lastFound;
        }

        Follow(RenderedMesh.Anchor a, Vector3d world, float[] mesh, int light) {
            be = a.be();
            key = a.key();
            Vector3f c = new Vector3f((float) (world.x - be.getX()), (float) (world.y - be.getY()), (float) (world.z - be.getZ()));
            center = new Vector3f();
            model = PartHoleMesh.toPart(a.pose(), c, mesh, center);
            placed = new org.joml.Matrix4f(a.pose());
            pos = new Vec3(world.x, world.y, world.z);
            this.mesh = mesh;
            this.light = light;
        }

        // true when the part moved (or was cut otherwise) since the last frame
        private RenderedMesh.PartPose lastPose;
        boolean place(ClientLevel level, RenderedMesh.PartPose now) {
            if(!HoleBenchMetrics.legacy() && lastPose==now) {
                if(HoleBenchMetrics.CHECK_MOTION) {
                    HoleBenchMetrics.poseChecks++;
                    if(!now.pose().equals(placed) || !java.util.Arrays.deepEquals(now.planes(),cut))
                        HoleBenchMetrics.failure="Позу следа нельзя было пропустить: изменилась матрица или срез";
                }
                return false;
            }
            lastPose=now;
            boolean samePose = now.pose().equals(placed), sameCut = java.util.Arrays.deepEquals(now.planes(), cut);
            if (samePose && sameCut) return false;
            if(HoleBenchMetrics.CHECK_MOTION) HoleBenchMetrics.poseUpdates++;
            Perf.moved(be, !samePose, !sameCut, PartHoleMesh.poseDiff(now.pose(), placed), PartHoleMesh.cutDiff(now.planes(), cut));
            placed = new org.joml.Matrix4f(now.pose());
            cut = now.planes() == null ? null : PartHoleMesh.copy(now.planes());
            Vector3f c = new Vector3f(), n = new Vector3f();
            mesh = PartHoleMesh.place(placed, cut, center, model, c, n);
            Vec3 at = new Vec3(be.getX() + c.x, be.getY() + c.y, be.getZ() + c.z);
            if (at.distanceToSqr(pos) > 1e-4) light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(at.x + n.x * 0.05, at.y + n.y * 0.05, at.z + n.z * 0.05));
            pos = at;
            return true;
        }

    }

    // holes on moving parts put where their part is this frame; gone with the part (the block entity gone, the part
    // no longer drawn)
    // (holes on moving parts are rare: while there are none, the pass over every hole is skipped)
    private static boolean following;

    private static void follow(ClientLevel level, long now) {
        if (!following) return;
        boolean[] any = {false};
        HOLES.removeIf(d -> {
            Hole h = (Hole) d.host;
            Follow f = h.follow();
            if (f == null) return false;
            var poses = RenderedMesh.poses(level, f.be, now);
            if (poses == null) return true;
            RenderedMesh.PartPose pp = f.pose(poses);
            if (pp == null) return true;
            // moved: its batch is built again (a door standing still costs nothing)
            if (f.place(level, pp)) {
                d.moved(f.pos.x, f.pos.y, f.pos.z, f.mesh, f.light);
                HoleDecals.Batch b = d.batch;
                if (b != null) b.dirty = true;
            }
            any[0] = true;
            return false;
        });
        following = any[0];
    }

    // plane = where on the face's axis the block's pixels are (NaN = the hit point's)
    private record Mask(int u0, int v0, int w, int h, boolean[] solid, double plane) {
    }

    private static final List<Shot> SHOTS = new ArrayList<>();
    private static final java.util.LinkedHashMap<Integer,Shot> RECENT_SHOTS=new java.util.LinkedHashMap<>();
    public static void stop(BulletStopPayload packet) {
        if(!Double.isFinite(packet.age()) || packet.age()<0 || !Double.isFinite(packet.point().lengthSqr()))return;
        // the piece the stop falls on: the last one begun by its age (TracerStops.piece); the later ones do not fly
        List<Shot> pieces = new ArrayList<>();
        for (var s : SHOTS) if (s.id == packet.shot()) pieces.add(s);
        double[] starts = new double[pieces.size()];
        for (int i = 0; i < starts.length; i++) starts[i] = pieces.get(i).born - pieces.get(i).rootBorn;
        int found = TracerStops.piece(starts, packet.age());
        var recent = found >= 0 ? pieces.get(found) : RECENT_SHOTS.get(packet.shot());
        if(recent!=null){
            Vec3 sp = packet.point();
            PENDING.removeIf(p->p.shot()==packet.shot() && past(p.hit().getLocation(), sp, recent.v));
            HOLES.removeIf(d->{Hole h=(Hole)d.host;return h.shot()==packet.shot() && past(h.hit()==null?h.pos():h.hit(), sp, recent.v);});
        }
        // none begun by then (the first already gone from SHOTS): all of those left are past the stop
        if (recent != null) for (var shot : pieces) if (found < 0 || shot.born > recent.born) {
            shot.confirmedEnd = 0;
            shot.end = 0;
            shot.struck = true; // never flown: no stop of its own
        }
        for(var shot:SHOTS)if(shot.id==packet.shot() && (recent==null || shot.born==recent.born)) {
            shot.confirmedEnd=TracerFlight.confirmedEnd(packet.age(), shot.born, shot.rootBorn);
            shot.end=TracerFlight.endAtStop(shot.checked, shot.confirmedEnd);
            shot.stopPoint=packet.point();
            strike(shot);
        }
    }
    // p past the server's stop point along v (TracerFlight.past)
    private static boolean past(Vec3 p, Vec3 stop, Vec3 v) {
        return TracerFlight.past(p.x, p.y, p.z, stop.x, stop.y, stop.z, v.x, v.y, v.z);
    }

    private static final List<Shot> BOUNCED = new ArrayList<>(); // bullets that bounced off this frame, flown from the next
    // every hole (core's list, drawn there: HoleDecals), each with its Hole as host
    private static final ArrayDeque<HoleDecal> HOLES = HoleDecals.HOLES;
    private static boolean serverAnnounces;
    private static double lastFrame = Double.NaN;
    private static final BulletClock FLIGHT_CLOCK = new BulletClock();

    private static double flightTime() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return FLIGHT_CLOCK.current();
        return ClientSmoke.flightTime(FLIGHT_CLOCK.sample(mc.level.getGameTime(),
                mc.getDeltaTracker().getGameTimeDeltaPartialTick(!mc.level.tickRateManager().isFrozen())));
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
        Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        float hud = hudFov(camera);
        if (hud > 1F && hud < 179F && camera.getFov() > 1F && camera.getFov() < 179F) {
            float k = (float) (Math.tan(Math.toRadians(camera.getFov() * 0.5)) / Math.tan(Math.toRadians(hud * 0.5)));
            p.x *= k;
            p.y *= k;
        }
        return p;
    }

    private static java.lang.reflect.Field hudFovField;
    private static boolean hudFovMissing;

    public static float hudFov(Camera camera) {
        if (hudFovMissing) return 70F;
        try {
            if (hudFovField == null) {
                hudFovField = Camera.class.getDeclaredField("hudFov");
                hudFovField.setAccessible(true);
            }
            return hudFovField.getFloat(camera);
        } catch (ReflectiveOperationException | RuntimeException e) {
            hudFovMissing = true;
            GunFeel.LOGGER.warn("No Camera.hudFov, tracers assume 70", e);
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
        return config.velocity >= 5F && (colors(config) != NONE || ExplosiveAmmo.shell(config));
    }

    // the muzzle of the gun in this player's hands, in the world, while it is drawn in first person (in the last half
    // second), or null
    public static @org.jspecify.annotations.Nullable Vec3 drawnMuzzle() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || GunClock.nanos() - muzzleTime >= 500_000_000L || !mc.options.getCameraType().isFirstPerson()) return null;
        Camera camera = mc.gameRenderer.mainCamera();
        Vector3f w = camera.rotation().transform(new Vector3f(MUZZLE));
        return camera.position().add(w.x, w.y, w.z);
    }

    // true when this bullet type's tracer is drawn here instead of by NTM
    public static boolean replaces(BulletConfig config) {
        return serverAnnounces && Config.tracers && config != null && config.velocity >= 5F && colors(config) != NONE;
    }

    @SuppressWarnings("unchecked")
    private static int[] colors(BulletConfig config) {
        int[] c = COLORS.get(config);
        if (c != null) return c;
        c = NONE;
        try {
            Field f = RenderBulletMK4.class.getDeclaredField("RENDERERS");
            f.setAccessible(true);
            Map<BulletConfig, RenderBulletMK4.Tracer> renderers = (Map<BulletConfig, RenderBulletMK4.Tracer>) f.get(null);
            RenderBulletMK4.Tracer tracer = renderers.get(config);
            // a round of the mod's (a config NTM did not make, so none of its own): its lookalike's, NTM's too (drawn by
            // NTM with ours off)
            BulletConfig like = acup.gunfeel.ammo.NewAmmo.lookalike(config);
            if (tracer == null && like != config && (tracer = renderers.get(like)) != null) RenderBulletMK4.setRenderer(config, tracer);
            if (tracer != null) {
                RenderBulletMK4.State state = new RenderBulletMK4.State();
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
        MobSmoke.tracer(p.id());
        Rng.announce(p.id());
        serverAnnounces = true;
        if (!Config.tracers && !Config.bulletHoles && !Config.bulletFx) {
            HitReports.untracked(p);
            return;
        }
        if (p.config() < 0 || p.config() >= BulletConfig.configs.size()) return;
        BulletConfig config = BulletConfig.configs.get(p.config());
        if (config.velocity < 5F) return;
        int[] c = colors(config);
        if (c == NONE && ExplosiveAmmo.shell(config)) c = UNDRAWN;
        if (c == NONE) {
            HitReports.untracked(p);
            return;
        }
        ClientSmoke.packet();
        Shot s = new Shot(p, config, c, flightTime());
        Minecraft mc = Minecraft.getInstance();
        // the player's own shot leaves the muzzle drawn in their hands
        Vec3 muzzle = mc.player != null && p.owner() == mc.player.getId() ? drawnMuzzle() : null;
        if (muzzle != null) {
            s.muzzleOffset = muzzle.subtract(s.start);
            if (TracerFlight.farMuzzle(s.muzzleOffset.x, s.muzzleOffset.y, s.muzzleOffset.z)) s.muzzleOffset = Vec3.ZERO;
            if (GunFeel.LOGGER.isDebugEnabled()) {
                Camera camera = mc.gameRenderer.mainCamera();
                // both points in view space (x right, y up, -z forward), for debug.log
                Vector3f st = new Vector3f((float) (s.start.x - camera.position().x), (float) (s.start.y - camera.position().y), (float) (s.start.z - camera.position().z));
                camera.rotation().conjugate(new org.joml.Quaternionf()).transform(st);
                GunFeel.LOGGER.debug("tracer muzzle view {} start view {} fov {} hud {} offset {}", MUZZLE, st, camera.getFov(), hudFov(camera), s.muzzleOffset);
            }
        }
        acup.gunfeel.water.WaterFx.traced(p.id());
        // under water: a gas bubble at the muzzle, no flash
        if (mc.level != null) acup.gunfeel.water.WaterFx.fired(mc.level, s.start.add(s.muzzleOffset), s.v, config);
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
        RECENT_SHOTS.put(s.id,s);
        if(RECENT_SHOTS.size()>512)RECENT_SHOTS.remove(RECENT_SHOTS.keySet().iterator().next());
        if (SHOTS.size() > 512) SHOTS.remove(0).gone = true;
        BulletFx.fly(() -> s.at(Math.min(age(s), Double.isNaN(s.end) ? s.lifeTicks : s.end)),
                () -> !s.gone && Double.isNaN(s.end) && age(s) < s.lifeTicks);
    }

    // /gunfeel clearholes: every hole, scratch and scorch mark in this world, and the ones still to be made; how many
    public static int clearHoles() {
        int n = HOLES.size() + PENDING.size();
        HOLES.clear();
        PENDING.clear();
        HoleDecals.clear();
        return n;
    }

    public static void clear() {
        for (Shot s : SHOTS) s.gone = true;
        SHOTS.clear();
        RECENT_SHOTS.clear();
        HitReports.clear();
        HOLES.clear();
        PENDING.clear();
        HoleDecals.clear();
        RenderedMesh.clear();
        FLIGHT_CLOCK.reset();
        lastFrame = Double.NaN;
        serverAnnounces = false;
    }

    public static void submit(SubmitCustomGeometryEvent event) {
        if (ribbons != null) ribbons.beginFrame(RenderPort26.frameNumber());
        if(HoleBenchMetrics.ENABLED) HoleBenchmark.applyMode();
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Vec3 cam = event.getLevelRenderState().cameraRenderState.pos;
        long now = GunClock.nanos();
        // a frame's worth of flight, so a fast bullet's tracer does not break into dashes
        double tickNow = flightTime();
        double frameTicks = TracerGeometry.frameTicks(tickNow, lastFrame);
        lastFrame = tickNow;
        // one screen pixel at one block away, for the tracer's least width
        Minecraft m = Minecraft.getInstance();
        float pixel = TracerGeometry.pixel(m.options.fov().get(), m.getWindow().getHeight());
        TracerRibbons.Batch streaks = ribbons().begin();
        BOUNCED.clear();
        Iterator<Shot> it = SHOTS.iterator();
        while (it.hasNext()) {
            Shot s = it.next();
            double t = Math.max(0, tickNow - s.born);
            long pf = Perf.start();
            fly(s, level, Math.min(t, s.lifeTicks));
            Perf.add(Perf.FLY, pf);
            if (s.waterFx != null) waterFx(s, level, t);
            var segment = TracerGeometry.segment(t, s.end, s.lifeTicks, Config.tracerLength, s.speed, frameTicks);
            double head = segment.head(), tail = segment.tail();
            boolean expired = segment.expired();
            ClientSmoke.segment(t, expired);
            if (expired) {
                if (TestLog.client && Double.isNaN(s.end)) TestLog.c(s.id, "end", "by", "life", "at", s.at(s.lifeTicks));
                if (s.reports && Double.isNaN(s.end)) HitReports.tested(s.id, Double.POSITIVE_INFINITY);
                s.gone = true;
                it.remove();
                continue;
            }
            // in water: the round itself, seen (water effects)
            if (Double.isNaN(s.end) || head < s.end - 1e-6) {
                Vec3 at = s.at(head);
                double wf = s.waterPath != null ? s.waterPath.fAt(Vecs.of(at)) : s.waterF;
                Vec3 vel = new Vec3(s.v.x, TracerFlight.vy(s.v.y, s.g, head), s.v.z);
                double k = s.waterF > 0 ? wf / s.waterF : 1;
                acup.gunfeel.water.SunkBullets.flying(level, s.config, at, vel, wf, vel.length() * k);
            }
            if (streaks == null || !Config.tracers || !s.drawn || !segment.visible()) continue;
            s.ribbon(streaks, head, tail, cam, pixel);
        }
        SHOTS.addAll(BOUNCED);
        for(var bounced:BOUNCED)RECENT_SHOTS.put(bounced.id,bounced);
        BOUNCED.clear();
        if (streaks != null) RenderPort26.submitAt(event, cam, now, acup.gunfeel.host.render.Intent.QUEUE, streaks);
        makePending();
        long pd = Perf.start();
        holes(event, cam, now);
        Perf.add(Perf.HOLE_DRAW, pd);
        Perf.frame(SHOTS.size(), HOLES.size());
    }

    // the shot's water events up to t (and not past where it hit something), to the effects
    private static void waterFx(Shot s, ClientLevel level, double t) {
        double upTo = Double.isNaN(s.end) ? t : Math.min(t, s.end);
        var it = s.waterFx.iterator();
        while (it.hasNext()) {
            Object[] q = it.next();
            if ((double) q[0] > upTo + 1e-9) continue;
            it.remove();
            acup.gunfeel.water.WaterFx.tracerEvent(level, (acup.gunfeel.water.LiquidEvents.Hit) q[1], s.config);
        }
    }

    // the point of the tested path at t ticks. The first tick runs straight from the shooter's eyes to where the
    // bullet is after it, as the server tests it (a bend at the muzzle would cut corners the server's bullet passes)
    private static Vec3 tested(Shot s, double t) {
        Vec3 e = s.eye;
        TracerFlight.tested(s.start.x, s.start.y, s.start.z, s.v.x, s.v.y, s.v.z, s.g, e != null,
                e == null ? 0 : e.x, e == null ? 0 : e.y, e == null ? 0 : e.z, t, VEC);
        return new Vec3(VEC[0], VEC[1], VEC[2]);
    }

    // scratch for TracerFlight's points, read at once into a Vec3 (the render thread's)
    private static final double[] VEC = new double[3];

    // test the bullet's path up to t ticks against blocks and entities; stops it at the first thing it meets. A tick
    // at a time, as the server moves it: water changes the speed only at a tick's end (a slow frame spans several)
    private static void fly(Shot s, ClientLevel level, double t) {
        TracerFlight.fly(s, level, t);
    }

    private static void flyStep(Shot s, ClientLevel level, double t) {
        // a trace: the path is tested a whole tick at a time, as the server moves the bullet, and up to the whole tick
        // past the server's stop, so where it meets a block hangs neither on the frames nor on when the stop came
        t = TracerFlight.stepTo(t, s.confirmedEnd, Trace.ON);
        if (!Double.isNaN(s.end) || t <= s.checked) return;
        // water: not past where it cuts this piece
        water(s, level);
        if (!Double.isNaN(s.waterCut)) t = Math.min(t, s.waterCut);
        if (t <= s.checked) {
            // water cut it where the last step ended (a stop or a skip right at a tick's start)
            waterEnd(s, s.checked);
            return;
        }
        TestLog.shot(s.id);
        // the real path, without the muzzle offset, decides what is hit
        Vec3 ra = tested(s, s.checked), rb = tested(s, t);
        List<BlockHitResult> through = new ArrayList<>();
        Vec3 dir = rb.subtract(ra);
        double len = dir.length();
        double hitEntity = Double.NaN;
        if (len > 1e-6 && s.id<0 && !s.config.doesPenetrate) {
            AABB area = new AABB(ra, rb).inflate(1.0);
            java.util.function.Predicate<Entity> filter = e -> e.isPickable() && e.isAlive() && e.getId() != s.owner && !(e instanceof net.minecraft.world.entity.projectile.Projectile);
            for (Entity e : ModelHits.candidates(level, null, level.getEntities((Entity) null, area, filter), area, filter)) {
                var hit = e.getBoundingBox().inflate(0.3).clip(ra, rb);
                if (hit.isPresent()) {
                    double d = hit.get().distanceTo(ra);
                    if (Double.isNaN(hitEntity) || d < hitEntity) hitEntity = d;
                }
            }
        }
        // this player's own bullet: the models drawn here decide what it hits, and the server takes it (ClientHits)
        List<HitReports.Met> met = len > 1e-6 && s.reports ? HitReports.meet(level, s.owner,
                s.born - s.rootBorn + s.checked >= s.config.selfDamageDelay, s.checked <= 0 && s.born == s.rootBorn, ra, rb) : List.of();
        if (!met.isEmpty() && !s.config.doesPenetrate) hitEntity = met.getFirst().distance();
        // blocks it pierces (PassableClip.pierced, as the server has it): a hole where it goes in and where it comes out.
        // A mob's laser shot goes through glass, no hole on it (BeamLasers)
        Vec3 at = ra;
        BlockHitResult block = BeamLasers.clip(level, s.config, at, rb, through::add);
        for (int i = 0; i < 16 && len > 1e-6 && block.getType() != HitResult.Type.MISS; i++) {
            if (!Double.isNaN(hitEntity) && hitEntity < block.getLocation().distanceTo(ra)) break;
            Vec3 unit = dir.scale(1.0 / len);
            BlockPos pos = block.getBlockPos().immutable();
            if (s.config.onImpact != null) { // explosive: goes off on the first block
                logStop(s, level, block, "explosive", Float.NaN);
                break;
            }
            boolean once = PassableClip.paidOnce(block), known = once && s.pierced.contains(pos);
            BlockHitResult out = PassableClip.exit(level, block, unit);
            if (out == null) {
                logStop(s, level, block, "no_exit", Float.NaN);
                break;
            }
            // behind water f² of the damage, as the server has it (WaterTick.k)
            float wk = waterK(s, block.getLocation());
            float left = known ? s.damage : wk == 1F ? PassableClip.pierced(level, block, out, s.damage, s.config, s.penetration)
                    : wk <= 0F ? -1F : PassableClip.pierced(level, block, out, s.damage * wk, s.config, s.penetration) / wk;
            waterHole = waterHole(s, block.getLocation());
            if (left < 0F) {
                logStop(s, level, block, "held", (float) block.getLocation().distanceTo(out.getLocation()));
                break;
            }
            if (TestLog.client && !known) TestLog.c(s.id, "block", "block", level.getBlockState(pos), "pos", pos, "at", block.getLocation(),
                    "material", WorldLog.material(level, block), "result", "pierce", "damage", s.damage, "left", left,
                    "path", block.getLocation().distanceTo(out.getLocation()));
            standBlock(s, pos);
            if (!known) {
                if (once) s.pierced.add(pos);
                s.damage = left;
                // from one steel panel straight into the next (two stacked steel corners): no hole, sound or particles
                // on the face between them, where nothing shows; it went into this one from inside the last
                if (!once || !fromInside(level, block, unit)) hit(level, block, s.config, unit, false);
                // a window: one hole, seen from both sides, and no second one a pixel behind it
                if (once && !against(level, out)) hit(level, out, s.config, unit.scale(-1.0), false);
            }
            // it comes out beyond this step's end: inside the block till the next one
            if (out.getLocation().distanceTo(ra) >= len) {
                block = BlockHitResult.miss(rb, block.getDirection(), BlockPos.containing(rb));
                break;
            }
            at = out.getLocation().add(unit.scale(1e-3));
            block = BeamLasers.clip(level, s.config, at, rb, through::add);
        }
        double reach = block.getType() == HitResult.Type.MISS ? rb.distanceTo(ra) : block.getLocation().distanceTo(ra);
        if (block.getType() != HitResult.Type.MISS) waterHole = waterHole(s, block.getLocation());
        if (!Double.isNaN(hitEntity) && hitEntity >= reach) hitEntity = Double.NaN;
        // the hits before what stops it (the first one, unless it goes through mobs)
        for (var m : met) {
            if (m.distance() >= reach) break;
            HitReports.hit(s.id, m, TracerFlight.hitTime(s.born, s.rootBorn, s.checked, t, m.distance(), len));
            if (TestLog.client) TestLog.c(s.id, "client_hit", "target", m.entity().getId(), "zone", m.zone(), "at", m.point());
            if (!s.config.doesPenetrate) break;
        }
        Vec3 stop = rb;
        if (!Double.isNaN(hitEntity)) {
            s.end = TracerFlight.endByEntity(s.checked, t, hitEntity, len);
            TracerFlight.along(ra.x, ra.y, ra.z, dir.x, dir.y, dir.z, hitEntity / len, VEC);
            stop = new Vec3(VEC[0], VEC[1], VEC[2]);
            if (TestLog.client) TestLog.c(s.id, "end", "by", "entity", "at", stop);
        } else if (block.getType() != HitResult.Type.MISS) {
            s.end = TracerFlight.endByBlock(s.checked, t, reach, len);
            stop = block.getLocation();
            standBlock(s, block.getBlockPos());
            // through shallow water into the bottom: its crumbs (WaterTick.blocks has it for the bullet)
            if (s.waterPath != null) {
                var bottom = s.waterPath.bottom(Vecs.of(stop), block.getDirection().get3DDataValue());
                if (bottom != null) {
                    if (s.waterFx == null) s.waterFx = new java.util.ArrayList<>();
                    s.waterFx.add(new Object[] {s.end, bottom});
                }
            }
            if (TestLog.client) TestLog.c(s.id, "end", "by", "block", "block", level.getBlockState(block.getBlockPos()), "pos", block.getBlockPos(), "at", stop);
            Vec3 vel = new Vec3(s.v.x, TracerFlight.vy(s.v.y, s.g, s.end), s.v.z);
            if (len > 1e-6 && ricochet(s, level, block, vel)) {
                // NTM's standard ricochet: a scratch, no hit effects (the server plays the ricochet's sound; on steel
                // ours, BulletFx.ricochetSound); the bullet flies on mirrored on the face's axis unless that was its last
                if (TestLog.client) TestLog.c(s.id, "ricochet", "block", level.getBlockState(block.getBlockPos()), "pos", block.getBlockPos(),
                        "material", WorldLog.material(level, block.getBlockPos()), "result", "bounced", "bounce", s.ricochets + 1);
                if (holes(s.config)) {
                    scratch = vel.normalize();
                    try {
                        addHole(level, block, s.config, vel.normalize());
                    } finally {
                        scratch = null;
                    }
                }
                if (s.ricochets < s.config.maxRicochetCount) {
                    int ax = block.getDirection().getAxis().ordinal();
                    long left = TracerFlight.left(s.lifeTicks, s.end);
                    if (left > 0) {
                        // in water this tick: it bounces on at the f, damage and opening it has where it bounced, as the
                        // server's bullet (WaterTick.end), not at the tick's start
                        var wp = s.waterPath;
                        double q = wp != null && s.waterF > 0 ? TracerFlight.ratio(wp.fAt(Vecs.of(stop)), s.waterF) : 1;
                        TracerFlight.bounce(ax, vel.x, vel.y, vel.z, q, VEC);
                        Shot bounced = new Shot(s, stop, new Vec3(VEC[0], VEC[1], VEC[2]), s.born + s.end, left);
                        if (wp != null) {
                            bounced.waterF = s.waterF * q;
                            bounced.damage = s.damage * TracerFlight.k(q);
                            bounced.waterOpened = wp.openedAt(wp.t(Vecs.of(stop)));
                        }
                        BOUNCED.add(bounced);
                    }
                }
            } else if (len > 1e-6 && !ExplosiveAmmo.heavy(s.config)) {
                hit(level, block, s.config, dir.scale(1.0 / len), s.config.onImpact != null);
            }
        }
        if (!s.whizzed || !s.suppressed) {
            BulletFx.Pass pass = BulletFx.pass(s.owner, ra, stop);
            if (pass != null) {
                if (!s.whizzed) s.whizzed = BulletFx.whizz(level, pass, s.speed);
                if (!s.suppressed) s.suppressed = Suppression.pass(s.owner, s.config, pass.d(), s.speed);
            }
        }
        // blocks it flew through on the way (leaves): their crumbs, no hole
        if (len > 1e-6) {
            double far = stop.distanceToSqr(ra);
            for (BlockHitResult h : through) if (h.getLocation().distanceToSqr(ra) < far) {
                if (TestLog.client) TestLog.c(s.id, "through", "block", level.getBlockState(h.getBlockPos()), "pos", h.getBlockPos(), "at", h.getLocation());
                BulletFx.blockHit(level, h, dir.scale(1.0 / len), s.config.onImpact != null);
            }
        }
        s.checked = t;
        waterHole = 1F;
        waterEnd(s, t);
        if(!Double.isNaN(s.confirmedEnd) && t>=s.confirmedEnd)s.end=s.confirmedEnd;
        // how far its path is tested: done when it stopped and goes on as no other piece
        if (s.reports) HitReports.tested(s.id, Double.isNaN(s.end) ? s.born - s.rootBorn + t
                : goesOn(s) ? s.born - s.rootBorn + s.end : Double.POSITIVE_INFINITY);
        strike(s);
        TestLog.shot(-1);
    }

    // the piece stopped and goes on as no other (a bounce, water's turn): where it stopped counts near the player once
    private static void strike(Shot s) {
        if (s.struck || Double.isNaN(s.end) || goesOn(s)) return;
        s.struck = true;
        Suppression.impact(s.owner, s.config, s.at(s.end), s.speed);
    }

    // a piece of the same bullet begun after this one (a bounce, water's turn)
    private static boolean goesOn(Shot s) {
        for (Shot b : BOUNCED) if (b.id == s.id && b != s && b.born >= s.born) return true;
        return false;
    }

    // water cut this piece by t: it stops, or goes on as a new piece, slower or turned
    private static void waterEnd(Shot s, double t) {
        if (!Double.isNaN(s.end) || Double.isNaN(s.waterCut) || t < s.waterCut - 1e-9) return;
        s.end = s.waterCut;
        Shot next = waterNext(s);
        if (next != null) BOUNCED.add(next);
        else if (TestLog.client) TestLog.c(s.id, "end", "by", "water", "at", s.at(s.end));
    }

    // a hole's size behind water, × (0.5 + 0.5·f) where it is (the hole code reads it while fly makes one)
    private static float waterHole = 1F;

    private static float waterHole(Shot s, Vec3 at) {
        double f = s.waterPath != null ? s.waterPath.fAt(Vecs.of(at)) : s.waterF;
        return (float) acup.gunfeel.water.WaterPath.holeScale(f);
    }

    // what is left of the piece's damage at a point of this tick's path (WaterTick.k)
    private static float waterK(Shot s, Vec3 at) {
        if (s.waterPath == null || s.waterF <= 0) return 1F;
        return TracerFlight.k(TracerFlight.ratio(s.waterPath.fAt(Vecs.of(at)), s.waterF));
    }

    // the water on the piece's next tick of path, worked out as the server's bullet does it (WaterTick): a whole tick
    // at a time, the speed changing at the tick's end, the path cut at a stop or a skip
    private static void water(Shot s, ClientLevel level) {
        int k = TracerFlight.tick(s.checked);
        if (k == s.waterTick || !Double.isNaN(s.waterCut)) return;
        s.waterTick = k;
        s.waterPath = null;
        var settings = acup.gunfeel.water.WaterPath.Settings.current();
        if (!settings.on() || k >= s.lifeTicks) return;
        var cls = acup.gunfeel.water.WaterClasses.of(s.config);
        boolean fuze = acup.gunfeel.water.WaterClasses.fuze(s.config).any();
        if (fuze) settings = settings.fuzed();
        Vec3 a = tested(s, k), b = tested(s, k + 1);
        var r = acup.gunfeel.water.WaterPath.trace(level, a, b, s.waterF, cls, acup.gunfeel.water.WaterClasses.expansion(s.config),
                s.waterOpened, s.waterSkips, acup.gunfeel.water.WaterTick.seed(s.id, s.waterSkips), settings, null);
        if (r.events.isEmpty() && r.water <= 0) return;
        s.waterPath = r;
        // as the server has it (WaterTick.fuze): an impact fuze from the air goes off where it meets the surface
        if (fuze && acup.gunfeel.water.WaterSettings.fuze()) for (var e : r.events) {
            if (e.type() != acup.gunfeel.water.WaterEvents.Type.ENTER) continue;
            s.waterCut = k + r.t(e.at());
            s.waterFuzed = true;
            return;
        }
        if (!r.events.isEmpty()) {
            if (s.waterFx == null) s.waterFx = new java.util.ArrayList<>();
            for (var e : r.events) s.waterFx.add(new Object[] {k + r.t(e.at()), e});
        }
        acup.gunfeel.water.WaterFx.tracerTick(level, r);
        if (r.cut()) s.waterCut = k + r.t(r.end());
        else if (r.f < s.waterF - 1e-12 && k + 1 < s.lifeTicks) s.waterCut = k + 1;
    }

    // the piece that goes on after water cut this one (null: water stopped it). As on the server: after a skip it
    // waits at the surface till the tick's end, then flies off turned
    private static Shot waterNext(Shot s) {
        var r = s.waterPath;
        if (r == null || r.stop != null || s.waterF <= 0 || s.waterFuzed) return null;
        int k = s.waterTick;
        double at = k + 1;
        long left = TracerFlight.left(s.lifeTicks, at);
        if (left <= 0) return null;
        double f = r.skip != null ? r.skip.f() : r.f, ratio = TracerFlight.ratio(f, s.waterF);
        Vec3 from = r.skip != null ? Vecs.mc(r.skip.at()) : tested(s, at);
        var d = r.skip != null ? r.skip.dir() : null;
        TracerFlight.afterWater(s.v.x, s.v.y, s.v.z, s.g, at, d != null, d == null ? 0 : d.x(), d == null ? 0 : d.y(), d == null ? 0 : d.z(), ratio, VEC);
        Vec3 v = new Vec3(VEC[0], VEC[1], VEC[2]);
        return new Shot(s, from, v, s.born + at, left, f, s.waterSkips + (r.skip != null ? 1 : 0), s.damage * TracerFlight.k(ratio));
    }

    // NTM's steel panels: the only blocks the two rules below hold for (any other pair keeps its holes between them:
    // a grate against a scaffold, glass against glass)
    private static final java.util.Set<String> PANELS = java.util.Set.of("hbm:steel_corner", "hbm:steel_wall");

    private static boolean panel(BlockState state) {
        return PANELS.contains(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    // the bullet went into this steel panel straight from inside the last one: no hole where it went in
    private static boolean fromInside(ClientLevel level, BlockHitResult hit, Vec3 unit) {
        if (!hit.isInside() || !panel(level.getBlockState(hit.getBlockPos()))) return false;
        BlockPos was = BlockPos.containing(hit.getLocation().subtract(unit.scale(2e-3)));
        return panel(level.getBlockState(was));
    }

    // the steel panel's face lies against another panel's solid part (the bullet goes on straight into it): a hole
    // there could not be seen, it would only spill onto the faces around
    private static boolean against(ClientLevel level, BlockHitResult hit) {
        if (!panel(level.getBlockState(hit.getBlockPos()))) return false;
        Direction f = hit.getDirection();
        Vec3 p = hit.getLocation().add(f.getStepX() * 1e-3, f.getStepY() * 1e-3, f.getStepZ() * 1e-3);
        BlockPos n = BlockPos.containing(p);
        if (n.equals(hit.getBlockPos())) return false;
        BlockState st = level.getBlockState(n);
        if (!panel(st)) return false;
        net.minecraft.world.phys.shapes.VoxelShape shape = st.getCollisionShape(level, n);
        if (shape.isEmpty()) return false;
        Vec3 local = p.subtract(n.getX(), n.getY(), n.getZ());
        for (AABB b : shape.toAabbs()) if (b.contains(local)) {
            dbg("  no hole at {}: its face lies against {}", hit.getLocation(), n);
            return true;
        }
        return false;
    }

    // the test log: the bullet stops at this block on the client (the hit itself: "end" below in fly)
    private static void logStop(Shot s, ClientLevel level, BlockHitResult hit, String why, float path) {
        if (!TestLog.client) return;
        BlockPos pos = hit.getBlockPos();
        TestLog.c(s.id, "block", "block", level.getBlockState(pos), "pos", pos, "at", hit.getLocation(), "material", WorldLog.material(level, hit),
                "result", "stop", "why", why, "damage", s.damage, "path", Float.isNaN(path) ? null : path);
    }

    // NTM's standard ricochet (BulletConfig.LAMBDA_STANDARD_RICOCHET) as the server has it: a bullet without an impact
    // effect meeting a face at no more than its ricochetAngle bounces off; glass (hat instrument) and glowstone break
    private static boolean ricochet(Shot s, ClientLevel level, BlockHitResult hit, Vec3 vel) {
        BulletConfig c = s.config;
        if (c.onImpact != null || c.onRicochet != BulletConfig.LAMBDA_STANDARD_RICOCHET) return false;
        BlockState state = level.getBlockState(hit.getBlockPos());
        if (state.isAir()) return false;
        // the decision is core's (Ricochet); what NTM's ricochet breaks and the rules asked first, in the order they were
        boolean breaks = state.instrument() == net.minecraft.world.level.block.state.properties.NoteBlockInstrument.HAT
                || state.is(net.minecraft.world.level.block.Blocks.GLOWSTONE);
        boolean rule = !breaks && BulletRules.ricochet(Cells.ruleState(level, hit.getBlockPos(), state));
        Direction f = hit.getDirection();
        return Ricochet.bounces(breaks, rule, f.getStepX(), f.getStepY(), f.getStepZ(), vel.x, vel.y, vel.z, c.ricochetAngle);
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

    static void dbg(String fmt, Object... args) {
        if (debugHoles) GunFeel.LOGGER.info("[holedebug] " + fmt, args);
    }

    // a triangle's corners, for the hole debug log
    private static String corners(RenderedMesh.Tri t) {
        return v(t.corner(0)) + " " + v(t.corner(1)) + " " + v(t.corner(2));
    }

    private static String v(Vec3 p) {
        return String.format(java.util.Locale.ROOT, "(%.4f %.4f %.4f)", p.x, p.y, p.z);
    }

    private static String v(Vector3d p) {
        return String.format(java.util.Locale.ROOT, "(%.4f %.4f %.4f)", p.x, p.y, p.z);
    }

    // holes waiting to be made: a burst's holes (a shotgun, explosive rounds into a scaffold) are made over the next
    // frames, as many as fit in HOLE_BUDGET_NS a frame (at least one), instead of all in the frame they were hit
    // fx: the hit's sound and particles wait for the hole (a machine: where its model is met, not its hitbox); 0 none,
    // 1 a hit, 2 an explosive round's
    private record Pending(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir, Vec3 scratch, int shot, int fx) {
    }

    private static final ArrayDeque<Pending> PENDING = new ArrayDeque<>();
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
        if(!holes(config))return;
        PENDING.addLast(new Pending(level,hit,config,packet.direction(),null,packet.shot(),0));
    }
    static int pendingHoles() { return PENDING.size(); }
    // the hole frames' stand (HoleFrameStand): a hole as a bullet's, its marks from the shot's number, no particles or sound
    static void standHole(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir, int shot) {
        PENDING.addLast(new Pending(level, hit, config, dir, null, shot, 0));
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
    private static final long HOLE_BUDGET_NS = 3_000_000L;

    // whether a hit of this round leaves a hole (the rubber slug and the nuclear .50 none: NewAmmo.noHole)
    private static boolean holes(BulletConfig config) {
        return Config.bulletHoles && !acup.gunfeel.ammo.NewAmmo.noHole(config);
    }

    private static void addHole(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir) {
        PENDING.addLast(new Pending(level, hit, config, dir, scratch, TestLog.shot(), 0));
    }

    // a hit's hole and its sound and particles. On a machine (a multiblock's cell, a block a renderer draws) its hitbox
    // is not what is seen: the effects wait for the hole and go where it is made; no hole there (the bullet met the
    // hitbox where nothing is drawn), none. Elsewhere at once.
    private static void hit(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir, boolean explosive) {
        BlockState state = level.getBlockState(hit.getBlockPos());
        boolean machine = Cells.ruleState(level, hit.getBlockPos(), state) != state
                || state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL;
        if (holes(config) && machine) {
            PENDING.addLast(new Pending(level, hit, config, dir, scratch, TestLog.shot(), explosive ? 2 : 1));
            return;
        }
        if (holes(config)) addHole(level, hit, config, dir);
        long px = Perf.start();
        BulletFx.blockHit(level, hit, dir, explosive);
        Perf.add(Perf.FX, px);
    }

    // A fragment grenade's holes (FragFx): small ones, made by the same code as a bullet's. All the holes of one burst
    // are born together, so they count as one hit against holeMax; they wait their turn in the queue under the same time
    // budget as the others. `fx`: the hit's particles and sound as well.
    private record FragHit(ClientLevel level, BlockHitResult hit, Vec3 dir, BulletConfig config, long born, float scale, boolean fx) {
    }

    private static final ArrayDeque<FragHit> FRAG = new ArrayDeque<>();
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
        // a flood of bursts (a stand, a crowd) does not pile up holes the budget cannot make for minutes
        if (FRAG.size() >= FRAG_QUEUE_MAX) return;
        if (Config.bulletHoles || fx) FRAG.addLast(new FragHit(level, hit, dir, config, born, scale, fx));
    }

    static final int FRAG_QUEUE_MAX = 240;

    static int pendingFragmentHits() { return FRAG.size(); }

    static void clearFragmentQueue() { FRAG.clear(); }

    // dev (FragStand): holes made so far, kept ones or not (at the limit, a new hit's holes push the oldest's out)
    static int holesMadeTotal() { return holesMade; }

    private static void makeFragments(long from, ClientLevel now) {
        int made = 0;
        while (!FRAG.isEmpty() && (made == 0 || GunClock.nanos() - from < HOLE_BUDGET_NS)) {
            FragHit f = FRAG.pollFirst();
            if (f.level() != now) continue;
            if (Config.bulletHoles) {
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
            if (f.fx()) BulletFx.blockHit(f.level(), f.hit(), f.dir(), false);
            made++;
        }
    }

    private static void makePending() {
        long from = GunClock.nanos();
        int made = 0;
        ClientLevel now = Minecraft.getInstance().level;
        makeFragments(from, now);
        while (!PENDING.isEmpty() && (made == 0 || GunClock.nanos() - from < HOLE_BUDGET_NS)) {
            Pending p = PENDING.pollFirst();
            if (p.level() != now || !Config.bulletHoles) continue;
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
            if(holesMade!=before)ExplosiveSmoke.hole(p.config(),((Hole) HOLES.peekLast().host).size());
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
            made++;
        }
    }

    // holes made so far (the test log tells a made hole from one given up)
    private static int holesMade;
    // the last hole made went on a machine's window (MachineGlass): its sound and crumbs are glass's
    private static boolean metWindow;

    // the blast stand's bullets (BlastStand): the blocks each shot went through or stopped in, as its holes are made
    static java.util.Map<Integer, java.util.Set<BlockPos>> standHoles;

    private static void standBlock(Shot s, BlockPos pos) {
        if (standHoles != null && s.id >= 0) standHoles.computeIfAbsent(s.id, k -> new java.util.HashSet<>()).add(pos.immutable());
    }

    private static void addMade(Hole h) {
        holesMade++;
        HOLES.addLast(decal(h));
        if (h.follow() != null) following = true;
    }

    // the hole as core draws it (HoleDecals), this record its host
    private static HoleDecal decal(Hole h) {
        Mask m = h.mask();
        Direction f = h.face();
        Follow follow = h.follow();
        HoleDecal d = new HoleDecal(h.pos().x, h.pos().y, h.pos().z, f.getAxis().ordinal(), f.getAxisDirection().getStep(), h.turn(), h.born(),
                h.light(), h.kind(), h.size(), h.rect(), m == null ? 0 : m.u0(), m == null ? 0 : m.v0(), m == null ? 0 : m.w(), m == null ? 0 : m.h(),
                m == null ? null : m.solid(), h.plane(), h.late(), h.cull(), h.mesh(), h.front(), h.drawn(), h.machine(), follow != null, h);
        if (follow != null) d.moved(follow.pos.x, follow.pos.y, follow.pos.z, follow.mesh, follow.light);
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
        public boolean transparent(BakedQuad q, int x, int y) { return q.materialInfo().sprite().contents().isTransparent(0, x, y); }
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
        public long[] shape(BlockState st) { return PassableClip.shape(st); }
        public boolean shell(BlockState st) { return PassableClip.shell(st); }
        public BlockState ruleState(ClientLevel l, BlockPos p, BlockState st) { return Cells.ruleState(l, p, st); }
        public boolean scorch(Object config) { return ((BulletConfig) config).onImpact != null; }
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
        public int light(ClientLevel l, BlockPos p) { return LightCoordsUtil.getLightCoords(l, p); }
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
            GunFeel.LOGGER.info("Bullet hole on {} took {} ms: renderers {}, block models {}, hit point {}, pieces {}, hidden test {}, shadow {}, cells {}, meshes {} ({} triangles, {} near, {} pieces, {} polygons)",
                    level.getBlockState(pos), took / 1_000_000L, ms(renderers), ms(models), ms(hit), ms(pieces), ms(hide), ms(shade),
                    ms(cells), ms(System.nanoTime() - meshesStarted), tris, near, count, polys);
        }
    }

    private static void makeHole(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 dir) {
        HOLE_MAKER.makeHole(level, hit, config, dir);
    }

    // The block's model quads, each with whether the game draws it there: a quad with a cull face the neighbour covers
    // (Block.shouldRenderFace, as the chunk mesh and RenderedMesh.models) is not drawn.
    private static Map<BakedQuad, Boolean> drawnQuads(ClientLevel level, BlockPos at, BlockState st) {
        Map<BakedQuad, Boolean> out = new java.util.LinkedHashMap<>();
        var model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(st);
        List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(net.minecraft.util.RandomSource.create(42L), parts);
        for (var part : parts) {
            for (Direction d : Direction.values()) {
                boolean shown = net.minecraft.world.level.block.Block.shouldRenderFace(st, level.getBlockState(at.relative(d)), d);
                for (BakedQuad q : part.getQuads(d)) out.merge(q, shown, Boolean::logicalOr);
            }
            for (BakedQuad q : part.getQuads(null)) out.put(q, true);
        }
        return out;
    }

    private static long drawnChecked;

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
    // doors), each limit on its own (HoleLimits, HoleLimitsTest)
    private static int trimmedMax = -1, trimmedMachines = -1;

    private static void trimHoles() {
        trimmedMax = Config.holeMax;
        trimmedMachines = Config.holeMaxMachines;
        HoleLimits.trim(HOLES, d -> d.machine, d -> d.born, false, Config.holeMax);
        HoleLimits.trim(HOLES, d -> d.machine, d -> d.born, true, Config.holeMaxMachines);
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

    private static boolean seeThrough(TextureAtlasSprite sprite) {
        return SEE_THROUGH.computeIfAbsent(sprite, sp -> {
            var c = sp.contents();
            for (int y = 0; y < c.height(); y++) for (int x = 0; x < c.width(); x++) if (c.isTransparent(0, x, y)) return true;
            return false;
        });
    }

    // a block drawn with the translucent terrain (glass): its holes are drawn after it
    private static final Map<BlockState, Boolean> TRANSLUCENT = new java.util.IdentityHashMap<>();
    private static Object translucentOf;

    private static boolean translucent(BlockState state) {
        if (state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) return false;
        // kept per state until the models are loaded anew
        Object models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        if (models != translucentOf) {
            TRANSLUCENT.clear();
            translucentOf = models;
        }
        return TRANSLUCENT.computeIfAbsent(state, Tracers::translucentModel);
    }

    private static boolean translucentModel(BlockState state) {
        var model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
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
            var model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(st);
            List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> parts = new ArrayList<>();
            model.collectParts(net.minecraft.util.RandomSource.create(42L), parts);
            for (var part : parts) {
                for (Direction d : Direction.values()) {
                    if (!net.minecraft.world.level.block.Block.shouldRenderFace(st, level.getBlockState(at.relative(d)), d)) continue;
                    for (BakedQuad q : part.getQuads(d)) if (q.direction().getAxis() == axis) out.add(q);
                }
                for (BakedQuad q : part.getQuads(null)) if (q.direction().getAxis() == axis) out.add(q);
            }
            return out;
        });
    }

    private static TracerRibbons ribbons;

    private static TracerRibbons ribbons() {
        if (ribbons == null) ribbons = new TracerRibbons(RenderPort26.INSTANCE, new TracerRibbons.Host() {
            public float width() { return Config.tracerWidth; }
            public long start() { return Perf.start(); }
            public void drawn(int count, long started) {
                ClientSmoke.tracerDrawn(count);
                Perf.add(Perf.TRACERS, started);
            }
            public void overflow() {
                GunFeel.LOGGER.warn("All 256 tracer Part slots are busy; skipping tracer submission");
            }
        });
        return ribbons;
    }

    private static long blocksChecked;

    private static void holes(SubmitCustomGeometryEvent event, Vec3 cam, long now) {
        decals();
        if (!HoleDecals.any()) return;
        long life = HoleDecals.life();
        HoleDecals.expire(now, life);
        // the limits changed (/gunfeel quality, the config file): applied now, not when the next hole is made
        if (Config.holeMax != trimmedMax || Config.holeMaxMachines != trimmedMachines) trimHoles();
        // the block it was made on was broken, replaced or changed its shape (a door opened): gone with it. Not on
        // a change that leaves the block where it was (a door powered, a block waterlogged)
        // (four times a second, not every frame: a look at every hole's block)
        var lvl = Minecraft.getInstance().level;
        long pc = Perf.start();
        boolean checkBlocks = lvl != null && now - blocksChecked > 250_000_000L;
        if (checkBlocks) blocksChecked = now;
        if (checkBlocks) HOLES.removeIf(d -> {
            Hole h = (Hole) d.host;
            BlockState st = lvl.getBlockState(h.block());
            if (st == h.state()) return false;
            if (st.getBlock() != h.state().getBlock()) return true;
            // on a moving part: it goes with the part, not with the block's shape (a door's open state)
            if (h.follow() != null) return false;
            return net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(st.getShape(lvl, h.block()), h.state().getShape(lvl, h.block()),
                    net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME);
        });
        // holes on what a renderer draws (a door's leaf): gone when it is no longer drawn there (the door opened)
        if (lvl != null && now - drawnChecked > 300_000_000L) {
            drawnChecked = now;
            HOLES.removeIf(d -> {
                Hole h = (Hole) d.host;
                return h.drawn() && h.follow() == null && !stillDrawn(lvl, h);
            });
        }
        Perf.add(Perf.CHECKS, pc);
        long pf = Perf.start();
        if (lvl != null) follow(lvl, now);
        Perf.add(Perf.FOLLOW, pf);
        // which holes are in which batch, and the ones sent this frame (HoleDecals, at the place for QUEUE: here; and
        // under the transparency chain for OVER_GLASS: here as well, after them)
        RenderPort26.submit(event, cam, now);
    }

    // a late hole on a block of the translucent terrain: drawn under the glass as well (HolePasses)
    private static boolean under(Hole h) {
        return h.late() && h.block() != null && translucent(h.state());
    }

    // holes on glass without the transparency chain: drawn after the clouds and rain (RenderLevelStageEvent.AfterWeather),
    // which show through the glass behind them (HoleDecals, at the place for OVER_GLASS)
    public static void afterWeather(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterWeather event) {
        decals();
        RenderPort26.afterWeather(event);
    }

    // the drawing of the holes: core's (HoleDecals), through the render port, once before the first frame drawn
    private static boolean decalsReady;

    private static void decals() {
        if (decalsReady) return;
        decalsReady = true;
        HoleDecals.init(CoreServices.load(acup.gunfeel.host.render.RenderPort.class, acup.gunfeel.host.render.RenderPort.MISSING), new HoleDecals.Host() {
            @Override
            public boolean under(HoleDecal d) {
                return Tracers.under((Hole) d.host);
            }

            @Override
            public void batchDrawn() {
                ClientSmoke.holeDrawn();
            }

            @Override
            public boolean wantProbe() {
                return HoleBenchmark.wantPixelProbe();
            }

            @Override
            public void probe(Runnable reference, Runnable cached) {
                HoleVisualProbe.capture(reference, cached);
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
    public static void afterOpaqueFeatures(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueFeatures event) {
        decals();
        RenderPort26.afterOpaque(event);
    }
}
