package acup.gunfeel.water;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.particle.SpentCasing;

import acup.gunfeel.Config;
import acup.gunfeel.GunFeel;
import acup.gunfeel.Vec3d;
import acup.gunfeel.Vecs;
import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.host.render.Blend;
import acup.gunfeel.host.render.CameraFrame;
import acup.gunfeel.host.render.Intent;
import acup.gunfeel.host.render.Layouts;
import acup.gunfeel.host.render.MaterialSpec;
import acup.gunfeel.host.render.RenderSink;
import acup.gunfeel.host.render.VertexWriter;
import acup.gunfeel.render.RenderFrame1710;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.chunk.EmptyChunk;

// Bullets under water you can see (notes/water/bubble-demo.tpl.html): a low-poly model of the round (AmmoModels, as
// big next to NTM's casing of the round as the real bullet next to its case, × waterBodyScale) while it flies in water, a hollow or soft point opening into a mushroom as it goes, a light streak
// behind it fading as it slows; and once the water stopped it, a body on the client only (SunkPhysics): it drifts
// on, tumbles and sinks at 1.2 blocks a second, and lies on the bottom (waterBodyLife seconds, at most waterBodyMax).
// A bullet that hit a block is gone, as in NTM. A round with an impact fuze is no body of ours: it sinks as NTM's own
// entity and goes off at the first thing it touches (the explosives part); its model is drawn at that entity while
// it lasts. A phosphorus pellet does not burn under water, it sinks as shot does.
public final class SunkBullets {
    private SunkBullets() {
    }

    // core's: the bodies, the flying ones, their vertices (SunkRounds); here the game's rounds, world and entities
    static final SunkRounds CORE = new SunkRounds();

    // the water stopped a bullet (WaterFx on STOP): a body where it stopped, moving on at 1.5 blocks a second
    static void stopped(LiquidEvents.Hit e) {
        if (Config.waterBodyMax <= 0 || broken) return;
        try {
            body(e);
        } catch (RuntimeException x) {
            broke(x);
        }
    }

    private static void body(LiquidEvents.Hit e) {
        BulletConfig config = WaterFx.config(e);
        String ammo = WaterFx.ammo(config);
        // an impact fuze (grenades, rockets, HE and incendiary rounds): NTM's entity sinks on, the explosives part's
        if (ammo == null || config == null || WaterClasses.fuze(config).any() || WaterClasses.of(config).explosive) return;
        AmmoModels.Model m = model(config);
        if (m == null) return;
        CORE.stopped(m, ammo, e.at(), e.dir(), WaterFx.FX_RANDOM, Config.waterBodyMax, Config.waterBodyLife);
    }

    // a blast nearby (the explosives part's event): the bodies near it pushed, the farther the less
    static void blast(double x, double y, double z, double power, boolean inc) {
        CORE.blast(x, y, z, power, inc);
    }

    static void clear() {
        CORE.clear();
        frame = null;
        broken = false;
    }

    // An exception in the bodies' physics or in a model (a block of another mod in boxes, say, or a model that does not
    // load) would leave the world's drawing or the water's event and take the game with it: it is written to the log
    // once, and the rounds in water are off till this world or dimension is left
    private static boolean broken;

    private static void broke(RuntimeException e) {
        if (broken) return;
        broken = true;
        GunFeel.LOGGER.error("rounds in water failed, off till the world is left", e);
        CORE.clear();
    }

    public static int bodies() {
        return CORE.bodies();
    }

    public static int asleep() {
        return CORE.asleep();
    }

    // for the stand
    public static List<SunkPhysics.Body> list() {
        return CORE.list();
    }

    public static double physicsMs() {
        return CORE.physicsMs();
    }

    // ---- bullets in flight under water, collected from the tracers each frame ----

    // Tracers, each frame, each shot: its head, its direction, its f and speed (blocks a tick)
    public static void flying(World level, @Nullable BulletConfig config, Vec3 head, Vec3 dir, double f, double speed) {
        if (!WaterFx.on() || broken || dir.xCoord * dir.xCoord + dir.yCoord * dir.yCoord + dir.zCoord * dir.zCoord < 1e-12) return;
        if (config == null || !WaterFx.wetAt(level, head)) return;
        try {
            if (roundsScale != Config.waterBodyScale) {
                ROUNDS.clear();
                roundsScale = Config.waterBodyScale;
            }
            CORE.fly(ROUNDS.computeIfAbsent(config, SunkBullets::round), Vecs.of(head), Vecs.of(dir), f, speed);
        } catch (RuntimeException e) {
            broke(e);
        }
    }

    // a config's model, once: the frame asks for it per shot
    private static final Map<BulletConfig, SunkRounds.Round> ROUNDS = new IdentityHashMap<>();
    private static float roundsScale = Float.NaN;

    private static SunkRounds.Round round(BulletConfig config) {
        String ammo = WaterFx.ammo(config);
        AmmoModels.Model m = model(config);
        return new SunkRounds.Round(m, ammo != null && "jhp".equals(SunkRounds.variant(ammo)), m != null && m.expands ? WaterClasses.of(config).length : 0);
    }

    // the model of a round: as big next to NTM's casing of it as the real bullet next to its case, × waterBodyScale
    public static AmmoModels.@Nullable Model model(@Nullable BulletConfig config) {
        String ammo = WaterFx.ammo(config);
        if (ammo == null || config == null) return null;
        SpentCasing c = config.casing;
        AmmoModels.Casing casing = c == null || c.getType() == null ? null
                : new AmmoModels.Casing(c.getType().name(), c.getScaleX(), c.getScaleY(), c.getScaleZ());
        return AmmoModels.of("ammo_standard_" + ammo, casing, Config.waterBodyScale);
    }

    // ---- each frame: physics, then the models ----
    private static long lastNanos;
    private static final double[] EMPTY = new double[0];
    private static final SunkPhysics.World WORLD = new SunkPhysics.World() {
        private final List<AxisAlignedBB> boxes = new ArrayList<>();

        @Override
        public double[] boxes(int x, int y, int z) {
            World level = Minecraft.getMinecraft().theWorld;
            if (level == null) return EMPTY;
            Block b = level.getBlock(x, y, z);
            if (b.getMaterial() == Material.air || b.getMaterial().isLiquid()) return EMPTY;
            boxes.clear();
            AxisAlignedBB cell = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
            try {
                b.addCollisionBoxesToList(level, x, y, z, cell, boxes, null);
            } catch (RuntimeException e) {
                // a mod's block that wants the entity: taken as a whole one
                boxes.clear();
                boxes.add(cell);
            }
            if (boxes.isEmpty()) return EMPTY;
            double[] out = new double[boxes.size() * 6];
            int i = 0;
            for (AxisAlignedBB a : boxes) {
                out[i++] = a.minX;
                out[i++] = a.minY;
                out[i++] = a.minZ;
                out[i++] = a.maxX;
                out[i++] = a.maxY;
                out[i++] = a.maxZ;
            }
            return out;
        }

        @Override
        public boolean water(int x, int y, int z) {
            World level = Minecraft.getMinecraft().theWorld;
            return level != null && WaterSurface.wet(level, x, y, z);
        }

        // the block and its metadata, apart without building its boxes
        @Override
        public int block(int x, int y, int z) {
            World level = Minecraft.getMinecraft().theWorld;
            return level == null ? 0 : Block.getIdFromBlock(level.getBlock(x, y, z)) << 4 | level.getBlockMetadata(x, y, z);
        }

        // the client's blockExists is true everywhere: a chunk that did not come is an empty one
        @Override
        public boolean loaded(int x, int z) {
            World level = Minecraft.getMinecraft().theWorld;
            return level != null && !(level.getChunkFromChunkCoords(x >> 4, z >> 4) instanceof EmptyChunk);
        }
    };

    private static int solid, quads, models, streaks;
    private static SunkRounds.@Nullable Frame frame;
    private static Vec3d cam = Vec3d.ZERO;

    // the light at a model: the block's it is in
    private static final SunkRounds.Light LIGHT = (x, y, z) -> {
        World level = Minecraft.getMinecraft().theWorld;
        return level == null ? 0 : level.getLightBrightnessForSkyBlocks(x, y, z, 0);
    };

    /** once, the first world entered: the rounds' place in the frame, with the solid world */
    static void wire() {
        var port = RenderFrame1710.PORT;
        solid = port.material(new MaterialSpec("ntmgunfeel_sunk_rounds", "minecraft:core/entity", Layouts.DECAL, Blend.OPAQUE, 0, true, true, 0, 0, true,
                "ntmgunfeel:textures/particle/water_white.png", true, false));
        quads = port.material(new MaterialSpec("ntmgunfeel_sunk_streaks", "minecraft:core/position_color", Layouts.COLOR, Blend.TRANSLUCENT, 0, true, false,
                0, 0, false, null, false, false));
        models = port.part(out -> write(out, false));
        streaks = port.part(out -> write(out, true));
        port.drawer(Intent.QUEUE, SunkBullets::draw);
    }

    private static void write(VertexWriter out, boolean streak) {
        SunkRounds.Frame f = frame;
        if (broken || f == null) return;
        try {
            if (streak) SunkRounds.streaks(out, f.flying(), cam);
            else CORE.models(out, f, cam, 0.5F, 0.5F, LIGHT);
        } catch (RuntimeException e) {
            broke(e);
        }
    }

    @Hook(HookPoint.WATER_DRAW)
    private static void draw(RenderSink sink) {
        World level = Minecraft.getMinecraft().theWorld;
        if (broken || level == null || !WaterFx.drawn()) return;
        try {
            CameraFrame view = sink.frame();
            cam = new Vec3d(view.camX(), view.camY(), view.camZ());
            long now = System.nanoTime();
            double dt = lastNanos == 0 ? 0 : Math.max(0, Math.min((now - lastNanos) / 1e9, 0.05));
            lastNanos = now;
            CORE.step(WORLD, dt, Minecraft.getMinecraft().isGamePaused());
            frame = CORE.take(fuzed(level));
            if (frame == null) return;
            sink.queue(solid, models, 1024);
            if (!frame.flying().isEmpty()) sink.queue(quads, streaks, frame.flying().size() * 8);
        } catch (RuntimeException e) {
            broke(e);
        }
    }

    // NTM's own sinking rounds with an impact fuze, stopped by the water: their model where the entity is, lying along
    // its heading (the explosives part moves them; gone with the entity)
    private static List<SunkRounds.Fuzed> fuzed(World level) {
        if (!WaterFx.on()) return List.of();
        List<SunkRounds.Fuzed> out = null;
        float pt = RenderFrame1710.partial();
        List<?> all = level.loadedEntityList;
        for (int i = 0, n = all.size(); i < n; i++) {
            if (!(all.get(i) instanceof EntityBulletBaseMK4 b)) continue;
            BulletConfig config = b.getBulletConfig();
            if (!WaterClasses.fuze(config).any()) continue;
            track(b);
            double x = b.lastTickPosX + (b.posX - b.lastTickPosX) * pt, y = b.lastTickPosY + (b.posY - b.lastTickPosY) * pt,
                    z = b.lastTickPosZ + (b.posZ - b.lastTickPosZ) * pt;
            double dx = b.posX - cam.x(), dy = b.posY - cam.y(), dz = b.posZ - cam.z();
            if (dx * dx + dy * dy + dz * dz > 48 * 48 || !sinking(b) || !WaterFx.wetAt(level, x, y, z)) continue;
            AmmoModels.Model m = model(config);
            if (m == null) continue;
            if (out == null) out = new ArrayList<>();
            out.add(new SunkRounds.Fuzed(m, new Vec3d(x, y, z), headingOf(b)));
        }
        return out == null ? List.of() : out;
    }

    // the level way a round goes while it flies, kept for its model once it sinks (26.2: WaterTick.end, from the client
    // bullet's own tick). NTM 1.7.10's client copy does not move by itself: the server's moves of it come, and its last
    // tick's move is this. A sinking one goes straight down and keeps the way it flew
    private static void track(Entity en) {
        Vec3d way = en instanceof WaterBullet ? level(en.posX - en.lastTickPosX, en.posZ - en.lastTickPosZ) : null;
        if (way != null) ((WaterBullet) en).gunfeel$sunkHeading(way);
    }

    /** a move's level way, of length 1; null under a hundredth of a block */
    static @Nullable Vec3d level(double dx, double dz) {
        double d = Math.sqrt(dx * dx + dz * dz);
        return d > 1e-2 ? new Vec3d(dx / d, 0, dz / d) : null;
    }

    // a round with an impact fuze that water stopped: this client's copy does not see the stop (the server moves it), but
    // the server's motion of it comes (WaterTick.announce), the sinking one (WaterTick.sink: 0, at most 0.05 down, 0),
    // while a flying one keeps a motion of length 1 (also for the stand). A copy none came for yet is no sunk one
    public static boolean sinking(Entity en) {
        return WaterBullet.stopped(en) || en instanceof WaterBullet w && w.gunfeel$sent() != 0
                && en.motionX * en.motionX + en.motionY * en.motionY + en.motionZ * en.motionZ < 0.01;
    }

    // the way a sunk round with an impact fuze lies (also for the stand)
    public static Vec3d headingOf(Entity en) {
        Vec3d h = en instanceof WaterBullet w ? w.gunfeel$sunkHeading() : null;
        return h != null ? h : heading(en.rotationYaw);
    }

    // the heading of NTM's round from its yaw, when its way is not known: NTM sets yaw = atan2(dX, dZ) in flight
    // (EntityThrowableNT.onUpdate), so the heading is (sin, cos), not a player's (-sin, cos)
    static Vec3d heading(float yawDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        return new Vec3d(Math.sin(yaw), 0, Math.cos(yaw));
    }
}
