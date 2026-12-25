package acup.gunfeel;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.AnimationPlayback;
import com.hbm.render.anim.AnimationSequence;
import com.hbm.render.item.weapon.sedna.WeaponItemRenderer;
import com.hbm.util.GameTime;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;

/** Изолированные часы предпросмотра: без пакетов, патронов и настоящей перезарядки. */
public final class ArmAnimationPreview {
    private static Item item;
    private static AnimationPlayback animation;
    private static GunAnimation type;
    private static final PreviewClock CLOCK = new PreviewClock();
    private ArmAnimationPreview() {}
    public static boolean active() {
        var mc = Minecraft.getInstance();
        return animation != null && mc.gui.screen() instanceof ArmEditorScreen
                && mc.player != null && mc.player.getMainHandItem().getItem() == item;
    }
    // this animation of the held gun under the cue's name (the arm editor: the reload from an empty magazine)
    static void start(GunAnimation cue, com.hbm.render.anim.BusAnimation buses) {
        clear();
        var player = Minecraft.getInstance().player;
        if (buses == null || player == null || !(player.getMainHandItem().getItem() instanceof GunBaseNTItem gun)) return;
        var stack = player.getMainHandItem();
        item = gun; type = cue;
        // with the channels of the gun's drawing: without them it reads no bus. Held, so the first frame plays too
        animation = WeaponItemRenderer.playback(stack, GameTime.now(), buses, true, 1.0);
        CLOCK.sampled(GunClock.nanos());
    }
    /** The animation begun so long ago that it is at the preview's own time now: NTM's clock stands still through a frame. */
    public static AnimationPlayback animation() {
        if (animation == null) return null;
        return new AnimationPlayback(animation.item(), GameTime.now() - millis(), animation.clip(), true, animation.timeScale(), animation.channels());
    }
    public static GunAnimation type() { return type; }
    static int duration() { return animation == null ? 0 : Math.max(1,animation.clip().getDuration()); }
    public static int millis() { return CLOCK.millis(GunClock.nanos(), ArmAnimationPreview::duration); }
    static void seek(double time) { CLOCK.seek(time, duration(), GunClock::nanos); }
    static void play(boolean value) { CLOCK.play(value, GunClock.nanos(), ArmAnimationPreview::duration); }
    static void speed(double value) { CLOCK.speed(value, GunClock.nanos(), ArmAnimationPreview::duration); }
    public static double[] transform(String bus) {
        var sequence = animation.clip().getBus(bus);
        double[] out = new double[15];
        return sequence == null ? AnimationSequence.identity(out) : sequence.sample(millis(), animation.timeScale(), out);
    }
    static void clear() { animation=null; item=null; CLOCK.clear(); }
}
