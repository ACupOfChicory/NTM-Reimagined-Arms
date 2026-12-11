package acup.gunfeel;

// Flat vector shapes as quads with a colour per corner, into a list of vertices (x, y, argb) and the box round them;
// the version draws the list (26.2: GuiShapes, by the GUI's own colour pipeline). Angles: 0 = up, clockwise, radians.
// Edges along circles get a one-pixel alpha fade against stair steps.
public class ShapeMesh {
    float[] xy = new float[256];
    int[] col = new int[128];
    int n; // vertices
    float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
    public float feather = 0.5F; // GUI px of the soft edge

    public void reset() {
        n = 0;
        minX = minY = Float.MAX_VALUE;
        maxX = maxY = -Float.MAX_VALUE;
        feather = 0.5F;
    }

    private void vertex(float x, float y, int c) {
        if (n * 2 + 2 > xy.length) {
            xy = java.util.Arrays.copyOf(xy, xy.length * 2);
            col = java.util.Arrays.copyOf(col, col.length * 2);
        }
        xy[n * 2] = x;
        xy[n * 2 + 1] = y;
        col[n++] = c;
        if (x < minX) minX = x;
        if (y < minY) minY = y;
        if (x > maxX) maxX = x;
        if (y > maxY) maxY = y;
    }

    public void quad(float x0, float y0, int c0, float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3) {
        if ((c0 | c1 | c2 | c3) >>> 24 == 0) return;
        // the GUI pipeline culls back faces: keep the winding that line() has (it shows), turn the others round
        float area = (x0 * y1 - x1 * y0) + (x1 * y2 - x2 * y1) + (x2 * y3 - x3 * y2) + (x3 * y0 - x0 * y3);
        if (area > 0) {
            vertex(x3, y3, c3);
            vertex(x2, y2, c2);
            vertex(x1, y1, c1);
            vertex(x0, y0, c0);
            return;
        }
        vertex(x0, y0, c0);
        vertex(x1, y1, c1);
        vertex(x2, y2, c2);
        vertex(x3, y3, c3);
    }

    public static int argb(int rgb, float alpha) {
        int a = Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        return a << 24 | rgb & 0xFFFFFF;
    }

    public static int alpha(int argb, float mul) {
        return argb(argb, (argb >>> 24) / 255F * mul);
    }

    public static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }

    private static float px(float r, float a) {
        return (float) Math.sin(a) * r;
    }

    private static float py(float r, float a) {
        return (float) -Math.cos(a) * r;
    }

    private static int segs(float r, float span) {
        return Math.max(2, (int) Math.ceil(Math.abs(span) * Math.max(r, 4) / 2.5F));
    }

    // an annular sector (a full ring for span >= 2 pi); colour goes from cIn at r0 to cOut at r1
    public void sector(float ox, float oy, float r0, float r1, float a0, float a1, int cIn, int cOut) {
        int k = segs(r1, a1 - a0);
        float f = feather;
        for (int i = 0; i < k; i++) {
            float b0 = a0 + (a1 - a0) * i / k, b1 = a0 + (a1 - a0) * (i + 1) / k;
            band(ox, oy, r0, r1, b0, b1, cIn, cOut);
            band(ox, oy, r1, r1 + f, b0, b1, cOut, cOut & 0xFFFFFF);
            if (r0 > f) band(ox, oy, r0 - f, r0, b0, b1, cIn & 0xFFFFFF, cIn);
        }
    }

    public void ring(float ox, float oy, float r0, float r1, int cIn, int cOut) {
        sector(ox, oy, r0, r1, 0, (float) (Math.PI * 2), cIn, cOut);
    }

    private void band(float ox, float oy, float r0, float r1, float b0, float b1, int c0, int c1) {
        quad(ox + px(r0, b0), oy + py(r0, b0), c0, ox + px(r1, b0), oy + py(r1, b0), c1,
                ox + px(r1, b1), oy + py(r1, b1), c1, ox + px(r0, b1), oy + py(r0, b1), c0);
    }

    // a filled circle, colour cMid at the centre to cEdge at the rim
    public void disc(float x, float y, float r, int cMid, int cEdge) {
        int k = segs(r, (float) (Math.PI * 2));
        for (int i = 0; i < k; i++) {
            float b0 = (float) (Math.PI * 2 * i / k), b1 = (float) (Math.PI * 2 * (i + 1) / k);
            quad(x, y, cMid, x + px(r, b0), y + py(r, b0), cEdge, x + px(r, b1), y + py(r, b1), cEdge, x, y, cMid);
            band(x, y, r, r + feather, b0, b1, cEdge, cEdge & 0xFFFFFF);
        }
    }

    // a straight line w wide
    public void line(float x0, float y0, float x1, float y1, float w, int c) {
        float dx = x1 - x0, dy = y1 - y0, l = (float) Math.sqrt(dx * dx + dy * dy);
        if (l < 1e-4F) return;
        float nx = -dy / l * w / 2, ny = dx / l * w / 2;
        quad(x0 + nx, y0 + ny, c, x1 + nx, y1 + ny, c, x1 - nx, y1 - ny, c, x0 - nx, y0 - ny, c);
    }

    public void radial(float a, float r0, float r1, float w, int c) {
        line(px(r0, a), py(r0, a), px(r1, a), py(r1, a), w, c);
    }

    // Scratch storage is allocated on first use; capacities only grow, while edgeSize starts afresh for every edge.
    private static final float[] NONE = new float[0];
    private float[] petalEdge = NONE, petalAcc = NONE;
    private float[] petalOut = NONE, petalIn = NONE;
    private int edgeSize;

    // a donut piece with parallel gaps of `gap` px at its sides and corners rounded by `rad` px; colour by radius
    public void petal(float ox, float oy, float r0, float r1, float a0, float a1, float gap, float rad, int cIn, int cOut) {
        if (a1 - a0 >= Math.PI * 2 - 1e-4) {
            sector(ox, oy, r0, r1, 0, (float) (Math.PI * 2), cIn, cOut);
            return;
        }
        float g1 = (float) Math.asin(Math.min(.9, gap / 2 / r1)), g0 = (float) Math.asin(Math.min(.9, gap / 2 / r0));
        float ax = px(r1, a0 + g1), ay = py(r1, a0 + g1), bx = px(r1, a1 - g1), by = py(r1, a1 - g1);
        float cx = px(r0, a1 - g0), cy = py(r0, a1 - g0), dx = px(r0, a0 + g0), dy = py(r0, a0 + g0);
        float side = distance(ax, ay, dx, dy);
        rad = Math.min(rad, Math.min(side / 2.2F, (a1 - a0 - 2 * g0) * r0 / 2.2F));
        int k = segs(r1, a1 - a0) + 8;
        if (k * 2 > petalOut.length) {
            int capacity = Math.max(k * 2, petalOut.length * 2);
            petalOut = new float[capacity];
            petalIn = new float[capacity];
        }
        edge(ax, ay, dx, dy, bx, by, cx, cy, r1, a0 + g1, a1 - g1, rad);
        resample(petalOut, k);
        edge(dx, dy, ax, ay, cx, cy, bx, by, r0, a0 + g0, a1 - g0, rad);
        resample(petalIn, k);
        float f = feather;
        for (int i = 0; i < k - 1; i++) {
            int at = i * 2;
            float i0x = petalIn[at], i0y = petalIn[at + 1], i1x = petalIn[at + 2], i1y = petalIn[at + 3];
            float o0x = petalOut[at], o0y = petalOut[at + 1], o1x = petalOut[at + 2], o1y = petalOut[at + 3];
            int ci0 = shade(i0x, i0y, r0, r1, cIn, cOut), ci1 = shade(i1x, i1y, r0, r1, cIn, cOut);
            int co0 = shade(o0x, o0y, r0, r1, cIn, cOut), co1 = shade(o1x, o1y, r0, r1, cIn, cOut);
            quad(ox + i0x, oy + i0y, ci0, ox + o0x, oy + o0y, co0, ox + o1x, oy + o1y, co1, ox + i1x, oy + i1y, ci1);
            // JOML 1.10.8 length: float squares/sum, double sqrt, then float. Its lerp below does not use FMA.
            float lo0 = length(o0x, o0y), lo1 = length(o1x, o1y), li0 = length(i0x, i0y), li1 = length(i1x, i1y);
            quad(ox + o0x, oy + o0y, co0, ox + grow(o0x, lo0, f), oy + grow(o0y, lo0, f), co0 & 0xFFFFFF,
                    ox + grow(o1x, lo1, f), oy + grow(o1y, lo1, f), co1 & 0xFFFFFF, ox + o1x, oy + o1y, co1);
            quad(ox + grow(i0x, li0, -f), oy + grow(i0y, li0, -f), ci0 & 0xFFFFFF, ox + i0x, oy + i0y, ci0,
                    ox + i1x, oy + i1y, ci1, ox + grow(i1x, li1, -f), oy + grow(i1y, li1, -f), ci1 & 0xFFFFFF);
        }
    }

    private static float length(float x, float y) {
        return (float) Math.sqrt(x * x + y * y);
    }

    private static float distance(float ax, float ay, float bx, float by) {
        float dx = ax - bx, dy = ay - by;
        return length(dx, dy);
    }

    private static float grow(float p, float l, float d) {
        return l < 1e-4F ? p : p * ((l + d) / l);
    }

    private static int shade(float x, float y, float r0, float r1, int c0, int c1) {
        float t = r1 > r0 ? Math.max(0, Math.min(1, (length(x, y) - r0) / (r1 - r0))) : 0;
        int a = Math.round((c0 >>> 24) + ((c1 >>> 24) - (c0 >>> 24)) * t);
        return a << 24 | mix(c0, c1, t);
    }

    // one long edge of a petal, side to side: corner p (other corner along its side: q), arc at r, corner s (side: u)
    private void edge(float px, float py, float qx, float qy, float sx, float sy, float ux, float uy,
                      float r, float b0, float b1, float rad) {
        edgeSize = 0;
        float o0 = b0 + rad / r, o1 = b1 - rad / r;
        float lp = distance(px, py, qx, qy), ls = distance(sx, sy, ux, uy);
        float startX = toward(px, qx, rad, lp), startY = toward(py, qy, rad, lp);
        float endX = toward(sx, ux, rad, ls), endY = toward(sy, uy, rad, ls);
        float arc0x = px(r, o0), arc0y = py(r, o0), arc1x = px(r, o1), arc1y = py(r, o1);
        int k = Math.max(2, (int) Math.ceil(Math.abs(o1 - o0) * r / 2F));
        int size = edgeSize + k + 9;
        if (size * 2 > petalEdge.length) {
            int capacity = Math.max(size * 2, petalEdge.length * 2);
            petalEdge = java.util.Arrays.copyOf(petalEdge, capacity);
            petalAcc = new float[capacity / 2];
        }
        for (int i = 0; i <= 4; i++) addEdge(bez(startX, px, arc0x, i / 4F), bez(startY, py, arc0y, i / 4F));
        for (int i = 1; i < k; i++) {
            float a = o0 + (o1 - o0) * i / k;
            addEdge(px(r, a), py(r, a));
        }
        for (int i = 0; i <= 4; i++) addEdge(bez(arc1x, sx, endX, i / 4F), bez(arc1y, sy, endY, i / 4F));
    }

    private void addEdge(float x, float y) {
        petalEdge[edgeSize * 2] = x;
        petalEdge[edgeSize * 2 + 1] = y;
        edgeSize++;
    }

    private static float toward(float p, float q, float d, float l) {
        return l < 1e-4F ? p : (q - p) * (d / l) + p;
    }

    private static float bez(float a, float c, float b, float t) {
        float u = 1 - t;
        return u * u * a + 2 * u * t * c + t * t * b;
    }

    // the polyline as k points evenly spaced along its length; ignore the unused tail of each scratch array
    private void resample(float[] out, int k) {
        petalAcc[0] = 0;
        for (int i = 1; i < edgeSize; i++) {
            int at = i * 2;
            petalAcc[i] = petalAcc[i - 1] + distance(petalEdge[at], petalEdge[at + 1], petalEdge[at - 2], petalEdge[at - 1]);
        }
        float total = petalAcc[edgeSize - 1];
        int j = 0;
        for (int i = 0; i < k; i++) {
            float d = total * i / (k - 1);
            while (j < edgeSize - 2 && petalAcc[j + 1] < d) j++;
            float seg = petalAcc[j + 1] - petalAcc[j], t = seg < 1e-6F ? 0 : (d - petalAcc[j]) / seg;
            t = Math.max(0, Math.min(1, t));
            int at = j * 2;
            out[i * 2] = petalEdge[at] + (petalEdge[at + 2] - petalEdge[at]) * t;
            out[i * 2 + 1] = petalEdge[at + 1] + (petalEdge[at + 3] - petalEdge[at + 1]) * t;
        }
    }

    // black-and-colour hazard stripes in the band r0..r1 of the sector a0..a1, leaning, sliding along the circle by `shift` px
    public void hazard(float ox, float oy, float r0, float r1, float a0, float a1, int bg, int fg, float shift) {
        sector(ox, oy, r0, r1, a0, a1, bg, bg);
        float rm = (r0 + r1) / 2, pitch = 6, lean = 3;
        float da = pitch / rm, w = da / 2, l = lean / rm;
        float start = a0 - da * 2 + (float) ((shift / rm) % da + da) % da;
        for (float s = start; s < a1 + da; s += da) {
            // stripe: inner edge s..s+w, outer edge shifted by the lean
            float i0 = Math.max(a0, s), i1 = Math.min(a1, s + w), q0 = Math.max(a0, s + l), q1 = Math.min(a1, s + w + l);
            if (i1 <= i0 && q1 <= q0) continue;
            if (i1 < i0) i1 = i0 = Math.min(Math.max(s, a0), a1);
            if (q1 < q0) q1 = q0 = Math.min(Math.max(s + l, a0), a1);
            quad(ox + px(r0, i0), oy + py(r0, i0), fg, ox + px(r1, q0), oy + py(r1, q0), fg,
                    ox + px(r1, q1), oy + py(r1, q1), fg, ox + px(r0, i1), oy + py(r0, i1), fg);
        }
    }

    /**
     * The GUI rectangle the shapes cover under a 2D pose (the m00 to m21 of JOML's Matrix3x2f): x, y, width and height
     * into out, all 0 with no shapes. Each corner as JOML 1.10.8's transformPosition: two multiplications, addition,
     * addition (no FMA).
     */
    public void cover(float m00, float m01, float m10, float m11, float m20, float m21, int[] out) {
        int x = 0, y = 0, w = 0, h = 0;
        if (n != 0) {
            float ax = m00 * minX + m10 * minY + m20, ay = m01 * minX + m11 * minY + m21;
            float bx = m00 * maxX + m10 * maxY + m20, by = m01 * maxX + m11 * maxY + m21;
            float cx = m00 * minX + m10 * maxY + m20, cy = m01 * minX + m11 * maxY + m21;
            float dx = m00 * maxX + m10 * minY + m20, dy = m01 * maxX + m11 * minY + m21;
            float x0 = Math.min(Math.min(ax, bx), Math.min(cx, dx)), y0 = Math.min(Math.min(ay, by), Math.min(cy, dy));
            float x1 = Math.max(Math.max(ax, bx), Math.max(cx, dx)), y1 = Math.max(Math.max(ay, by), Math.max(cy, dy));
            x = (int) Math.floor(x0);
            y = (int) Math.floor(y0);
            w = (int) Math.ceil(x1 - x0) + 1;
            h = (int) Math.ceil(y1 - y0) + 1;
        }
        out[0] = x;
        out[1] = y;
        out[2] = w;
        out[3] = h;
    }
}
