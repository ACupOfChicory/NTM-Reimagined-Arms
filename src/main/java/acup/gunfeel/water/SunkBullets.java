package acup.gunfeel.water;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;

import acup.gunfeel.Config;
//? if >=26 {
import acup.gunfeel.RenderPort26;
//?} else {
/*import acup.gunfeel.RenderPort1211;
*///?}
import acup.gunfeel.Vecs;
import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import net.minecraft.client.Minecraft;
//? if >=26 {
import net.minecraft.client.renderer.rendertype.RenderTypes;
//?} else {
/*import net.minecraft.client.renderer.RenderType;
*///?}
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
//? if >=26 {
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
//?}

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
    static void stopped(WaterEvents.Event e) {
        if (Config.waterBodyMax <= 0 || broken) return;
        try {
            body(e);
        } catch (RuntimeException x) {
            broke(x);
        }
    }

    private static void body(WaterEvents.Event e) {
        BulletConfig config = WaterFx.config(e);
        String ammo = WaterFx.ammo(config);
        // an impact fuze (grenades, rockets, HE and incendiary rounds): NTM's entity sinks on, the explosives part's
        if (ammo == null || config == null || WaterClasses.fuze(config).any() || WaterClasses.of(config).explosive) return;
        AmmoModels.Model m = model(config);
        if (m == null) return;
        CORE.stopped(m, ammo, Vecs.of(e.at()), Vecs.of(e.dir()), WaterFx.FX_RANDOM, Config.waterBodyMax, Config.waterBodyLife);
    }

    // a blast nearby (the explosives part's event): the bodies near it pushed, the farther the less
    static void blast(Vec3 at, double power, boolean inc) {
        CORE.blast(at.x, at.y, at.z, power, inc);
    }

    static void clear() {
        CORE.clear();
        broken = false;
    }

    // An exception in the bodies' physics or in a model (a block of another mod in boxes, say, or a model that does not
    // load) would leave the world's drawing or the water's event and take the game with it: it is written to the log
    // once, and the rounds in water are off till this world or dimension is left
    private static boolean broken;

    private static void broke(RuntimeException e) {
        if (broken) return;
        broken = true;
        acup.gunfeel.GunFeel.LOGGER.error("rounds in water failed, off till the world is left", e);
        CORE.clear();
    }

    public static int bodies() {
        return CORE.bodies();
    }

    public static int asleep() {
        return CORE.asleep();
    }

    // for the stand (WaterFxStand)
    public static List<SunkPhysics.Body> list() {
        return CORE.list();
    }

    public static double physicsMs() {
        return CORE.physicsMs();
    }

    // ---- bullets in flight under water, collected from the tracers each frame ----

    // Tracers, each frame, each shot: its head, its direction, its f and speed (blocks a tick)
    public static void flying(Level level, @Nullable BulletConfig config, Vec3 head, Vec3 dir, double f, double speed) {
        if (!WaterFx.on() || broken || dir.lengthSqr() < 1e-12) return;
        if (config == null || !WaterFx.wetAt(level, head)) return;
        try {
            fly(config, head, dir, f, speed);
        } catch (RuntimeException e) {
            broke(e);
        }
    }

    private static void fly(BulletConfig config, Vec3 head, Vec3 dir, double f, double speed) {
        if (roundsScale != Config.waterBodyScale) {
            ROUNDS.clear();
            roundsScale = Config.waterBodyScale;
        }
        CORE.fly(ROUNDS.computeIfAbsent(config, SunkBullets::round), Vecs.of(head), Vecs.of(dir), f, speed);
    }

    // a config's model, once: the frame asks for it per shot
    private static final java.util.Map<BulletConfig, SunkRounds.Round> ROUNDS = new java.util.IdentityHashMap<>();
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
        com.hbm.particle.casing.Casing c = config.casing;
        AmmoModels.Casing casing = c == null || c.getType() == null ? null
                : new AmmoModels.Casing(c.getType().name(), c.getScaleX(), c.getScaleY(), c.getScaleZ());
        return AmmoModels.of("ammo_standard_" + ammo, casing, Config.waterBodyScale);
    }

    // ---- each frame: physics, then the models ----
    private static long lastNanos;
    private static final SunkPhysics.World WORLD = new SunkPhysics.World() {
        @Override
        public double[] boxes(int x, int y, int z) {
            Level level = Minecraft.getInstance().level;
            if (level == null) return EMPTY;
            BlockPos p = new BlockPos(x, y, z);
            VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
            if (shape.isEmpty()) return EMPTY;
            List<AABB> boxes = shape.toAabbs();
            double[] out = new double[boxes.size() * 6];
            int i = 0;
            for (AABB b : boxes) {
                out[i++] = b.minX + x;
                out[i++] = b.minY + y;
                out[i++] = b.minZ + z;
                out[i++] = b.maxX + x;
                out[i++] = b.maxY + y;
                out[i++] = b.maxZ + z;
            }
            return out;
        }

        @Override
        public boolean water(int x, int y, int z) {
            Level level = Minecraft.getInstance().level;
            return level != null && WaterSurface.wet(level, x, y, z);
        }

        @Override
        public int block(int x, int y, int z) {
            Level level = Minecraft.getInstance().level;
            // block states are one object each, so the identity tells them apart without building the shape
            return level == null ? 0 : System.identityHashCode(level.getBlockState(CELL.set(x, y, z)));
        }

        @Override
        public boolean loaded(int x, int z) {
            Level level = Minecraft.getInstance().level;
            return level != null && level.hasChunk(x >> 4, z >> 4);
        }
    };
    private static final BlockPos.MutableBlockPos CELL = new BlockPos.MutableBlockPos();
    private static final double[] EMPTY = new double[0];

    @Hook(HookPoint.WATER_DRAW)
    // 1.21.1: no event: drawn where it is called (its caller's stage, the level's model view the camera's turn)
    //? if >=26 {
    public static void submit(SubmitCustomGeometryEvent event, Level level, Vec3 cam) {
    //?} else {
    /*public static void submit(Level level, Vec3 cam) {
    *///?}
        if (broken) return;
        try {
            //? if >=26 {
            draw(event, level, cam);
            //?} else {
            /*draw(level, cam);
            *///?}
        } catch (RuntimeException e) {
            broke(e);
        }
    }

    //? if >=26 {
    private static void draw(SubmitCustomGeometryEvent event, Level level, Vec3 cam) {
    //?} else {
    /*private static void draw(Level level, Vec3 cam) {
    *///?}
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0 : Math.clamp((now - lastNanos) / 1e9, 0, 0.05);
        lastNanos = now;
        boolean paused = Minecraft.getInstance().isPaused();
        CORE.step(WORLD, dt, paused);
        SunkRounds.Frame frame = CORE.take(fuzed(level, cam));
        if (frame == null) return;
        TextureAtlasSprite white = WaterParticle.sprite("ntmgunfeel:water_white");
        float u = (white.getU0() + white.getU1()) / 2, v = (white.getV0() + white.getV1()) / 2;
        acup.gunfeel.Vec3d at = Vecs.of(cam);
        // the light at a model: the block's it is in
        //? if >=26 {
        SunkRounds.Light light = (x, y, z) -> LightCoordsUtil.getLightCoords(level, new BlockPos(x, y, z));
        //?} else {
        /*SunkRounds.Light light = (x, y, z) -> LightCoordsUtil.getLightColor(level, new BlockPos(x, y, z));
        *///?}
        // 1.21.1: the models written and drawn now, under submit's guard, the streaks queued
        //? if >=26 {
        event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(), RenderTypes.entitySolid(TextureAtlas.LOCATION_PARTICLES), (p, vc) -> {
            // drawn later, with the frame: its own guard
            if (broken) return;
            try {
                CORE.models(RenderPort26.writer(p, vc), frame, at, u, v, light);
            } catch (RuntimeException e) {
                broke(e);
            }
        });
        if (!frame.flying().isEmpty()) streaks(event, frame.flying(), at);
        //?} else {
        /*RenderType solid = RenderType.entitySolid(TextureAtlas.LOCATION_PARTICLES);
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        CORE.models(RenderPort1211.writer(IDENTITY, buffers.getBuffer(solid)), frame, at, u, v, light);
        buffers.endBatch(solid);
        if (!frame.flying().isEmpty()) streaks(frame.flying(), at);
        *///?}
    }

    // NTM's own sinking rounds with an impact fuze, stopped by the water: their model where the entity is, lying along
    // its heading (the explosives part moves them; gone with the entity)
    private static List<SunkRounds.Fuzed> fuzed(Level level, Vec3 cam) {
        if (!WaterFx.on() || !(level instanceof net.minecraft.client.multiplayer.ClientLevel cl)) return List.of();
        List<SunkRounds.Fuzed> out = null;
        //? if >=26 {
        float pt = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        //?} else {
        /*float pt = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        *///?}
        for (Entity en : cl.entitiesForRendering()) {
            if (!(en instanceof com.hbm.entity.projectile.BulletBaseMK4Entity b) || !WaterClasses.fuze(b.config).any()) continue;
            if (en.distanceToSqr(cam) > 48 * 48 || !sinking(en)) continue;
            Vec3 at = en.getPosition(pt);
            if (!WaterFx.wetAt(level, at)) continue;
            String ammo = WaterFx.ammo(b.config);
            AmmoModels.Model m = ammo == null ? null : model(b.config);
            if (m == null) continue;
            if (out == null) out = new ArrayList<>();
            out.add(new SunkRounds.Fuzed(m, Vecs.of(at), Vecs.of(headingOf(en))));
        }
        return out == null ? List.of() : out;
    }

    // a round with an impact fuze that water stopped: this client's own bullet may not have seen the stop (it goes by
    // the server's packets), but then the server's motion of it came, the sinking one (WaterTick.sink: 0, at most
    // 0.05 down, 0), while a flying one keeps a motion of length 1 or of its speed; a rocket just out of the tube has
    // no speed yet, and so no motion on an NTM whose motion is the speed (also for the stand)
    public static boolean sinking(Entity en) {
        if (WaterBullet.stopped(en)) return true;
        return en.getDeltaMovement().lengthSqr() < 0.01 && !(acup.gunfeel.BulletMotion.ntm() == acup.gunfeel.BulletMotion.SPEED
                && en instanceof com.hbm.entity.projectile.BulletBaseMK4Entity b && acup.gunfeel.BulletWay.speed(b) < 0.1);
    }

    // the way a sunk round with an impact fuze lies (also for the stand)
    public static Vec3 headingOf(Entity en) {
        Vec3 h = en instanceof WaterBullet w ? w.gunfeel$sunkHeading() : null;
        return h != null ? h : heading(en.getYRot());
    }

    // the heading of NTM's round from its yaw, when water did not keep the way it flew (WaterBullet.sunkHeading): NTM
    // sets yaw = atan2(dX, dZ) in flight (BulletBaseMK4Entity.tick), so the heading is (sin, cos), not a player's
    // (-sin, cos)
    static Vec3 heading(float yawDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        return new Vec3(Math.sin(yaw), 0, Math.cos(yaw));
    }

    // the light streak behind a bullet in water, bright while it is fast, gone below a fifth of its speed
    //? if >=26 {
    private static void streaks(SubmitCustomGeometryEvent event, List<SunkRounds.Flying> flying, acup.gunfeel.Vec3d cam) {
        event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(), RenderTypes.debugQuads(), acup.gunfeel.RibbonPasses26.twice((p, vc) -> {
            if (broken) return;
            try {
                SunkRounds.streaks(RenderPort26.writer(p, vc), flying, cam);
            } catch (RuntimeException e) {
                broke(e);
            }
        }));
    }
    //?} else {
    /*private static void streaks(List<SunkRounds.Flying> flying, acup.gunfeel.Vec3d cam) {
        Queued.flying = flying;
        Queued.cam = cam;
        RenderPort1211.submitAt(Vecs.mc(cam), 0, acup.gunfeel.host.render.Intent.QUEUE, sink -> sink.queue(Queued.MATERIAL, Queued.PART, flying.size() * 8));
    }

    // the tracers' material: no depth of the streaks' in the frame, nor in the smoke's copy of it
    private static final class Queued {
        private static final int MATERIAL = RenderPort1211.INSTANCE.material(acup.gunfeel.TracerRibbons.MATERIAL);
        private static final int PART = RenderPort1211.INSTANCE.part(out -> {
            if (broken) return;
            try {
                SunkRounds.streaks(out, Queued.flying, Queued.cam);
            } catch (RuntimeException e) {
                // drawn later, with the frame: its own guard
                broke(e);
            }
        });
        private static List<SunkRounds.Flying> flying = List.of();
        private static acup.gunfeel.Vec3d cam = acup.gunfeel.Vec3d.ZERO;
    }

    // positions are from the camera, the level's model view turns them
    private static final com.mojang.blaze3d.vertex.PoseStack.Pose IDENTITY = new com.mojang.blaze3d.vertex.PoseStack().last();
    *///?}
}
