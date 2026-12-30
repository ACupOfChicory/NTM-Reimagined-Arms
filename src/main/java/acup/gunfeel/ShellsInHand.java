package acup.gunfeel;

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
    /** a shell's length in the model, and how far the way into the gun goes down along it */
    private static final float LENGTH = 0.82F, DOWN = 0.1F;

    private static @Nullable ItemStack gun;
    private static boolean drawing;
    private static long clip;
    private static int count = 1;

    private ShellsInHand() {
    }

    /** a gun begins to be drawn */
    public static void begin(ItemStack stack) {
        gun = ShellsAtOnce.of(stack) > 1 ? stack : null;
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
                pose.translate(0F, -DOWN * i, LENGTH * i);
                WeaponItemRenderer.submitPart(collector, pose, type, model, part, light, color);
                pose.popPose();
            }
        } finally {
            drawing = false;
        }
    }
}
