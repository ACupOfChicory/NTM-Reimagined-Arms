package acup.ntmarms;

import org.lwjgl.opengl.GL11;

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;

import acup.ntmarms.gl54.LowAmmoPlace;
import acup.ntmarms.heat.Overheat;
import acup.ntmarms.host.Body;
import acup.ntmarms.host.NtmGunHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.GuiIngameForge;

// TaCZ-style ammo HUD in the bottom-right corner, drawn instead of NTM's counter next to the hotbar:
//   [gun]  | 006  0015
//          |      [ammo]
//          | ======== durability
// One block per receiver (akimbo and multi-barrel guns get several, stacked upward).
public final class Hud {
    private static final Drawing DRAW = new Drawing();

    private Hud() {
    }

    /** the screen's size in GUI pixels */
    public static void render(int width, int height, EntityPlayer player, ItemStack stack) {
        Wiring.checks().hudDrawn();
        int n = HudBase.read(EntityBody.of(player), Body.MAIN_HAND);
        DRAW.player = player;
        DRAW.stack = stack;
        DRAW.width = width;
        DRAW.height = height;
        GuiDraw.begin();
        try {
            HudPainter.render(DRAW, stack, n, HudPainter.edge(width), HudPainter.edge(height));
            // the hearts and the food are drawn before the hotbar here: their heights are known already
            HudPainter.lowAmmo(DRAW, HudPainter.edge(width), HudPainter.edge(height));
        } finally {
            GuiDraw.end();
            // not to keep the player and its world after the frame
            DRAW.player = null;
            DRAW.stack = null;
        }
    }

    // NTM's reads of the HUD (NtmGunHud.hudBlocks), in 26.2's order. Nothing of Hud's own: a server's root gives the port
    // too (Wiring) and must not load the drawing
    static final class Reads {
        private Reads() {
        }

        static int hudBlocks(Body holder, int hand, int[] ints, float[] floats, Object[] objects, String[] texts) {
            if (hand != Body.MAIN_HAND || !(EntityBody.entity(holder) instanceof EntityPlayer player)) return 0;
            ItemStack stack = player.getHeldItem();
            if (stack == null || !(stack.getItem() instanceof ItemGunBaseNT gun)) return 0;
            InventoryPlayer inv = player.inventory;
            int n = 0;
            for (int c = gun.getConfigCount() - 1; c >= 0; c--) {
                GunConfig config = gun.getConfig(stack, c);
                Receiver[] receivers = config.getReceivers(stack);
                if (receivers == null) continue;
                for (int r = receivers.length - 1; r >= 0; r--) {
                    IMagazine<?> mag = receivers[r].getMagazine(stack);
                    if (mag == null) continue;
                    if (n < texts.length) {
                        floats[n * NtmGunHud.H_FLOATS + NtmGunHud.H_WEAR] = ItemGunBaseNT.getWear(stack, c);
                        floats[n * NtmGunHud.H_FLOATS + NtmGunHud.H_DURABILITY] = config.getDurability(stack);
                        block(player, inv, stack, mag, n, ints, objects, texts);
                    }
                    n++;
                }
            }
            return n;
        }

        private static void block(EntityPlayer player, InventoryPlayer inv, ItemStack stack, IMagazine<?> mag, int n, int[] ints,
                Object[] objects, String[] texts) {
            int k = n * NtmGunHud.H_INTS, o = n * NtmGunHud.H_OBJECTS;
            ItemStack icon = mag.getIconForHUD(stack, player);
            objects[o + NtmGunHud.H_GL54] = null;
            texts[n] = null;
            if (mag instanceof MagazineSingleTypeBase single) {
                ints[k + NtmGunHud.H_KIND] = NtmGunHud.HUD_SINGLE;
                int amount = single.getAmount(stack, inv);
                ints[k + NtmGunHud.H_AMOUNT] = amount;
                ints[k + NtmGunHud.H_CAPACITY] = single.getCapacity(stack);
                BulletConfig type = reserveType(single, stack, inv);
                ints[k + NtmGunHud.H_RESERVE] = AmmoLock.count(type, inv);
                // an empty magazine, not locked, loads what is found first: its icon
                if (type != null && amount == 0 && type.ammo != null) icon = type.ammo.toStack();
            } else if (mag instanceof MagazineBelt && mag.getAmount(stack, inv) >= 9999) {
                // a belt off the inventory: an infinite ammo bag with its ammo counts 9999
                ints[k + NtmGunHud.H_KIND] = NtmGunHud.HUD_BELT_INFINITE;
            } else {
                ints[k + NtmGunHud.H_KIND] = NtmGunHud.HUD_OTHER;
                texts[n] = mag.reportAmmoStateForHUD(stack, player);
            }
            objects[o + NtmGunHud.H_ICON] = icon;
            ints[k + NtmGunHud.H_LOCKED] = AmmoLock.locked(stack) ? 1 : 0;
        }

        // the ammo the reserve counts: the magazine's type, or for an empty one not locked what a reload finds first
        private static BulletConfig reserveType(MagazineSingleTypeBase mag, ItemStack gun, InventoryPlayer inv) {
            BulletConfig type = mag.getAmount(gun, inv) == 0 ? mag.getFirstConfig(gun, inv) : null;
            return type != null ? type : mag.getType(gun, inv);
        }
    }

    private static final class Drawing implements HudPainter.Draw {
        EntityPlayer player;
        ItemStack stack;
        int width, height;

        @Override public int skip() { return Wiring.checks().hudSkip(); }
        @Override public int width(String text) { return GuiDraw.width(text); }
        @Override public boolean empty(Object item) { return ((ItemStack) item).getItem() == null; }
        @Override public void text(String text, int x, int y, int color, boolean shadow) { GuiDraw.text(text, x, y, color, shadow); }
        @Override public void fill(int x0, int y0, int x1, int y1, int color) { GuiDraw.fill(x0, y0, x1, y1, color); }
        @Override public void item(Object item, int x, int y) { GuiDraw.item((ItemStack) item, x, y); }
        @Override public void push2x(int x, int y) {
            GL11.glPushMatrix();
            GL11.glTranslatef(x, y, 0F);
            GL11.glScalef(2F, 2F, 1F);
        }
        @Override public void pop() { GL11.glPopMatrix(); }
        @Override public float heat() { return Overheat.heat(stack, player.worldObj.getTotalWorldTime()); }
        @Override public Object silhouette() { return Silhouette.get(stack.getItem()); }
        // the whole picture always (HudPainter), so no part of it to tell
        @Override public void blit(Object silhouette, int x, int y, float u, float v, int w, int h, int tw, int th, int sw, int sh) {
            GuiDraw.blit(((DynamicTexture) silhouette).getGlTextureId(), x, y, w, h);
        }
        // what comes later lies above (GuiDraw)
        @Override public void nextStratum() { }
        @Override public long lowClock() { return Minecraft.getSystemTime(); }
        @Override public String translate(String key) { return I18n.format(key); }
        // no second hand nor attack indicator; the name's height does not look at the rows
        @Override public LowAmmoPlace.Bars bars() {
            boolean hearts = Minecraft.getMinecraft().playerController.shouldDrawHUD();
            return new LowAmmoPlace.Bars(width, height, LowAmmoPlace.HOTBAR, GuiIngameForge.left_height, GuiIngameForge.right_height,
                    GuiDraw.width(stack.getDisplayName()), LowAmmoPlace.nameRise(0, hearts));
        }
    }
}
