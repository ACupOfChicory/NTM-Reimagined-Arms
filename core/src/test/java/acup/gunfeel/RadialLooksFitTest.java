package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import acup.gunfeel.gl54.GrenadeKind;
import acup.gunfeel.gl54.LowAmmoPlace;
import acup.gunfeel.host.render.GuiCanvas;
import acup.gunfeel.host.render.RadialEntries;

// The ammo menu stays on the screen in a small window: every look, with the captions of a cartridge, a grenade and a
// mixed magazine, drawn on a canvas that keeps how far up and down it went.
class RadialLooksFitTest {
    private static final List<String> STYLES = List.of("steel", "petals", "bubbles", "ntm", "glass", "arc");
    private static final int GLYPH = 9; // with its shadow

    // the numbers of the one balance in the caption, not NTM's
    private boolean hp;

    @Test
    void theCaptionFitsUnderTheMenu() {
        for (boolean door : new boolean[] {false, true}) for (int height : new int[] {202, 240, 270, 360}) for (String style : STYLES) for (int kind = 0; kind < 3; kind++) for (int hover = 0; hover < 4; hover++) {
            Reach r = new Reach();
            hp = door;
            draw(r, style, kind, hover, RadialLooks.centreY(height));
            String at = style + ", caption " + kind + ", sector " + hover + ", " + height + " high: " + r.top + " to " + r.bottom;
            assertTrue(r.bottom <= height, at);
            assertTrue(r.top >= 0, at);
        }
    }

    @Test
    void theOneBalancesNumbersAreInTheCaption() {
        hp = true;
        for (String style : STYLES) for (int kind = 0; kind < 2; kind++) {
            Reach r = new Reach();
            // the sector 1 against the loaded 2
            draw(r, style, kind, 1, 180);
            String at = style + ", caption " + kind + ": " + r.texts;
            if (kind == 0) assertTrue(r.texts.containsAll(List.of("ntmgunfeel.ammo.mob ", "11, ntmgunfeel.ammo.in_head 16.5")), at);
            assertTrue(r.texts.containsAll(List.of("ntmgunfeel.ammo.player ", "9, ntmgunfeel.ammo.in_head 13", "ntmgunfeel.ammo.armor ", "3", "\u22121")), at);
            assertTrue(!r.texts.contains("ntmgunfeel.ammo.damage ") && !r.texts.contains("ntmgunfeel.ammo.head "), at);
        }
    }

    @Test
    void theCaptionStaysOffABarAtTheBottom() {
        for (int height : new int[] {240, 270, 300, 360}) for (String style : STYLES) for (int kind = 0; kind < 3; kind++) for (int hover = 0; hover < 4; hover++) {
            Reach r = new Reach();
            draw(r, style, kind, hover, RadialLooks.centreY(height, 22));
            String at = style + ", caption " + kind + ", sector " + hover + ", " + height + " high: " + r.top + " to " + r.bottom;
            assertTrue(r.bottom <= height - 22, at);
            assertTrue(r.top >= 0, at);
        }
        assertEquals(180, RadialLooks.centreY(360, 22), "room enough: the middle of the screen");
    }

    // the game's own bars (Gui, GuiIngameForge): hearts and food, armour over the hearts, the held item's name
    private static LowAmmoPlace.Bars bars(int height, boolean hearts, boolean armour) {
        return new LowAmmoPlace.Bars(427, height, LowAmmoPlace.HOTBAR, hearts ? armour ? 59 : 49 : 39, hearts ? 49 : 39, 30, LowAmmoPlace.nameRise(0, hearts));
    }

    @Test
    void theCaptionStaysOffTheHeartsAndTheName() {
        for (int height : new int[] {240, 270, 300, 360}) for (boolean hearts : new boolean[] {false, true}) for (boolean armour : new boolean[] {false, true})
            for (boolean named : new boolean[] {false, true}) {
                // 240 has room over the hotbar, the hearts and the food, not over the armour or the name too
                if (height == 240 && (hearts && armour || named)) continue;
                int bar = bars(height, hearts, armour).top(named);
                // 270 has no room between the crosshair and a name over the hearts: the name gives way, the hearts do not
                float centre = RadialLooks.centreY(height, bar);
                if (height == 270 && hearts && named) bar = bars(height, true, armour).top(false);
                for (String style : STYLES) for (int kind = 0; kind < 3; kind++) for (int hover = 0; hover < 4; hover++) {
                    Reach r = new Reach();
                    draw(r, style, kind, hover, centre);
                    String at = style + ", caption " + kind + ", sector " + hover + ", " + height + " high, bars " + bar + ": " + r.top + " to " + r.bottom;
                    assertTrue(r.bottom <= height - bar, at);
                    assertTrue(r.top >= 0, at);
                }
            }
    }

    @Test
    void theCaptionStaysUnderTheCrosshair() {
        for (int height : new int[] {240, 270, 300, 360}) for (int bar = 0; bar <= 80; bar++)
            assertTrue(RadialLooks.centreY(height, bar) + RadialDial.R_OUT + 10 >= height / 2F + 24, height + " high, bars " + bar);
    }

    @Test
    void theHighestBarShown() {
        assertEquals(29, bars(240, false, false).top(false));
        assertEquals(39, bars(240, true, false).top(false));
        assertEquals(49, bars(240, true, true).top(false));
        assertEquals(47, bars(240, false, false).top(true));
        assertEquals(61, bars(240, true, true).top(true));
        assertEquals(180, RadialLooks.centreY(360, bars(360, true, true).top(false)), "room enough: the middle of the screen");
    }

    @Test
    void inTheMiddleWhereItFits() {
        assertEquals(135, RadialLooks.centreY(270));
        assertEquals(180, RadialLooks.centreY(360));
        assertEquals(50, RadialLooks.centreY(100), "nothing fits: the middle");
    }

    private void draw(Reach r, String style, int kind, int hover, float cy) {
        RadialLooks.Frame f = new RadialLooks.Frame();
        f.g = r;
        f.entries = new Entries(kind);
        f.n = 4;
        f.step = RadialDial.TAU / 4;
        f.hover = hover;
        f.cur = (hover + 1) % 4;
        f.stats = new AmmoStats[4];
        for (int i = 0; i < 4; i++) f.stats[i] = new AmmoStats(10 + i, 1, 1.5F, 0, 0, hp ? new AmmoStats.Hp(8 + i, 12 + i, 2 + i) : null);
        f.h = new float[RadialDial.MAX];
        f.h[hover] = 1;
        java.util.Arrays.fill(f.in, 1);
        f.any = f.open = 1;
        f.ms = 1000;
        RadialLooks.draw(f, style, 213, cy);
    }

    private static final class Reach implements GuiCanvas {
        final List<String> texts = new java.util.ArrayList<>();
        float cy, top = Float.MAX_VALUE, bottom = -Float.MAX_VALUE;

        private void at(float from, float to) {
            top = Math.min(top, cy + from);
            bottom = Math.max(bottom, cy + to);
        }

        @Override
        public ShapeMesh mesh() {
            return new ShapeMesh();
        }

        @Override
        public void shapes(ShapeMesh mesh) {
            if (mesh.n > 0) at(mesh.minY, mesh.maxY);
        }

        @Override
        public void begin(float cx, float cy, float scale, boolean blur) {
            this.cy = cy;
        }

        @Override
        public void end() {
        }

        @Override
        public void icon(int choice, float x, float y, float scale) {
            at(y - 8 * scale, y + 8 * scale);
        }

        @Override
        public void text(String s, float x, float y, int argb, float scale, int left) {
            at(y, y + GLYPH * scale);
            texts.add(s);
        }

        @Override
        public void fill(int x0, int y0, int x1, int y1, int argb) {
            at(y0, y1);
        }

        @Override
        public int width(String s) {
            return s.length() * 6;
        }

        @Override
        public String tr(String key) {
            return key;
        }
    }

    // 0: a cartridge, 1: a magazine of one kind, 2: a mixed one
    private record Entries(int kind) implements RadialEntries {
        @Override
        public boolean hideCount() {
            return false;
        }

        @Override
        public int count(int choice) {
            return 64;
        }

        @Override
        public String name(int choice) {
            return "Round (Kind)";
        }

        @Override
        public boolean grenades(int choice) {
            return kind > 0;
        }

        @Override
        public int magazines(int choice) {
            return 1;
        }

        @Override
        public List<String> contents(int choice) {
            return kind == 0 ? null : kind == 1 ? List.of("he", "he") : GrenadeKind.SAMPLE_MIX;
        }

        @Override
        public String contentsKind(int choice) {
            return kind == 2 ? GrenadeKind.MIXED : "he";
        }

        @Override
        public GrenadeKind grenade(int choice) {
            return kind == 1 ? GrenadeKind.HE : null;
        }
    }
}
