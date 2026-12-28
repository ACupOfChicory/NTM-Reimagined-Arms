package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import acup.gunfeel.host.render.GuiCanvas;

//? if >=26 {
import org.joml.Matrix3x2fStack;
//?} else {
//?}

import com.hbm.items.weapon.sedna.BulletConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.item.ItemStack;

import static acup.gunfeel.RadialDial.MAX;
import static acup.gunfeel.RadialDial.TAU;
import static acup.gunfeel.RadialDial.h;

// Client: the radial ammo menu (ammo key held, AmmoLockKey). The ammo the held gun takes and the player has, one
// sector each, clockwise from the top. The mouse turns an unseen pointer out of the centre instead of the camera
// (MixinMouseTurn); the sector it points at slides out and is taken when the key is let go. Looks: Config.ammoMenu
// (steel, petals, bubbles, ntm, glass, arc), colour Config.ammoMenuColor; drafts in notes/radial-site. Under the hovered
// ammo's name: its damage from the gun in hand, a head hit and a hit on armour (AmmoStats), against the loaded one; with
// the one balance what it does to a mob, to a player and to one in armour (ShotTips).
public final class RadialMenu {
    private static List<BulletConfig> types;
    private static AmmoStats[] stats;
    private static ItemStack gun = ItemStack.EMPTY;
    private static BulletConfig current;

    private RadialMenu() {
    }

    public static boolean isOpen() {
        return types != null;
    }

    /** the GL-54's crosshair, the mod's or NTM's, is not drawn now (MixinClientRegistry); the other guns keep theirs */
    public static boolean hidesCrosshair() {
        var player = Minecraft.getInstance().player;
        var gl54 = acup.gunfeel.gl54.Gl54Items.GUN;
        return acup.gunfeel.gl54.Gl54Hud.hidesCrosshair(isOpen(), player != null && gl54 != null && player.getMainHandItem().getItem() == gl54.get());
    }

    // the choices' RoundTable numbers (AmmoChoices), what choices() last read
    private static final int[] CHOICES = new int[MAX];
    private static int chosen;

    // the choices for the gun in the main hand: what its first magazine takes and the inventory or its bags hold
    static List<BulletConfig> choices() {
        List<BulletConfig> out = new ArrayList<>();
        var player = Minecraft.getInstance().player;
        chosen = 0;
        if (player == null) return out;
        chosen = AmmoChoices.choices(EntityBody.of(player), CHOICES);
        // the GL-54: one entry per distinct contents of the magazines in the inventory (only magazines, not kinds)
        if (chosen == acup.gunfeel.host.NtmGunHud.ROUNDS_GL54) {
            var inv = player.getInventory();
            for (var e : acup.gunfeel.gl54.MagLogic.entries(acup.gunfeel.gl54.GrenadeType.magazines(inv), acup.gunfeel.gl54.GrenadeType.counts(inv))) {
                if (out.size() < MAX) out.add(acup.gunfeel.gl54.GrenadeType.entry(e.contents(), e.magazines()));
            }
            return out;
        }
        for (int i = 0; i < chosen; i++) out.add(RoundNumbers.round(CHOICES[i]));
        return out;
    }

    // stack: the main hand's (every caller's), the one choices() reads
    static boolean open(ItemStack stack) {
        List<BulletConfig> list = choices();
        if (list.isEmpty()) return false;
        boolean gl = chosen == acup.gunfeel.host.NtmGunHud.ROUNDS_GL54;
        var holder = EntityBody.of(Minecraft.getInstance().player);
        types = list;
        stats = AmmoChoices.stats(holder, CHOICES, list.size(), gl);
        if (HurtDoorBase.on()) for (int i = 0; i < list.size(); i++) stats[i] = ShotTips.figures(stack, list.get(i), stats[i]);
        gun = stack;
        if (TestLog.client) for (int i = 0; i < list.size(); i++) {
            AmmoStats a = stats[i];
            AmmoStats.Hp hp = a == null ? null : a.hp();
            TestLog.c(-1, "ammo", "gun", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()), "ammo", list.get(i).id,
                    "damage", a == null ? null : a.damage(), "projectiles", a == null ? null : a.projectiles(), "perShot", a == null ? null : a.perShot(),
                    "head", a == null || a.headshotMult() <= 1F ? null : a.headshot(), "armored", a == null ? null : a.perShotArmored(),
                    "player", hp == null ? null : hp.body(), "playerHead", hp == null ? null : hp.head(), "playerArmored", hp == null ? null : hp.armored());
        }
        // the GL-54: the kind of the magazine in the gun (the barrel's grenade can be the old kind)
        // the entry with the contents the gun is loaded with, else what R would take
        if (gl) {
            var grenades = (acup.gunfeel.gl54.GrenadeMagazine) AmmoLock.primary(stack);
            var gm = acup.gunfeel.gl54.GrenadeMagazine.gun(stack);
            current = acup.gunfeel.gl54.GrenadeType.entry(gm.mag().isEmpty() ? grenades.wanted(stack, Minecraft.getInstance().player.getInventory()) : gm.mag(), 0);
        } else {
            int t = AmmoChoices.current(holder);
            current = t == 0 ? null : RoundNumbers.round(t);
        }
        bar = 0;
        RadialDial.open(list.size(), GunClock.nanos());
        FRAME.open();
        return true;
    }

    static void close() {
        types = null;
        stats = null;
        gun = ItemStack.EMPTY;
    }

    static ItemStack gun() {
        return gun;
    }

    // MixinMouseTurn: mouse movement while open
    public static void move(double dx, double dy) {
        RadialDial.move(dx, dy);
    }

    static BulletConfig hovered() {
        int i = hoveredIndex();
        return i < 0 ? null : types.get(i);
    }

    private static int hoveredIndex() {
        return types == null ? -1 : RadialDial.hovered(types.size());
    }

    private static final RadialMenuEntries ENTRIES = new RadialMenuEntries();
    private static final Canvas CANVAS = new Canvas();
    private static final RadialLooks.Frame FRAME = new RadialLooks.Frame();
    private static net.minecraft.locale.Language language;
    // from the screen's bottom to over what the caption is not to lie on: the hotbar, the hearts, the food, the held
    // item's name while it is shown. The highest since the menu was opened: it is not to sink as the name fades
    private static int bar;

    static void render(GuiGraphicsExtractor g) {
        if (types == null) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        long now = GunClock.nanos();
        float dt = RadialDial.frame(now);
        var activeLanguage = net.minecraft.locale.Language.getInstance();
        if (language != activeLanguage) {
            FRAME.open();
            language = activeLanguage;
        }
        RadialLooks.Frame f = FRAME;
        CANVAS.g = g;
        CANVAS.font = mc.font;
        ENTRIES.items = types;
        f.g = CANVAS;
        f.entries = ENTRIES;
        f.stats = stats;
        f.n = types.size();
        f.step = TAU / f.n;
        f.hover = hoveredIndex();
        f.cur = types.indexOf(current);
        f.acc = Config.ammoMenuColor;
        f.ms = RadialDial.since(now);
        RadialDial.settle(f.n, f.hover, dt);
        f.h = h;
        f.any = RadialDial.any;
        RadialDial.in(f.n, f.ms, f.in); // clockwise
        f.open = RadialDial.open(f.ms);
        String style = Config.ammoMenu;

        //? if >=26 {
        var hud = (acup.gunfeel.mixin.mc.HudAccess) mc.gui.hud;
        //?} else {
        /*var hud = (acup.gunfeel.mixin.mc.HudAccess) mc.gui;
        *///?}
        bar = Math.max(bar, Hud.bars(g, gun).top(hud.gunfeel$nameTicks() > 0));

        try {
            RadialLooks.draw(f, style, g.guiWidth() / 2F, RadialLooks.centreY(g.guiHeight(), bar));
        } finally {
            CANVAS.g = null;
            CANVAS.font = null;
            ENTRIES.items = null;
        }
    }

    private static final class Canvas implements GuiCanvas {
        GuiGraphicsExtractor g;
        Font font;
        private GuiShapes base, over;
        private int meshes;

        @Override
        public ShapeMesh mesh() {
            // GuiRenderer builds both meshes and resets GuiRenderState before the next extract.
            GuiShapes mesh;
            if (meshes++ == 0) {
                if (base == null) base = new GuiShapes(g);
                mesh = base;
            } else {
                if (over == null) over = new GuiShapes(g);
                mesh = over;
            }
            mesh.reset(g);
            return mesh;
        }

        @Override
        public void shapes(ShapeMesh mesh) {
            ((GuiShapes) mesh).submit(g);
        }

        @Override
        public void begin(float cx, float cy, float scale, boolean blur) {
            meshes = 0;
            // 1.21.1: no strata there: the menus' blur and the depth forgotten by hand (GuiStrata)
            //? if >=26 {
            g.nextStratum();
            if (blur) {
                try {
                    g.blurBeforeThisStratum();
                } catch (RuntimeException e) {
                    // blurred once this frame already
                }
            }
            //?} else {
            /*if (blur) acup.gunfeel.port.GuiStrata.blur(g);
            else acup.gunfeel.port.GuiStrata.next(g);
            *///?}
            //? if >=26 {
            Matrix3x2fStack pose = g.pose();
            //?} else {
            /*com.hbm.backport.client.gui.GuiPoseStack pose = g.pose();
            *///?}
            pose.pushMatrix();
            pose.translate(cx, cy);
            pose.scale(scale, scale);
        }

        @Override
        public void end() {
            g.pose().popMatrix();
        }

        @Override
        public void icon(int choice, float x, float y, float scale) {
            // The choice's stack, consumed immediately without another ammoStack().
            ItemStack s = ENTRIES.items.get(choice).ammoStack();
            if (s == null || s.isEmpty()) return;
            //? if >=26 {
            Matrix3x2fStack pose = g.pose();
            //?} else {
            /*com.hbm.backport.client.gui.GuiPoseStack pose = g.pose();
            *///?}
            pose.pushMatrix();
            pose.translate(x, y);
            pose.scale(scale, scale);
            g.item(s, -8, -8);
            pose.popMatrix();
        }

        @Override
        public void text(String s, float x, float y, int argb, float scale, int left) {
            //? if >=26 {
            Matrix3x2fStack pose = g.pose();
            //?} else {
            /*com.hbm.backport.client.gui.GuiPoseStack pose = g.pose();
            *///?}
            pose.pushMatrix();
            pose.translate(x, y);
            pose.scale(scale, scale);
            g.text(font, s, left, 0, argb, true);
            pose.popMatrix();
        }

        @Override
        public void fill(int x0, int y0, int x1, int y1, int argb) {
            g.fill(x0, y0, x1, y1, argb);
        }

        @Override
        public int width(String s) {
            return font.width(s);
        }

        @Override
        public String tr(String key) {
            return I18n.get(key);
        }
    }
}
