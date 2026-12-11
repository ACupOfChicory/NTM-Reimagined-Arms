package acup.gunfeel;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.HbmAnimations;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;

/** Изолированные часы предпросмотра: без пакетов, патронов и настоящей перезарядки. */
public final class ArmAnimationPreview {
    private static Item item;
    private static HbmAnimations.Animation animation;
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
        if (buses == null || player == null || !(player.getMainHandItem().getItem() instanceof ItemGunBaseNT gun)) return;
        var stack = player.getMainHandItem();
        item = gun; type = cue;
        animation = new HbmAnimations.Animation(stack.getItem().getDescriptionId(), com.hbm.util.GameTime.now(), buses, true);
        CLOCK.sampled(GunClock.nanos());
    }
    public static HbmAnimations.Animation animation() { return animation; }
    public static GunAnimation type() { return type; }
    static int duration() { return animation == null ? 0 : Math.max(1,animation.animation.getDuration()); }
    public static int millis() { return CLOCK.millis(GunClock.nanos(), ArmAnimationPreview::duration); }
    static void seek(double time) { CLOCK.seek(time, duration(), GunClock::nanos); }
    static void play(boolean value) { CLOCK.play(value, GunClock.nanos(), ArmAnimationPreview::duration); }
    static void speed(double value) { CLOCK.speed(value, GunClock.nanos(), ArmAnimationPreview::duration); }
    public static double[] transform(String bus) {
        var sequence = animation.animation.getBus(bus);
        var result = sequence == null ? null : sequence.getTransformation(millis());
        return result == null ? HbmAnimations.identity() : result;
    }
    static void clear() { animation=null; item=null; CLOCK.clear(); }
}
