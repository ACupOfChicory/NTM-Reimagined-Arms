package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import acup.gunfeel.fire.FireTune.Row;
import acup.gunfeel.fire.FireTune.Sheet;
import acup.gunfeel.fire.FireTune.Toggle;

/**
 * FireTune reads and writes the F10 file as FireTuneScreen did on 26.2 before it went to core (its load and its lines,
 * kept below): the same values from the same lines, the same lines from the same values.
 */
class FireTuneTest {
    static final int[] FUELS = {3, 0, 1, 2};
    static final String[] NAMES = {"Дизель", "Газ", "Напалм", "Balefire"};
    static final String[] KINDS = {"Мобы", "Земля", "Струя"};

    // two sets of the same settings (rows' values by fuel 0..3 and by kind), each its own arrays
    static final class Set {
        final Row[] rows = {new Row("width", "%s", new double[] {0.1, 0.2, 0.3, 0.4}, 0, 1.5, 0.01, ""),
                new Row("cubes", "%s", new double[] {4, 5, 6, 7}, 0, 40, 1, ""), new Row("open", "%s", new double[] {1, 1, 1, 1}, 0, 5, 0.01, "")};
        final Toggle[] toggles = {new Toggle("shell", "", new double[] {1, 1, 0, 1}), new Toggle("sparks", "", new double[] {0, 1, 1, 1})};
        final Row[] lodRows = {new Row("start", "%s", new double[] {16, 16, 20}, 2, 96, 1, ""), new Row("band", "%s", new double[] {8, 8, 8}, 0.5, 48, 0.5, "")};
        final Toggle[] lodToggles = {new Toggle("on", "", new double[] {1, 1, 1})};
        final Sheet fuel = new Sheet("", NAMES, FUELS, rows, toggles);
        final Sheet lod = new Sheet("LOD ", KINDS, new int[] {0, 1, 2}, lodRows, lodToggles);

        List<double[]> all() {
            List<double[]> out = new ArrayList<>();
            for (Row r : rows) out.add(r.values());
            for (Toggle t : toggles) out.add(t.values());
            for (Row r : lodRows) out.add(r.values());
            for (Toggle t : lodToggles) out.add(t.values());
            return out;
        }
    }

    // FireTuneScreen.load's loop as it was
    static void oldRead(List<String> lines, Set s, List<String> bad) {
        for (String l : lines) {
            int colon = l.indexOf(':');
            if (colon < 0) continue;
            String name = l.substring(0, colon).trim();
            boolean lod = name.startsWith("LOD ");
            int c = lod ? List.of(KINDS).indexOf(name.substring(4).trim()) : List.of(NAMES).indexOf(name);
            if (c < 0) continue;
            for (String kv : l.substring(colon + 1).trim().split("\\s+")) {
                String[] p = kv.split("=");
                if (p.length != 2) continue;
                double v;
                try {
                    v = Double.parseDouble(p[1]);
                } catch (NumberFormatException e) {
                    bad.add(kv);
                    continue;
                }
                if (!Double.isFinite(v)) continue;
                for (Row r : lod ? s.lodRows : s.rows)
                    if (r.key().equals(p[0])) r.values()[lod ? c : FUELS[c]] = Math.clamp(v, r.min(), r.max());
                for (Toggle t : lod ? s.lodToggles : s.toggles)
                    if (t.key().equals(p[0])) t.values()[lod ? c : FUELS[c]] = v >= 0.5 ? 1 : 0;
            }
        }
    }

    // its lines as they were
    static String oldNumber(double v, double step) {
        int digits = step >= 1 ? 0 : step >= 0.1 ? 1 : step >= 0.01 ? 2 : step >= 0.001 ? 3 : 4;
        return String.format(Locale.ROOT, "%." + digits + "f", v);
    }

    static String oldLine(Set s, int c) {
        StringBuilder b = new StringBuilder(NAMES[c]).append(':');
        for (Row r : s.rows) b.append(' ').append(r.key()).append('=').append(oldNumber(r.values()[FUELS[c]], r.fine()));
        for (Toggle t : s.toggles) b.append(' ').append(t.key()).append('=').append(t.on(FUELS[c]) ? 1 : 0);
        return b.toString();
    }

    static String oldLodLine(Set s, int k) {
        StringBuilder b = new StringBuilder("LOD ").append(KINDS[k]).append(':');
        for (Toggle t : s.lodToggles) b.append(' ').append(t.key()).append('=').append(t.on(k) ? 1 : 0);
        for (Row r : s.lodRows) b.append(' ').append(r.key()).append('=').append(oldNumber(r.values()[k], r.fine()));
        return b.toString();
    }

    @Test
    void readsAsItDid() {
        List<String> lines = List.of("Газ: width=0.55 cubes=12 shell=0 sparks=0.7", "Напалм: width=9 open=-3 cubes=-0 shell=0.49",
                "  Balefire  : width=abc cubes=NaN open=Infinity sparks=1e0", "Дизель: width=0.123456 =5 cubes== open=2.5=1", "LOD Земля: on=0 start=200 band=0.1",
                "LOD   Струя  : start=33.3 band=12", "LOD Газ: start=50", "Мобы: start=50", "LOD : on=0", "no colon here", "Unknown: width=1", "Газ:", "Газ:width=0.7  open=3");
        Set a = new Set(), b = new Set();
        List<String> badA = new ArrayList<>(), badB = new ArrayList<>();
        oldRead(lines, a, badA);
        FireTune.read(lines, new Sheet[] {b.lod, b.fuel}, badB::add);
        assertEquals(badA, badB);
        for (int i = 0; i < a.all().size(); i++) assertArrayEquals(a.all().get(i), b.all().get(i), "values " + i);
    }

    @Test
    void writesAsItDid() {
        Set s = new Set();
        FireTune.read(List.of("Газ: width=0.555 cubes=12.6 shell=0", "LOD Земля: on=0 start=17.5 band=0.75", "Напалм: open=-0"), new Sheet[] {s.lod, s.fuel}, kv -> {});
        for (int c = 0; c < NAMES.length; c++) assertEquals(oldLine(s, c), FireTune.line(s.fuel, c, false));
        for (int k = 0; k < KINDS.length; k++) assertEquals(oldLodLine(s, k), FireTune.line(s.lod, k, true));
        for (double v : new double[] {0, -0.0, 0.005, 1.23456, 95.5, -1e-9}) for (double step : new double[] {1, 0.5, 0.1, 0.01, 0.001, 0.0001})
            assertEquals(oldNumber(v, step), FireTune.number(v, step));
    }
}
