package acup.ntmarms;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SprintHold<G, K> {
    public static final float DEFAULT_TIME = 0.15F;
    // the sprint time and its tick are core's (SprintClock); the click held back is here
    public static final class State<G, K> extends SprintClock {
        // a click held back: its gun, config index, receiver and key (GUN_PRIMARY / GUN_SECONDARY)
        public G gun;
        public int index, receiver;
        public K key;
        // the key whose own action was held back, to be done again as it is: a gun's second trigger may fire otherwise
        // than a click on a receiver does. null: a click on the receiver above
        public K action;
    }

    private final Map<UUID, State<G, K>> STATES = new ConcurrentHashMap<>();
    // the key NTM is handling a press of right now (server thread), null outside a press
    private K pressing;

    public State<G, K> state(UUID id) { return STATES.get(id); }
    public State<G, K> tick(UUID id) { return STATES.computeIfAbsent(id, k -> new State<>()); }
    public void pressing(K key) { pressing = key; }
    public boolean pressed(K primary, K secondary) { return pressing == primary || pressing == secondary; }
    public boolean blocked(UUID id) {
        State<G, K> s = STATES.get(id);
        return s != null && s.time > 0F;
    }
    public void disabled(State<G, K> s) {
        s.time = 0F;
        s.key = null;
    }
    public void gun(State<G, K> s, G gun) {
        s.gun = gun;
    }
    public void index(State<G, K> s, int index) {
        s.index = index;
    }
    public boolean allowClick(State<G, K> s, int receiver) {
        s.receiver = receiver;
        s.key = pressing;
        s.action = null;
        return false;
    }
    public boolean allowAction(State<G, K> s) {
        s.key = pressing;
        s.action = pressing;
        return false;
    }
    public interface Retry<G, K, S, P> {
        G gun(S stack);
        G validGun(S stack);
        boolean held(S stack, int index, K key);
        boolean idle(S stack, int index);
        // state.action: do that key's own action, null: click the receiver
        void fire(S stack, P player, G gun, int index, int receiver, State<G, K> state);
    }
    public <S, P> void retry(State<G, K> s, S stack, P player, Retry<G, K, S, P> click) {
        if (s == null || s.key == null) return;
        if (s.gun != click.gun(stack)) {
            s.key = null;
            return;
        }
        G gun = click.validGun(stack);
        if (gun == null || !click.held(stack, s.index, s.key)) {
            s.key = null;
            return;
        }
        if (s.time > 0F || !click.idle(stack, s.index)) return;
        int index = s.index, receiver = s.receiver;
        s.key = null;
        click.fire(stack, player, gun, index, receiver, s);
    }
    public static boolean on(String id) {
        return ReaimTimes.flag(id + ".sprintFireDelay", on());
    }
    private static boolean on() {
        return ReaimTimes.flag("sprintFireDelay", true);
    }
    /** A gun that fires on the run: its own delay is off while the others have theirs. */
    public static boolean fromTheRun(String id) {
        return on() && !on(id);
    }
    /** Whether the gun in hand ends its holder's sprint now: aiming, or a fire key held. */
    public static boolean stops(String id, boolean aiming, boolean firing) {
        return stops(on(), on(id), aiming, firing);
    }
    // all: the delay of guns in general; own: this gun's. A gun that fires on the run ends it only to aim
    static boolean stops(boolean all, boolean own, boolean aiming, boolean firing) {
        return aiming && (all || own) || firing && own;
    }
    public static float time(String id) {
        return Math.max(0F, ReaimTimes.number(id + ".sprintFireTime", ReaimTimes.number("sprintFireTime", DEFAULT_TIME)));
    }
}
