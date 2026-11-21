package acup.gunfeel;

import org.joml.Vector2f;

// Frozen R3b-1 petal implementation, including its JOML operations.
class ShapeMeshPetalOld extends ShapeMesh {
    private static float px(float r, float a) {
        return (float) Math.sin(a) * r;
    }

    private static float py(float r, float a) {
        return (float) -Math.cos(a) * r;
    }

    private static int segs(float r, float span) {
        return Math.max(2, (int) Math.ceil(Math.abs(span) * Math.max(r, 4) / 2.5F));
    }

    // a donut piece with parallel gaps of `gap` px at its sides and corners rounded by `rad` px; colour by radius
    public void petal(float ox, float oy, float r0, float r1, float a0, float a1, float gap, float rad, int cIn, int cOut) {
        if (a1 - a0 >= Math.PI * 2 - 1e-4) {
            sector(ox, oy, r0, r1, 0, (float) (Math.PI * 2), cIn, cOut);
            return;
        }
        float g1 = (float) Math.asin(Math.min(.9, gap / 2 / r1)), g0 = (float) Math.asin(Math.min(.9, gap / 2 / r0));
        Vector2f A = pt(r1, a0 + g1), B = pt(r1, a1 - g1), C = pt(r0, a1 - g0), D = pt(r0, a0 + g0);
        float side = A.distance(D);
        rad = Math.min(rad, Math.min(side / 2.2F, (a1 - a0 - 2 * g0) * r0 / 2.2F));
        int k = segs(r1, a1 - a0) + 8;
        Vector2f[] out = resample(edge(A, D, B, C, r1, a0 + g1, a1 - g1, rad), k);
        Vector2f[] in = resample(edge(D, A, C, B, r0, a0 + g0, a1 - g0, rad), k);
        float f = feather;
        for (int i = 0; i < k - 1; i++) {
            Vector2f i0 = in[i], i1 = in[i + 1], o0 = out[i], o1 = out[i + 1];
            int ci0 = shade(i0, r0, r1, cIn, cOut), ci1 = shade(i1, r0, r1, cIn, cOut), co0 = shade(o0, r0, r1, cIn, cOut), co1 = shade(o1, r0, r1, cIn, cOut);
            quad(ox + i0.x, oy + i0.y, ci0, ox + o0.x, oy + o0.y, co0, ox + o1.x, oy + o1.y, co1, ox + i1.x, oy + i1.y, ci1);
            // soft rim outside and inside, pushed away from the centre / toward it
            quad(ox + o0.x, oy + o0.y, co0, ox + grow(o0, f).x, oy + grow(o0, f).y, co0 & 0xFFFFFF,
                    ox + grow(o1, f).x, oy + grow(o1, f).y, co1 & 0xFFFFFF, ox + o1.x, oy + o1.y, co1);
            quad(ox + grow(i0, -f).x, oy + grow(i0, -f).y, ci0 & 0xFFFFFF, ox + i0.x, oy + i0.y, ci0,
                    ox + i1.x, oy + i1.y, ci1, ox + grow(i1, -f).x, oy + grow(i1, -f).y, ci1 & 0xFFFFFF);
        }
    }

    private static Vector2f pt(float r, float a) {
        return new Vector2f(px(r, a), py(r, a));
    }

    private static Vector2f grow(Vector2f p, float d) {
        float l = p.length();
        return l < 1e-4F ? p : new Vector2f(p).mul((l + d) / l);
    }

    private static int shade(Vector2f p, float r0, float r1, int c0, int c1) {
        float t = r1 > r0 ? Math.max(0, Math.min(1, (p.length() - r0) / (r1 - r0))) : 0;
        int a = Math.round((c0 >>> 24) + ((c1 >>> 24) - (c0 >>> 24)) * t);
        return a << 24 | mix(c0, c1, t);
    }

    // one long edge of a petal, side to side: corner p (other corner along its side: q), arc at r, corner s (side: u)
    private static java.util.List<Vector2f> edge(Vector2f p, Vector2f q, Vector2f s, Vector2f u, float r, float b0, float b1, float rad) {
        java.util.List<Vector2f> l = new java.util.ArrayList<>();
        float o0 = b0 + rad / r, o1 = b1 - rad / r;
        Vector2f start = toward(p, q, rad), end = toward(s, u, rad), arc0 = pt(r, o0), arc1 = pt(r, o1);
        for (int i = 0; i <= 4; i++) l.add(bez(start, p, arc0, i / 4F));
        int k = Math.max(2, (int) Math.ceil(Math.abs(o1 - o0) * r / 2F));
        for (int i = 1; i < k; i++) l.add(pt(r, o0 + (o1 - o0) * i / k));
        for (int i = 0; i <= 4; i++) l.add(bez(arc1, s, end, i / 4F));
        return l;
    }

    private static Vector2f toward(Vector2f p, Vector2f q, float d) {
        float l = p.distance(q);
        return l < 1e-4F ? new Vector2f(p) : new Vector2f(q).sub(p).mul(d / l).add(p);
    }

    private static Vector2f bez(Vector2f a, Vector2f c, Vector2f b, float t) {
        float u = 1 - t;
        return new Vector2f(u * u * a.x + 2 * u * t * c.x + t * t * b.x, u * u * a.y + 2 * u * t * c.y + t * t * b.y);
    }

    // the polyline as k points evenly spaced along its length
    private static Vector2f[] resample(java.util.List<Vector2f> l, int k) {
        float[] acc = new float[l.size()];
        for (int i = 1; i < l.size(); i++) acc[i] = acc[i - 1] + l.get(i).distance(l.get(i - 1));
        float total = acc[acc.length - 1];
        Vector2f[] out = new Vector2f[k];
        int j = 0;
        for (int i = 0; i < k; i++) {
            float d = total * i / (k - 1);
            while (j < acc.length - 2 && acc[j + 1] < d) j++;
            float seg = acc[j + 1] - acc[j], t = seg < 1e-6F ? 0 : (d - acc[j]) / seg;
            out[i] = new Vector2f(l.get(j)).lerp(l.get(j + 1), Math.max(0, Math.min(1, t)));
        }
        return out;
    }

}

