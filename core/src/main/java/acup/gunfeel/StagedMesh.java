package acup.gunfeel;

import java.util.*;

// A block entity's drawing taken a piece at a time (MeshShapes, no frame given more than its budget). On the game's
// thread only what reads the world or the game's textures: the renderer's state taken from the block entity
// (stage), the textures it draws with looked up one a piece (resolve), the parts that pose a shared model one a
// piece (emit). The renderer's submit, which reads only that state (submit), the files of its textures, and the
// rest of its parts made into triangles (prepare) go on the worker.
abstract class StagedMesh<R,Y,L,I,P,T extends MeshTex,TR> {
    interface Pieces<R,Y,L,I,P,T,TR> extends java.util.function.Function<L,T> {
        default long nanos() { return System.nanoTime(); }
        R submitInto();
        Iterable<Y> types(R rec);
        L textureOf(Y type);
        boolean glass(L loc);
        Map<L,T> textures();
        Object present(L loc) throws Exception;
        boolean atlas(Object texture);
        T atlasTex(Object texture) throws Exception;
        boolean dynamic(Object texture);
        I pixels(Object texture);
        T read(L loc);
        default T apply(L loc) { return read(loc); }
        T image(I pixels) throws Exception;
        T opaque();
        List<P> parts(R rec);
        boolean shared(R rec, int index);
        void emit(P part, List<TR> out);
        void fail(Throwable t);
        void cost(long extract, long submit, int textures, long prepare, int here, long longest);
    }
    static String describeCost(long extract, long submit, int textures, long prepare, int here, long longest) {
        return String.format(java.util.Locale.ROOT, "extract %.2f, submit %.2f (worker), %d textures, prepare %.2f (worker), %d parts here, longest %.2f ms",
                extract / 1e6, submit / 1e6, textures, prepare / 1e6, here, longest / 1e6);
    }
    protected Pieces<R,Y,L,I,P,T,TR> pieces;
    private R rec;
    private final List<L> locs = new ArrayList<>();
    private final List<L> toRead = new ArrayList<>();
    private final Map<L, I> toCopy = new HashMap<>();
    private final List<P> here = new ArrayList<>();
    private final List<TR> out = new ArrayList<>();
    private int resolved, part;
    private volatile boolean failed;
    private long submitNanos, prepareNanos, longestHere;
    protected long extractNanos;

    // on the worker: the renderer's submit into a recorder, the textures it names
    public void submit() {
        long t0 = pieces.nanos();
        rec = pieces.submitInto();
        if (rec == null) failed = true;
        else for (Y type : pieces.types(rec)) {
            L loc = pieces.textureOf(type);
            if (loc == null || pieces.glass(loc) || pieces.textures().containsKey(loc) || locs.contains(loc)) continue;
            locs.add(loc);
        }
        submitNanos = pieces.nanos() - t0;
    }

    // on the game's thread: one texture looked up (an atlas, a texture drawn into, or a file to read); true: all are
    public boolean resolve() {
        if (failed || resolved >= locs.size()) return true;
        L loc = locs.get(resolved++);
        try {
            Object t = pieces.present(loc);
            if (pieces.atlas(t)) pieces.textures().putIfAbsent(loc, pieces.atlasTex(t));
            else if (pieces.dynamic(t) && pieces.pixels(t) != null) toCopy.put(loc, pieces.pixels(t));
            else toRead.add(loc);
        } catch (Exception e) {
            toRead.add(loc);
        }
        return resolved >= locs.size();
    }

    // on the worker: the textures read, the parts that pose nothing shared made into triangles
    public void prepare() {
        if (failed) return;
        long t0 = pieces.nanos();
        for (L loc : toRead) pieces.textures().computeIfAbsent(loc, pieces);
        for (var e : toCopy.entrySet()) pieces.textures().computeIfAbsent(e.getKey(), k -> {
            try {
                return pieces.image(e.getValue());
            } catch (Exception x) {
                return pieces.opaque();
            }
        });
        try {
            for (int i = 0; i < pieces.parts(rec).size(); i++) {
                if (pieces.shared(rec, i)) here.add(pieces.parts(rec).get(i));
                else pieces.emit(pieces.parts(rec).get(i), out);
            }
        } catch (Throwable t) {
            fail(t);
        }
        prepareNanos = pieces.nanos() - t0;
    }

    // on the game's thread: one part that poses a shared model made into triangles; true: all are
    public boolean emit() {
        if (failed || part >= here.size()) return done();
        try {
            long t0 = pieces.nanos();
            pieces.emit(here.get(part++), out);
            longestHere = Math.max(longestHere, pieces.nanos() - t0);
        } catch (Throwable t) {
            fail(t);
            return done();
        }
        return part >= here.size() && done();
    }

    private boolean done() {
        pieces.cost(extractNanos, submitNanos, locs.size(), prepareNanos, here.size(), longestHere);
        return true;
    }

    private void fail(Throwable t) {
        pieces.fail(t);
        failed = true;
        synchronized (out) {
            out.clear();
        }
    }

    public List<TR> tris() {
        return failed ? List.of() : out;
    }
}


