package acup.ntmarms;

import static acup.ntmarms.RadialDial.MAX;
import static acup.ntmarms.RadialDial.TAU;
import static acup.ntmarms.RadialDial.h;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import com.hbm.items.weapon.sedna.BulletConfig;

import acup.ntmarms.host.Body;
import acup.ntmarms.host.render.GuiCanvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

// Client: the radial ammo menu (ammo key held, AmmoLockKey). The ammo the held gun takes and the player has, one
// sector each, clockwise from the top. The mouse turns an unseen pointer out of the centre instead of the camera
// (MixinMouseTurn); the sector it points at slides out and is taken when the key is let go. Looks: Config.ammoMenu
// (steel, petals, bubbles, ntm, glass, arc), colour Config.ammoMenuColor. Under the hovered ammo's name: its damage from
// the gun in hand, a head hit and a hit on armour (AmmoStats), against the loaded one. 1.7.10: no blur under "glass",
// the GL-54's magazines are not here yet.
public final class RadialMenu {
    private static @Nullable List<BulletConfig> types;
    private static AmmoStats @Nullable [] stats;
    private static @Nullable ItemStack gun;
    private static @Nullable BulletConfig current;

    private RadialMenu() {
    }

    public static boolean isOpen() {
        return types != null;
    }

    // the choices' RoundTable numbers (AmmoChoices), what choices() last read
    private static final int[] CHOICES = new int[MAX];

    // the choices for the gun in the main hand: what its first magazine takes and the inventory or its bags hold
    static List<BulletConfig> choices() {
        List<BulletConfig> out = new ArrayList<>();
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player == null) return out;
        int chosen = AmmoChoices.choices(EntityBody.of(player), CHOICES);
        for (int i = 0; i < chosen; i++) out.add(RoundNumbers.round(CHOICES[i]));
        return out;
    }

    // stack: the main hand's (every caller's), the one choices() reads
    static boolean open(ItemStack stack) {
        List<BulletConfig> list = choices();
        if (list.isEmpty()) return false;
        Body holder = EntityBody.of(Minecraft.getMinecraft().thePlayer);
        types = list;
        stats = AmmoChoices.stats(holder, CHOICES, list.size(), false);
        gun = stack;
        if (TestLog.client) for (int i = 0; i < list.size(); i++) {
            AmmoStats a = stats[i];
            TestLog.c(-1, "ammo", "gun", NtmArmsClient.gunId(stack.getItem()), "ammo", list.get(i).id,
                    "damage", a == null ? null : a.damage(), "projectiles", a == null ? null : a.projectiles(), "perShot", a == null ? null : a.perShot(),
                    "head", a == null || a.headshotMult() <= 1F ? null : a.headshot(), "armored", a == null ? null : a.perShotArmored());
        }
        int t = AmmoChoices.current(holder);
        current = t == 0 ? null : RoundNumbers.round(t);
        RadialDial.open(list.size(), GunClock.nanos());
        FRAME.open();
        return true;
    }

    static void close() {
        types = null;
        stats = null;
        gun = null;
    }

    static @Nullable ItemStack gun() {
        return gun;
    }

    // MixinMouseTurn: mouse movement while open
    public static void move(double dx, double dy) {
        RadialDial.move(dx, dy);
    }

    static @Nullable BulletConfig hovered() {
        int i = hoveredIndex();
        return i < 0 ? null : types.get(i);
    }

    private static int hoveredIndex() {
        return types == null ? -1 : RadialDial.hovered(types.size());
    }

    private static final RadialMenuEntries ENTRIES = new RadialMenuEntries();
    private static final Canvas CANVAS = new Canvas();
    private static final RadialLooks.Frame FRAME = new RadialLooks.Frame();
    private static @Nullable String language;

    /** the screen's size in GUI pixels */
    public static void render(int width, int height) {
        if (types == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        long now = GunClock.nanos();
        float dt = RadialDial.frame(now);
        String activeLanguage = mc.gameSettings.language;
        if (!activeLanguage.equals(language)) {
            FRAME.open();
            language = activeLanguage;
        }
        RadialLooks.Frame f = FRAME;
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

        GuiDraw.begin();
        try {
            RadialLooks.draw(f, Config.ammoMenu, width / 2F, RadialLooks.centreY(height));
        } finally {
            GuiDraw.end();
            ENTRIES.items = null;
        }
    }

    private static final class Canvas implements GuiCanvas {
        private final GuiShapes base = new GuiShapes(), over = new GuiShapes();
        private int meshes;

        @Override
        public ShapeMesh mesh() {
            // a mesh is drawn before the next but one is asked for
            GuiShapes mesh = meshes++ == 0 ? base : over;
            mesh.reset();
            return mesh;
        }

        @Override
        public void shapes(ShapeMesh mesh) {
            ((GuiShapes) mesh).submit();
        }

        @Override
        public void begin(float cx, float cy, float scale, boolean blur) {
            meshes = 0;
            push(cx, cy, scale);
        }

        @Override
        public void end() {
            GL11.glPopMatrix();
        }

        private static void push(float x, float y, float scale) {
            GL11.glPushMatrix();
            GL11.glTranslatef(x, y, 0F);
            GL11.glScalef(scale, scale, 1F);
        }

        @Override
        public void icon(int choice, float x, float y, float scale) {
            ItemStack s = ENTRIES.stack(choice);
            if (s == null) return;
            push(x, y, scale);
            GuiDraw.item(s, -8, -8);
            GL11.glPopMatrix();
        }

        @Override
        public void text(String s, float x, float y, int argb, float scale, int left) {
            push(x, y, scale);
            GuiDraw.text(s, left, 0, argb, true);
            GL11.glPopMatrix();
        }

        @Override
        public void fill(int x0, int y0, int x1, int y1, int argb) {
            GuiDraw.fill(x0, y0, x1, y1, argb);
        }

        @Override
        public int width(String s) {
            return GuiDraw.width(s);
        }

        @Override
        public String tr(String key) {
            return I18n.format(key);
        }
    }
}
