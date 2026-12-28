package acup.gunfeel;

import acup.gunfeel.host.render.GuiCanvas;
import acup.gunfeel.host.render.RadialEntries;
import acup.gunfeel.gl54.GrenadeKind;

import static acup.gunfeel.RadialDial.R_IN;
import static acup.gunfeel.RadialDial.R_OUT;
import static acup.gunfeel.RadialDial.TAU;
import static acup.gunfeel.RadialDial.sx;
import static acup.gunfeel.RadialDial.sy;

// The six radial menu looks and their shared layout, independent of the GUI version.
final class RadialLooks {
    private static final int WHITE = 0xFFFFFF;

    private RadialLooks() {
    }

    static final class Frame {
        GuiCanvas g;
        RadialEntries entries;
        AmmoStats[] stats;
        int n, hover, cur, acc;
        float step, open, any, ms;
        float[] in = new float[RadialDial.MAX], h;
        float ex, ey;
        final int[] order = new int[RadialDial.MAX];
        final int[] counts = new int[RadialDial.MAX];
        final String[] countText = new String[RadialDial.MAX];
        final boolean[] countGl = new boolean[RadialDial.MAX];
        // GL entries are snapshots taken on opening; counts are read on every draw.
        final GrenadeKind[] kinds = new GrenadeKind[RadialDial.MAX];
        final String[] contentsKinds = new String[RadialDial.MAX];
        final boolean[] kindKnown = new boolean[RadialDial.MAX];
        final String[] labels = new String[7];
        final StatLine[] lines = {new StatLine(), new StatLine(), new StatLine(), new StatLine(), new StatLine(), new StatLine()};
        int captionIndex = -2;
        String captionName, captionTop, captionMain, captionCodes;

        void open() {
            java.util.Arrays.fill(countText, null);
            java.util.Arrays.fill(labels, null);
            java.util.Arrays.fill(kindKnown, false);
            java.util.Arrays.fill(contentsKinds, null);
            for (StatLine line : lines) line.line = line.formatted = null;
            captionIndex = -2;
        }

        void selection() {
            if (captionIndex == hover) return;
            captionIndex = hover;
            captionName = captionTop = captionMain = captionCodes = null;
            if (hover < 0) return;
            captionName = entries.name(hover);
            if (captionName == null) return;
            int p = captionName.lastIndexOf(" ("), q = captionName.lastIndexOf(')');
            if (p > 0 && q > p) {
                captionTop = captionName.substring(0, p);
                captionMain = captionName.substring(p + 2, q);
            } else captionMain = captionName;
        }

        float ang(int i) {
            return i * step;
        }
    }

    private static final class StatLine {
        String value, line, delta, formatted;
        float now, loaded, number, projectiles, head;

        String format(float number, float projectiles) {
            if (formatted == null || Float.compare(this.number, number) != 0 || Float.compare(this.projectiles, projectiles) != 0) {
                this.number = number;
                this.projectiles = projectiles;
                formatted = AmmoStats.fmt(number) + (projectiles > 1 ? " ×" + AmmoStats.fmt(projectiles) : "");
            }
            return formatted;
        }

        // the same and what the head loses, where that is another number: "12, head 17"
        String format(Frame f, float number, float projectiles, float head) {
            if (Float.isNaN(number)) return "\u2014";
            if (formatted == null || Float.compare(this.number, number) != 0 || Float.compare(this.projectiles, projectiles) != 0 || Float.compare(this.head, head) != 0) {
                formatted = null;
                String body = format(number, projectiles), top = AmmoStats.fmt(head);
                this.head = head;
                formatted = head > number && !top.equals(AmmoStats.fmt(number)) ? body + ", " + label(f, "ntmgunfeel.ammo.in_head") + top : body;
            }
            return formatted;
        }
    }

    // how far from the centre the looks reach: a hovered sector above it, the last line of the lowest caption under it
    private static final float ABOVE = R_OUT + 10, BELOW = R_OUT + 14 + 44 + 10;
    // the most the menu goes up from the middle: its caption begins where the GL-54's crosshair ends, 24 under the middle
    private static final float LIFT = R_OUT + 10 - 24;

    /**
     * Where the menu's centre is on a screen this high (GUI pixels): the middle, or higher by as much as the caption under
     * it needs in a small window (240 of a 1280 x 720 one). The mouse turns a pointer of the menu's own, so it may move.
     */
    static float centreY(float height) {
        return centreY(height, 0F);
    }

    /** the same with {@code bar} pixels at the screen's bottom that the caption is not to be laid over */
    static float centreY(float height, float bar) {
        return Math.min(height / 2F, Math.max(Math.max(ABOVE, height / 2F - LIFT), height - bar - BELOW));
    }

    static void draw(Frame f, String style, float cx, float cy) {
        f.selection();
        f.g.begin(cx, cy, RadialDial.scale(f.open), style.equals("glass"));
        ShapeMesh sh = f.g.mesh();
        switch (style) {
            case "petals" -> petals(f, sh, true);
            case "bubbles" -> bubbles(f, sh, true);
            case "ntm" -> ntm(f, sh, true);
            case "glass" -> glass(f, sh, true);
            case "arc" -> arc(f, sh, true);
            default -> steel(f, sh, true);
        }
        f.g.shapes(sh);
        ShapeMesh over = f.g.mesh(); // marks above the icons
        switch (style) {
            case "petals" -> petals(f, over, false);
            case "bubbles" -> bubbles(f, over, false);
            case "ntm" -> ntm(f, over, false);
            case "glass" -> glass(f, over, false);
            case "arc" -> arc(f, over, false);
            default -> steel(f, over, false);
        }
        f.g.shapes(over);
        f.g.end();
    }

    // ---- shared bits ----

    private static void icon(Frame f, int i, float x, float y, float scale) {
        float k = scale * (0.6F + 0.4F * f.in[i]);
        f.g.icon(i, x, y, k);
    }

    static void text(Frame f, String s, float x, float y, int rgb, float alpha, float scale) {
        if (alpha < 0.03F) return;
        int argb = ShapeMesh.argb(rgb, alpha * f.open);
        // 1.21.1's font draws an alpha of 1 to 3 as opaque: the menu opening or closing flashed its text
        if (argb >>> 24 < 4) return;
        int left = -f.g.width(s) / 2;
        f.g.text(s, x, y, argb, scale, left);
    }

    private static String count(Frame f, int i) {
        if (f.entries.hideCount()) return "";
        if (f.entries.grenades(i)) return glCount(f, i);
        int c = f.entries.count(i);
        return countText(f, i, c, false);
    }

    private static String countText(Frame f, int i, int c, boolean gl) {
        if (f.countText[i] == null || f.counts[i] != c || f.countGl[i] != gl) {
            f.counts[i] = c;
            f.countGl[i] = gl;
            f.countText[i] = c == RadialEntries.INFINITE ? "∞" : gl ? "×" + c : Integer.toString(c);
        }
        return f.countText[i];
    }

    // icon above, count below; both grow with the hover
    private static void entry(Frame f, int i, float r, float grow, int rgb, float alpha) {
        float a = f.ang(i), x = sx(r, a), y = sy(r, a);
        icon(f, i, x, y - 4 - 2 * f.h[i], 1 + grow * f.h[i]);
        text(f, count(f, i), x, y + 6 + 3 * f.h[i], rgb, alpha * f.in[i], 1);
        glDots(f, i, x, y + 16 + 3 * f.h[i]);
        f.ex = x;
        f.ey = y;
    }

    // the GL-54's sector label: how many magazines of these contents there are, and under it a strip of dots of the grenades
    private static String glCount(Frame f, int i) {
        return countText(f, i, f.entries.magazines(i), true);
    }

    private static GrenadeKind grenade(Frame f, int i) {
        if (!f.kindKnown[i]) {
            f.kinds[i] = f.entries.grenade(i);
            f.kindKnown[i] = true;
        }
        return f.kinds[i];
    }

    private static String contentsKind(Frame f, int i) {
        if (f.contentsKinds[i] == null) f.contentsKinds[i] = f.entries.contentsKind(i);
        return f.contentsKinds[i];
    }

    // the strip of the entry's grenades in fire order: 2 x 2 dots, 3 px apart, centred under the count
    private static void glDots(Frame f, int i, float x, float y) {
        if (!f.entries.grenades(i) || f.entries.contents(i) == null) return;
        int n = f.entries.contents(i).size();
        float a = f.in[i] * f.open;
        if (a < 0.03F) return;
        int left = Math.round(x - (n * 3 - 1) / 2F), top = Math.round(y);
        for (int k = 0; k < n; k++) {
            int rgb = GrenadeKind.argbOf(f.entries.contents(i).get(k)) & 0xFFFFFF;
            f.g.fill(left + k * 3, top, left + k * 3 + 2, top + 2, ShapeMesh.argb(rgb, a));
        }
    }

    // the hovered ammo's name: "Патрон 12 калибра (Пуля)" as two lines
    private static void caption(Frame f, float y, int top, int main) {
        if (f.hover < 0) return;
        if (f.captionName == null) return;
        if (f.captionTop != null) {
            text(f, f.captionTop, 0, y, top, 1, 1);
            text(f, f.captionMain, 0, y + 10, main, 1, 1);
        } else {
            text(f, f.captionMain, 0, y + 10, main, 1, 1);
        }
        if (f.entries.grenades(f.hover)) {
            glStats(f, f.hover, y);
            return;
        }
        stats(f, y + 24);
    }

    // the GL-54's lines under the name: the numbers (a dash where the kind has none yet), or for the mixed magazine its
    // order
    private static void glStats(Frame f, int i, float y) {
        if (f.entries.contents(i) != null && acup.gunfeel.gl54.GrenadeKind.MIXED.equals(contentsKind(f, i))) {
            text(f, label(f, "ntmgunfeel.gl54.order"), 0, y + 24, LABEL, 1, 1);
            StringBuilder codes = f.captionCodes == null ? new StringBuilder() : null;
            for (int k = 0; k < f.entries.contents(i).size(); k++) {
                if (codes != null) codes.append(k > 0 ? " " : "").append(acup.gunfeel.gl54.GrenadeKind.codeOf(f.entries.contents(i).get(k)));
                // the order as coloured squares (5 px apart), centred
                float cx = -(f.entries.contents(i).size() * 5 - 1) / 2F + k * 5, cy = y + 35;
                f.g.fill(Math.round(cx), Math.round(cy), Math.round(cx) + 4, Math.round(cy) + 4, GrenadeKind.argbOf(f.entries.contents(i).get(k)));
            }
            if (codes != null) f.captionCodes = codes.toString();
            text(f, f.captionCodes, 0, y + 42, 0x9A9A9A, 1, 1);
            return;
        }
        var kind = grenade(f, i);
        var now = kind != null && kind.hasNumbers() ? kind : null;
        var cur = f.cur >= 0 && f.cur != f.hover && f.entries.grenades(f.cur) ? grenade(f, f.cur) : null;
        float was = cur != null && cur.hasNumbers() && now != null ? cur.perShot : Float.NaN;
        AmmoStats s = f.stats != null && i < f.stats.length ? f.stats[i] : null;
        if (s != null && s.hp() != null) {
            people(f, now != null ? now.damage : "\u2014", now != null ? now.perShot : Float.NaN, was, s, cur == null ? null : f.stats[f.cur], y + 24);
            return;
        }
        stat(f, "ntmgunfeel.ammo.damage", now != null ? now.damage : "\u2014", now != null ? now.perShot : Float.NaN, was, y + 24);
        stat(f, "ntmgunfeel.ammo.head", "\u2014", Float.NaN, Float.NaN, y + 34);
        float armored = acup.gunfeel.gl54.frag.FragSpec.armored(now), armoredWas = acup.gunfeel.gl54.frag.FragSpec.armored(cur);
        stat(f, "ntmgunfeel.ammo.armor", Float.isNaN(armored) ? "\u2014" : f.lines[2].format(armored, 1), armored,
                Float.isNaN(armored) ? Float.NaN : armoredWas, y + 44);
    }


    private static final int BETTER = 0x7CDB6A, WORSE = 0xE5605A, LABEL = 0xAAAAAA;

    // the hovered ammo's numbers, one line each: damage (× projectiles for shot), a head hit, a whole shot into the
    // reference armour (AmmoStats.REF_DT/DR); when another ammo is loaded, the difference to it in green or red
    private static void stats(Frame f, float y) {
        if (f.hover < 0 || f.stats == null || f.hover >= f.stats.length) return;
        AmmoStats s = f.stats[f.hover];
        if (s == null) return;
        AmmoStats was = f.cur >= 0 && f.cur != f.hover && f.cur < f.stats.length ? f.stats[f.cur] : null;
        if (s.hp() != null) {
            people(f, f.lines[4].format(f, s.damage(), s.projectiles(), s.headshot()), s.perShot(), was == null ? Float.NaN : was.perShot(), s, was, y);
            return;
        }
        String dmg = f.lines[0].format(s.damage(), s.projectiles());
        stat(f, "ntmgunfeel.ammo.damage", dmg, s.perShot(), was == null ? Float.NaN : was.perShot(), y);
        y += 10;
        if (s.headshotMult() > 1F) {
            stat(f, "ntmgunfeel.ammo.head", f.lines[1].format(s.headshot(), 1), s.headshot(), was == null ? Float.NaN : was.headshot(), y);
            y += 10;
        }
        stat(f, "ntmgunfeel.ammo.armor", f.lines[2].format(s.perShotArmored(), 1), s.perShotArmored(),
                was == null ? Float.NaN : was.perShotArmored(), y);
    }

    // the same three lines with the one balance: NTM's damage is a mob's hurt; a player's is the balance's, of a whole shot
    private static void people(Frame f, String mob, float now, float loaded, AmmoStats s, AmmoStats was, float y) {
        AmmoStats.Hp hp = s.hp(), had = was == null ? null : was.hp();
        stat(f, "ntmgunfeel.ammo.mob", mob, now, loaded, y);
        stat(f, "ntmgunfeel.ammo.player", f.lines[5].format(f, hp.body(), 1, hp.head()), hp.body(), had == null ? Float.NaN : had.body(), y + 10);
        stat(f, "ntmgunfeel.ammo.armor", f.lines[2].format(f, hp.armored(), 1, 0), hp.armored(), had == null ? Float.NaN : had.armored(), y + 20);
    }

    private static int labelIndex(String key) {
        return switch (key) {
            case "ntmgunfeel.ammo.damage" -> 0;
            case "ntmgunfeel.ammo.head" -> 1;
            case "ntmgunfeel.ammo.armor" -> 2;
            case "ntmgunfeel.gl54.order" -> 3;
            case "ntmgunfeel.ammo.mob" -> 4;
            case "ntmgunfeel.ammo.player" -> 5;
            case "ntmgunfeel.ammo.in_head" -> 6;
            default -> throw new IllegalArgumentException(key);
        };
    }

    private static String label(Frame f, String key) {
        int i = labelIndex(key);
        if (f.labels[i] == null) f.labels[i] = f.g.tr(key) + " ";
        return f.labels[i];
    }

    private static void stat(Frame f, String key, String value, float now, float loaded, float y) {
        String label = label(f, key);
        StatLine cached = f.lines[labelIndex(key)];
        if (cached.line == null || !value.equals(cached.value) || Float.compare(now, cached.now) != 0 || Float.compare(loaded, cached.loaded) != 0) {
            cached.value = value;
            cached.now = now;
            cached.loaded = loaded;
            cached.line = label + value;
            cached.delta = Float.isNaN(loaded) ? "" : AmmoStats.delta(now, loaded);
        }
        String line = cached.line, d = cached.delta;
        int wl = f.g.width(line), wd = d.isEmpty() ? 0 : f.g.width(d) + 4;
        float left = -(wl + wd) / 2F;
        text(f, label, left + f.g.width(label) / 2F, y, LABEL, 1, 1);
        text(f, value, left + f.g.width(label) + f.g.width(value) / 2F, y, WHITE, 1, 1);
        if (!d.isEmpty()) text(f, d, left + wl + 4 + f.g.width(d) / 2F, y, now > loaded ? BETTER : WORSE, 1, 1);
    }

    private static int c(int rgb, float alpha, Frame f) {
        return ShapeMesh.argb(rgb, alpha * f.open);
    }

    // ---- the looks ----

    // A: a solid gunmetal ring with thin dividers; the hovered sector slides out lit from the rim
    private static void steel(Frame f, ShapeMesh sh, boolean base) {
        int n = f.n;
        float step = f.step;
        if (base) {
            sh.ring(0, 0, R_IN, R_OUT, c(0x22252A, .86F, f), c(0x0C0D10, .88F, f));
            for (int i = 0; i < n; i++) {
                float hv = f.h[i];
                if (hv < .01F) continue;
                float a = f.ang(i), ox = sx(5 * hv, a), oy = sy(5 * hv, a);
                sh.sector(ox, oy, R_IN, R_OUT * .55F + R_IN * .45F, a - step / 2, a + step / 2, c(0x2C2F35, .96F * hv, f), c(0x303238, .96F * hv, f));
                sh.sector(ox, oy, R_OUT * .55F + R_IN * .45F, R_OUT - 2.5F, a - step / 2, a + step / 2, c(0x303238, .96F * hv, f),
                        c(ShapeMesh.mix(0x303238, f.acc, .45F), .96F * hv, f));
                sh.sector(ox, oy, R_OUT - 2.5F, R_OUT, a - step / 2, a + step / 2, c(f.acc, hv, f), c(f.acc, hv, f));
            }
            if (n > 1) for (int i = 0; i < n; i++) sh.radial(f.ang(i) + step / 2, R_IN + 4, R_OUT - 4, 1, c(WHITE, .13F, f));
            sh.ring(0, 0, R_OUT - 1, R_OUT - .2F, c(WHITE, .10F, f), c(WHITE, .10F, f));
            sh.ring(0, 0, R_IN + .2F, R_IN + 1, c(WHITE, .10F, f), c(WHITE, .10F, f));
            return;
        }
        for (int i = 0; i < n; i++) {
            entry(f, i, 42 + 5 * f.h[i], .25F, i == f.cur ? f.acc : 0xEBEBEB, 1);
            if (i == f.cur) { // the loaded type: four corners round its icon (entry: centre y - 4 - 2h, 16 px x 1 + .25h), upright
                int col = c(f.acc, f.in[i], f);
                float half = 8 * (1 + .25F * f.h[i]) * (.6F + .4F * f.in[i]) + 2.5F, cy = f.ey - 4 - 2 * f.h[i];
                float x = f.ex, t = cy - half, b = cy + half;
                for (int sgn = -1; sgn <= 1; sgn += 2) {
                    float cx = x + half * sgn;
                    sh.line(cx, t, cx, t + 4, 1, col);
                    sh.line(cx + .5F * sgn, t, cx - 4 * sgn, t, 1, col);
                    sh.line(cx, b, cx, b - 4, 1, col);
                    sh.line(cx + .5F * sgn, b, cx - 4 * sgn, b, 1, col);
                }
            }
        }
        caption(f, R_OUT + 10, 0xAAAAAA, WHITE);
    }

    // B: separate rounded segments; the hovered one grows out and fills with colour, the rest dim
    private static void petals(Frame f, ShapeMesh sh, boolean base) {
        int n = f.n;
        float step = f.step, gap = n > 1 ? 3 : 0;
        if (base) {
            for (int i = 0; i < n; i++) {
                float hv = f.h[i], dim = f.any * (1 - hv), a = f.ang(i), al = f.in[i];
                float r0 = R_IN + 1, r1 = R_OUT - 5 + 9 * hv - 2 * dim;
                sh.petal(0, 0, r0, r1, a - step / 2, a + step / 2, gap, 4, c(0x111317, (.80F - .22F * dim) * al, f), c(0x111317, (.80F - .22F * dim) * al, f));
                if (hv > .01F) sh.petal(0, 0, r0, r1, a - step / 2, a + step / 2, gap, 4, c(f.acc, .10F * hv, f), c(f.acc, .55F * hv, f));
                // a thin rim on the outer edge
                sh.petal(0, 0, r1 - 1, r1, a - step / 2, a + step / 2, gap, 2,
                        hv > .01F ? c(f.acc, hv * al, f) : c(WHITE, .09F * al, f), hv > .01F ? c(f.acc, hv * al, f) : c(WHITE, .09F * al, f));
            }
            return;
        }
        for (int i = 0; i < n; i++) {
            float dim = 1 - .45F * f.any * (1 - f.h[i]);
            entry(f, i, 40 + 6 * f.h[i], .5F, WHITE, dim);
            if (i == f.cur) {
                float a = f.ang(i);
                sh.disc(sx(R_IN + 5, a), sy(R_IN + 5, a), 1.6F, c(f.acc, f.in[i], f), c(f.acc, f.in[i], f));
            }
        }
        caption(f, R_OUT + 12, 0xAAAAAA, ShapeMesh.mix(WHITE, f.acc, .35F));
    }

    // C: no ring, a circle each; the hovered one swells and moves out, its count big in the middle
    private static void bubbles(Frame f, ShapeMesh sh, boolean base) {
        int n = f.n;
        if (base) {
            for (int k = 0; k < 64; k += 2) sh.sector(0, 0, 43.5F, 44.5F, TAU * k / 64, TAU * (k + 1) / 64, c(WHITE, .2F, f), c(WHITE, .2F, f));
            int[] order = f.order;
            for (int i = 0; i < n; i++) {
                int j = i;
                while (j > 0 && Float.compare(f.h[order[j - 1]], f.h[i]) > 0) {
                    order[j] = order[j - 1];
                    j--;
                }
                order[j] = i;
            }
            for (int k = 0; k < n; k++) {
                int i = order[k];
                float hv = f.h[i], a = f.ang(i), x = sx(44 + 7 * hv, a), y = sy(44 + 7 * hv, a), cr = (13 + 5 * hv) * (.6F + .4F * f.in[i]), al = f.in[i];
                if (i == f.cur) sh.ring(x, y, cr + 2.5F, cr + 3.3F, c(WHITE, .65F * al, f), c(WHITE, .65F * al, f));
                sh.disc(x, y, cr, c(0x2E323A, .92F * al, f), c(0x0E1014, .9F * al, f));
                if (hv > .01F) {
                    sh.disc(x, y, cr, c(f.acc, .12F * hv, f), c(f.acc, .28F * hv, f));
                    sh.ring(x, y, cr - .5F, cr + 1, c(f.acc, hv * al, f), c(f.acc, hv * al, f));
                } else sh.ring(x, y, cr - .2F, cr + .6F, c(WHITE, .14F * al, f), c(WHITE, .14F * al, f));
            }
            sh.disc(0, 0, 21, c(0x0E1014, .78F, f), c(0x0E1014, .78F, f));
            sh.ring(0, 0, 21, 21.8F, c(WHITE, .12F, f), c(WHITE, .12F, f));
            return;
        }
        for (int i = 0; i < n; i++) {
            float hv = f.h[i], a = f.ang(i);
            icon(f, i, sx(44 + 7 * hv, a), sy(44 + 7 * hv, a), 1 + .45F * hv);
        }
        if (f.hover >= 0) text(f, count(f, f.hover), 0, -7, f.acc, 1, 2);
        caption(f, R_OUT + 12, 0xAAAAAA, WHITE);
    }

    // E: an olive ring around a radiation sign; the hovered sector slides out with a hazard stripe running round
    private static void ntm(Frame f, ShapeMesh sh, boolean base) {
        int n = f.n;
        float step = f.step;
        if (base) {
            sh.ring(0, 0, R_IN, R_OUT, c(0x343624, .88F, f), c(0x1E1F15, .9F, f));
            for (int i = 0; i < n; i++) {
                float hv = f.h[i];
                if (hv < .01F) continue;
                float a = f.ang(i), ox = sx(6 * hv, a), oy = sy(6 * hv, a);
                sh.sector(ox, oy, R_IN, R_OUT - 6, a - step / 2, a + step / 2, c(0x4E5032, .97F * hv, f), c(0x4E5032, .97F * hv, f));
                sh.hazard(ox, oy, R_OUT - 6, R_OUT, a - step / 2, a + step / 2, c(f.acc, hv, f), c(0x10100A, hv, f), f.ms / 60);
            }
            if (n > 1) for (int i = 0; i < n; i++) sh.radial(f.ang(i) + step / 2, R_IN, R_OUT, 1.5F, c(0x000000, .55F, f));
            sh.ring(0, 0, R_OUT - .7F, R_OUT + .7F, c(0x000000, .6F, f), c(0x000000, .6F, f));
            // the trefoil, turning slowly
            sh.disc(0, 0, R_IN - 4, c(f.acc, .95F, f), c(f.acc, .95F, f));
            int dark = c(0x15150E, 1, f);
            sh.disc(0, 0, 2.2F, dark, dark);
            float spin = f.ms / 9000;
            for (int k = 0; k < 3; k++) {
                float b = k * TAU / 3 + spin;
                sh.sector(0, 0, 4, 15, b - .5F, b + .5F, dark, dark);
            }
            return;
        }
        for (int i = 0; i < n; i++) entry(f, i, 41 + 6 * f.h[i], .25F, i == f.cur ? f.acc : 0xE8E6D6, 1);
        caption(f, R_OUT + 12, 0xAAAAAA, ShapeMesh.mix(WHITE, f.acc, .5F));
    }

    // F: frosted glass over the blurred world; the hovered sector lifts with a soft shadow and a coloured rim
    private static void glass(Frame f, ShapeMesh sh, boolean base) {
        int n = f.n;
        float step = f.step, gap = n > 1 ? 2 : 0;
        if (base) {
            sh.ring(0, 0, R_IN, R_OUT, c(WHITE, .10F, f), c(WHITE, .20F, f));
            sh.ring(0, 0, R_OUT - 1, R_OUT, c(WHITE, .45F, f), c(WHITE, .45F, f));
            sh.ring(0, 0, R_IN, R_IN + 1, c(WHITE, .25F, f), c(WHITE, .25F, f));
            if (n > 1) for (int i = 0; i < n; i++) sh.radial(f.ang(i) + step / 2, R_IN + 5, R_OUT - 5, 1, c(WHITE, .22F, f));
            for (int i = 0; i < n; i++) {
                float hv = f.h[i];
                if (hv < .01F) continue;
                float a = f.ang(i), ox = sx(6 * hv, a), oy = sy(6 * hv, a), r1 = R_OUT + 2 * hv;
                float keep = sh.feather;
                sh.feather = 4; // the shadow: soft and a little lower
                sh.petal(ox, oy + 3, R_IN + 2, r1 - 1, a - step / 2, a + step / 2, gap, 3, c(0x000000, .22F * hv, f), c(0x000000, .22F * hv, f));
                sh.feather = keep;
                sh.petal(ox, oy, R_IN + 1, r1, a - step / 2, a + step / 2, gap, 3, c(WHITE, .30F * hv, f), c(WHITE, .38F * hv, f));
                sh.petal(ox, oy, r1 - 2, r1, a - step / 2, a + step / 2, gap, 1, c(f.acc, hv, f), c(f.acc, hv, f));
            }
            return;
        }
        for (int i = 0; i < n; i++) {
            entry(f, i, 42 + 6 * f.h[i], .25F, WHITE, 1);
            if (i == f.cur) { // a small triangle outside, pointing in
                float a = f.ang(i), r = R_OUT + 6 + 6 * f.h[i];
                int col = c(WHITE, f.in[i], f);
                float tx = sx(r, a), ty = sy(r, a), ux = sx(1, a), uy = sy(1, a), vx = -uy, vy = ux;
                sh.quad(tx - ux * 2.5F, ty - uy * 2.5F, col, tx + ux * 1.5F + vx * 3, ty + uy * 1.5F + vy * 3, col,
                        tx + ux * 1.5F - vx * 3, ty + uy * 1.5F - vy * 3, col, tx - ux * 2.5F, ty - uy * 2.5F, col);
            }
        }
        caption(f, R_OUT + 14, 0xD2D2D2, WHITE);
    }

    // G: just icons round a thin arc; the hovered one grows, its part of the arc thickens in colour, the rest fade
    private static void arc(Frame f, ShapeMesh sh, boolean base) {
        int n = f.n;
        float step = f.step, gap = n > 1 ? .06F : 0;
        if (base) {
            sh.ring(0, 0, 0, 49, c(0x000000, .42F, f), c(0x000000, .25F, f));
            sh.ring(0, 0, 49, 70, c(0x000000, .25F, f), c(0x000000, 0, f));
            for (int i = 0; i < n; i++) {
                float hv = f.h[i], a = f.ang(i), al = f.in[i];
                int col = hv > .01F ? c(ShapeMesh.mix(WHITE, f.acc, hv), (.4F + .6F * hv) * al, f) : c(WHITE, .4F * al, f);
                sh.sector(0, 0, R_OUT - 1.5F - 2.5F * hv, R_OUT + .5F + 1.5F * hv, a - step / 2 + gap, a + step / 2 - gap, col, col);
            }
            return;
        }
        for (int i = 0; i < n; i++) {
            float dim = 1 - .5F * f.any * (1 - f.h[i]);
            entry(f, i, 44 + 5 * f.h[i], .6F, i == f.cur ? f.acc : WHITE, dim);
        }
        if (f.hover >= 0) {
            text(f, count(f, f.hover), 0, -12, f.acc, 1, 2);
            if (f.captionName != null) {
                text(f, f.captionMain, 0, 6, 0xEBEBEB, 1, 1);
            }
            stats(f, R_OUT + 12);
        }
    }
}
