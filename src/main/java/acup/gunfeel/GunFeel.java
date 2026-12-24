package acup.gunfeel;

import org.slf4j.Logger;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import acup.gunfeel.compat.CompatClient;
import acup.gunfeel.compat.Feature;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

// Client-side state and hooks; loaded only on the client (see GunFeelMod).
public final class GunFeel {
    // the same as DebugLog.LOGGER; code a dedicated server runs takes that one (this class is client only)
    public static final Logger LOGGER = DebugLog.LOGGER;

    // Renderer drawing the first-person gun right now (null outside of it).
    public static ItemRenderWeaponBase current;
    public static boolean currentAkimbo;
    private static final ShotWatch<Item> SHOTS = new ShotWatch<>();

    /** Each frame before the game takes the camera (MixinCameraFrame): the camera's recoil and a shock turn the view. */
    public static void beforeCamera() {
        if (Config.enabled && Feature.RECOIL.on()) CameraRecoil.frame();
        if (Feature.SHOCK.on()) acup.gunfeel.shock.client.ShockClient.turn(Minecraft.getInstance().getDeltaTracker());
    }

    static void init() {
        acup.gunfeel.compat.PunchyCompat.install();
        acup.gunfeel.compat.PunchyMovesCompat.install();
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> {
            ModelHitClient.frame();
            ModelHitClient.diagnostics();
            Config.poll();
            LocalPlayer player = Minecraft.getInstance().player;
            Item held = player == null ? null : player.getMainHandItem().getItem();
            Config.select(held instanceof ItemGunBaseNT ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held).toString() : null);
            if (held instanceof ItemGunBaseNT gun) SHOTS.frame(gun, newest(gun), GunClock.nanos());
            if (Feature.INSTANT_SWITCH.on()) InstantSwitch.frame(player);
        });
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> ClickAim.frame());
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, GunFeel::onRenderHand);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, e -> {
            if (Config.enabled && Feature.RECOIL.on() && CameraBurst.roll != 0F) e.setRoll(e.getRoll() + CameraBurst.roll);
        });
        NeoForge.EVENT_BUS.addListener(RegisterClientCommandsEvent.class, e -> {
            if (Feature.ARMS.on()) GripCommand.register(e.getDispatcher());
            CompatClient.register(e.getDispatcher());
        });
        if (Feature.TRACERS.on()) {
            acup.gunfeel.water.WaterFx.init();
            // a blast at water (WaterBlast, from the server): bubbles and a push under water, a column on the surface
            acup.gunfeel.water.WaterEvents.listenBlasts(acup.gunfeel.water.WaterFx::blastAt);
            // a grenade or rocket shot under water: its gas bubble
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, e -> {
                if (e.getLevel().isClientSide()) acup.gunfeel.water.WaterFx.joined(e.getLevel(), e.getEntity());
            });
        }
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent.class, e -> {
            if (Feature.TRACERS.on()) Tracers.submit(e);
            if (Feature.GL54.on()) acup.gunfeel.gl54.frag.FragFx.submit(e);
            // after the tracers: they hand over the rounds flying in water
            var level = Minecraft.getInstance().level;
            if (level != null && Feature.TRACERS.on()) {
                Vec3 cam = e.getLevelRenderState().cameraRenderState.pos;
                acup.gunfeel.water.WaterRings.submit(e, level, cam);
                acup.gunfeel.water.SunkBullets.submit(e, level, cam);
            }
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterWeather.class, e -> {
            if (Feature.TRACERS.on()) Tracers.afterWeather(e);
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.sound.PlaySoundEvent.class, e -> SoundNoWait.played++);
        // NTM's casings and suits first: they are opaque, and the smoke's copy of the depth comes after them
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,
                net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueFeatures.class, e -> {
                    CasingInstances.draw(e.getModelViewMatrix());
                    ArmorInstances.draw(e.getModelViewMatrix());
                });
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> ArmorInstances.frame());
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueFeatures.class, e -> {
            if (Feature.TRACERS.on()) Tracers.afterOpaqueFeatures(e);
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,
                net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueBlocks.class,e -> ModelHitDebug.captureTerrain());
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel.class,e -> {
            ModelHitClient.finishFrame();
            ModelHitDebug.render(e.getModelViewMatrix());
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            ModelHitClient.clear();
            CasingInstances.leave();
            ArmorInstances.leave();
            SoundNoWait.leaving();
            CompatClient.leave();
            ArmLayers.leave();
            if (Feature.TRACERS.on()) Tracers.clear();
            acup.gunfeel.gl54.frag.FragFx.clear();
            if (Feature.TRACERS.on()) acup.gunfeel.water.WaterFx.clear();
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn.class, e -> {
            if (Feature.MACHINE_MESH.on()) MeshShapes.generate();
            if (Feature.ARMS.on()) GunAtWall.reset();
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, e -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) FlightTicks.CLIENT.tick(mc.isPaused(), mc.level.tickRateManager().runsNormally());
            if (Feature.MACHINE_MESH.on()) MeshShapes.tick();
            WalkSprint.tick();
            if (Feature.TRACERS.on()) acup.gunfeel.water.WaterFx.clientTick();
            HitReports.tick();
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre.class, e -> {
            if (Feature.MACHINE_MESH.on()) MeshShapes.frame();
        });
        // NTM keeps the attack and pick keys off the world while a gun is held on them, but not the use key: aiming
        // on the right button also opened doors, pressed buttons, placed the off-hand block
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class, e -> {
            if (Feature.HOLD_AIM.on() && e.isUseItem() && com.hbm.client.Keybinds.isGunHeld() && com.hbm.client.Keybinds.isGunKey(Minecraft.getInstance().options.keyUse)) {
                e.setCanceled(true);
                e.setSwingHand(false);
            }
        });
    }

    // The gun is held with both hands, so the off-hand item is not drawn (it stays in the slot).
    private static void onRenderHand(RenderHandEvent event) {
        if (!Config.enabled || !Config.hideOffhand || event.getHand() != InteractionHand.OFF_HAND || !Feature.ARMS.on()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        if (ItemRenderWeaponBase.get(player.getMainHandItem()) == null) return;
        if (ItemRenderWeaponBase.get(event.getItemStack()) != null) return; // dual wielding guns
        event.setCanceled(true);
    }

    // NTM stamps gun.lastShot[i] when the shot animation arrives; a newer stamp is a new shot. The gun is about to be drawn;
    // the stamps are watched every frame (ShotWatch), so a shot of third person is as old here as it is.
    public static void checkShot(ItemStack stack) {
        ModelRecoil.gun(stack.getItem());
        if (!(stack.getItem() instanceof ItemGunBaseNT gun)) return;
        long age = SHOTS.age(gun, newest(gun), GunClock.nanos());
        if (age < 0L) return;
        ModelRecoil.shot(ItemGunBaseNT.getIsAiming(stack), age);
        WalkSprint.onShot(age);
    }

    // the gun's newest shot, NTM's stamp
    private static long newest(ItemGunBaseNT gun) {
        long newest = 0;
        if (gun.lastShot != null) for (long t : gun.lastShot) newest = Math.max(newest, t);
        return newest;
    }
}
