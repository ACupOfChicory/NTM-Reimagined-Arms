package acup.ntmarms;

import org.jspecify.annotations.Nullable;

import com.hbm.main.ResourceManager;
import com.hbm.render.item.weapon.sedna.WeaponItemRenderer;
import com.hbm.render.loader.HFRWavefrontObject;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.ItemStack;

/**
 * The shells ahead of the one NTM draws in the hand while a gun is loaded by twos (ShellsAtOnce): nose to tail, the hand
 * behind the last. Only the lever action shotgun's model is known.
 */
public final class ShellsInHand {
    /** a shell's length in the model */
    private static final double LENGTH = 0.82;
    /** NTM's way of a shell into the gun is looked along by this many milliseconds, for no longer than that */
    private static final int STEP = 5, LONGEST = 600;

    /** how far aside of where NTM has it a shell appears, in the hand that brings it, and by where on its way that is over */
    private static final double ASIDE_X = -1.2, ASIDE_Y = -1.3, ASIDE_Z = -0.5, FROM = -3, OVER = -2.1;

    private static final GunAnimState ANIM = new NtmAnimState();

    private static @Nullable ItemStack gun;
    private static boolean drawing, brought;
    private static long clip;
    private static int count = 1;

    private ShellsInHand() {
    }

    /** a gun begins to be drawn */
    public static void begin(ItemStack stack) {
        gun = ShellsAtOnce.of(stack) > 1 ? stack : null;
        brought = stack.getItem() == com.hbm.items.ModItems.GUN_MARESLEG.get();
    }

    /** NTM is about to draw a part of it. NTM's shell is there all at once: it is moved to where a hand would bring it from, and the arm after it, also where the arm's way is first measured (Arms.start) */
    public static void bring(PoseStack pose, HFRWavefrontObject model, int part) {
        if (!brought || drawing || Arms.measuring || model != ResourceManager.maresleg || part != model.partId("Shell")) return;
        // the second shell NTM draws lies in the gun
        brought = false;
        double[] at = NtmClient.bus("SHELL");
        if (at == null || !(at[2] < OVER)) return;
        double left = Math.min(1, (OVER - at[2]) / (OVER - FROM));
        left *= left * (3 - 2 * left);
        pose.translate(ASIDE_X * left, ASIDE_Y * left, ASIDE_Z * left);
    }

    /** NTM draws a part of it */
    public static void part(SubmitNodeCollector collector, PoseStack pose, RenderType type, HFRWavefrontObject model, int part, int light, int color) {
        if (gun == null || drawing || Arms.measuring || Arms.starting || model != ResourceManager.maresleg || part != model.partId("Shell")) return;
        ItemStack stack = gun;
        // the second shell NTM draws lies in the gun
        gun = null;
        double[] at = NtmClient.bus("SHELL");
        // on its way: at rest it is in the gun, out of sight
        if (at == null || !(at[2] < 0)) return;
        // one count for the whole push: the server fills the gun before its animation is over here
        long now = NtmClient.startMillis();
        if (now != clip) {
            clip = now;
            count = ShellsAtOnce.next(stack, Minecraft.getInstance().player.getInventory());
        }
        drawing = true;
        try {
            for (int i = 1; i < count; i++) {
                pose.pushPose();
                pose.translate(0, height(at, at[2] + LENGTH * i) - at[1], LENGTH * i);
                WeaponItemRenderer.submitPart(collector, pose, type, model, part, light, color);
                pose.popPose();
            }
        } finally {
            drawing = false;
        }
    }

    // how high the one behind will be when it comes as far as the one ahead is: both go the same way
    private static double height(double[] now, double far) {
        int from = Math.round(ANIM.millis());
        double[] last = now;
        for (int t = STEP; t <= LONGEST; t += STEP) {
            double[] next = ANIM.busAt("SHELL", from + t);
            if (next == null || next[2] < last[2]) break;
            if (next[2] >= far) return next[2] == last[2] ? next[1] : last[1] + (next[1] - last[1]) * (far - last[2]) / (next[2] - last[2]);
            last = next;
        }
        return last[1];
    }
}
