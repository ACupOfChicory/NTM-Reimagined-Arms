package acup.gunfeel;

import org.jspecify.annotations.Nullable;
import org.lwjgl.input.Keyboard;

import com.hbm.handler.HbmKeybinds;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.shock.client.ShockHud;
import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;

// Client: the ammo key (Controls, "NTM Reimagined Arms"; Y by default). A tap locks or unlocks the held gun's
// ammo type; held, it opens the radial ammo menu (on a locked gun too: the lock moves to the chosen ammo); a left click takes the
// hovered ammo, letting go of the key just closes it.
public final class AmmoLockKey {
    public static final KeyBinding KEY = new KeyBinding("key.ntmgunfeel.ammo_lock", Keyboard.KEY_Y, "key.category.ntmgunfeel.main");
    private static final AmmoKeyClock CLOCK = new AmmoKeyClock();
    private static final RadialKeys KEYS = new RadialKeys();
    private static final Menu MENU = new Menu();

    private static final class Menu implements AmmoKeyClock.Menu {
        @Nullable ItemStack stack;
        @Override public boolean isOpen() { return RadialMenu.isOpen(); }
        @Override public boolean sameGun() {
            ItemStack gun = RadialMenu.gun();
            return stack != null && gun != null && stack.getItem() == gun.getItem();
        }
        @Override public boolean screenOpen() { return Minecraft.getMinecraft().currentScreen != null; }
    }

    private AmmoLockKey() {
    }

    static void register() {
        ClientRegistry.registerKeyBinding(KEY);
        FMLCommonHandler.instance().bus().register(new Events());
        MinecraftForge.EVENT_BUS.register(new GameEvents());
    }

    public static final class Events {
        // NTM sends its keys at LOW: the menu has taken the press by then
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void key(InputEvent.KeyInputEvent e) {
            KeyBinding attack = Minecraft.getMinecraft().gameSettings.keyBindAttack;
            if (!RadialMenu.isOpen() || !Keyboard.getEventKeyState() || Keyboard.getEventKey() != attack.getKeyCode()) return;
            // attack on a key of the keyboard: it is down already, so up again, and its presses forgotten
            while (attack.isPressed()) {
            }
            KeyBinding.setKeyBindState(attack.getKeyCode(), false);
            click();
        }

        @SubscribeEvent
        public void tick(TickEvent.ClientTickEvent e) {
            if (e.phase == TickEvent.Phase.END) AmmoLockKey.tick();
        }
    }

    public static final class GameEvents {
        // before the game handles its keys: a left click in the open menu takes the hovered ammo and goes no further
        // (no swing, no digging while the button stays down)
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void click(MouseEvent e) {
            if (!RadialMenu.isOpen() || e.button < 0 || !e.buttonstate) return;
            if (e.button - 100 != Minecraft.getMinecraft().gameSettings.keyBindAttack.getKeyCode()) return;
            e.setCanceled(true);
            AmmoLockKey.click();
        }

        // over the whole HUD
        @SubscribeEvent
        public void menu(RenderGameOverlayEvent.Post e) {
            if (e.type == RenderGameOverlayEvent.ElementType.ALL) ShockHud.menu(e.resolution.getScaledWidth(), e.resolution.getScaledHeight());
        }
    }

    private static void click() {
        // NTM's fire key sits on the same button: up too, so the click does not shoot once the menu is gone
        KEYS.mute(RadialKeys.PRIMARY);
        BulletConfig c = RadialMenu.hovered();
        if (c == null) return;
        RadialMenu.close();
        send(() -> AmmoSelectPayload.KIND.toServer(new AmmoSelectPayload(c.id)));
    }

    /** what NTM is told of one of its gun keys ({@link RadialKeys}), {@code down} now (MixinGunKeysRadial) */
    public static boolean gunKey(HbmKeybinds.EnumKeybind key, boolean down) {
        int k = key == HbmKeybinds.EnumKeybind.GUN_PRIMARY ? RadialKeys.PRIMARY
                : key == HbmKeybinds.EnumKeybind.GUN_SECONDARY ? RadialKeys.SECONDARY
                : key == HbmKeybinds.EnumKeybind.GUN_TERTIARY ? RadialKeys.TERTIARY
                : key == HbmKeybinds.EnumKeybind.RELOAD ? RadialKeys.RELOAD : -1;
        return k < 0 ? down : KEYS.pressed(k, down, RadialMenu.isOpen());
    }

    private static void tick() {
        while (KEY.isPressed()) {
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        ItemStack stack = player == null ? null : player.getHeldItem();
        // (1.7.10 has no spectators)
        boolean gun = stack != null && stack.getItem() instanceof ItemGunBaseNT;
        boolean down = KEY.getIsKeyPressed() && mc.currentScreen == null;
        long now = GunClock.millis();

        MENU.stack = stack;
        if (CLOCK.close(gun, MENU) == AmmoKeyClock.CLOSE) RadialMenu.close();
        // NTM looks at its keys only when one moves: told at once that those held are let go
        if (CLOCK.press(down, gun, now) == AmmoKeyClock.OPEN && RadialMenu.open(stack)) HbmKeybinds.handleProps(false, 0);
        int action = CLOCK.release(down, gun, MENU);
        if (action == AmmoKeyClock.CLOSE) RadialMenu.close();
        else if (action == AmmoKeyClock.LOCK) send(() -> AmmoLockPayload.KIND.toServer(AmmoLockPayload.INSTANCE));
        CLOCK.finish(down);
        MENU.stack = null;
    }

    private static void send(Runnable packet) {
        try {
            packet.run();
        } catch (RuntimeException ex) {
            // not connected to a server
        }
    }
}
