package acup.ntmarms;

//? if >=26 {
import org.joml.Matrix3x2fStack;
//?} else {
//?}

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;

import acup.ntmarms.gl54.LowAmmoPlace;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

// TaCZ-style ammo HUD in the bottom-right corner, drawn instead of NTM's counter next to the hotbar:
//   [gun]  | 006  0015
//          |      [ammo]
//          | ======== durability
// One block per receiver (akimbo and multi-barrel guns get several, stacked upward).
public final class Hud {
    private static final int H_INTS = acup.ntmarms.host.NtmGunHud.H_INTS, H_FLOATS = acup.ntmarms.host.NtmGunHud.H_FLOATS,
            H_OBJECTS = acup.ntmarms.host.NtmGunHud.H_OBJECTS, H_KIND = acup.ntmarms.host.NtmGunHud.H_KIND,
            H_AMOUNT = acup.ntmarms.host.NtmGunHud.H_AMOUNT, H_CAPACITY = acup.ntmarms.host.NtmGunHud.H_CAPACITY,
            H_RESERVE = acup.ntmarms.host.NtmGunHud.H_RESERVE, H_LOCKED = acup.ntmarms.host.NtmGunHud.H_LOCKED,
            H_WEAR = acup.ntmarms.host.NtmGunHud.H_WEAR, H_DURABILITY = acup.ntmarms.host.NtmGunHud.H_DURABILITY,
            H_ICON = acup.ntmarms.host.NtmGunHud.H_ICON, H_GL54 = acup.ntmarms.host.NtmGunHud.H_GL54;

    private Hud() {
    }

    public static void render(GuiGraphicsExtractor g, LocalPlayer player, ItemStack stack, GunBaseNTItem gun) {
        Wiring.checks().hudDrawn();
        Font font = Minecraft.getInstance().font;
        int right = HudPainter.edge(g.guiWidth());
        int bottom = HudPainter.edge(g.guiHeight());
        int n = HudBase.read(EntityBody.of(player), acup.ntmarms.host.Body.MAIN_HAND);
        DRAW.g = g;
        DRAW.font = font;
        DRAW.player = player;
        DRAW.stack = stack;
        HudPainter.render(DRAW, stack, n, right, bottom);
        DRAW.release();
    }

    // the GL-54's LOW AMMO, a layer over the game's bars and the item's name (Gl54Client.init): their heights are known then
    public static void lowAmmo(GuiGraphicsExtractor g) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        DRAW.g = g;
        DRAW.font = Minecraft.getInstance().font;
        DRAW.player = player;
        DRAW.stack = player.getMainHandItem();
        HudPainter.lowAmmo(DRAW, HudPainter.edge(g.guiWidth()), HudPainter.edge(g.guiHeight()));
        DRAW.release();
    }

    // NTM's reads of the HUD (NtmGunHud.hudBlocks), in the order render and block made them before the port; the HUD's
    // system's class (Feature.HUD), so its calls of NTM's count there. Nothing of Hud's own: a server's stand reads
    // through it (AiCheckKit) without loading the drawing
    static final class Reads {
        private Reads() {
        }

        static int hudBlocks(acup.ntmarms.host.Body holder, int hand, int[] ints, float[] floats, Object[] objects, String[] texts) {
            if (!(EntityBody.entity(holder) instanceof net.minecraft.world.entity.player.Player player)) return 0;
            ItemStack stack = hand == acup.ntmarms.host.Body.MAIN_HAND ? player.getMainHandItem() : player.getOffhandItem();
            if (!(stack.getItem() instanceof GunBaseNTItem gun)) return 0;
            Inventory inv = player.getInventory();
            int n = 0;
            for (int c = gun.getConfigCount() - 1; c >= 0; c--) {
                GunConfig config = gun.getConfig(stack, c);
                Receiver[] receivers = NtmApi.receivers(config, stack);
                if (receivers == null) continue;
                for (int r = receivers.length - 1; r >= 0; r--) {
                    Magazine<?> mag = receivers[r].getMagazine(stack);
                    if (mag == null) continue;
                    if (n < texts.length) {
                        floats[n * H_FLOATS + H_WEAR] = GunBaseNTItem.getWear(stack, c);
                        floats[n * H_FLOATS + H_DURABILITY] = config.getDurability(stack);
                        block(player, inv, stack, mag, n, ints, objects, texts);
                    }
                    n++;
                }
            }
            return n;
        }

        private static void block(net.minecraft.world.entity.player.Player player, Inventory inv, ItemStack stack, Magazine<?> mag, int n, int[] ints,
                Object[] objects, String[] texts) {
            int k = n * H_INTS, o = n * H_OBJECTS;
            ItemStack icon = NtmApi.hudIcon(mag, stack, player);
            objects[o + H_GL54] = null;
            texts[n] = null;
            if (mag instanceof acup.ntmarms.gl54.GrenadeMagazine grenades) {
                // the GL-54: the number is the barrel and the magazine in the colour of the next grenade, the reserve the
                // grenades R would load, a bar for a reload; no red (gl54/Gl54Hud)
                ints[k + H_KIND] = acup.ntmarms.host.NtmGunHud.HUD_GL54;
                objects[o + H_GL54] = glModel(grenades, stack, player, inv);
                if (grenades.getAmount(stack, inv) == 0) icon = acup.ntmarms.gl54.Gl54Items.magazine(new acup.ntmarms.gl54.MagContents(grenades.wanted(stack, inv)));
            } else if (mag instanceof MagazineSingleTypeBase single) {
                ints[k + H_KIND] = acup.ntmarms.host.NtmGunHud.HUD_SINGLE;
                int amount = single.getAmount(stack, inv);
                ints[k + H_AMOUNT] = amount;
                ints[k + H_CAPACITY] = single.getCapacity(stack);
                BulletConfig type = reserveType(single, stack, inv);
                ints[k + H_RESERVE] = AmmoLock.count(type, inv);
                // an empty magazine, not locked, loads what is found first: its icon
                if (type != null && amount == 0 && type.ammoStack() != null && !type.ammoStack().isEmpty()) icon = type.ammoStack();
            } else if (mag instanceof com.hbm.items.weapon.sedna.mags.MagazineBelt && mag.getAmount(stack, inv) >= 9999) {
                // a belt off the inventory: an infinite ammo bag with its ammo counts 9999
                ints[k + H_KIND] = acup.ntmarms.host.NtmGunHud.HUD_BELT_INFINITE;
            } else {
                ints[k + H_KIND] = acup.ntmarms.host.NtmGunHud.HUD_OTHER;
                texts[n] = NtmApi.hudState(mag, stack, player);
            }
            objects[o + H_ICON] = icon;
            ints[k + H_LOCKED] = AmmoLock.locked(stack) ? 1 : 0;
        }

        // the GL-54's numbers from the gun in the hand and the inventory
        private static acup.ntmarms.gl54.Gl54Hud.Model glModel(acup.ntmarms.gl54.GrenadeMagazine mag, ItemStack stack, net.minecraft.world.entity.player.Player player, Inventory inv) {
            var gun = acup.ntmarms.gl54.GrenadeMagazine.gun(stack);
            int reserve = acup.ntmarms.gl54.MagLogic.reserve(acup.ntmarms.gl54.GrenadeType.magazines(inv), acup.ntmarms.gl54.GrenadeType.counts(inv), mag.wanted(stack, inv));
            // the reload's bar from the client's animation; a server's check (AiCheckKit) reads the rest
            float frac = !player.level().isClientSide() ? -1F : acup.ntmarms.gl54.Gl54Gun.reloadFrac(NtmClient.lastAnimation(0),
                    NtmClient.animationAge(0), GunBaseNTItem.getState(stack, 0), mag.getAmountBeforeReload(stack) <= 0);
            return acup.ntmarms.gl54.Gl54Hud.model(gun, reserve, frac);
        }

        // the ammo the reserve counts: the magazine's type, or for an empty one not locked what a reload finds first
        private static BulletConfig reserveType(MagazineSingleTypeBase mag, ItemStack gun, Inventory inv) {
            BulletConfig type = mag.getAmount(gun, inv) == 0 ? mag.getFirstConfig(gun, inv) : null;
            return type != null ? type : mag.getType(gun, inv);
        }
    }

    private static final Drawing DRAW = new Drawing();

    private static final class Drawing implements HudPainter.Draw {
        GuiGraphicsExtractor g;
        Font font;
        LocalPlayer player;
        ItemStack stack;
        // 1.21.1: DE's GUI pose
        //? if >=26 {
        Matrix3x2fStack pose;
        //?} else {
        /*com.hbm.backport.client.gui.GuiPoseStack pose;
        *///?}

        // not to keep the player and its world after the frame
        void release() {
            g = null;
            font = null;
            player = null;
            stack = null;
            pose = null;
        }

        @Override public int skip() { return Wiring.checks().hudSkip(); }
        @Override public int width(String text) { return font.width(text); }
        @Override public boolean empty(Object item) { return ((ItemStack) item).isEmpty(); }
        @Override public void text(String text, int x, int y, int color, boolean shadow) { g.text(font, text, x, y, color, shadow); }
        @Override public void fill(int x0, int y0, int x1, int y1, int color) { g.fill(x0, y0, x1, y1, color); }
        @Override public void item(Object item, int x, int y) { g.item((ItemStack) item, x, y); }
        @Override public void push2x(int x, int y) {
            pose = g.pose();
            pose.pushMatrix();
            pose.translate(x, y);
            pose.scale(2F, 2F);
        }
        @Override public void pop() { pose.popMatrix(); }
        @Override public float heat() { return acup.ntmarms.heat.Overheat.heat(stack, player.level().getGameTime()); }
        @Override public Object silhouette() { return Silhouette.get(stack.getItem()); }
        @Override public void blit(Object silhouette, int x, int y, float u, float v, int w, int h, int tw, int th, int sw, int sh) {
            g.blit(RenderPipelines.GUI_TEXTURED, (Identifier) silhouette, x, y, u, v, w, h, tw, th, sw, sh);
        }
        // 1.21.1: no strata there: the depth drawn so far forgotten (GuiStrata)
        //? if >=26 {
        @Override public void nextStratum() { g.nextStratum(); }
        //?} else {
        /*@Override public void nextStratum() { acup.ntmarms.port.GuiStrata.next(g); }
        *///?}
        @Override public long lowClock() { return Hud.lowClock(); }
        @Override public String translate(String key) { return net.minecraft.client.resources.language.I18n.get(key); }
        @Override public LowAmmoPlace.Bars bars() { return Hud.bars(g, stack); }
    }

    /** the game's own bars at the screen's bottom as it has drawn them this frame, {@code stack} the held item */
    static LowAmmoPlace.Bars bars(GuiGraphicsExtractor g, ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        //? if >=26 {
        int left = mc.gui.hud.leftHeight, right = mc.gui.hud.rightHeight;
        //?} else {
        /*int left = mc.gui.leftHeight, right = mc.gui.rightHeight;
        *///?}
        int reach = LowAmmoPlace.HOTBAR;
        if (mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT) {
            if (!mc.player.getOffhandItem().isEmpty()) reach = LowAmmoPlace.OFFHAND;
        } else if (mc.options.attackIndicator().get() == net.minecraft.client.AttackIndicatorStatus.HOTBAR) reach = LowAmmoPlace.INDICATOR;
        boolean hearts = mc.gameMode != null && mc.gameMode.canHurtPlayer();
        return new LowAmmoPlace.Bars(g.guiWidth(), g.guiHeight(), reach, left, right, mc.font.width(stack.getHoverName()),
                LowAmmoPlace.nameRise(Math.max(left, right), hearts));
    }

    // the clock of the blink; a stand sets it (HudShots) to take a frame in a known half
    static volatile long lowClockFixed = -1L;

    private static long lowClock() {
        return lowClockFixed >= 0 ? lowClockFixed : net.minecraft.util.Util.getMillis();
    }

}
