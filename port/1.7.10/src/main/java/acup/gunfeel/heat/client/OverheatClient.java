package acup.gunfeel.heat.client;

import java.util.List;

import acup.gunfeel.EntityBody;
import acup.gunfeel.heat.Overheat;
import acup.gunfeel.heat.OverheatServer;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * Client: a hot barrel smokes at the muzzle of whoever holds it, players and AI bots alike (the heat comes with the gun the
 * server sends). Thin wisps from SMOKE_FROM, thicker to the top heat. One's own gun in first person has NTM's smoke after
 * the shot (longer when hot: MixinOverheatSmoke), so it gets none of these.
 */
public final class OverheatClient {
    private OverheatClient() {
    }

    /** wisps only of guns this near the camera, blocks */
    static final double NEAR = 48;
    /** a wisp a tick at most, this share of the ticks at the top heat */
    static final float WISPS = 0.4F;

    public static void init() {
        FMLCommonHandler.instance().bus().register(new Events());
    }

    public static final class Events {
        @SubscribeEvent
        public void tick(TickEvent.ClientTickEvent e) {
            if (e.phase == TickEvent.Phase.END) OverheatClient.tick();
        }
    }

    private static void tick() {
        if (!Overheat.on()) return;
        Minecraft mc = Minecraft.getMinecraft();
        World level = mc.theWorld;
        if (level == null || mc.isGamePaused()) return;
        EntityLivingBase camera = mc.renderViewEntity;
        if (camera == null) return;
        boolean firstPerson = mc.gameSettings.thirdPersonView == 0;
        long now = level.getTotalWorldTime();
        double[] eye = new double[3];
        EntityBody.of(camera).eye(eye);
        // a smoke particle is no entity of this list
        for (Entity e : (List<Entity>) level.loadedEntityList) {
            if (!(e instanceof EntityLivingBase living) || e.isInvisible() || e.getDistanceSq(eye[0], eye[1], eye[2]) > NEAR * NEAR) continue;
            if (e == camera && firstPerson) continue;
            if (Overheat.gun(living.getHeldItem()) == null) continue;
            float h = Overheat.heat(living.getHeldItem(), now);
            float share = WISPS * Overheat.ramp(h, Overheat.SMOKE_FROM, 1F);
            if (share <= 0F || level.rand.nextFloat() >= share) continue;
            Vec3 m = OverheatServer.muzzle(living);
            level.spawnParticle("smoke", m.xCoord, m.yCoord, m.zCoord, (level.rand.nextFloat() - 0.5F) * 0.01, 0.02 + 0.03 * h,
                    (level.rand.nextFloat() - 0.5F) * 0.01);
        }
    }
}
