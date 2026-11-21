package acup.gunfeel.water;

import java.util.ArrayDeque;
import org.jspecify.annotations.Nullable;
import acup.gunfeel.CoreServices;
import acup.gunfeel.GameMath;
import acup.gunfeel.host.ExplosiveShots;
import acup.gunfeel.host.WaterShots;
import acup.gunfeel.water.LiquidEvents.Liquid;
import acup.gunfeel.water.LiquidPath.Cell;
import acup.gunfeel.water.LiquidPath.Fluids;

// An NTM explosion at water (the explosives' part, point 4). Under water the blast goes further and harder (water
// hardly compresses), over it weaker: with its centre in water (or on the surface) mobs in water take it out to
// waterBlastRadius × its range, those out of the water half of what they would. Blocks break as NTM breaks them.
// Hooked into EntityProcessorCross.process (MixinWaterBlastProcessor); ExplosionVNT.explode tells the players near
// (WaterBlastPayload → WaterEvents.blast) for the plume and the bubble.
public class WaterBlastBase {
    protected WaterBlastBase() {}

    // a centre this far over the surface still counts as on it: NTM's small blasts sit 0.25 over the point hit
    protected static final double GAP = 0.3;
    // a blast this far over the surface still shows on it (a plume)
    protected static final double NEAR = 1.0;
    // how far up the surface is looked for
    protected static final int DEPTH = 8;
    // a mob out of the water takes this much of the blast
    public static final float ABOVE = 0.5F;

    /** The two decisions read from a version's place record. */
    public interface Found {
        boolean inWater();
        Liquid liquid();
    }

    /** Stateless construction in the version's point and record types. */
    public interface Factory<P extends Found> {
        Object surface(double x, double y, double z);
        P place(boolean inWater, double above, @Nullable Object surface, Liquid liquid);
    }

    // null: no liquid at the point or within NEAR under it. A point on a block's face (a blast where a bullet hit a
    // wall under water) goes by the liquid next to it.
    public static <P extends Found> @Nullable P place(Fluids w, double x, double y, double z, Factory<P> factory) {
        P at = place0(w, x, y, z, factory);
        if (at != null) return at;
        final double e = 0.02;
        for (int i = 0; i < 6; i++) {
            // Preserve Vec3.add, including adding positive zero to the untouched coordinates.
            double qx = x + (i == 0 ? e : i == 1 ? -e : 0);
            double qy = y + (i == 4 ? e : i == 5 ? -e : 0);
            double qz = z + (i == 2 ? e : i == 3 ? -e : 0);
            if (w.at(GameMath.floor(qx), GameMath.floor(qy), GameMath.floor(qz)) == null) continue;
            at = place0(w, qx, qy, qz, factory);
            if (at != null) return at;
        }
        return null;
    }

    private static <P extends Found> @Nullable P place0(Fluids w, double px, double py, double pz, Factory<P> factory) {
        int x = GameMath.floor(px), y = GameMath.floor(py), z = GameMath.floor(pz);
        Cell c = w.at(x, y, z);
        int cy = y;
        if (c == null || py > y + c.height() + 1e-9) {
            // over the liquid of this cell, or in the air over the one under it
            if (c == null) {
                c = w.at(x, y - 1, z);
                cy = y - 1;
            }
            if (c == null) return null;
        }
        double top = cy + c.height();
        int k = 0;
        // the column up: a full cell with liquid over it goes on
        while (k < DEPTH && c.height() >= 0.999 - 1e-6) {
            Cell up = w.at(x, cy + 1, z);
            if (up == null || up.liquid() != c.liquid()) break;
            c = up;
            cy++;
            top = cy + c.height();
            k++;
        }
        Object surface = k >= DEPTH ? null : factory.surface(px, top, pz);
        double above = Math.max(0, py - top);
        if (above > NEAR) return null;
        return factory.place(above <= GAP, above, surface, c.liquid());
    }

    // the blast's centre is in water: what the processor does with it
    record Wet(float mult) {}
    private static final ThreadLocal<ArrayDeque<Object>> PROCESS = ThreadLocal.withInitial(ArrayDeque::new);
    private static final Object DRY = new Object();

    /** Live core settings, replaceable by a read-counting fake in the equivalence test. */
    interface Settings {
        boolean ballistics();
        float blastRadius();
    }
    private static final class Live {
        static final Settings SETTINGS = new Settings() {
            @Override public boolean ballistics() { return WaterSettings.ballistics(); }
            @Override public float blastRadius() { return WaterSettings.blastRadius(); }
        };
    }
    private static final class ShotsPort {
        static final WaterShots SHOTS = CoreServices.load(WaterShots.class, WaterShots.MISSING);
    }
    private static final class ExplosionsPort {
        static final ExplosiveShots SHOTS = CoreServices.load(ExplosiveShots.class, ExplosiveShots.MISSING);
    }

    public static void begin(Object world, double x, double y, double z) {
        begin(world, x, y, z, ShotsPort.SHOTS, Live.SETTINGS);
    }

    // EntityProcessorCross.process starts (HEAD)
    static void begin(Object world, double x, double y, double z, WaterShots shots, Settings settings) {
        Object state = DRY;
        if (!shots.clientLevel(world) && settings.ballistics()) {
            Found p = shots.place(world, shots.point(x, y, z));
            if (p != null && p.inWater() && p.liquid() == Liquid.WATER) state = new Wet(Math.max(1F, settings.blastRadius()));
        }
        PROCESS.get().push(state);
    }

    // ... and ends (RETURN)
    public static void end() {
        ArrayDeque<Object> s = PROCESS.get();
        if (!s.isEmpty()) s.pop();
    }
    private static @Nullable Wet wet() {
        Object s = PROCESS.get().peek();
        return s instanceof Wet w ? w : null;
    }

    // the range the processor gathers mobs in and counts the falloff by
    public static float size(float size) {
        Wet w = wet();
        return w == null ? size : size * w.mult;
    }

    public static boolean inWater(Object e) { return ShotsPort.SHOTS.inWater(e); }
    public static double distance(double scaled, Object e) { return distance(scaled, e, ShotsPort.SHOTS); }
    public static double knockback(double knockback, Object e) { return knockback(knockback, e, ShotsPort.SHOTS); }
    public static float damage(float size, double knockback, Object e, Damage calc) { return damage(size, knockback, e, calc, ShotsPort.SHOTS); }

    // a mob's distance / range: one out of the water goes by the blast's own range
    static double distance(double scaled, Object e, WaterShots shots) {
        Wet w = wet();
        return w == null || shots.inWater(e) ? scaled : scaled * w.mult;
    }

    // its push: one out of the water half
    static double knockback(double knockback, Object e, WaterShots shots) {
        Wet w = wet();
        return w == null || shots.inWater(e) ? knockback : knockback * ABOVE;
    }
    public interface Damage {
        float of(float size, double knockback);
    }

    // its damage, with the processor's size and the push as counted: one out of the water by the blast's own size and
    // push, half of it
    static float damage(float size, double knockback, Object e, Damage calc, WaterShots shots) {
        Wet w = wet();
        if (w == null || shots.inWater(e)) return calc.of(size, knockback);
        return calc.of(size / w.mult, knockback / ABOVE) * ABOVE;
    }

    // the bullet whose impact this is (WaterImpact), for the event's incendiary
    protected static final ThreadLocal<Object> BULLET = new ThreadLocal<>();
    public static void announce(Object e) {
        WaterShots shots = ShotsPort.SHOTS;
        shots.watch(e);
        announceAfterWatch(e, shots, ExplosionsPort.SHOTS);
    }

    // ExplosionVNT.explode (HEAD), the server: tell the players near when it is at water
    static void announce(Object e, WaterShots shots, ExplosiveShots explosions) {
        shots.watch(e);
        announceAfterWatch(e, shots, explosions);
    }

    private static void announceAfterWatch(Object e, WaterShots shots, ExplosiveShots explosions) {
        Object level = explosions.world(e);
        if (!shots.serverLevel(level)) return;
        Object at = shots.origin(e);
        Found p = shots.place(level, at);
        if (p == null) return;
        Object b = BULLET.get();
        boolean incendiary = b != null && shots.incendiary(b);
        shots.send(e, level, at, p, incendiary);
    }
}
