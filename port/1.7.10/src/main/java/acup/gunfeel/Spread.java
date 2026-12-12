package acup.gunfeel;

import java.util.function.Supplier;

// STUB of the server part's Spread (26.2: the spread by the shooter's state): only what the dynamic crosshair calls. Its
// spread goes with NTM's own until Lego.calcSpread is hooked by that part.
public final class Spread {
    private static final ThreadLocal<Boolean> QUERY = ThreadLocal.withInitial(() -> false);

    private Spread() {
    }

    /** {@code spread} worked out as a query, not a shot: the test log leaves it out */
    public static float quietly(Supplier<Float> spread) {
        boolean was = QUERY.get();
        QUERY.set(true);
        try {
            return spread.get();
        } finally {
            QUERY.set(was);
        }
    }
}
