package acup.gunfeel;

import java.util.*;

// custom geometry drawn straight onto an atlas: the sprite under (u, v)
class AtlasGrid<S> implements MeshTex {
    private final List<S>[] grid;
    private static final int G = 32;

    private final Access<S> access;
    interface Access<S> {
        float u0(S sprite);
        float u1(S sprite);
        float v0(S sprite);
        float v1(S sprite);
        boolean opaque(S sprite, float u, float v);
        int color(S sprite, float u, float v);
    }
    interface Source<S> extends Access<S> {
        void open(Object source) throws Exception;
        Iterable<S> sprites(Object source) throws Exception;
    }

    @SuppressWarnings("unchecked")
    AtlasGrid(Iterable<S> sprites, Access<S> access) {
        this.access = access;
        grid = new List[G * G];
        layout(sprites);
    }
    @SuppressWarnings("unchecked")
    AtlasGrid(Object source, Source<S> access) throws Exception {
        access.open(source);
        this.access = access;
        grid = new List[G * G];
        layout(access.sprites(source));
    }
    private void layout(Iterable<S> sprites) {
        for (S sp : sprites) {
            int x0 = cell(access.u0(sp)), x1 = cell(access.u1(sp)), y0 = cell(access.v0(sp)), y1 = cell(access.v1(sp));
            for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
                if (grid[y * G + x] == null) grid[y * G + x] = new ArrayList<>();
                grid[y * G + x].add(sp);
            }
        }
    }

    static int cell(float f) {
        return Math.clamp((int) (f * G), 0, G - 1);
    }

    /** the sprite whose place on the atlas holds (u, v), or null */
    S at(float u, float v) {
        List<S> l = grid[cell(v) * G + cell(u)];
        if (l != null) for (S sp : l) {
            if (u >= access.u0(sp) && u <= access.u1(sp) && v >= access.v0(sp) && v <= access.v1(sp)) return sp;
        }
        return null;
    }

    public boolean opaque(float u, float v) {
        List<S> l = grid[cell(v) * G + cell(u)];
        if (l != null) for (S sp : l) {
            if (u >= access.u0(sp) && u <= access.u1(sp) && v >= access.v0(sp) && v <= access.v1(sp)) return access.opaque(sp, u, v);
        }
        return true;
    }

    public int color(float u, float v) {
        List<S> l = grid[cell(v) * G + cell(u)];
        if (l != null) for (S sp : l) {
            if (u >= access.u0(sp) && u <= access.u1(sp) && v >= access.v0(sp) && v <= access.v1(sp)) return access.color(sp, u, v);
        }
        return 0;
    }

    public boolean seeThrough() {
        return true;
    }
}
