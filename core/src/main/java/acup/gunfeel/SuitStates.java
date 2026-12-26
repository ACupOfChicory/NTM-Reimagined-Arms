package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What a hit leaves on the set a player wears, on the server: the electric shock (ShockMark: no abilities for a while)
 * and the hold on the DNS suit's flight. By the player's id, on the server's thread alone; the player's own client is
 * told the ticks, for it is the client that flies.
 */
final class SuitStates {
    private SuitStates() {
    }

    /** ticks a hit holds the flight down */
    static final int HOLD_TICKS = 100;
    /** the fastest held flight, blocks a tick: 10 a second */
    static final double HELD_SPEED = 0.5;
    /** what a tick of the DNS suit's flight costs its plate, HE */
    static final long FLIGHT_COST = 20_000;
    /** a stream of hits tells the client no more often than this many ticks: the hold is that much uneven */
    private static final int AGAIN = 10;

    private static final Map<UUID, ShockMark> SHOCKS = new HashMap<>();
    private static final Map<UUID, Long> HOLDS = new HashMap<>();

    /** an electric hit on a worn set at {@code now}; false: it does not take, the last one is too near */
    static boolean shock(UUID player, HurtNumbers n, long now) {
        return SHOCKS.computeIfAbsent(player, k -> new ShockMark()).hit(n, now);
    }

    static boolean shocked(UUID player, long now) {
        if (SHOCKS.isEmpty()) return false;
        ShockMark mark = SHOCKS.get(player);
        return mark != null && mark.on(now);
    }

    /** a hit on one in the air at {@code now}; false: held already, for all but a few ticks as long */
    static boolean hold(UUID player, long now) {
        Long since = HOLDS.get(player);
        if (since != null && now >= since && now - since < AGAIN) return false;
        HOLDS.put(player, now);
        return true;
    }

    static boolean held(UUID player, long now) {
        if (HOLDS.isEmpty()) return false;
        Long since = HOLDS.get(player);
        return since != null && now >= since && now - since < HOLD_TICKS;
    }

    /** a new body wears nothing of the old one's */
    static void forget(UUID player) {
        SHOCKS.remove(player);
        HOLDS.remove(player);
    }

    static void clear() {
        SHOCKS.clear();
        HOLDS.clear();
    }

    /** what to multiply a held flight's motion of {@code speed} blocks a tick by */
    static double held(double speed) {
        return speed > HELD_SPEED ? HELD_SPEED / speed : 1;
    }

    /**
     * One player's held flight as the server sees it go: the client flies by itself, and one that does not heed the hold
     * is found by the way it makes. A second's way is asked at once, half as much again allowed: a slow connection
     * brings several ticks' moves in one.
     */
    static final class Watch {
        static final int TICKS = 20;
        static final double MOST = HELD_SPEED * TICKS * 1.5;
        /** a longer way in one tick is a teleport */
        static final double JUMP = 8;

        private int ticks;
        private double way, x, y, z;

        /** a tick of held flight that ended here; true: too far, go back to where {@link #x()} says */
        boolean tick(double nx, double ny, double nz) {
            if (ticks++ == 0) {
                from(nx, ny, nz);
                return false;
            }
            double dx = nx - lastX, dy = ny - lastY, dz = nz - lastZ, step = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (step > JUMP) {
                ticks = 1;
                from(nx, ny, nz);
                return false;
            }
            way += step;
            last(nx, ny, nz);
            if (way > MOST) {
                ticks = 0;
                return true;
            }
            if (ticks > TICKS) {
                ticks = 1;
                from(nx, ny, nz);
            }
            return false;
        }

        private double lastX, lastY, lastZ;

        private void from(double nx, double ny, double nz) {
            x = nx;
            y = ny;
            z = nz;
            way = 0;
            last(nx, ny, nz);
        }

        private void last(double nx, double ny, double nz) {
            lastX = nx;
            lastY = ny;
            lastZ = nz;
        }

        double x() {
            return x;
        }

        double y() {
            return y;
        }

        double z() {
            return z;
        }
    }
}
