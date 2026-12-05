package acup.gunfeel;

// collects the vertices a renderer writes (position, texture coordinates), then cuts them into triangles
class TriCapture {
    enum Topology { QUADS, TRIANGLES, TRIANGLE_STRIP, TRIANGLE_FAN, OTHER }
    interface Sink {
        int x();
        int y();
        int z();
        void add(double[] p, float[] uv, MeshTex tex, boolean cull);
        void dropped(MeshTex tex, int a, int b, int c);
    }
    Topology topology;
    MeshTex tex;
    boolean cull;
    private float[] v = new float[5 * 64];
    // each vertex's alpha (0..255; 255 until the renderer gives a colour)
    private int[] alpha = new int[64];
    private int n;

    void vertex(float x, float y, float z) {
        if ((n + 1) * 5 > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
        if (n + 1 > alpha.length) alpha = java.util.Arrays.copyOf(alpha, alpha.length * 2);
        alpha[n] = 255;
        v[n * 5] = x;
        v[n * 5 + 1] = y;
        v[n * 5 + 2] = z;
        n++;
    }

    void uv(float u, float vv) {
        if (n > 0) {
            v[(n - 1) * 5 + 3] = u;
            v[(n - 1) * 5 + 4] = vv;
        }
    }

    void color(int r, int g, int b, int a) {
        if (n > 0) alpha[n - 1] = a & 255;
    }

    void color(int color) {
        if (n > 0) alpha[n - 1] = color >>> 24;
    }

    private void tri(int a, int b, int c, Sink sink) {
        // drawn (almost) clear at every corner: light, not something there (the solar boiler's mirror beams,
        // alpha 1 %): bullets and holes go through it
        if (alpha[a] < MeshPixels.CLEAR && alpha[b] < MeshPixels.CLEAR && alpha[c] < MeshPixels.CLEAR) {
            sink.dropped(tex, alpha[a], alpha[b], alpha[c]);
            return;
        }
        double[] p = new double[9];
        float[] uv = new float[6];
        int[] idx = {a, b, c};
        for (int i = 0; i < 3; i++) {
            int k = idx[i] * 5;
            // in double: int + float adds in float, and a world number past 16 keeps a few bits of the model's
            // own (the same machine came out one step apart on two spots)
            p[i * 3] = sink.x() + (double) v[k];
            p[i * 3 + 1] = sink.y() + (double) v[k + 1];
            p[i * 3 + 2] = sink.z() + (double) v[k + 2];
            uv[i * 2] = v[k + 3];
            uv[i * 2 + 1] = v[k + 4];
        }
        sink.add(p, uv, tex, cull);
        // a machine's clear pixels are its windows: a second triangle, the same, showing only those as glass
        if (tex instanceof MeshPixels.Image<?> img && img.window != null && img.glassIn(uv)) sink.add(p, uv, img.window, cull);
    }

    void finish(Sink sink) {
        switch (topology) {
            case QUADS -> {
                for (int i = 0; i + 3 < n; i += 4) {
                    tri(i, i + 1, i + 2, sink);
                    tri(i, i + 2, i + 3, sink);
                }
            }
            case TRIANGLES -> {
                for (int i = 0; i + 2 < n; i += 3) tri(i, i + 1, i + 2, sink);
            }
            case TRIANGLE_STRIP -> {
                for (int i = 0; i + 2 < n; i++) tri(i, i + 1, i + 2, sink);
            }
            case TRIANGLE_FAN -> {
                for (int i = 1; i + 1 < n; i++) tri(0, i, i + 1, sink);
            }
            default -> {
            }
        }
    }
}


