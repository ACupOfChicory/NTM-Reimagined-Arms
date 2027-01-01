package acup.ntmarms.gl54.frag;

import java.util.List;

//? if >=26 {
import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexConsumer;
//?}

import acup.ntmarms.PassableClip;
import acup.ntmarms.Tracers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
//? if >=26 {
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
//?} else {
/*import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
*///?}

// The client's side of a fragment burst: from the packet's point, direction and seed it makes the same rays as the server
// (FragPattern), clips each against its own blocks for where it stops, and draws a bright streak flying out along each. No
// creature is looked for: a streak that crossed one goes on to the block or the end of the range. The rays, the choice of
// holes and the streaks are core's (FragStreaks).
public final class FragFx {
    private FragFx() {
    }

    private static final FragStreaks STREAKS = new FragStreaks();

    // dev (the stand): the age of every burst held at this many seconds (NaN: real time); streaks drawn the last frame;
    // whether a burst puffs
    public static volatile double holdAge = Double.NaN;
    public static volatile int drawn;
    public static volatile boolean puffs = true;
    // dev: what the last packet cost on the client (casting the rays and handing the holes over), ns, and the holes handed over
    public static volatile long lastHandleNanos;
    public static volatile int lastHoles;

    public static void handle(FragPayload p) {
        long t0 = System.nanoTime();
        ClientLevel level = Minecraft.getInstance().level;
        FragSpec spec = FragSpec.of(p.kind());
        if (level == null || spec == null) return;
        if (p.forward()) spec = spec.forward();
        var stops = new net.minecraft.world.phys.BlockHitResult[FragSpec.RAYS];
        var config = com.hbm.items.weapon.sedna.factory.XFactory9mm.p9_sp;
        long born = Tracers.fragmentBurstTime();
        Vec3 from = p.point();
        lastHoles = STREAKS.burst(spec, p.seed(), from.x, from.y, from.z, p.dir().x, p.dir().y, p.dir().z, System.nanoTime(), new FragStreaks.Host() {
            @Override
            public double clip(int i, double x, double y, double z) {
                var hit = acup.ntmarms.TurretHulls.clip(level, from, new Vec3(x, y, z), (a, b) -> PassableClip.clip(level, a, b));
                if (hit.getType() == HitResult.Type.BLOCK) stops[i] = hit;
                return hit.getType() == HitResult.Type.MISS ? -1 : hit.getLocation().distanceTo(from);
            }

            @Override
            public boolean holes() {
                return config != null && (acup.ntmarms.Config.bulletHoles || acup.ntmarms.Config.bulletFx);
            }

            // put by the bullets' own code; the server's rays are the same, so no packet carries them
            @Override
            public void hole(int i, double dx, double dy, double dz, boolean fx) {
                Tracers.fragmentHit(level, stops[i], new Vec3(dx, dy, dz), config, born, FragStreaks.HOLE_SCALE, fx);
            }
        });
        lastHandleNanos = System.nanoTime() - t0;
        if (!puffs) return;
        // the flash, and the dark smoke it leaves; NTM's and the game's puff of a blast would hide the fragments
        //? if >=26 {
        level.addParticle(net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFE8B8), from.x, from.y, from.z, 0, 0, 0);
        //?} else {
        /*level.addParticle(ParticleTypes.FLASH, from.x, from.y, from.z, 0, 0, 0);
        *///?}
        double[] v = new double[3];
        for (int i = 0; i < FragStreaks.PUFFS; i++) {
            FragStreaks.puff(p.seed(), i, v);
            level.addParticle(ParticleTypes.LARGE_SMOKE, from.x, from.y, from.z, v[0], v[1], v[2]);
        }
    }

    public static void clear() {
        STREAKS.clear();
    }

    //? if >=26 {
    public static void submit(SubmitCustomGeometryEvent event) {
    //?} else {
    /*// at AFTER_BLOCK_ENTITIES (26.2's SubmitCustomGeometryEvent), into the render port's queue
    public static void submit(RenderLevelStageEvent event) {
    *///?}
        //? if >=26 {
        Vec3 cam = event.getLevelRenderState().cameraRenderState.pos;
        //?} else {
        /*Vec3 cam = event.getCamera().getPosition();
        *///?}
        Minecraft mc = Minecraft.getInstance();
        float pixel = (float) (2.0 * Math.tan(Math.toRadians(mc.options.fov().get()) * 0.5) / Math.max(1, mc.getWindow().getHeight()));
        List<float[]> streaks = STREAKS.frame(System.nanoTime(), holdAge, cam.x, cam.y, cam.z, pixel);
        drawn = streaks.size();
        if (streaks.isEmpty()) return;
        //? if >=26 {
        event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(), acup.ntmarms.RibbonPasses26.layer(), acup.ntmarms.RibbonPasses26.twice((p, vc) -> {
            for (float[] k : streaks) streak(p.pose(), vc, k);
        }));
        //?} else {
        /*Queued.streaks = streaks;
        acup.ntmarms.RenderPort1211.submitAt(cam, 0, acup.ntmarms.host.render.Intent.QUEUE,
                sink -> sink.queue(Queued.MATERIAL, Queued.PART, streaks.size() * 8));
        *///?}
    }

    //? if >=26 {
    private static void streak(Matrix4f m, VertexConsumer vc, float[] k) {
        FragStreaks.streak(k, (x, y, z, argb) -> vc.addVertex(m, x, y, z).setColor(argb));
    }
    //?} else {
    /*// the tracers' material: no depth of the streaks' in the frame, nor in the smoke's copy of it
    private static final class Queued {
        private static final int MATERIAL = acup.ntmarms.RenderPort1211.INSTANCE.material(acup.ntmarms.TracerRibbons.MATERIAL);
        private static final int PART = acup.ntmarms.RenderPort1211.INSTANCE.part(out -> {
            for (float[] k : Queued.streaks) FragStreaks.streak(k, out::color);
        });
        private static List<float[]> streaks = List.of();
    }
    *///?}
}
