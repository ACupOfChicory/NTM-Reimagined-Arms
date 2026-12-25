package acup.gunfeel;

import acup.gunfeel.gl54.Gl54Hud;
import acup.gunfeel.gl54.LowAmmoPlace;

// The corner HUD's layout and drawing order; game reads stay lazy at their original draw positions.
public final class HudPainter {
    private static final int GREY = 0xCCFFFFFF;

    public interface Draw {
        int skip();
        int width(String text);
        boolean empty(Object item);
        void text(String text, int x, int y, int color, boolean shadow);
        void fill(int x0, int y0, int x1, int y1, int color);
        void item(Object item, int x, int y);
        void push2x(int x, int y);
        void pop();
        float heat();
        Object silhouette();
        void blit(Object silhouette, int x, int y, float u, float v, int w, int h, int tw, int th, int sw, int sh);
        void nextStratum();
        long lowClock();
        String translate(String key);
        /** what the game draws at the bottom of the screen, asked for only when LOW AMMO is to be drawn */
        LowAmmoPlace.Bars bars();
    }

    // the GL-54's block was drawn this frame, its LOW AMMO not yet
    private static boolean lowLeft;

    private HudPainter() {
    }

    public static int edge(int size) {
        return size - 8;
    }

    public static void render(Draw g, Object stack, int n, int right, int bottom) {
        for (int i = 0; i < n; i++) {
            block(g, stack, HudBase.block(i), right, bottom);
            bottom -= 34;
        }
        lowLeft = n > 0;
    }

    public static void block(Draw g, Object stack, HudBase.Block b,
            int right, int bottom) {
        if (g.skip() == 2) return;
        int top = bottom - 30;
        String big = b.big, small = b.small;
        Object icon = b.icon;
        Gl54Hud.Model gl = b.gl;
        boolean drawGun = b.drawGun;
        float health = b.health;

        // ammo icon and reserve, right-aligned
        // a fixed column (as wide as "0000"), so a short ∞ or a belt without reserve does not move the icon and padlock
        int smallW = Math.max(16, g.width("0000"));
        int smallX = right - smallW;
        if (small != null) {
            // digits fill the column; a lone ∞ sits in its middle
            int sx = small.equals("\u221E") ? smallX + (smallW - g.width(small)) / 2 : smallX;
            g.text(small, sx, top + 2, GREY, true);
        }
        if (icon != null && !g.empty(icon)) g.item(icon, smallX, top + 12);
        if (b.locked) lock(g, smallX + 18, top + 17);

        // big magazine count at 2x, leading zeros dimmed
        int bigW = g.width(big) * 2;
        int bigX = smallX - 4 - bigW;
        g.push2x(bigX, top + 2);
        int lead = b.lead;
        String zeros = big.substring(0, lead);
        int color = b.color, dim = b.dim;
        if (!zeros.isEmpty()) g.text(zeros, 0, 0, dim, true);
        g.text(big.substring(lead), g.width(zeros), 0, color, true);
        g.pop();

        // durability bar under the numbers
        int barL = bigX, barR = right, barY = top + 28;
        g.fill(barL, barY, barR, barY + 2, 0x80000000);
        if (gl != null && gl.bar() >= 0F) { // reloading: the bar of the reload instead of the durability
            g.fill(barL, barY, barL + Math.round((barR - barL) * gl.bar()), barY + 2, Gl54Hud.BAR_COLOR);
        } else {
            int fillR = barL + Math.round((barR - barL) * health);
            g.fill(barL, barY, fillR, barY + 2, HudColors.durabilityColor(health));
        }
        // the barrel's heat (acup.gunfeel.heat.Overheat, the M2 and the AM-180) just under it while warm: yellow, to red as
        // its effects come on
        float heat = g.heat();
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
        if (drawGun && g.skip() != 1) {
            Object silhouette = g.silhouette();
            if (silhouette != null) {
                int w = 72, h = w * SilhouetteRaster.H / SilhouetteRaster.W;
                g.blit(silhouette, sepX - 6 - w, top + (30 - h) / 2, 0F, 0F, w, h,
                        SilhouetteRaster.W, SilhouetteRaster.H, SilhouetteRaster.W, SilhouetteRaster.H);
            } else {
                g.item(stack, sepX - 6 - 16, top + 7);
            }
        }
    }

    /**
     * The GL-54's LOW AMMO, blinking under its silhouette instead of a red number, or higher where the game's bars are in
     * its place ({@link LowAmmoPlace}). Apart from the block: the bars' heights are known only once the game has drawn
     * them. Once after {@link #render}, which it needs to have drawn the block this frame.
     */
    public static void lowAmmo(Draw g, int right, int bottom) {
        if (!lowLeft) return;
        lowLeft = false;
        HudBase.Block b = HudBase.block(0);
        if (b.gl == null || !b.gl.lowAmmo() || !b.drawGun || g.skip() == 2 || !Gl54Hud.blinkOn(g.lowClock())) return;
        String text = g.translate("ntmgunfeel.gl54.low_ammo");
        int top = bottom - 30, w = g.width(text);
        int x = right - Math.max(16, g.width("0000")) - 4 - g.width(b.big) * 2 - 6 - 6 - 72 + 36 - w / 2;
        g.text(text, x, LowAmmoPlace.y(x, x + w, top + 28, top - 1 - LowAmmoPlace.LINE, g.bars()), Gl54Hud.LOW_COLOR, true);
    }

    // the ammo lock: a small grey padlock (5 x 7), with a shadow
    private static void lock(Draw g, int x, int y) {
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

    // yellow below the heat where it starts to tell, to red at the top
}
