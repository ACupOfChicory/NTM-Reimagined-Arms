package acup.gunfeel.gl54;

import java.util.ArrayList;
import java.util.List;

// How a GL-54 magazine item looks, from its grenades (the 26.2 MagItem and MagTint draw it): the colour of each mark on its
// icon, its bar, and the order a mixed one shows in its tooltip.
public final class MagLooks {
    // the colour of the empty hole (the body's darkest, as the author's mag.py paints it) where there is no such grenade. Not
    // a transparent tint: a layer with alpha 0 does not leave the base showing, it blanks the pixel in the item's picture
    public static final int EMPTY = 0xFF12121E;

    private MagLooks() {
    }

    // the colour of the Nth mark on the icon: the kind of the grenade in that place of the remaining list, else the hole's
    public static int colorOf(List<String> rounds, int index) {
        return index < rounds.size() ? GrenadeKind.argbOf(rounds.get(index)) : EMPTY;
    }

    // the bar shows on a filled magazine that is neither empty nor full
    public static boolean barVisible(boolean emptyItem, int size) {
        return !emptyItem && size > 0 && size < MagLogic.CAPACITY;
    }

    // its width, of 13
    public static int barWidth(int size) {
        return Math.round(13F * size / MagLogic.CAPACITY);
    }

    // its hue (the version turns it into a colour at full saturation and value): red empty, green full
    public static float barHue(int size) {
        return Math.max(0F, (float) size / MagLogic.CAPACITY) / 3F;
    }

    // a run of the same grenade in a mixed magazine's order: shown as its code, "×n" after it for more than one, in its colour
    public record Run(String key, int count) {
        public String text() {
            return GrenadeKind.codeOf(key) + (count > 1 ? "×" + count : "");
        }

        public int rgb() {
            return GrenadeKind.argbOf(key) & 0xFFFFFF;
        }
    }

    // the order of a magazine, its runs from the first grenade to fire
    public static List<Run> runs(List<String> rounds) {
        List<Run> out = new ArrayList<>();
        int i = 0;
        while (i < rounds.size()) {
            String key = rounds.get(i);
            int run = 1;
            while (i + run < rounds.size() && rounds.get(i + run).equals(key)) run++;
            out.add(new Run(key, run));
            i += run;
        }
        return out;
    }
}
