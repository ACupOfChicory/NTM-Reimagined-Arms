package acup.ntmarms.host;

import java.util.ArrayList;
import java.util.List;

/**
 * Hurts without the game, for core's tests: a hurt is a {@link Hurt} (which questions it answers yes, its direct
 * entity's kind, NTM's category, its type's name: each may be null), each call noted in {@link #calls} in order.
 */
public final class FakeHurts implements Hurts {
    /** a hurt: {@code yes} the bits (1 << question) {@link Hurts#is} answers true */
    public record Hurt(int yes, int directKind, String category, String typeName) {
        // each source is its own, as the game's
        @Override
        public boolean equals(Object o) {
            return this == o;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(this);
        }
    }

    public final List<String> calls = new ArrayList<>();

    @Override
    public boolean is(Object hurt, int what) {
        calls.add("is " + what);
        return (((Hurt) hurt).yes() & 1 << what) != 0;
    }

    @Override
    public int directKind(Object hurt) {
        calls.add("directKind");
        return ((Hurt) hurt).directKind();
    }

    @Override
    public String ntmCategory(Object hurt) {
        calls.add("ntmCategory");
        return ((Hurt) hurt).category();
    }

    @Override
    public String typeName(Object hurt) {
        calls.add("typeName");
        return ((Hurt) hurt).typeName();
    }

    @Override public Body direct(Object hurt) { calls.add("direct"); return null; }
    @Override public Body cause(Object hurt) { calls.add("cause"); return null; }
    @Override public boolean ntmExplosion(Object hurt) { calls.add("ntmExplosion"); return false; }
}
