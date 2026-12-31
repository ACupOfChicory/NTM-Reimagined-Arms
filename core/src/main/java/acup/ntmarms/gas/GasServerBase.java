package acup.ntmarms.gas;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import acup.ntmarms.CoreServices;
import acup.ntmarms.GameMath;
import acup.ntmarms.host.Body;
import acup.ntmarms.host.GasBodies;
import acup.ntmarms.host.GasGround;
import acup.ntmarms.host.WorldView;
import acup.ntmarms.host.Worlds;
import acup.ntmarms.smoke.SmokeCloud;
import acup.ntmarms.smoke.SmokeCloudSet;
import acup.ntmarms.smoke.SmokeGrid;

/**
 * The gases' work on the living, on the server, once a level tick: the concentration of each gas at a head, the
 * protection the armour gives against it, one step of {@link GasModel}, and what comes of it (damage, slowing, the
 * mask's wear, the black lung, the effects, the packets to a player). Alongside it the floor mustard leaves.
 *
 * <p>Only what is in a gas, stands on a floor with mustard on it or still carries a dose is looked at: the
 * {@code AFFLICTED} set of a level. Such a floor harms and dries whether there is a cloud left or not. The level's
 * clouds are {@link GasGround#clouds}, its time and random its {@link WorldView}'s; the living and what is done to them
 * {@link GasBodies} (26.2: {@code GasServer.Reads}). The decisions are made here, the version does them.
 */
public class GasServerBase {
    private static final Map<Object, Set<Body>> AFFLICTED = new ConcurrentHashMap<>();
    private static final Map<Object, GasFloor> FLOORS = new ConcurrentHashMap<>();
    private static final Map<UUID, int[]> SENT = new ConcurrentHashMap<>();
    /** The game tick from which the regeneration effect may heal each one again at a mustard dose. */
    private static final Map<Body, double[]> REGENERATES_FROM = new WeakHashMap<>();
    /** Whole units of filter wear that are put on a mask at once (a write every tick would resend the helmet). */
    static final float WEAR_LUMP = 25F;

    // the last tick's cost, for the stand: ns spent, entities looked at
    public static volatile long lastNanos, ticks;

    private static final class Ports {
        static final GasGround GROUND = CoreServices.load(GasGround.class, GasGround.MISSING);
        static final GasBodies BODIES = CoreServices.load(GasBodies.class, GasBodies.MISSING);
    }

    protected GasServerBase() {
    }

    public static GasFloor floor(Object level) {
        return FLOORS.computeIfAbsent(level, l -> new GasFloor());
    }

    /** A level unloads (26.2: GasServer.forget(Level)). */
    public static void forget(Object level) {
        AFFLICTED.remove(level);
        FLOORS.remove(level);
    }

    /** A player logs out (26.2: GasServer.forget(UUID)). */
    public static void forgetPlayer(UUID player) {
        SENT.remove(player);
    }

    /**
     * A thing that came into a server level with a dose in it (loaded, through a portal) is looked at again, and a
     * player's client is told its numbers anew, changed or not (26.2: GasServer.joined).
     */
    public static void joined(Object level, Body b) {
        joined(level, b, Ports.BODIES);
    }

    static void joined(Object level, Body b, GasBodies port) {
        if (port.existing(b) == null) return;
        afflicted(level).add(b);
        if (port.serverPlayer(b)) SENT.remove(b.uuid());
    }

    /**
     * A player has a new body ({@code b}: a respawn, the way back from the End). The dose of the one that died went with
     * it and nothing else tells the client so: it would keep the last numbers sent, and with them the ban on sprinting
     * (26.2: GasServer.respawned).
     */
    public static void respawned(Body b) {
        respawned(b, Ports.BODIES);
    }

    static void respawned(Body b, GasBodies port) {
        // a dose the game brought over to the new body (the End) is live: joined has seen to it
        if (port.existing(b) == null) sendState(port, b, new GasState(), true);
    }

    private static Set<Body> afflicted(Object level) {
        return AFFLICTED.computeIfAbsent(level, l -> Collections.newSetFromMap(new ConcurrentHashMap<>()));
    }

    /** Once a level tick (26.2: GasServer.tick). */
    public static void tick(Object level) {
        tick(level, Worlds.of(level), Ports.GROUND, Ports.BODIES);
    }

    static void tick(Object level, WorldView world, GasGround ground, GasBodies port) {
        Set<Body> held = AFFLICTED.get(level);
        SmokeCloudSet<?> all = ground.clouds(level);
        boolean clouds = all != null && !all.isEmpty();
        GasFloor stained = FLOORS.get(level);
        boolean floor = stained != null && stained.size() > 0;
        if (!clouds && !floor && (held == null || held.isEmpty())) return;
        long t0 = System.nanoTime();
        Map<Body, float[]> in = new IdentityHashMap<>();
        // the throwers a mustard cloud spares now: the floor under it spares them as well
        Set<Integer> sparing = Set.of();
        if (clouds) {
            long time = world.gameTime();
            List<Body> near = new ArrayList<>();
            double[] eye = new double[3];
            for (SmokeCloud c : all.clouds()) {
                GasKind gas = GasKind.of(c.kind());
                if (gas == null || !c.grid.occupied()) continue;
                if (gas == GasKind.MUSTARD && time % GasRules.FLOOR_EVERY == 0) markFloor(level, c);
                int[] b = c.grid.box();
                // a chemical thrower's cloud leaves its own thrower alone for a while (ChemSpare)
                int spared = port.spared(level, c);
                if (gas == GasKind.MUSTARD && spared >= 0) {
                    if (sparing.isEmpty()) sparing = new HashSet<>();
                    sparing.add(spared);
                }
                near.clear();
                port.near(level, c.baseX() + b[0], c.baseY() + b[1], c.baseZ() + b[2], c.baseX() + b[3] + 1, c.baseY() + b[4] + 1, c.baseZ() + b[5] + 1, near);
                for (Body e : near) {
                    if (e.id() == spared) continue;
                    // the block the eyes are in (26.2: BlockPos.containing(getEyePosition()))
                    e.eye(eye);
                    float v = Math.min(1F, c.cell(GameMath.floor(eye[0]), GameMath.floor(eye[1]), GameMath.floor(eye[2])));
                    if (v <= 0F) continue;
                    float[] conc = in.computeIfAbsent(e, k -> new float[GasState.N]);
                    conc[gas.ordinal()] = Math.max(conc[gas.ordinal()], v);
                }
            }
            if (time % GasRules.FLOOR_EVERY == 0) floor(level).dry(GasRules.FLOOR_EVERY);
        } else if (floor && world.gameTime() % GasRules.FLOOR_EVERY == 0) stained.dry(GasRules.FLOOR_EVERY);
        Set<Body> set = afflicted(level);
        if (clouds || floor) onFloor(level, port, set, sparing, in);
        List<Body> todo = new ArrayList<>(set);
        for (Body e : in.keySet()) if (!set.contains(e)) todo.add(e);
        float[] none = new float[GasState.N];
        for (Body e : todo) {
            // (a player gone through a portal is the same body, neither removed nor dead: the level it is in counts its dose)
            if (e.removed() || !e.alive() || e.level() != level) {
                set.remove(e);
                continue;
            }
            if (e.spectator()) continue;
            float[] c = in.getOrDefault(e, none);
            GasState s = port.state(e);
            set.add(e);
            step(level, world, port, e, s, c);
            if (!s.active()) {
                clear(port, e);
                set.remove(e);
            }
        }
        long spent = System.nanoTime() - t0;
        lastNanos = spent;
        ticks++;
    }

    // the clean ones standing on the mustard, into {@code in} with no gas at their heads: once they have a dose they are
    // looked at with the rest
    private static void onFloor(Object level, GasBodies port, Set<Body> set, Set<Integer> sparing, Map<Body, float[]> in) {
        GasFloor floor = floor(level);
        List<Body> near = new ArrayList<>();
        for (int[] b : floor.boxes()) {
            near.clear();
            port.near(level, b[0], b[1], b[2], b[3] + 1, b[4] + 1, b[5] + 1, near);
            for (Body e : near)
                if (!set.contains(e) && !in.containsKey(e) && !sparing.contains(e.id()) && underfoot(floor, port, e) > 0F) in.put(e, new float[GasState.N]);
        }
    }

    /** The floor's contamination under this one's feet, 0 in the air. */
    private static float underfoot(GasFloor floor, GasBodies port, Body e) {
        return e.onGround() ? floor.under(port.floorKey(e), e.y()) : 0F;
    }

    private static void clear(GasBodies port, Body e) {
        port.drop(e);
        if (port.serverPlayer(e)) sendState(port, e, new GasState(), true);
    }

    // one living thing, one tick
    static void step(Object level, WorldView world, GasBodies port, Body e, GasState s, float[] c) {
        float[] p = new float[GasState.N];
        // the mustard on the floor counts even where the air is clean
        float floorG = underfoot(floor(level), port, e);
        protection(port, e, s, c, p, floorG > 0F);
        GasModel.tick(s, c, p, floorG, port.bareSlots(e), port.wetOrRain(e), world.random()::nextInt);
        wearFilters(port, e, s);
        // slow: an attribute modifier, the same for the player and the mob
        if (s.slow > 0F) port.slow(e, s.slow);
        else port.unslow(e);
        if (s.noSprint && e.sprinting()) port.stopSprint(e);
        if (s.nausea) port.refresh(e, GasBodies.NAUSEA);
        if (s.darkness) port.refresh(e, GasBodies.DARKNESS);
        if (s.blackLung > 0) port.blackLung(e, s.blackLung);
        boolean player = port.serverPlayer(e);
        if (s.coughNow && player) port.cough(level, e);
        if (s.smellNow && player) port.smell(e);
        float hp = GasModel.takeDamage(s);
        if (hp > 0F) hurt(port, level, e, hp);
        if (player) sendState(port, e, s, false);
    }

    /** The gas's damage, marked as the gas's while it is done ({@link #gasNow}). */
    private static void hurt(GasBodies port, Object level, Body e, float hp) {
        boolean was = GAS_NOW.get();
        GAS_NOW.set(true);
        try {
            port.hurt(level, e, hp);
        } finally {
            GAS_NOW.set(was);
        }
    }

    /**
     * The stand (BalanceCheck, pass g4): one tick of the gases for {@code e} at concentration {@code conc} of {@code gas}
     * at its head, by the same step as a cloud's (a fake player is not among the level's entities a cloud finds).
     */
    public static void standStep(Object level, Body e, GasKind gas, float conc) {
        standStep(level, Worlds.of(level), Ports.BODIES, e, gas, conc);
    }

    static void standStep(Object level, WorldView world, GasBodies port, Body e, GasKind gas, float conc) {
        float[] c = new float[GasState.N];
        if (gas != null) c[gas.ordinal()] = conc;
        step(level, world, port, e, port.state(e), c);
    }

    private static final ThreadLocal<Boolean> GAS_NOW = ThreadLocal.withInitial(() -> false);

    /** The hurt under way is the gas's (this mod's clouds' damage), not a weapon's. */
    public static boolean gasNow() {
        return GAS_NOW.get();
    }

    // ---- protection

    // the protection against each gas that is about, and the wear it puts on the filter (kept in the state until a lump)
    private static void protection(GasBodies port, Body e, GasState s, float[] c, float[] p, boolean floor) {
        Object head = port.head(e);
        for (GasKind g : GasKind.values()) {
            int i = g.ordinal();
            boolean about = c[i] > 0F || floor && g == GasKind.MUSTARD;
            if (!about || port.empty(head) && g != GasKind.MUSTARD) continue;
            if (g == GasKind.MUSTARD) {
                boolean helmet = !port.empty(head) && port.protects(e, GasProtection.GAS_BLISTERING);
                boolean suit = port.hazmat(e);
                p[i] = GasModel.mustardProtection(helmet, suit, helmet ? port.filterLeft(head) : 1F);
                if (helmet && c[i] > 0F) s.wear[i] += GasModel.filterWear(g, c[i]);
            } else if (port.protects(e, g.protection)) {
                p[i] = GasModel.coefficient(port.filterLeft(head));
                s.wear[i] += GasModel.filterWear(g, c[i]);
            }
        }
    }

    private static void wearFilters(GasBodies port, Body e, GasState s) {
        float sum = 0F;
        for (float w : s.wear) sum += w;
        if (sum < WEAR_LUMP) return;
        int n = (int) sum;
        for (int i = 0; i < s.wear.length; i++) s.wear[i] = 0F;
        port.wearFilter(e, n);
        s.worn += n;
    }

    // ---- the floor under a mustard cloud

    private static void markFloor(Object level, SmokeCloud c) {
        GasFloor floor = floor(level);
        int[] b = c.grid.box();
        SmokeGrid g = c.grid;
        for (int y = Math.max(1, b[1]); y <= b[4]; y++) for (int z = b[2]; z <= b[5]; z++) for (int x = b[0]; x <= b[3]; x++) {
            if (g.density(x, y, z) < GasRules.FLOOR_MARK_C || g.closed(x, y, z) || !g.closed(x, y - 1, z)) continue;
            floor.mark(GasFloor.key(c.baseX() + x, c.baseY() + y, c.baseZ() + z), GasRules.MUSTARD_FLOOR_G);
        }
    }

    // ---- the player's side

    /** The HUD's numbers go to the player when they changed (every five ticks at most), and once more when they are gone. */
    static void sendState(GasBodies port, Body p, GasState s, boolean gone) {
        UUID id = p.uuid();
        int[] before = SENT.get(id);
        if (gone) {
            if (before != null) {
                SENT.remove(id);
                port.send(p, new float[GasState.N], 0F, false);
            }
            return;
        }
        int[] now = {Math.round(s.dose[GasState.CHLORINE] * 10F), Math.round(s.dose[GasState.MUSTARD] * 10F), Math.round(s.dose[GasState.ACID] * 10F),
                Math.round(s.k * 100F), s.noSprint ? 1 : 0};
        if (before != null && (Arrays.equals(before, now) || p.age() % 5 != 0)) return;
        SENT.put(id, now);
        port.send(p, s.dose.clone(), s.k, s.noSprint);
    }

    /**
     * Whether natural healing is shut for this one (the mustard's dose is at its first level). The regeneration effect is
     * held back then ({@link #regenerates}). Healing done at once (a potion of healing, a stimpak, NTM's medicine) is
     * neither: the version asks only where the other two heal.
     */
    public static boolean noRegen(Body e) {
        return noRegen(e, Ports.BODIES);
    }

    static boolean noRegen(Body e, GasBodies port) {
        GasState s = port.existing(e);
        return s != null && s.dose[GasState.MUSTARD] >= GasRules.MUSTARD_L1;
    }

    /**
     * Whether the regeneration effect heals this one the {@code hp} it is about to (the game's: 1, more often the higher
     * its level). Always without a mustard dose; with one, no faster than {@link GasRules#MUSTARD_REGENERATION}: Regeneration
     * I as it is, and of a stronger one's heals only as many. On a client always: its server tells it its health.
     */
    public static boolean regenerates(Body e, float hp) {
        return regenerates(e, hp, Worlds.of(e.level()), Ports.BODIES);
    }

    static boolean regenerates(Body e, float hp, WorldView world, GasBodies port) {
        if (world.client()) return true;
        boolean held = noRegen(e, port);
        long now = world.gameTime();
        // ticks this much healing takes at the most a dose allows
        double takes = hp * (20F / GasRules.MUSTARD_REGENERATION);
        synchronized (REGENERATES_FROM) {
            // one for the creature, not for an effect, and kept in and out of the dose: neither gives a heal more
            double[] from = REGENERATES_FROM.computeIfAbsent(e, k -> new double[] {now});
            if (!held) {
                from[0] = Math.max(from[0], now + takes);
                return true;
            }
            if (now < from[0]) return false;
            // the effect's heals fall a few ticks past the time: the next is counted from that time, or the pace would drop.
            // Not after a pause (full health): nothing is saved up
            from[0] = (now - from[0] <= takes / 2 ? from[0] : now) + takes;
            return true;
        }
    }

    /** Vanilla milk drunk: the phosgene dose by half. */
    public static void milk(Body e) {
        milk(e, Ports.BODIES);
    }

    static void milk(Body e, GasBodies port) {
        GasState s = port.existing(e);
        if (s != null) GasModel.milk(s);
    }

    /** A lump of the Nauseator has burst on this one. */
    public static void lump(Body e) {
        lump(e, Ports.BODIES);
    }

    static void lump(Body e, GasBodies port) {
        GasModel.corroded(port.state(e), GasRules.ACID_K_HIT);
        afflicted(e.level()).add(e);
    }

    /** The acid's corrosion on this one, 0 to {@link GasRules#ACID_K_MAX} (0 on a client: the armour is worked out on the server). */
    public static float corrosion(Body e) {
        return corrosion(e, Ports.BODIES);
    }

    static float corrosion(Body e, GasBodies port) {
        GasState s = port.existing(e);
        return s == null ? 0F : s.k;
    }

    // tests: a level's afflicted set and a player's last sent numbers
    static Set<Body> afflictedNow(Object level) {
        return AFFLICTED.get(level);
    }

    static int[] sentNow(UUID player) {
        return SENT.get(player);
    }
}
