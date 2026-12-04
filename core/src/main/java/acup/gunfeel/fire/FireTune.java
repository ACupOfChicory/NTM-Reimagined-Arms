package acup.gunfeel.fire;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The fire's settings in F10 (FireTuneScreen on 26.2) as numbers: a setting's row, a switch, a line of the file
 * (ntmgunfeel-fire-tune.txt) and its reading. The values themselves are the systems' own arrays (by fuel or by the
 * fire's kind), which a row or a switch holds and sets in place.
 */
final class FireTune {
    private FireTune() {
    }

    /**
     * A setting: its key in the file, its label (%s: the value), its values by fuel, range, step (the wheel's and a drag's;
     * with Shift a tenth of it), hint, and its label at its most when that means something else ("вся струя").
     */
    record Row(String key, String label, double[] values, double min, double max, double step, String hint, String top) {
        Row(String key, String label, double[] values, double min, double max, double step, String hint) {
            this(key, label, values, min, max, step, hint, null);
        }

        /** The fine step (Shift): a tenth, but a whole count's one. */
        double fine() {
            return step >= 1 ? step : step / 10;
        }

        String text(double v) {
            return top != null && v >= max - 1e-9 ? top : label.formatted(number(v, fine()));
        }
    }

    /** A look's switch by fuel (1 on, 0 off): its key in the file, its slider's row. */
    record Toggle(String key, String name, double[] values) {
        boolean on(int fuel) {
            return values[fuel] >= 0.5;
        }
    }

    /**
     * Lines of one kind in the file: {@code prefix} before the name ("" or "LOD "), the names, the column of the values
     * each name's line sets, its settings and switches.
     */
    record Sheet(String prefix, String[] names, int[] columns, Row[] rows, Toggle[] toggles) {
    }

    /** A value with as many digits as its step has (the check's too). */
    static String number(double v, double step) {
        int digits = step >= 1 ? 0 : step >= 0.1 ? 1 : step >= 0.01 ? 2 : step >= 0.001 ? 3 : 4;
        return String.format(Locale.ROOT, "%." + digits + "f", v);
    }

    /** A sheet's {@code n}th name's line: its settings, then its switches ({@code togglesFirst}: the other way). */
    static String line(Sheet s, int n, boolean togglesFirst) {
        int c = s.columns[n];
        StringBuilder b = new StringBuilder(s.prefix).append(s.names[n]).append(':');
        if (togglesFirst) toggles(b, s.toggles, c);
        for (Row r : s.rows) b.append(' ').append(r.key).append('=').append(number(r.values[c], r.fine()));
        if (!togglesFirst) toggles(b, s.toggles, c);
        return b.toString();
    }

    private static void toggles(StringBuilder b, Toggle[] toggles, int c) {
        for (Toggle t : toggles) b.append(' ').append(t.key).append('=').append(t.on(c) ? 1 : 0);
    }

    /**
     * The file's lines into the sheets' values: a line «name: key=value ...» of the first sheet whose prefix it starts
     * with (one with none takes the rest); a value clamped to its row's range, a switch on from 0.5; an unknown name or
     * key left, a value not a number said to {@code bad} and left.
     */
    static void read(List<String> lines, Sheet[] sheets, Consumer<String> bad) {
        for (String l : lines) {
            int colon = l.indexOf(':');
            if (colon < 0) continue;
            String name = l.substring(0, colon).trim();
            Sheet s = null;
            for (Sheet t : sheets) if (name.startsWith(t.prefix)) {
                s = t;
                break;
            }
            if (s == null) continue;
            int n = List.of(s.names).indexOf(s.prefix.isEmpty() ? name : name.substring(s.prefix.length()).trim());
            if (n < 0) continue;
            int c = s.columns[n];
            for (String kv : l.substring(colon + 1).trim().split("\\s+")) {
                String[] p = kv.split("=");
                if (p.length != 2) continue;
                double v;
                try {
                    v = Double.parseDouble(p[1]);
                } catch (NumberFormatException e) {
                    bad.accept(kv);
                    continue;
                }
                if (!Double.isFinite(v)) continue;
                for (Row r : s.rows) if (r.key.equals(p[0])) r.values[c] = Math.min(r.max, Math.max(v, r.min));
                for (Toggle t : s.toggles) if (t.key.equals(p[0])) t.values[c] = v >= 0.5 ? 1 : 0;
            }
        }
    }
}
