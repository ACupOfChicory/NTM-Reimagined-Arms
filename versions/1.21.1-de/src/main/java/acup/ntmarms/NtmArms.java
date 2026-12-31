package acup.ntmarms;

import org.slf4j.Logger;

import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;

import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

// 1.21.1-de's copy of the shared NtmArms: only what the ported parts take from it yet (the logger, the gun drawn now).
// The client's hooks (init's events) and checkShot come back with the systems they call (ModelHitClient, ModelRecoil,
// WalkSprint, the arms, the HUD): the part that ports one puts its lines back here as the shared file has them; when
// all are back, this copy goes and the shared NtmArms is built (echo).
// Client-side state and hooks; loaded only on the client (see NtmArmsMod).
public final class NtmArms {
    // the same as DebugLog.LOGGER; code a dedicated server runs takes that one (this class is client only)
    public static final Logger LOGGER = DebugLog.LOGGER;

    // Renderer drawing the first-person gun right now (null outside of it).
    public static ItemRenderWeaponBase current;
    public static boolean currentAkimbo;
    private static final ShotWatch<net.minecraft.world.item.Item> SHOTS = new ShotWatch<>();

    static void init() {
        acup.ntmarms.compat.PunchyCompat.install();
        // delta's: the model hitboxes' frame (ModelHitClient) and F3+B (ModelHitDebug), as the shared init has them;
        // 1.21.1's level stages are one event's (AFTER_SKY 1.21.1 only: F3+B's targets are taken from there)
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> {
            ModelHitClient.frame();
            ModelHitClient.diagnostics();
            ArmorInstances.frame();
            KeptParts.frame();
            // echo's: the config read again when its file changed, the held gun's settings (the arms, WalkSprint)
            Config.poll();
            var player = net.minecraft.client.Minecraft.getInstance().player;
            var held = player == null ? null : player.getMainHandItem().getItem();
            Config.select(held instanceof com.hbm.items.weapon.sedna.ItemGunBaseNT ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held).toString() : null);
            if (held instanceof com.hbm.items.weapon.sedna.ItemGunBaseNT gun) SHOTS.frame(gun, NtmClient.newestShot(gun), GunClock.nanos());
            // charlie's: a gun drawn at once (InstantSwitch), as the shared init has it
            if (acup.ntmarms.compat.Feature.INSTANT_SWITCH.on()) InstantSwitch.frame(net.minecraft.client.Minecraft.getInstance().player);
            // the camera's recoil: MixinItemGunBaseNT gives it NTM's kick and stops NTM's own
            if (Config.enabled && acup.ntmarms.compat.Feature.RECOIL.on()) CameraRecoil.frame();
            // the shapes bullets meet in DE's machines, scaffolds and poles, from what is drawn (the jar's pack is 26.2's)
            if (acup.ntmarms.compat.Feature.MACHINE_MESH.on()) MeshShapes.frame();
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles.class, e -> {
            if (Config.enabled && acup.ntmarms.compat.Feature.RECOIL.on() && CameraBurst.roll != 0F) e.setRoll(e.getRoll() + CameraBurst.roll * (1F - NtmClient.eased.looking()));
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
        if (acup.ntmarms.compat.Feature.TRACERS.on()) {
            acup.ntmarms.water.WaterFx.init();
            // a blast at water (WaterBlast, from the server): bubbles and a push under water, a column on the surface
            acup.ntmarms.water.WaterEvents.listenBlasts(acup.ntmarms.water.WaterFx::blastAt);
            // a grenade or rocket shot under water: its gas bubble, a tick later than 26.2 (1.21.1 sends the round's
            // movement after the round)
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, e -> {
                if (e.getLevel().isClientSide()) acup.ntmarms.water.JoinedRounds.joined(e.getEntity());
            });
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Pre.class, e -> acup.ntmarms.water.JoinedRounds.tick());
            NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
                var level = net.minecraft.client.Minecraft.getInstance().level;
                if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || level == null) return;
                var cam = e.getCamera().getPosition();
                // bravo's: the tracers and holes queued first (they hand over the rounds flying in water), then the
                // batches' own pass (26.2's AfterOpaqueFeatures, after the submit there too)
                acup.ntmarms.Tracers.submit(cam);
                acup.ntmarms.Tracers.afterOpaqueFeatures(e);
                acup.ntmarms.water.WaterRings.submit(level, cam);
                acup.ntmarms.water.SunkBullets.submit(level, cam);
            });
        }
        // charlie's: the GL-54's fragments' streaks after the tracers, at AFTER_BLOCK_ENTITIES (26.2's
        // SubmitCustomGeometryEvent), as the shared init has them
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES && acup.ntmarms.compat.Feature.GL54.on())
                acup.ntmarms.gl54.frag.FragFx.submit(e);
        });
        // the depth of the held gun as it was before the pack's lighting, first of all
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, false, RenderLevelStageEvent.class, e -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) HandNearPack.back();
        });
        // the bullet holes over a shader pack's picture that has no place for them, before the smoke of grenades
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, false, RenderLevelStageEvent.class, e -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) HolesOverPack.lay();
        });
        // the muzzle's smoke and flash over a shader pack's picture, after the smoke of grenades there (SmokeClientSetup's listener)
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, false, RenderLevelStageEvent.class, e -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) MuzzleOverPack.lay();
        });
        // echo's and charlie's: the client commands (/grip, the compat one), as the shared init has them
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RegisterClientCommandsEvent.class, e -> {
            if (acup.ntmarms.compat.Feature.ARMS.on()) GripCommand.register(e.getDispatcher());
            acup.ntmarms.compat.CompatClient.register(e.getDispatcher());
        });
        // echo's: the off hand under a gun held in both hands, the wall's state on joining, as the shared init has them
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderHandEvent.class, NtmArms::onRenderHand);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn.class, e -> {
            if (acup.ntmarms.compat.Feature.MACHINE_MESH.on()) ModelShapes.start();
            if (acup.ntmarms.compat.Feature.MACHINE_MESH.on()) MeshShapes.generate();
            if (acup.ntmarms.compat.Feature.ARMS.on()) GunAtWall.reset();
        });
        // NTM's clouds over what of the sky's clouds and rain is behind them (NtmClouds); bravo's: holes on glass without
        // the transparency chain; then the ribbons nearer than all of those (RibbonPasses); the clouds', the ribbons'
        // and those holes' depth for the smoke, which is laid after this: SmokeClientSetup's listener comes later
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
            NtmClouds.afterWeather();
            if (acup.ntmarms.compat.Feature.TRACERS.on()) acup.ntmarms.Tracers.afterWeather(e);
            RibbonPasses.over();
            NtmClouds.beforeSmoke();
            HoleDepths.give(RibbonPasses.beforeSmoke());
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            ArmLayers.leave();
            ModelHitClient.clear();
            if (acup.ntmarms.compat.Feature.TRACERS.on()) {
                acup.ntmarms.Tracers.clear();
                acup.ntmarms.water.WaterFx.clear();
                acup.ntmarms.water.JoinedRounds.leave();
            }
            acup.ntmarms.gl54.frag.FragFx.clear();
            CasingInstances.leave();
            RibbonPasses.leave();
            SlicePasses.leave();
            HoleDepths.clear();
            CoverDepths.leave();
            NtmClouds.leave();
            FrameCover.leave();
            ArmorInstances.leave();
            acup.ntmarms.compat.CompatClient.leave();
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, e -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level != null) FlightTicks.CLIENT.tick(mc.isPaused(), mc.level.tickRateManager().runsNormally());
            if (acup.ntmarms.compat.Feature.MACHINE_MESH.on()) MeshShapes.tick();
            WalkSprint.tick();
            if (acup.ntmarms.compat.Feature.TRACERS.on()) acup.ntmarms.water.WaterFx.clientTick();
            HitReports.tick();
        });
        // DE too keeps the attack and pick keys off the world while a gun is held on them, but not the use key: aiming
        // on the right button also opened doors, pressed buttons, placed the off-hand block
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class, e -> {
            if (acup.ntmarms.compat.Feature.HOLD_AIM.on() && e.isUseItem() && com.hbm.client.Keybinds.isGunHeld()
                    && com.hbm.client.Keybinds.isGunKey(net.minecraft.client.Minecraft.getInstance().options.keyUse)) {
                e.setCanceled(true);
                e.setSwingHand(false);
            }
        });
    }

    // The gun is held with both hands, so the off-hand item is not drawn (it stays in the slot).
    private static void onRenderHand(net.neoforged.neoforge.client.event.RenderHandEvent event) {
        if (!Config.enabled || !Config.hideOffhand || event.getHand() != net.minecraft.world.InteractionHand.OFF_HAND
                || !acup.ntmarms.compat.Feature.ARMS.on()) return;
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null) return;
        if (ItemRenderWeaponBase.get(player.getMainHandItem()) == null) return;
        if (ItemRenderWeaponBase.get(event.getItemStack()) != null) return; // dual wielding guns
        event.setCanceled(true);
    }

    // NTM stamps gun.lastShot[i] when the shot animation arrives; a newer stamp is a new shot. The gun is about to be drawn;
    // the stamps are watched every frame (ShotWatch), so a shot of third person is as old here as it is.
    public static void checkShot(net.minecraft.world.item.ItemStack stack) {
        ModelRecoil.gun(stack.getItem());
        if (!(stack.getItem() instanceof com.hbm.items.weapon.sedna.ItemGunBaseNT gun)) return;
        long age = SHOTS.age(gun, NtmClient.newestShot(gun), GunClock.nanos());
        if (age < 0L) return;
        ModelRecoil.shot(com.hbm.items.weapon.sedna.ItemGunBaseNT.getIsAiming(stack), age);
        WalkSprint.onShot(age);
    }
}
