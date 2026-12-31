package acup.ntmarms;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.HurtDoorBase.By;
import acup.ntmarms.host.Body;

/**
 * Who has set a player on fire. NTM keeps of a burning the ticks it has left alone, and many places of its code add to
 * them: a bullet, a blast, a puddle, lava. So whoever strikes a player or has them in his fire is noted as they do
 * ({@link #touch}), and where a burning has grown longer since NTM's last look at it, it is the last noted one's; nobody's
 * when there was none.
 */
final class HurtFires {
    private HurtFires() {
    }

    /** NTM's kinds, in its order: fire, phosphorus, balefire, black fire */
    static final int KINDS = 4;

    /** Who is behind a hurt whose source names nobody; {@code body}: null for a turret and a thing. */
    record Behind(By by, @Nullable Body body) {
        static final Behind TURRET = new Behind(By.TURRET, null), THING = new Behind(By.THING, null);

        static Behind of(Body striker) {
            return new Behind(striker.player() ? By.PLAYER : By.MOB, striker);
        }

        By to(Body target) {
            return body == target ? By.SELF : by;
        }
    }

    // how long before NTM's look a touch may have been: it looks once a tick, before or after the shots of it
    private static final int FRESH = 1;

    private static final class Burning {
        final int[] left = new int[KINDS];
        final @Nullable Behind[] lit = new Behind[KINDS];
        @Nullable Behind touch;
        long touched, seen;
    }

    // by the id, not the body: who burns whom would keep both for good
    private static final Map<UUID, Burning> BURNING = new ConcurrentHashMap<>();

    /** {@code who} strikes {@code target} or has them in his fire */
    static void touch(UUID target, Behind who, long now) {
        Burning b = BURNING.computeIfAbsent(target, k -> new Burning());
        b.touch = who;
        b.touched = b.seen = now;
    }

    /** NTM is about to look at the burnings, {@code left} ticks of each */
    static void before(UUID target, int[] left, long now) {
        Burning b = BURNING.get(target);
        if (b == null) return;
        Behind who = b.touch != null && now >= b.touched && now - b.touched <= FRESH ? b.touch : null;
        for (int i = 0; i < KINDS; i++) if (left[i] > b.left[i]) b.lit[i] = who;
    }

    /** NTM has looked: what it has left of each */
    static void after(UUID target, int[] left, long now) {
        boolean burns = false;
        for (int l : left) burns |= l > 0;
        Burning b = burns ? BURNING.computeIfAbsent(target, k -> new Burning()) : BURNING.get(target);
        if (b == null) return;
        for (int i = 0; i < KINDS; i++) {
            b.left[i] = left[i];
            if (left[i] <= 0) b.lit[i] = null;
        }
        if (burns) b.seen = now;
    }

    /** whose the burning of {@code kind} is, or null: nobody's */
    static @Nullable Behind lit(UUID target, int kind) {
        Burning b = BURNING.get(target);
        return b == null || kind < 0 || kind >= KINDS ? null : b.lit[kind];
    }

    static void sweep(long now) {
        BURNING.values().removeIf(b -> now - b.seen > 200 || now < b.seen);
    }

    static void forget() {
        BURNING.clear();
    }

    // ---------------------------------------------------------------- the puddles

    private static final Map<Object, Behind> PUDDLES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** a fire on the ground is {@code who}'s: the first told */
    static void puddle(Object fire, @Nullable Behind who) {
        if (who != null) PUDDLES.putIfAbsent(fire, who);
    }

    static @Nullable Behind puddleOf(Object fire) {
        return PUDDLES.isEmpty() ? null : PUDDLES.get(fire);
    }
}
