package acup.ntmarms;

import org.jspecify.annotations.Nullable;

import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.AnimationSequence;
import com.hbm.render.anim.BusAnimation;

/** The gun's animation for core (GunAnimState): NTM's animation of the held gun, the arm editor's preview time. */
public final class NtmAnimState implements GunAnimState {
    private static final PlayingName NAME = new PlayingName();

    @Override
    public boolean playing() {
        return NtmClient.playing();
    }

    @Override
    public @Nullable String type() {
        GunAnimation type = NtmClient.lastAnimation(0);
        String ntm = type == null ? null : type.name();
        return previewing() ? ntm : NAME.of(NtmClient.playback(), ntm);
    }

    // NTM is about to start an animation of the gun in the hand (MixinHbmAnimations)
    public static void started(@Nullable GunAnimation type) {
        NAME.started(type == null ? null : type.name(), NtmClient.playback());
    }

    @Override
    public float millis() {
        if (Wiring.checks().armPreview()) return Wiring.checks().armPreviewMillis();
        BusAnimation clip = NtmClient.clip();
        if (clip == null) return 0F;
        // in the time of NTM's own animation, which the hands' keys are written in
        return (now() - NtmClient.startMillis()) / (PacedAnimation.of(clip) * NtmClient.timeScale());
    }

    @Override
    public long startMillis() {
        return NtmClient.startMillis();
    }

    @Override
    public long now() {
        return com.hbm.util.GameTime.now();
    }

    @Override
    public boolean previewing() {
        return Wiring.checks().armPreview();
    }

    @Override
    public boolean hasBus(String bus) {
        return seq(bus) != null;
    }

    @Override
    public int busTime(String bus) {
        AnimationSequence seq = seq(bus);
        return seq == null ? 0 : Math.round(NtmClient.millis(seq) / pace(bus));
    }

    @Override
    public double @Nullable [] busAt(String bus, int ms) {
        AnimationSequence seq = seq(bus);
        return seq == null ? null : NtmClient.sample(seq, Math.round(ms * pace(bus)));
    }

    @Override
    public double @Nullable [] busNow(String bus) {
        return NtmClient.bus(bus);
    }

    private static float pace(String bus) {
        BusAnimation clip = NtmClient.clip();
        return clip == null ? 1F : PacedAnimation.of(clip, bus);
    }

    private static @Nullable AnimationSequence seq(String bus) {
        BusAnimation clip = NtmClient.clip();
        return clip == null ? null : clip.getBus(bus);
    }
}
