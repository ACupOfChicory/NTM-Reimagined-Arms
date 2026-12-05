package acup.gunfeel;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Consumer;

// NTM's lasers go through glass as through air.
final class LaserSteps<L,C,V,H> {
    interface Access<L,C,V,H> {
        C field(String owner, String name);
        boolean throughGlass(C round);
        Consumer<H> told(L level, Consumer<H> passed);
        H clip(L level, V from, V to, Consumer<H> passed);
        H clip(L level, V from, V to);
        boolean block(H hit);
        boolean glass(L level, H hit);
        V subtractNormalize(V to, V from);
        double distanceSqr(V from, V to);
        H exit(L level, H hit, V dir);
        V location(H hit);
        V addScaled(V at, V dir, double scale);
        H miss(V to, H hit);
    }
    private final Access<L,C,V,H> a;
    LaserSteps(Access<L,C,V,H> access) { a = access; }

    private volatile Set<C> lasers;
    // looks that found some fields but not all: kept after this many (an NTM without one of them), till then asked again
    // (asked while NTM was still making its configs)
    private static final int TRIES = 64;
    private volatile int tries;

    Set<C> lasers(String[][] fields) {
        Set<C> s = lasers;
        if (s != null) return s;
        Set<C> out = Collections.newSetFromMap(new IdentityHashMap<>());
        int all = 0;
        for (String[] row : fields) for (int i = 1; i < row.length; i++) {
            all++;
            C c = a.field(row[0], row[i]);
            if (c != null) out.add(c);
        }
        if (out.size() == all || !out.isEmpty() && ++tries >= TRIES) lasers = out;
        return out;
    }

    // the most glass a shot goes through in one look (BeamServer.STEPS)
    static final int STEPS = 64;

    // the first block that stops a shot of `round` going from `from` to `to` (PassableClip.clip, `passed` told of the
    // blocks it flies through); a laser goes on through the glass on its way, the glass not told of
    H clip(L level, C round, V from, V to, Consumer<H> passed) {
        if (!a.throughGlass(round)) return a.clip(level, from, to, passed);
        Consumer<H> told = a.told(level, passed);
        V dir = a.subtractNormalize(to, from), at = from;
        double len = a.distanceSqr(from, to);
        for (int i = 0; i < STEPS; i++) {
            H hit = a.clip(level, at, to, told);
            if (!a.block(hit) || !a.glass(level, hit)) return hit;
            at = past(level, hit, dir);
            if (a.distanceSqr(at, from) >= len) return a.miss(to, hit);
        }
        return a.clip(level, at, to);
    }

    // just past the block it hit, going along `dir` (unit): out of its shape, else a little on
    V past(L level, H hit, V dir) {
        H out = a.exit(level, hit, dir);
        V p = out != null ? a.location(out) : a.addScaled(a.location(hit), dir, 0.05);
        return a.addScaled(p, dir, 1e-3);
    }
}
