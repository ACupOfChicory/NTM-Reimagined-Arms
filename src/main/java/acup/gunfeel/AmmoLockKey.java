package acup.gunfeel;

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//? if >=26 {
import net.minecraft.resources.Identifier;
//?}
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

// Client: the ammo key (Controls, "NTM Reimagined Arms"; Y by default). A tap locks or unlocks the held gun's
// ammo type; held, it opens the radial ammo menu (on a locked gun too: the lock moves to the chosen ammo); a left click takes the
// hovered ammo, letting go of the key just closes it.
public final class AmmoLockKey {
    //? if >=26 {
    public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath("ntmgunfeel", "main"));
    //?} else {
    /*// 1.21.1: a category is its translation key (26.2 makes the same key from the id)
    public static final String CATEGORY = "key.category.ntmgunfeel.main";
    *///?}
    public static final KeyMapping KEY = new KeyMapping("key.ntmgunfeel.ammo_lock", 89 /* GLFW_KEY_Y */, CATEGORY);
    private static final AmmoKeyClock CLOCK = new AmmoKeyClock();
    private static final Menu MENU = new Menu();

    private static final class Menu implements AmmoKeyClock.Menu {
        ItemStack stack;
        Minecraft mc;
        @Override public boolean isOpen() { return RadialMenu.isOpen(); }
        @Override public boolean sameGun() { return stack.getItem() == RadialMenu.gun().getItem(); }
        //? if >=26 {
        @Override public boolean screenOpen() { return mc.gui.screen() != null; }
        //?} else {
        /*@Override public boolean screenOpen() { return mc.screen != null; }
        *///?}
    }

    private AmmoLockKey() {
    }

    static void register(IEventBus modBus) {
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> {
            //? if >=26 {
            e.registerCategory(CATEGORY);
            //?}
            e.register(KEY);
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> click());
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
        //? if >=26 {
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Post.class, e -> RadialMenu.render(e.getGuiGraphics()));
        //?} else {
        /*NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Post.class, e -> RadialMenu.render(com.hbm.backport.client.gui.GuiGraphicsExtractor.of(e.getGuiGraphics())));
        *///?}
    }

    // before the game handles its keys: a left click in the open menu takes the hovered ammo and goes no further (no
    // swing, no digging while the button stays down)
    private static void click() {
        if (!RadialMenu.isOpen()) return;
        var attack = Minecraft.getInstance().options.keyAttack;
        boolean clicked = false;
        while (attack.consumeClick()) clicked = true;
        if (!clicked) return;
        ((acup.gunfeel.mixin.mc.KeyMappingAccess) attack).gunfeel$setIsDown(false);
        // NTM's fire key sits on the same button: up too, so the click does not shoot once the menu is gone
        ((acup.gunfeel.mixin.mc.KeyMappingAccess) (Object) com.hbm.client.Keybinds.GUN_PRIMARY).gunfeel$setIsDown(false);
        BulletConfig c = RadialMenu.hovered();
        if (c == null) return;
        RadialMenu.close();
        // the GL-54's wheel entries are magazines with some contents: those go as a list, not as a config's number
        if (c instanceof acup.gunfeel.gl54.GrenadeType g && g.contents != null) send(new acup.gunfeel.gl54.Gl54SelectPayload(g.contents));
        else send(new AmmoSelectPayload(c.id));
    }

    private static void tick() {
        while (KEY.consumeClick()) {
        }
        var mc = Minecraft.getInstance();
        var player = mc.player;
        ItemStack stack = player == null ? ItemStack.EMPTY : player.getMainHandItem();
        // no ammo wheel for a spectator, who may not use the gun (spectatorNoGuns)
        boolean gun = stack.getItem() instanceof ItemGunBaseNT && !SpectatorGuns.blocks(player);
        //? if >=26 {
        boolean down = KEY.isDown() && mc.gui.screen() == null;
        //?} else {
        /*boolean down = KEY.isDown() && mc.screen == null;
        *///?}
        long now = GunClock.millis();

        MENU.stack = stack;
        MENU.mc = mc;
        if (CLOCK.close(gun, MENU) == AmmoKeyClock.CLOSE) RadialMenu.close();
        if (CLOCK.press(down, gun, now) == AmmoKeyClock.OPEN) RadialMenu.open(stack);
        int action = CLOCK.release(down, gun, MENU);
        if (action == AmmoKeyClock.CLOSE) RadialMenu.close();
        else if (action == AmmoKeyClock.LOCK) send(AmmoLockPayload.INSTANCE);
        CLOCK.finish(down);
        MENU.stack = null;
    }

    private static void send(CustomPacketPayload p) {
        try {
            //? if >=26 {
            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(p);
            //?} else {
            /*net.neoforged.neoforge.network.PacketDistributor.sendToServer(p);
            *///?}
        } catch (RuntimeException ex) {
            // not connected to a server
        }
    }
}
