package acup.gunfeel;

import java.util.IdentityHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.hbm.handler.HbmKeybinds;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.fire.VoxelFire;
import acup.gunfeel.water.WaterEvents;
import acup.gunfeel.water.WaterFx;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

/** Client-side state and events (26.2: GunFeel.init); loaded only on the client ({@link GunFeelMod}). */
public final class GunFeelClient {
    /** the renderer drawing the first-person gun right now (null outside of it) */
    public static @Nullable ItemRenderWeaponBase current;
    public static boolean currentAkimbo;

    private static final Map<Item, Long> SEEN_SHOT = new IdentityHashMap<>();
    private static final Map<Item, String> IDS = new IdentityHashMap<>();
    // the world the guns were measured in
    private static @Nullable Object world;

    private GunFeelClient() {
    }

    static void init() {
        Config.poll();
        GunFeelClient events = new GunFeelClient();
        FMLCommonHandler.instance().bus().register(events);
        MinecraftForge.EVENT_BUS.register(events);
        // the water's effects (K3)
        WaterFx.init();
        WaterEvents.listenBlasts(WaterFx::blastAt);
        // the bullets (K3)
        Suppression.init();
        // the model hitboxes, F3+B, the player's own hits (K3)
        ModelHitClientEvents.register();
        // fire (K4)
        VoxelFire.init();
    }

    /** once a frame before the world is drawn (26.2: RenderFrameEvent.Pre) */
    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        Config.poll();
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        selectHeld(player);
        if (Feature.INSTANT_SWITCH.on()) InstantSwitch.frame(player);
        if (Config.enabled && Feature.RECOIL.on()) CameraRecoil.frame();
        // the machines' shapes (K2b), a step a frame
        if (Feature.MACHINE_MESH.on()) MeshShapes.frame();
        // fire (K4)
        VoxelFire.frameStart(e.renderTickTime);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        // the classes and textures of explosions (K4)
        ExplosionWarmup.tick();
        Object now = Minecraft.getMinecraft().theWorld;
        if (now != world) {
            world = now;
            GunAtWall.reset();
            // the bullets (K3); before the water, which they tell of
            Tracers.clear();
            // the spent casings (K3)
            CasingInstances.leave();
            if (now != null && Feature.CASINGS.on()) CasingInstances.wire();
            // the shapes blocks are drawn with (K2b)
            RenderedMesh.clear();
            if (now != null && Feature.MACHINE_MESH.on()) MeshShapes.generate();
        }
        WalkSprint.tick();
        Suppression.tick();
        if (Feature.MACHINE_MESH.on()) MeshShapes.tick();
        // the water's effects (K3); another world is its own to see
        if (Feature.TRACERS.on()) WaterFx.clientTick();
        // fire (K4)
        VoxelFire.tick();
    }

    /** a round that comes into sight under water (26.2: EntityJoinLevelEvent) */
    @SubscribeEvent
    public void joined(EntityJoinWorldEvent e) {
        if (e.world.isRemote && Feature.TRACERS.on()) WaterFx.joined(e.world, e.entity);
    }

    /** what was read off the textures goes when they are loaded anew: an atlas, the blocks' or the items' */
    @SubscribeEvent
    public void stitched(TextureStitchEvent.Post e) {
        RenderedMesh.texturesChanged();
        if (e.map.getTextureType() != 0) return;
        BlockSprites.clear();
        BulletFx.texturesLoaded();
    }

    public static boolean isGun(@Nullable ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemGunBaseNT;
    }

    /**
     * The use key is one of NTM's gun keys and a gun is held: the press is the gun's, not the block's it looks at
     * (MixinGunUseKey).
     */
    public static boolean useKeyIsTheGuns() {
        Minecraft mc = Minecraft.getMinecraft();
        if (!Feature.HOLD_AIM.on() || mc.thePlayer == null || !isGun(mc.thePlayer.getHeldItem())) return false;
        int use = mc.gameSettings.keyBindUseItem.getKeyCode();
        return use == HbmKeybinds.gunPrimaryKey.getKeyCode() || use == HbmKeybinds.gunSecondaryKey.getKeyCode()
                || use == HbmKeybinds.gunTertiaryKey.getKeyCode() || use == HbmKeybinds.reloadKey.getKeyCode();
    }

    /** the settings of the gun in hand, the common ones with none */
    public static void selectHeld(@Nullable EntityPlayer player) {
        ItemStack held = player == null ? null : player.getHeldItem();
        Config.select(held != null && isGun(held) ? gunId(held.getItem()) : null);
    }

    /** The gun's id as the settings have it, 26.2's: "hbm:gun_g3" (NTM 1.7.10 registers "hbm:item.gun_g3"). */
    public static String gunId(Item item) {
        return IDS.computeIfAbsent(item, i -> {
            String raw = Item.itemRegistry.getNameForObject(i);
            return raw == null ? "" : ItemNames.canonical(raw);
        });
    }

    public static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }

    /** how far the gun is raised to the eye, 0..1 */
    public static float aiming(float partial) {
        return lerp(partial, ItemGunBaseNT.prevAimingProgress, ItemGunBaseNT.aimingProgress);
    }

    /**
     * An NTM gun vanilla's ItemRenderer draws in first person: Shader Fixer (NTM_GUN_FIX) takes NTM's own pass away, and
     * vanilla then swings and lowers the gun, which NTM never does (MixinItemRendererGunSwing).
     */
    public static boolean ntmGunInVanillaHand(@Nullable ItemStack stack) {
        return stack != null && MinecraftForgeClient.getItemRenderer(stack, IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON) instanceof ItemRenderWeaponBase;
    }

    /** such a gun, and the mod's sway takes the place of its lag turns (MixinItemRendererGunSway): its settings selected */
    public static boolean swayInVanillaHand(@Nullable ItemStack stack) {
        if (!Feature.ARMS.on() || !ntmGunInVanillaHand(stack)) return false;
        Config.select(gunId(stack.getItem()));
        return Config.enabled && Minecraft.getMinecraft().thePlayer != null;
    }

    /** NTM stamps gun.lastShot[i] when the shot animation arrives; a newer stamp is a new shot. */
    public static void checkShot(ItemStack stack) {
        if (!(stack.getItem() instanceof ItemGunBaseNT gun) || gun.lastShot == null) return;
        long newest = 0;
        for (long t : gun.lastShot) newest = Math.max(newest, t);
        Long seen = SEEN_SHOT.put(gun, newest);
        if (seen == null || newest <= seen) return;
        ModelRecoil.shot(ItemGunBaseNT.getIsAiming(stack));
        WalkSprint.onShot();
    }
}
