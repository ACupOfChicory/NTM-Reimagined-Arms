package acup.gunfeel;

// HEAD's block and lock. The local game stubs only forward reads and drawing to the call recorder.
final class HudPainterOld {
    private static final int GREY = 0xCCFFFFFF;
    interface Draw extends HudPainter.Draw {
    }
    private static Draw out;

    static void block(Draw draw, Object gun, HudBase.Block b, int right, int bottom) {
        out = draw;
        block(new GuiGraphicsExtractor(), new Font(), new LocalPlayer(), item(gun), b, right, bottom);
    }

    static void render(Draw draw, Object gun, int n, int right, int bottom) {
        out = draw;
        GuiGraphicsExtractor g = new GuiGraphicsExtractor();
        Font font = new Font();
        LocalPlayer player = new LocalPlayer();
        ItemStack stack = item(gun);
        for (int i = 0; i < n; i++) {
            block(g, font, player, stack, HudBase.block(i), right, bottom);
            bottom -= 34;
        }
    }

    private static void block(GuiGraphicsExtractor g, Font font, LocalPlayer player, ItemStack stack, HudBase.Block b,
            int right, int bottom) {
        if (skip() == 2) return;
        int top = bottom - 30;
        String big = b.big, small = b.small;
        ItemStack icon = item(b.icon);
        acup.gunfeel.gl54.Gl54Hud.Model gl = b.gl;
        boolean drawGun = b.drawGun;
        float health = b.health;

        // ammo icon and reserve, right-aligned
        // a fixed column (as wide as "0000"), so a short ∞ or a belt without reserve does not move the icon and padlock
        int smallW = Math.max(16, font.width("0000"));
        int smallX = right - smallW;
        if (small != null) {
            // digits fill the column; a lone ∞ sits in its middle
            int sx = small.equals("\u221E") ? smallX + (smallW - font.width(small)) / 2 : smallX;
            g.text(font, small, sx, top + 2, GREY, true);
        }
        if (icon != null && !icon.isEmpty()) g.item(icon, smallX, top + 12);
        if (b.locked) lock(g, smallX + 18, top + 17);

        // big magazine count at 2x, leading zeros dimmed
        int bigW = font.width(big) * 2;
        int bigX = smallX - 4 - bigW;
        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(bigX, top + 2);
        pose.scale(2F, 2F);
        int lead = b.lead;
        String zeros = big.substring(0, lead);
        int color = b.color, dim = b.dim;
        if (!zeros.isEmpty()) g.text(font, zeros, 0, 0, dim, true);
        g.text(font, big.substring(lead), font.width(zeros), 0, color, true);
        pose.popMatrix();

        // durability bar under the numbers
        int barL = bigX, barR = right, barY = top + 28;
        g.fill(barL, barY, barR, barY + 2, 0x80000000);
        if (gl != null && gl.bar() >= 0F) { // reloading: the bar of the reload instead of the durability
            g.fill(barL, barY, barL + Math.round((barR - barL) * gl.bar()), barY + 2, acup.gunfeel.gl54.Gl54Hud.BAR_COLOR);
        } else {
            int fillR = barL + Math.round((barR - barL) * health);
            g.fill(barL, barY, fillR, barY + 2, HudColors.durabilityColor(health));
        }
        // the barrel's heat (acup.gunfeel.heat.Overheat, the M2 and the AM-180) just under it while warm: yellow, to red as
        // its effects come on
        float heat = Overheat.heat(stack, player.level().getGameTime());
        if (heat > 0.02F) {
            int heatY = barY + 3;
            g.fill(barL, heatY, barR, heatY + 2, 0x80000000);
            g.fill(barL, heatY, barL + Math.round((barR - barL) * heat), heatY + 2, HudColors.heatColor(heat));
        }
        // a mixed magazine: its order behind the barrel's grenade as coloured dots (2 x 2, 3 px apart)
        if (gl != null) for (int i = 0; i < gl.dots().length; i++) g.fill(bigX + i * 3, top + 21, bigX + i * 3 + 2, top + 23, gl.dots()[i]);

        // separator and gun icon
        int sepX = bigX - 6;
        g.fill(sepX, top, sepX + 1, bottom, 0xCCFFFFFF);
        if (drawGun && skip() != 1) {
            Identifier silhouette = Silhouette.get(stack.getItem());
            if (silhouette != null) {
                int w = 72, h = w * Silhouette.H / Silhouette.W;
                g.blit(RenderPipelines.GUI_TEXTURED, silhouette, sepX - 6 - w, top + (30 - h) / 2, 0F, 0F, w, h,
                        Silhouette.W, Silhouette.H, Silhouette.W, Silhouette.H);
            } else {
                g.item(stack, sepX - 6 - 16, top + 7);
            }
        }
        // LOW AMMO blinking under the silhouette instead of the red number (this gun only)
        if (gl != null && gl.lowAmmo() && drawGun && acup.gunfeel.gl54.Gl54Hud.blinkOn(lowClock())) {
            String text = I18n.get("ntmgunfeel.gl54.low_ammo");
            g.text(font, text, sepX - 6 - 72 + 36 - font.width(text) / 2, top + 28, acup.gunfeel.gl54.Gl54Hud.LOW_COLOR, true);
        }
    }

    // the ammo lock: a small grey padlock (5 x 7), with a shadow
    private static void lock(GuiGraphicsExtractor g, int x, int y) {
        g.nextStratum(); // above the item icon
        for (int pass = 0; pass < 2; pass++) {
            int o = pass == 0 ? 1 : 0, c = pass == 0 ? 0x80000000 : 0xFFA0A0A0;
            g.fill(x + 1 + o, y + o, x + 4 + o, y + 1 + o, c); // shackle top
            g.fill(x + 1 + o, y + 1 + o, x + 2 + o, y + 3 + o, c);
            g.fill(x + 3 + o, y + 1 + o, x + 4 + o, y + 3 + o, c);
            g.fill(x + o, y + 3 + o, x + 5 + o, y + 7 + o, c); // body
        }
        g.fill(x + 2, y + 4, x + 3, y + 6, 0xFF505050); // keyhole
    }

    private static int skip() { return out.skip(); }
    private static long lowClock() { return out.lowClock(); }
    private static ItemStack item(Object value) { return value == null ? null : new ItemStack(value); }
    private record ItemStack(Object value) {
        boolean isEmpty() { return out.empty(value); }
        Object getItem() { return value; }
    }
    private record Identifier(Object value) {
    }
    private static final class Font {
        int width(String text) { return out.width(text); }
    }
    private static final class LocalPlayer {
        LocalPlayer level() { return this; }
        long getGameTime() { return 0; }
    }
    private static final class Overheat {
        static float heat(ItemStack stack, long tick) { return out.heat(); }
    }
    private static final class I18n {
        static String get(String key) { return out.translate(key); }
    }
    private static final class Silhouette {
        static final int W = 192, H = 64;
        static Identifier get(Object item) {
            Object value = out.silhouette();
            return value == null ? null : new Identifier(value);
        }
    }
    private static final class RenderPipelines {
        static final Object GUI_TEXTURED = new Object();
    }
    private static final class Matrix3x2fStack {
        int x, y;
        void pushMatrix() { }
        void translate(float x, float y) { this.x = (int) x; this.y = (int) y; }
        void scale(float x, float y) { out.push2x(this.x, this.y); }
        void popMatrix() { out.pop(); }
    }
    private static final class GuiGraphicsExtractor {
        final Matrix3x2fStack pose = new Matrix3x2fStack();
        Matrix3x2fStack pose() { return pose; }
        void text(Font font, String text, int x, int y, int color, boolean shadow) { out.text(text, x, y, color, shadow); }
        void fill(int x0, int y0, int x1, int y1, int color) { out.fill(x0, y0, x1, y1, color); }
        void item(ItemStack item, int x, int y) { out.item(item.value, x, y); }
        void nextStratum() { out.nextStratum(); }
        void blit(Object pipeline, Identifier silhouette, int x, int y, float u, float v, int w, int h, int tw, int th, int sw, int sh) {
            out.blit(silhouette.value, x, y, u, v, w, h, tw, th, sw, sh);
        }
    }
}
