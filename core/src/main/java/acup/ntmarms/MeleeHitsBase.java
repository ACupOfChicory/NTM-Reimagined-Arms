package acup.ntmarms;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.host.Body;

/**
 * The blows between players (MeleeRule) as the version asks them: the names of blows the item in the hand does not tell,
 * the shell of a Ballistic Gauntlet under way, the rest of the heavy hammers, and who is stunned till when. The version
 * tells of the blows and slows the one stunned. The server's thread alone.
 */
class MeleeHitsBase {
    MeleeHitsBase() {
    }

    // made when first asked: with the door shut nobody needs the numbers' file
    private static final class Held {
        static final MeleeRule RULE = new MeleeRule(HurtNumbers::get);
    }

    static MeleeRule rule() {
        return Held.RULE;
    }

    /** What the rules need of the game for one stunned. */
    interface Slowed {
        /** its speed is multiplied by {@code times} until told otherwise; false: it has none */
        boolean slow(Body who, double times);

        void free(Body who);

        /** the time of its world, ticks */
        long now(Body who);
    }

    // who is slowed and until when, by the time of their level
    private static final Map<Body, Long> STUNNED = new HashMap<>();
    // the gauntlet's shell whose pellet or blast hurts now
    private static MeleeRule.@Nullable Shell shellNow;

    /** the server stops: another world in the same game starts its ticks anew */
    static void clear(Slowed game) {
        if (HurtDoorBase.on()) rule().clear();
        for (Body e : STUNNED.keySet()) game.free(e);
        STUNNED.clear();
    }

    /** a tick of the server; {@code now}: the overworld's time, {@code sweeps}: now and then */
    static void tick(Slowed game, long now, boolean sweeps) {
        if (!STUNNED.isEmpty()) {
            boolean on = HurtDoorBase.on();
            for (Iterator<Map.Entry<Body, Long>> it = STUNNED.entrySet().iterator(); it.hasNext();) {
                var one = it.next();
                if (on && !one.getKey().removed() && game.now(one.getKey()) < one.getValue()) continue;
                game.free(one.getKey());
                it.remove();
            }
        }
        if (sweeps && HurtDoorBase.on()) rule().sweep(now);
    }

    /** {@code who} has died and come back: a new body is not stunned */
    static void back(UUID who) {
        if (HurtDoorBase.on()) rule().forget(who);
    }

    // ---------------------------------------------------------------- blows by their names

    /** a blow of the table's {@code blade}, whatever is in the hand */
    static boolean struck(String blade, BooleanSupplier hurt) {
        boolean[] done = {false};
        HurtDoorBase.during(new HurtDoorBase.Strike(HurtWhat.blade(blade), true), () -> done[0] = hurt.getAsBoolean());
        return done[0];
    }

    /** whoever is hurt by {@code blast} is struck by {@code blade} */
    public static void blast(String blade, Runnable blast) {
        if (HurtDoorBase.on()) HurtDoorBase.during(new HurtDoorBase.Strike(HurtWhat.blade(blade), true), blast);
        else blast.run();
    }

    // ---------------------------------------------------------------- the gauntlet

    /** a pellet of {@code shell} has come somewhere: what it hurts, by its blast too, is struck by the gauntlet */
    public static void lands(Object shell, Runnable impact) {
        MeleeRule.Shell was = shellNow;
        shellNow = (MeleeRule.Shell) shell;
        try {
            blast(MeleeRule.GAUNTLET, impact);
        } finally {
            shellNow = was;
        }
    }

    /** what goes to the door of {@code arrived} of the gauntlet's shell that hurts now; NaN: none does */
    static float ofShell(float arrived) {
        return shellNow == null ? Float.NaN : shellNow.takes(arrived);
    }

    // ---------------------------------------------------------------- the rest between two blows

    /** A blow of the item in the hand: NTM's damage of it that goes to the door, the ticks the item rests after it (0: as the game has it). */
    record Blow(float damage, int rest) {
    }

    /**
     * {@code by} strikes a player with {@code item} for {@code arrived}. {@code swing}: the game's own share of the hand's
     * rest; {@code own}: the ticks between two whole blows by the item alone, {@code delay}: with the effects.
     */
    static Blow blow(UUID by, String item, long now, float arrived, double swing, double own, double delay) {
        MeleeRule rule = rule();
        double pace = rule.pace(by, item, now, swing, own, delay / own);
        float damage = pace < 1 ? rule.paced(item, arrived, swing, pace) : arrived;
        double rest = rule.rest(item, own);
        return new Blow(damage, rest > 0 ? (int) Math.round(rest) : 0);
    }

    /** 1.7.10: {@code arrived} of a blow at a body still safe after a hurt, which the game weighs against the last one ({@link MeleeRule#again}) */
    static float again(UUID by, String item, float arrived) {
        return rule().paced(item, arrived, 1, rule().again(by));
    }

    /**
     * An edition whose {@code item} swings for {@code own} where the table's swings for another number (1.7.10: an iron
     * sword 7, not 6): {@code arrived} as the table's edition has it, so that a whole swing is a whole one in both.
     */
    static float asTable(String item, float arrived, double own) {
        double whole = HurtNumbers.get().swing(item);
        return whole > 0 && own > 0 && whole != own ? (float) (arrived * whole / own) : arrived;
    }

    /** the same of the game's own blast, counted by {@code factor} there (TurretBody.GAME here) */
    static float blastAsTable(float arrived, double factor) {
        return arrived > 1 ? (float) ((arrived - 1) * TurretBody.GAME / factor + 1) : arrived;
    }

    /** the ticks between two whole blows at {@code speed} of the game's attack speed */
    static double delay(double speed) {
        return 20 / Math.max(0.1, speed);
    }

    // ---------------------------------------------------------------- the stun and the drink

    /** What a blow does besides its hurt. {@code drinks}: the health it gives {@code by} back; {@code stuns}: whom it struck, if alive ({@link #stun}). */
    record After(Body by, Body target, float drinks, boolean stuns) {
    }

    /** the loss is a player's blow with a blade that stuns or drinks, the first one of the blow, or null; {@code runs}: the blade in the hand has its charge */
    static @Nullable After after(HurtDoorBase.Loss loss, Slowed game, java.util.function.Predicate<Body> runs) {
        if (loss.by() != HurtDoorBase.By.PLAYER || loss.what() == null || loss.what().of() != HurtWhat.Of.BLADE) return null;
        Body by = loss.striker(), target = loss.target();
        if (by == null || !by.player() || target == null || !target.living()) return null;
        String item = loss.what().name();
        boolean stuns = rule().stuns(item);
        float drinks = rule().drinks(item, loss.health() + loss.yellow() + loss.shield());
        if (!stuns && drinks <= 0F || !rule().first(by.uuid(), game.now(by)) || !runs.test(by)) return null;
        return new After(by, target, drinks, stuns);
    }

    /** {@code target} is stunned, unless it is or has only just been */
    static void stun(Body target, Slowed game) {
        long now = game.now(target);
        if (target.alive() && rule().stun(target.uuid(), now) && game.slow(target, rule().stunSpeed())) STUNNED.put(target, now + rule().stunTicks());
    }

    /** the way up of a throw of a player that would be {@code up} */
    static double thrown(double up) {
        return Math.min(up, MeleeRule.UP);
    }
}
