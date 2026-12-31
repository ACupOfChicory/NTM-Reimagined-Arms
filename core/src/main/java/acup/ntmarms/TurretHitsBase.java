package acup.ntmarms;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

/**
 * What a hit is to a turret with health (TurretHealth), as the version asks it: which blocks have any, what of a round and
 * of a blow comes to one, and that a shot through several of its cells is one hit.
 */
class TurretHitsBase {
    TurretHitsBase() {
    }

    /** the block {@code path} of the mod {@code from} is a turret of the table's names */
    static boolean named(String from, String path) {
        return from.equals("hbm") && path.startsWith("turret_") && TurretNames.known(path);
    }

    /** what the turret {@code name} stands, in NTM's damage; 0: it has no health, now or at all */
    static double whole(@Nullable String name) {
        return name == null || !HurtDoorBase.on() ? 0 : TurretHealth.whole(HurtNumbers.get(), name);
    }

    // the last shot that went into each turret and through its plate: its other cells are the same hit
    private record Through(int shot, long tick) {
    }

    private static final Map<Object, Through> THROUGH = Collections.synchronizedMap(new WeakHashMap<>());

    /** the shot {@code id} has gone through {@code turret}'s plate this tick already */
    static boolean wentThrough(Object turret, int id, long now) {
        Through before = THROUGH.get(turret);
        return before != null && before.shot == id && before.tick == now;
    }

    /** the shot {@code id} goes through a cell of {@code turret}'s plate; false: through another one before, a hit counted already */
    static boolean goesThrough(Object turret, int id, long now) {
        Through through = new Through(id, now);
        return !through.equals(THROUGH.put(turret, through));
    }

    /** what a round of {@code damage} itself brings where it stops: one that goes off ({@code bursts}) its blast alone, a HEAT its jet as well */
    static double direct(double damage, boolean bursts, boolean heat) {
        return !bursts ? damage : heat ? damage * TurretHealth.JET : 0;
    }

    /** a blow of {@code damage} as the game counts it at a creature: one struck too soon is weak; {@code swing}: the share of the hand's rest that is over */
    static double blow(double damage, double swing) {
        return damage * (0.2 + 0.8 * swing * swing);
    }

    private static final Map<Object, Long> STRUCK = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * 1.7.10, whose hand has no rest of its own: the share of {@code rest} ticks that is over since {@code by} last struck a
     * turret, for {@link #blow}; this one is counted as the last from now on.
     */
    static double swing(Object by, long now, double rest) {
        Long before = STRUCK.put(by, now);
        // a time to come is another world's clock
        return before == null || before > now ? 1 : Math.min(1, (now - before + 0.5) / rest);
    }

    /** a siege turret's shell or rocket goes off: all it hurts is by the name {@code shot} (TurretNames.siege) and by a turret; null: it has none */
    static void lands(@Nullable String shot, Runnable impact) {
        if (shot == null) impact.run();
        else HurtDoorBase.during(new HurtDoorBase.Strike(HurtWhat.turret(shot, true), true, 1, null, HurtFires.Behind.TURRET), impact);
    }

    /** the round of {@code shot} into {@code out}, if there is one */
    static void round(Set<String> out, @Nullable String shot) {
        if (shot != null) out.add(shot.substring(shot.indexOf('.') + 1));
    }
}
