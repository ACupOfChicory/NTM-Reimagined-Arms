package acup.gunfeel;

import java.util.*;

final class MeshCache<K,P,T> {
    interface Memo<K,P> { Map<K,P> frame(Map<K,P> submitted); }
    interface Memos<K,P> extends java.util.function.Function<Object,Memo<K,P>> {}
    private final Map<Object,Map<K,P>> POSES = new HashMap<>();
    private final Map<Object,Memo<K,P>> STABLE_POSES = new HashMap<>();
    private long posesAt;
    // what each block entity drew, kept a moment: one burst into a machine reads it once
    private final Map<Object,Got<T>> CACHE = new HashMap<>();
    static final long FRESH = 250_000_000L;
    record Got<T>(long at, List<T> tris) {}
    void frame(long frame) {
        if (frame != posesAt) {
            POSES.clear();
            posesAt = frame;
        }
    }
    boolean hasPose(Object pos) { return POSES.containsKey(pos); }
    Map<K,P> pose(Object pos) { return POSES.get(pos); }
    void trimStable() {
        if (STABLE_POSES.size()>512) STABLE_POSES.clear();
    }
    Map<K,P> stable(Object immutable, Map<K,P> submitted, Memos<K,P> memos) {
        return STABLE_POSES.computeIfAbsent(immutable,memos).frame(submitted);
    }
    void pose(Object immutable, Map<K,P> got) { POSES.put(immutable,got); }
    void expire(long now) { CACHE.values().removeIf(g -> now - g.at() > 8 * FRESH); }
    Got<T> get(Object pos) { return CACHE.get(pos); }
    void put(Object immutable, Got<T> got) { CACHE.put(immutable,got); }
    void clear() {
        CACHE.clear();
        POSES.clear(); STABLE_POSES.clear(); posesAt=0;
    }
}

