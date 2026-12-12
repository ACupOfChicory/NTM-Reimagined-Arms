package acup.gunfeel;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;

/**
 * Client: how far the camera is below a standing one's while what it looks from lies (MixinProneCamera). It goes half of
 * what is left each tick, as 26.2's camera does between two eye heights.
 */
public final class ProneCamera {
    private static EntityLivingBase of;
    private static float down, before;

    private ProneCamera() {
    }

    /** lower than standing eyes by this much; another entity looked from since the last tick: by its own at once */
    public static float down(float partial) {
        EntityLivingBase view = Minecraft.getMinecraft().renderViewEntity;
        return view == of ? before + (down - before) * partial : whole(view);
    }

    private static float whole(EntityLivingBase view) {
        return Prone.lying(view) && !view.isPlayerSleeping() ? Stances.DOWN : 0F;
    }

    public static final class Events {
        @SubscribeEvent
        public void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getMinecraft();
            EntityLivingBase view = mc.renderViewEntity;
            if (view == null || mc.theWorld == null) {
                of = null;
                return;
            }
            if (mc.isGamePaused()) return;
            float to = whole(view);
            if (view != of) {
                of = view;
                down = to;
            }
            before = down;
            down += (to - down) * 0.5F;
            if (Math.abs(to - down) < 1E-3F) down = to;
        }
    }
}
