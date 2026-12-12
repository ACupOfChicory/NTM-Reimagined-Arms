package acup.gunfeel;

import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import com.hbm.render.anim.HbmAnimations;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.item.ItemStack;

/** One pass of NTM's renderer over the first-person gun (MixinItemRenderWeaponBase): its start, sway and end. */
public final class HandPass {
    private HandPass() {
    }

    /**
     * The gun's settings selected, its rest pose read the first time (draw run with nothing drawn), the gun current. The
     * gun drawn may not be the one in hand (switching slots): its own settings.
     */
    public static void begin(ItemRenderWeaponBase renderer, ItemStack stack, Runnable draw) {
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        Config.select(GunFeelClient.gunId(stack.getItem()));
        boolean akimbo = renderer.isAkimbo(player);
        if (!Arms.measuring && Config.enabled && Config.arms && !akimbo && HbmAnimations.getRelevantAnim(0) != null && Arms.needsMeasure(stack.getItem()))
            measure(stack, draw);
        GunFeelClient.current = renderer;
        GunFeelClient.currentAkimbo = akimbo;
        if (Config.enabled && !Arms.measuring) GunFeelClient.checkShot(stack);
        Arms.begin(stack);
    }

    // an empty scissor box: NTM turns the colour and depth writes on and off itself while it draws
    private static void measure(ItemStack stack, Runnable draw) {
        Arms.measuring = true;
        int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(0, 0, 0, 0);
        try {
            draw.run();
        } catch (RuntimeException e) {
            GunFeel.LOGGER.warn("Could not read the rest pose of {}", stack, e);
        } finally {
            while (GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) > depth) GL11.glPopMatrix();
            GL11.glPopAttrib();
            Arms.measuring = false;
        }
    }

    /** Before NTM's lag turns and bob: the mod's sway, walking and sprinting. */
    public static void sway(ItemStack stack) {
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        if (!Config.enabled || Arms.measuring || player == null) return;
        // the modelview before them: PistolHold places the gun from the hip there (WalkSprint.moved)
        WalkSprint.base();
        WeaponSway.apply(player);
        if (!GunFeelClient.currentAkimbo) WalkSprint.apply(player, stack);
    }

    /** NTM is about to place the gun (setupFirstPerson). */
    public static void place() {
        Arms.cameraFrame();
        WalkSprint.setup();
        PistolHold.setup();
    }

    /** The gun placed, NTM about to draw its model: the kick in the gun's frame. */
    public static void kick(ItemStack stack) {
        Arms.aimFrame();
        if (Config.enabled && !Arms.measuring) {
            Vector3f pivot = new Vector3f();
            float size = Arms.kickFrame(stack.getItem(), pivot);
            if (size > 0F) ModelRecoil.apply(size, pivot);
        }
        Arms.gunFrame();
    }

    /** The gun drawn: the arms. */
    public static void drawn(ItemStack stack) {
        Arms.end(stack, Config.enabled && !Arms.measuring && !GunFeelClient.currentAkimbo);
    }

    /** measured: NTM's own pass (setupTransformsAndRender), where the gun's place can be taken for the next frame. */
    public static void end(ItemStack stack, boolean measured) {
        GunFeelClient.current = null;
        if (Arms.measuring) return;
        if (measured) {
            WalkSprint.gunPlaced(stack.getItem());
            PistolHold.placed(stack.getItem());
        }
        GunFeelClient.selectHeld(Minecraft.getMinecraft().thePlayer);
    }
}
