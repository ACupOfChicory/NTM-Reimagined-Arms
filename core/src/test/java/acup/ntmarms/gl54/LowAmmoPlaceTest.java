package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

// LOW AMMO against what the game draws at the bottom of the screen, its rectangles written out here from the game's own
// code (Gui, 26.2's Hud, GuiIngameForge): in no window, scale and mode does one lie on the other.
class LowAmmoPlaceTest {
    private static final int TEXT = 46;
    private static final int[][] WINDOWS = {{854, 480}, {1280, 720}, {1920, 1080}};

    private record Box(String what, int x0, int y0, int x1, int y1) {
        boolean on(Box o) {
            return x0 < o.x1 && o.x0 < x1 && y0 < o.y1 && o.y0 < y1;
        }
    }

    // the scale the game takes for a wanted one (0: auto): as large as leaves 320 x 240
    private static int scale(int w, int h, int wanted) {
        int s = 1;
        while (s != wanted && s < w && s < h && w / (s + 1) >= 320 && h / (s + 1) >= 240) s++;
        return s;
    }

    private static List<Box> game(int w, int h, boolean hearts, int right, int heartRows, boolean armour, int rightRows, int name, boolean riseLifts) {
        List<Box> out = new ArrayList<>();
        int mid = w / 2;
        out.add(new Box("hotbar", mid - 91, h - 22, mid + 91, h));
        if (right == LowAmmoPlace.OFFHAND) out.add(new Box("second hand", mid + 91, h - 23, mid + 120, h));
        if (right == LowAmmoPlace.INDICATOR) out.add(new Box("attack indicator", mid + 97, h - 20, mid + 115, h - 2));
        out.add(new Box("experience", mid - 91, h - 29, mid + 91, h - 24));
        int left = 39, rise = 39;
        if (hearts) {
            for (int i = 0; i < heartRows; i++, left += 10) out.add(new Box("hearts", mid - 91, h - left, mid - 10, h - left + 9));
            if (armour) {
                out.add(new Box("armour", mid - 91, h - left, mid - 10, h - left + 9));
                left += 10;
            }
            for (int i = 0; i < rightRows; i++, rise += 10) out.add(new Box(i == 0 ? "food" : "air", mid + 10, h - rise, mid + 91, h - rise + 9));
        }
        int y = h - Math.max(riseLifts ? Math.max(left, rise) : 0, 59) + (hearts ? 0 : 14);
        if (name > 0) out.add(new Box("name", (w - name) / 2 - 2, y - 2, (w - name) / 2 + name + 2, y + 9 + 2));
        return out;
    }

    private static int place(int w, int h, boolean hearts, int right, int heartRows, boolean armour, int rightRows, int name, boolean riseLifts) {
        int left = hearts ? 39 + 10 * heartRows + (armour ? 10 : 0) : 39, rise = hearts ? 39 + 10 * rightRows : 39;
        var bars = new LowAmmoPlace.Bars(w, h, right, left, rise, name, LowAmmoPlace.nameRise(riseLifts ? Math.max(left, rise) : 0, hearts));
        int x = w - 120 - TEXT / 2;
        return LowAmmoPlace.y(x, x + TEXT, h - 10, h - 48, bars);
    }

    @Test
    void nothingOfTheGamesLiesOnItInAnyWindowScaleAndMode() {
        int raised = 0, under = 0;
        for (int[] window : WINDOWS) for (int wanted = 0; wanted <= 3; wanted++) {
            int s = scale(window[0], window[1], wanted), w = Math.ceilDiv(window[0], s), h = Math.ceilDiv(window[1], s);
            for (boolean hearts : new boolean[] {true, false}) for (int right : new int[] {LowAmmoPlace.HOTBAR, LowAmmoPlace.OFFHAND, LowAmmoPlace.INDICATOR})
                for (int rows = 1; rows <= 3; rows++) for (boolean armour : new boolean[] {true, false}) for (int air = 1; air <= 3; air++)
                    for (int name : new int[] {0, 30, 150, 260}) for (boolean lifts : new boolean[] {true, false}) {
                        int y = place(w, h, hearts, right, rows, armour, air, name, lifts), x = w - 120 - TEXT / 2;
                        Box text = new Box("text", x, y, x + TEXT, y + LowAmmoPlace.LINE);
                        String where = w + "x" + h + " hearts " + hearts + " right " + right + " rows " + rows + " air " + air + " name " + name + ": y " + y;
                        for (Box b : game(w, h, hearts, right, rows, armour, air, name, lifts)) assertFalse(text.on(b), b.what + " in " + where);
                        assertTrue(y > h / 2, "still by the gun in " + where);
                        if (y == h - 10) under++;
                        else {
                            raised++;
                            // not on the gun's picture
                            assertTrue(y + LowAmmoPlace.LINE <= h - 38, where);
                        }
                    }
        }
        assertTrue(raised > 0 && under > 0);
    }

    @Test
    void itStaysUnderTheGunWhereThereIsRoom() {
        for (int[] size : new int[][] {{1920, 1080}, {960, 540}, {640, 360}, {480, 270}})
            assertEquals(size[1] - 10, place(size[0], size[1], true, LowAmmoPlace.HOTBAR, 1, true, 1, 260, true));
        // the second hand's slot reaches farther
        assertEquals(270 - 48, place(480, 270, true, LowAmmoPlace.OFFHAND, 1, true, 1, 0, true));
    }

    @Test
    void itGoesUpWithTheRows() {
        assertEquals(240 - 48, place(427, 240, true, LowAmmoPlace.HOTBAR, 1, false, 1, 30, true));
        assertEquals(240 - 59, place(427, 240, true, LowAmmoPlace.HOTBAR, 1, false, 2, 30, true));
        // no hearts: just over the gun's picture
        assertEquals(240 - 48, place(427, 240, false, LowAmmoPlace.HOTBAR, 1, false, 1, 30, true));
        // a long name of the gun's own, lower with no hearts, in the air's row under water: over it
        assertEquals(240 - 48, place(427, 240, true, LowAmmoPlace.HOTBAR, 1, false, 1, 200, true));
        assertEquals(240 - 45 - 2 - 1 - 9, place(427, 240, false, LowAmmoPlace.HOTBAR, 1, false, 1, 200, true));
        assertEquals(240 - 59 - 2 - 1 - 9, place(427, 240, true, LowAmmoPlace.HOTBAR, 1, false, 2, 200, true));
    }
}
