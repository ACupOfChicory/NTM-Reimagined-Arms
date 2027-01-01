package acup.ntmarms.gl54;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import acup.ntmarms.Vec3d;

// The marks on the GL-54's reflex sight (the model's ReflexPanel, whose numbers are in Gl54Reflex), laid on the pane for one
// frame: where each is and its colour; the version draws them as light of its own (no lightmap, no shading). Each mark is a
// small opaque core of the LED's red with a soft glow around it that only adds light (premultiplied colours); the pane gets a
// faint coating tint. The marks are laid out on a grid of half a screen pixel on the pane, each point of it coloured by its
// distance to the mark (ReflexMath.light) and the colours blended between the points, only inside the pane's outline.
//  - the dot is always there, at the point where the gun's zero line crosses the pane (DOT_U, DOT_V of the pane); the aimed
//    pose puts that point in the middle of the screen (the version's ItemRenderGl54);
//  - aimed (and settled), the distance to the point the rangefinder found, and the burst's shift, stand in the lower right
//    corner in thin LED digits ("40+1"), "---" when there is none. With a point found, a thin ring sits where the barrel's aim
//    has to be to meet it (Gl54AimMath: the heading and the launch angle from where the shooter stands now): it is fixed in the
//    world, so it slides over the glass as the gun moves, and with the dot in the ring the barrel points where the grenade is to
//    go. Past the grenade's reach the ring is for the farthest angle and blinks. A ring off the pane is a chevron at the pane's
//    edge toward it. From the hip there is only the dot.
public final class ReflexMarks {
    // where the dot sits on the pane (fractions of its width and height): its middle, which is where the eye looks along the sight's
    // axis (ItemRenderGl54.aim*: the eye, the pane's middle and the screen's middle on one line)
    public static double DOT_U = 0.5, DOT_V = 0.5;
    // a screen pixel as a share of the pane's width at 1920x1080 with the sight aimed (the pane is about 219 px across there);
    // the marks' light is set in these pixels
    static final double PX = 1.0 / 219.0;
    // the dot's core across, as per mille of the pane's width: 2.2 px, which takes in the 2 x 2 pixels round the screen's middle
    // (where the dot sits aimed) and none of the next ones
    public static double DOT_PER_MILLE = 10.0;
    // the dot: a hard core, a glow of 140 falling with a sigma of 1.1 px (below 10 about 3.5 px from the middle), a faintly
    // hotter middle
    static final double DOT_PEAK = 140, DOT_SIGMA = 1.1, DOT_HOT = 40, DOT_HOT_RADIUS = 1.2;
    // the ring, the chevron and the digits: lines opaque 1 px across, their edges smoothed over half a pixel on each side
    // (1.5 px in all), with a faint glow
    static final ReflexMath.Light LINE = new ReflexMath.Light(0.75, 0.5, 70, 0.9, 0, 0);
    // the aim marker's ring: the radius of its line; the chevron's length and half width; how far inside the pane's edge its
    // tip stands (shares of the pane's width)
    public static final double RING_RADIUS = 0.0163;
    public static final double ARROW_LENGTH = 0.05, ARROW_HALF = 0.02, ARROW_INSET = 0.015;
    // a pixel of the digits' font as a share of the pane's width (the strokes run between their middles), and the margin of the corner
    public static final double DIGIT_PIXEL = 0.016, MARGIN_A = 0.07, MARGIN_B = 0.06;
    // the hints show once the aim has settled this far
    public static final float SETTLED = 0.95F;
    // the LED's red, #FF2418 (about 650 nm)
    static final int RED = 255, GREEN = 36, BLUE = 24;
    // the pane's coating: a faint blue film, premultiplied (3% of the view behind it is taken, a little blue given back)
    static final int GLASS = (8 << 24) | (3 << 16) | (4 << 8) | 6;

    /** what the aimed sight tells: the rangefinder's number, shift and point (null: none found), the eye, the camera's turn
     * (its view into the world), the clock the ring blinks by */
    public record Hints(float range, int offset, @Nullable Vec3d target, Vec3d eye, Quaternionfc camera, long millis) {
    }

    /** one corner of a quad, in the model's units; the colour ARGB, premultiplied */
    public interface Corner {
        void at(float x, float y, float z, int argb);
    }

    /** for a stand: points of the frame in the hand's view space, and numbers */
    public interface Probe {
        void point(String name, Vector3f view);

        void numbers(String name, float... values);
    }

    // a cell of light: its corner on the pane (a, b) and the premultiplied colours of its corners, counterclockwise from it
    private record Cell(double a, double b, int c00, int c10, int c11, int c01) {
    }

    private interface Distance {
        double at(double a, double b);
    }

    // the digits' cells, made again only when the text changes
    private static @Nullable String digitsText;
    private static @Nullable Gl54Reflex digitsFor;
    private static List<Cell> digits = List.of();

    private final Gl54Reflex r;
    private final List<double[]> glass;
    private final List<Cell> cells = new ArrayList<>();
    private final double cell;

    // `m` takes the model into the hand's view space, where the sight's geometry is the same at every turn of the view; the
    // fields of view (degrees) are the world's and the hand's
    public ReflexMarks(Gl54Reflex r, Matrix4fc m, float world, float hud, @Nullable Hints hints, @Nullable Probe probe) {
        this.r = r;
        double uL = r.uLength(), vL = r.vLength();
        double[][] window = new double[r.uv().length][];
        for (int i = 0; i < window.length; i++) window[i] = new double[] {r.uv()[i][0] * uL, r.uv()[i][1] * vL};
        double aD = DOT_U * uL, bD = DOT_V * vL;
        // the glass's tint under everything
        glass = ReflexMath.clip(Arrays.asList(window), window);

        // a screen pixel on the pane, and a cell
        double px = PX * uL;
        cell = px / 2.0;
        ReflexMath.Light dot = new ReflexMath.Light(DOT_PER_MILLE / 2000.0 / PX, 0, DOT_PEAK, DOT_SIGMA, DOT_HOT, DOT_HOT_RADIUS);
        double reach = (dot.half() + dot.reach()) * px + cell;
        light(cells, window, px, aD - reach, bD - reach, aD + reach, bD + reach, (a, b) -> Math.hypot(a - aD, b - bD), dot, aD, bD);
        if (probe != null) {
            probe.point("dot", view(m, point(r, aD, bD)));
            for (int i = 0; i < window.length; i++) probe.point("c" + i, view(m, point(r, window[i][0], window[i][1])));
            probe.point("o", view(m, new Vector3f()));
            probe.point("ex", view(m, new Vector3f(1, 0, 0)));
            probe.point("ey", view(m, new Vector3f(0, 1, 0)));
            probe.point("ez", view(m, new Vector3f(0, 0, 1)));
            probe.numbers("hudfov", hud, 0F, 0F, 0F, 0F, world);
            probe.numbers("scale", m.transformDirection(new Vector3f(1, 0, 0)).length(), (float) uL, (float) vL, 0F, 0F, world);
        }
        if (hints != null) hints(m, world, hud, hints, probe, window, px, aD, bD);
    }

    // what the sight's digits say: the distance now, as the grenade will fly it, and the burst's shift
    private static String text(Hints h, Gl54AimMath.@Nullable Aim aim) {
        return ReflexMath.rangeText(distance(h, aim), h.offset());
    }

    private static float distance(Hints h, Gl54AimMath.@Nullable Aim aim) {
        return aim != null ? (float) aim.horizontal() : h.range();
    }

    /** the same distance without the shift, for the screen on the gun's side */
    public static String number(Hints h) {
        return number(distance(h, aim(h)));
    }

    /** the same for a gun in nobody's sight (on the ground, in another's hands): the range as it was measured */
    public static String number(float range) {
        return ReflexMath.rangeText(range, 0);
    }

    private static Gl54AimMath.@Nullable Aim aim(Hints h) {
        Vec3d eye = h.eye(), target = h.target();
        if (target == null) return null;
        Vector3f look = h.camera().transform(new Vector3f(0F, 0F, -1F));
        return Gl54AimMath.solve(eye.x(), eye.y(), eye.z(), look.x, look.y, look.z, target.x(), target.y(), target.z());
    }

    private void hints(Matrix4fc m, float world, float hud, Hints h, @Nullable Probe probe, double[][] window, double px, double aD, double bD) {
        double uL = r.uLength();
        Gl54AimMath.Aim aim = aim(h);
        // the digits, right aligned in the lower right corner
        String text = text(h, aim);
        if (!text.equals(digitsText) || digitsFor != r) {
            digits = digits(r, window, text, px);
            digitsText = text;
            digitsFor = r;
        }
        cells.addAll(digits);
        if (aim == null) return;
        boolean lit = aim.reachable() || (h.millis() / 250L) % 2L == 0L;
        // the aim in the camera's view: the world's slopes, then the hand's
        Vector3f av = h.camera().conjugate(new Quaternionf()).transform(new Vector3f((float) aim.dx(), (float) aim.dy(), (float) aim.dz()));
        double depth = Math.max(-av.z, 0.01);
        double hx = ReflexMath.handSlope(av.x / depth, hud, world), hy = ReflexMath.handSlope(av.y / depth, hud, world);
        double[] at = markerAt(r, m, hx, hy);
        if (at == null) return;
        if (probe != null) {
            probe.point("marker", view(m, point(r, at[0], at[1])));
            probe.numbers("aim", (float) Math.toDegrees(aim.elevation()), (float) aim.horizontal(), aim.reachable() ? 1F : 0F, av.x, av.y, av.z);
        }
        if (!lit) return;
        if (ReflexMath.inside(window, at[0], at[1])) {
            double ring = RING_RADIUS * uL, out = ring + (LINE.half() + LINE.reach()) * px + cell;
            light(cells, window, px, at[0] - out, at[1] - out, at[0] + out, at[1] + out,
                    (a, b) -> Math.abs(Math.hypot(a - at[0], b - at[1]) - ring), LINE, at[0], at[1]);
            return;
        }
        // the dot's place to the ring, and the edge it leaves the pane by
        double[] edge = ReflexMath.exitPoint(window, aD, bD, at[0] - aD, at[1] - bD);
        if (edge == null) return;
        double da = at[0] - aD, db = at[1] - bD, n = Math.hypot(da, db);
        double inset = ARROW_INSET * uL;
        List<double[]> v = ReflexMath.arrow(edge[0] - da / n * inset, edge[1] - db / n * inset, da / n, db / n, ARROW_LENGTH * uL, ARROW_HALF * uL);
        double[][] arms = {{v.get(0)[0], v.get(0)[1], v.get(1)[0], v.get(1)[1]}, {v.get(0)[0], v.get(0)[1], v.get(2)[0], v.get(2)[1]}};
        double out = (LINE.half() + LINE.reach()) * px + cell;
        double a0 = Double.MAX_VALUE, b0 = Double.MAX_VALUE, a1 = -Double.MAX_VALUE, b1 = -Double.MAX_VALUE;
        for (double[] q : v) {
            a0 = Math.min(a0, q[0]);
            b0 = Math.min(b0, q[1]);
            a1 = Math.max(a1, q[0]);
            b1 = Math.max(b1, q[1]);
        }
        light(cells, window, px, a0 - out, b0 - out, a1 + out, b1 + out,
                (a, b) -> Math.min(ReflexMath.segmentDistance(a, b, arms[0]), ReflexMath.segmentDistance(a, b, arms[1])), LINE, Double.NaN, 0);
    }

    /** how many corners {@link #write} gives */
    public int corners() {
        return Math.max(0, glass.size() - 2) * 4 + cells.size() * 4;
    }

    /** the quads, four corners each: the tint first, the light over it (not to be sorted) */
    public void write(Corner out) {
        for (int i = 1; i + 1 < glass.size(); i++) {
            corner(out, glass.get(0)[0], glass.get(0)[1], GLASS);
            corner(out, glass.get(i)[0], glass.get(i)[1], GLASS);
            corner(out, glass.get(i + 1)[0], glass.get(i + 1)[1], GLASS);
            corner(out, glass.get(i + 1)[0], glass.get(i + 1)[1], GLASS);
        }
        for (Cell c : cells) {
            corner(out, c.a(), c.b(), c.c00());
            corner(out, c.a() + cell, c.b(), c.c10());
            corner(out, c.a() + cell, c.b() + cell, c.c11());
            corner(out, c.a(), c.b() + cell, c.c01());
        }
    }

    // The cells of light in the box (a0, b0)-(a1, b1) of the pane, on a grid of half a pixel whose points are coloured for a mark
    // whose line is `distance` away; (ma, mb) is the dot's middle for the hot spot (NaN: none). Points outside the pane are dark,
    // and dark cells are left out.
    private static void light(List<Cell> out, double[][] window, double px, double a0, double b0, double a1, double b1, Distance distance,
            ReflexMath.Light l, double ma, double mb) {
        double cell = px / 2.0;
        long i0 = (long) Math.floor(a0 / cell), j0 = (long) Math.floor(b0 / cell);
        int ni = (int) Math.ceil(a1 / cell - i0) + 1, nj = (int) Math.ceil(b1 / cell - j0) + 1;
        int[][] c = new int[ni][nj];
        for (int i = 0; i < ni; i++) {
            for (int j = 0; j < nj; j++) {
                double a = (i0 + i) * cell, b = (j0 + j) * cell;
                if (!ReflexMath.inside(window, a, b)) continue;
                double middle = Double.isNaN(ma) ? Double.MAX_VALUE : Math.hypot(a - ma, b - mb) / px;
                c[i][j] = ReflexMath.light(l, distance.at(a, b) / px, middle, RED, GREEN, BLUE);
            }
        }
        for (int i = 0; i + 1 < ni; i++)
            for (int j = 0; j + 1 < nj; j++)
                if ((c[i][j] | c[i + 1][j] | c[i + 1][j + 1] | c[i][j + 1]) != 0)
                    out.add(new Cell((i0 + i) * cell, (j0 + j) * cell, c[i][j], c[i + 1][j], c[i + 1][j + 1], c[i][j + 1]));
    }

    // the digits as thin strokes, right aligned in the lower right corner of the pane
    private static List<Cell> digits(Gl54Reflex r, double[][] window, String text, double px) {
        double uL = r.uLength(), vL = r.vLength(), dp = DIGIT_PIXEL * uL;
        // the pane's a runs to the gun's left, which is the screen's left seen from behind: the text reads along falling a,
        // its last column nearest the pane's right edge (a = 0)
        double start = MARGIN_A * uL + ReflexMath.textWidth(text) * dp, bottom = MARGIN_B * vL;
        List<double[]> strokes = new ArrayList<>();
        for (double[] s : ReflexMath.strokes(text))
            strokes.add(new double[] {start - s[0] * dp, bottom + (ReflexMath.GLYPH_H - s[1]) * dp, start - s[2] * dp, bottom + (ReflexMath.GLYPH_H - s[3]) * dp});
        double out = (LINE.half() + LINE.reach()) * px + px / 2.0;
        List<Cell> cells = new ArrayList<>();
        light(cells, window, px, start - ReflexMath.textWidth(text) * dp - out, bottom - out, start + out, bottom + ReflexMath.GLYPH_H * dp + out, (a, b) -> {
            double d = Double.MAX_VALUE;
            for (double[] s : strokes) d = Math.min(d, ReflexMath.segmentDistance(a, b, s));
            return d;
        }, LINE, Double.NaN, 0);
        return List.copyOf(cells);
    }

    // Where the aim marker sits on the pane (a, b in its metric frame): the pane crossed by the ray from the eye with the hand's
    // slopes (sideways, upward) over a unit of depth; null when the ray is parallel to the pane or crosses it behind the eye.
    // `m` takes the model into the hand's view space.
    public static double @Nullable [] markerAt(Gl54Reflex r, Matrix4fc m, double hx, double hy) {
        Vector3f n = m.transformDirection(new Vector3f((float) r.normal()[0], (float) r.normal()[1], (float) r.normal()[2])).normalize();
        Vector3f dir = new Vector3f((float) hx, (float) hy, -1F);
        float denom = n.dot(dir);
        if (Math.abs(denom) < 1e-9F) return null;
        Vector3f origin = m.transformPosition(new Vector3f((float) r.origin()[0], (float) r.origin()[1], (float) r.origin()[2]), new Vector3f());
        float s = n.dot(origin) / denom;
        if (s <= 0F) return null;
        Vector3f p = new Matrix4f(m).invert().transformPosition(dir.mul(s, new Vector3f()));
        double a = 0, b = 0;
        for (int i = 0; i < 3; i++) {
            double d = p.get(i) - r.origin()[i];
            a += d * r.uAxis()[i];
            b += d * r.vAxis()[i];
        }
        return new double[] {a, b};
    }

    private static Vector3f view(Matrix4fc m, Vector3f v) {
        return m.transformPosition(v);
    }

    private static Vector3f point(Gl54Reflex r, double a, double b) {
        return new Vector3f((float) (r.origin()[0] + a * r.uAxis()[0] + b * r.vAxis()[0]), (float) (r.origin()[1] + a * r.uAxis()[1] + b * r.vAxis()[1]),
                (float) (r.origin()[2] + a * r.uAxis()[2] + b * r.vAxis()[2]));
    }

    // on the pane itself: a lift along its normal would shift the dot on the screen (the eye is not on the normal)
    private void corner(Corner out, double a, double b, int argb) {
        Vector3f v = point(r, a, b);
        out.at(v.x, v.y, v.z, argb);
    }
}
