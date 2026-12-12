package acup.gunfeel;

import org.slf4j.Logger;

import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;

import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

// 1.21.1-de's copy of the shared GunFeel: only what the ported parts take from it yet (the logger, the gun drawn now).
// The client's hooks (init's events) and checkShot come back with the systems they call (ModelHitClient, ModelRecoil,
// WalkSprint, the arms, the HUD): the part that ports one puts its lines back here as the shared file has them; when
// all are back, this copy goes and the shared GunFeel is built (echo).
// Client-side state and hooks; loaded only on the client (see GunFeelMod).
public final class GunFeel {
    // the same as DebugLog.LOGGER; code a dedicated server runs takes that one (this class is client only)
    public static final Logger LOGGER = DebugLog.LOGGER;

    // Renderer drawing the first-person gun right now (null outside of it).
    public static ItemRenderWeaponBase current;
    public static boolean currentAkimbo;

    static void init() {
        // delta's: the model hitboxes' frame (ModelHitClient) and F3+B (ModelHitDebug), as the shared init has them;
        // 1.21.1's level stages are one event's (AFTER_SKY 1.21.1 only: F3+B's targets are taken from there)
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> {
            ModelHitClient.frame();
            ModelHitClient.diagnostics();
            ArmorInstances.frame();
            // charlie's: a gun drawn at once (InstantSwitch), as the shared init has it
            if (acup.gunfeel.compat.Feature.INSTANT_SWITCH.on()) InstantSwitch.frame(net.minecraft.client.Minecraft.getInstance().player);
        });
        // charlie's: the turn the player sees sent with a gun key and while a fire key is held (ClickAim)
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> ClickAim.frame());
        // bravo's: NTM's suits by the GPU, taken in the level's entity pass and drawn after it
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, ArmorInstances::stage);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) ModelHitDebug.beginLevel();
            else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                ModelHitClient.finishFrame();
                ModelHitDebug.render(e.getModelViewMatrix());
            }
        });
        // alpha's: the water, as the shared init has it; its rings and sunk rounds at AFTER_BLOCK_ENTITIES, where 26.2's
        // SubmitCustomGeometryEvent is (RenderPort1211's QUEUE), before the port draws what was queued there
        if (acup.gunfeel.compat.Feature.TRACERS.on()) {
            acup.gunfeel.water.WaterFx.init();
            // a blast at water (WaterBlast, from the server): bubbles and a push under water, a column on the surface
            acup.gunfeel.water.WaterEvents.listenBlasts(acup.gunfeel.water.WaterFx::blastAt);
            // a grenade or rocket shot under water: its gas bubble
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, e -> {
                if (e.getLevel().isClientSide()) acup.gunfeel.water.WaterFx.joined(e.getLevel(), e.getEntity());
            });
            NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
                var level = net.minecraft.client.Minecraft.getInstance().level;
                if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || level == null) return;
                var cam = e.getCamera().getPosition();
                acup.gunfeel.water.WaterRings.submit(level, cam);
                acup.gunfeel.water.SunkBullets.submit(level, cam);
            });
        }
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            ModelHitClient.clear();
            if (acup.gunfeel.compat.Feature.TRACERS.on()) acup.gunfeel.water.WaterFx.clear();
            CasingInstances.leave();
            ArmorInstances.leave();
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, e -> {
            if (acup.gunfeel.compat.Feature.TRACERS.on()) acup.gunfeel.water.WaterFx.clientTick();
            HitReports.tick();
        });
    }
}
