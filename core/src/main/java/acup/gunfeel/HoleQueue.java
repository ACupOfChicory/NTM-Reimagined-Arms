package acup.gunfeel;

import java.util.ArrayDeque;

/**
 * Holes waiting to be made: a burst's holes (a shotgun, explosive rounds into a scaffold) are made over the next
 * frames, as many as fit in BUDGET_NS a frame (at least one), instead of all in the frame they were hit. A fragment
 * grenade's holes wait in a queue of their own, made first. Q a bullet's hole, F a fragment's; making one is the
 * game's (Staff).
 */
public final class HoleQueue<L, Q, F> {
    public static final long BUDGET_NS = 3_000_000L;
    /** a flood of bursts (a stand, a crowd) does not pile up holes the budget cannot make for minutes */
    public static final int FRAGMENTS_MAX = 240;

    public interface Staff<L, Q, F> {
        long nanos();
        /** bullet holes are on (Config.bulletHoles) */
        boolean holes();
        L level(Q pending);
        L fragmentLevel(F fragment);
        boolean fx(F fragment);
        /** the hole, and its log and effects */
        void make(Q pending);
        /** a fragment's hole */
        void makeFragment(F fragment);
        /** a fragment hit's particles and sound */
        void fragmentFx(F fragment);
    }

    private final Staff<L, Q, F> w;
    final ArrayDeque<Q> pending = new ArrayDeque<>();
    private final ArrayDeque<F> fragments = new ArrayDeque<>();

    public HoleQueue(Staff<L, Q, F> staff) {
        this.w = staff;
    }

    public void add(Q p) {
        pending.addLast(p);
    }

    public int pending() {
        return pending.size();
    }

    public void clear() {
        pending.clear();
    }

    /** a fragment hit is taken: there is room, and holes are on or it has its effects */
    public boolean takes(boolean fx) {
        return fragments.size() < FRAGMENTS_MAX && (w.holes() || fx);
    }

    public void addFragment(F f) {
        fragments.addLast(f);
    }

    public int fragments() {
        return fragments.size();
    }

    public void clearFragments() {
        fragments.clear();
    }

    /** this frame's holes in `now` (the level shown): the fragments' first, then the bullets', within the budget */
    public void make(L now) {
        long from = w.nanos();
        int made = 0;
        makeFragments(from, now);
        while (!pending.isEmpty() && (made == 0 || w.nanos() - from < BUDGET_NS)) {
            Q p = pending.pollFirst();
            if (w.level(p) != now || !w.holes()) continue;
            w.make(p);
            made++;
        }
    }

    private void makeFragments(long from, L now) {
        int made = 0;
        while (!fragments.isEmpty() && (made == 0 || w.nanos() - from < BUDGET_NS)) {
            F f = fragments.pollFirst();
            if (w.fragmentLevel(f) != now) continue;
            if (w.holes()) w.makeFragment(f);
            if (w.fx(f)) w.fragmentFx(f);
            made++;
        }
    }
}
