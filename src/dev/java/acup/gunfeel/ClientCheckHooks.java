package acup.gunfeel;

import java.util.List;

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.render.loader.HFRWavefrontObject;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.fire.FireStand;
import acup.gunfeel.fire.FireStandProbe;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * The client's checks as the game meets them (ClientChecks): each call goes on to its check as it did before the checks
 * left the jar, and the check decides there whether it runs (ClientSmoke.ENABLED, MobSmoke's, the stands' switches).
 * Given to Wiring by CheckModClient.
 */
final class ClientCheckHooks implements ClientChecks {
    private static final FireStand FIRE = new FireStandProbe();
    private static final ParticleStandHooks.Probe PARTICLES = new Particles();

    // ---- ClientSmoke
    @Override public void armBranch(boolean right, String branch) { ClientSmoke.armBranch(right, branch); }
    @Override public void particleAdded() { ClientSmoke.particleAdded(); }
    @Override public void hudDrawn() { ClientSmoke.hudDrawn(); }
    @Override public void shotPacket() { ClientSmoke.packet(); }
    @Override public double flightTime(double real) { return ClientSmoke.flightTime(real); }
    @Override public void tracerSegment(double age, boolean expired) { ClientSmoke.segment(age, expired); }
    @Override public void tracersDrawn(int count) { ClientSmoke.tracerDrawn(count); }
    @Override public void holesDrawn() { ClientSmoke.holeDrawn(); }
    @Override public void weaponSway(WeaponSwayMath.Turn turn, float aiming) { ClientSmoke.weaponSway(turn, aiming); }
    @Override public void weaponLag(float value) { ClientSmoke.weaponLag(value); }

    // ---- MobSmoke, HeadLabels
    @Override public boolean mobs() { return MobSmoke.enabled(); }
    @Override public boolean mobReview() { return MobSmoke.review(); }
    @Override public boolean mobsFrozen() { return MobSmoke.frozen(); }
    @Override public void mobTracer(int bullet) { MobSmoke.tracer(bullet); }
    @Override public void mobOutline(boolean ok, String text) { MobSmoke.debugProbe(ok, text); }
    @Override public void mobGpuPose(LivingEntity entity, boolean matches) { MobSmoke.gpuPose(entity, matches); }
    @Override public void mobGpuGeometry(LivingEntity entity, boolean matches) { MobSmoke.gpuGeometry(entity, matches); }
    @Override public void mobCaptured(LivingEntity entity, float anchor, List<ModelBox> boxes, String source) {
        MobSmoke.captured(entity, anchor, boxes, source);
    }
    @Override public void mobAccepted(LivingEntity entity, float anchor, List<ModelBox> boxes) { MobSmoke.accepted(entity, anchor, boxes); }
    @Override public void mobHitboxDrawn(Entity entity, boolean model) { MobSmoke.debug(entity, model); }
    @Override public void mobContourShot() { MobSmoke.contourShot(); }
    @Override public boolean headLabels() { return HeadLabels.ENABLED; }
    @Override public List<ModelBox> headLabelBoxes(Entity entity, List<ModelBox> current) { return HeadLabels.boxes(entity, current); }
    @Override public void headLabelOverlay(List<ModelDebugRender.Shape> shapes, int id, Entity entity) { HeadLabels.overlay(shapes, id, entity); }

    // ---- the hole bench and the stands
    @Override public void holeBenchMode() { HoleBenchmark.applyMode(); }
    @Override public boolean holePixelProbe() { return HoleBenchmark.wantPixelProbe(); }
    @Override public void holeProbe(Runnable reference, Runnable cached) { HoleVisualProbe.capture(reference, cached); }
    @Override public void explosiveHole(Object config, float size) { ExplosiveSmoke.hole((BulletConfig) config, size); }
    @Override public boolean gunHitStand() { return GunHitStand.ENABLED; }
    @Override public int hudSkip() { return Math.max(HudShots.skip, LowAmmoStand.skip); }
    @Override public void gl54Drawn(PoseStack pose, Object mesh, String[] names) {
        if (Gl54Probe.ON) Gl54Probe.run(pose, (HFRWavefrontObject) mesh, names);
        Gl54CaseStand.drawn(pose);
    }
    @Override public void gl54Case(net.minecraft.world.phys.Vec3 at) { Gl54CaseStand.put(at); }
    @Override public void flashDrawn(PoseStack pose) { Gl54CaseStand.flash(pose); }
    @Override public ParticleStandHooks.Probe particles() { return PARTICLES; }
    @Override public FireStand fire() { return FIRE; }

    // the particle engine's mixins to ParticleStand
    private static final class Particles implements ParticleStandHooks.Probe {
        @Override public boolean hidden() { return ParticleStand.hide; }
        @Override public void ticked(long ns, java.util.Map<?, ? extends ParticleGroup<?>> groups) { ParticleStand.ticked(ns, groups); }
        @Override public void groupTicked(Object group, long ns) { ParticleStand.groupTicked(group, ns); }
        @Override public void extracted(long ns) { ParticleStand.extracted(ns); }
        @Override public void groupExtracted(Object group, Object state, long ns) { ParticleStand.groupExtracted(group, state, ns); }
        @Override public void submitted(Object state, long ns) { ParticleStand.submitted(state, ns); }
        @Override public void prepared(long ns) { ParticleStand.prepared(ns); }
        @Override public void executed(long ns) { ParticleStand.executed(ns); }
        @Override public void flywheelFrame(long ns) { ParticleStand.flywheelFrame(ns); }
        @Override public void flywheelRender(long ns) { ParticleStand.flywheelRender(ns); }
        @Override public void gpuBegin(int part) { ParticleStand.gpuBegin(part); }
        @Override public void gpuEnd(int part) { ParticleStand.gpuEnd(part); }
        @Override public boolean refused(ParticleOptions options) { return ParticleStand.refused(options); }
        @Override public boolean added(Particle p) { return ParticleStand.added(p); }
    }

    // ---- the editors
    @Override public boolean armPreview() { return ArmAnimationPreview.active(); }
    @Override public Object armPreviewAnimation() { return ArmAnimationPreview.animation(); }
    @Override public Object armPreviewType() { return ArmAnimationPreview.type(); }
    @Override public int armPreviewMillis() { return ArmAnimationPreview.millis(); }
    @Override public double[] armPreviewTransform(String bus) { return ArmAnimationPreview.transform(bus); }
    @Override public boolean editorReplaying() { return GunEditor.replaying; }
}
