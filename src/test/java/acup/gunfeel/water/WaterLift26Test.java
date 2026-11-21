package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;
import static acup.gunfeel.water.WaterImpact26Test.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.*;

import acup.gunfeel.Vec3d;
import acup.gunfeel.Vecs;
import acup.gunfeel.water.LiquidPath.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

// WaterPath.Result keeps core's events (LiquidEvents.Hit); the client's listeners get a WaterEvents.Event made past
// fire's gate. Against the way it was (a46cd7a: an Event per event made in Result, t on its Vec3)
class WaterLift26Test {
    static final Settings S = Settings.DEFAULT;
    static final double SURFACE = 9 + (float) (8.0 / 9.0);

    static WaterPathTest.World pool() {
        return new WaterPathTest.World().pool(-8, 8, 0, 9, -8, 8);
    }

    // one-tick paths with every kind of event: entry, skip, exit, stop, several
    static List<WaterPath.Result> grid() {
        List<WaterPath.Result> out = new ArrayList<>();
        var w = pool();
        for (int deg : new int[] {2, 3, 5, 10, 30, 60, 90})
            for (WaterClass cls : new WaterClass[] {WaterClass.RIFLE, WaterClass.PISTOL, WaterClass.ROCKET, WaterClass.DART}) {
                double a = Math.toRadians(deg);
                Vec3 dir = new Vec3(Math.cos(a), -Math.sin(a), 0.1), hit = new Vec3(0.5, SURFACE, 0.5);
                out.add(WaterPath.trace(w, hit.subtract(dir.scale(3)), hit.add(dir.scale(3)), 1, cls, 0, 42L + deg, S, null));
                out.add(WaterPath.trace(w, hit.subtract(dir.scale(3)), hit.add(dir.scale(3)), 1, cls, 0, 42L + deg, S.fuzed(), null));
                out.add(WaterPath.trace(w, hit.subtract(dir.scale(3)).add(0, -2, 0), hit.add(dir.scale(3)).add(0, 4, 0), 0.6, cls, 0, 7L, S, null));
            }
        out.add(WaterPath.trace(w, new Vec3(-10, 5.5, 0.5), new Vec3(10, 5.5, 0.5), 1, WaterClass.DART, 0, 1L, S, null));
        out.add(WaterPath.trace(w, new Vec3(0.5, 8, 0.5), new Vec3(0.5, 2, 0.5), 0.16, WaterClass.PISTOL, 0, 1L, S, null));
        return out;
    }

    @Test
    void theGridHasEveryEvent() {
        var types = new java.util.HashSet<LiquidEvents.Type>();
        for (var r : grid()) for (var h : r.events) types.add(h.type());
        assertTrue(types.containsAll(List.of(LiquidEvents.Type.ENTER, LiquidEvents.Type.EXIT, LiquidEvents.Type.SKIP,
                LiquidEvents.Type.STOP)), types.toString());
    }

    // t at an event's point in core's terms is t at the Vec3 the old Event had, bit for bit
    @Test
    void tOfCorePointIsTOfTheGamePoint() {
        int n = 0;
        for (var r : grid()) {
            List<Vec3d> points = new ArrayList<>();
            for (var h : r.events) points.add(h.at());
            points.add(Vecs.of(r.from));
            points.add(Vecs.of(r.to));
            points.add(new Vec3d(Double.NaN, 1, 2));
            points.add(new Vec3d(-0.0, 1e300, -1e-300));
            points.add(new Vec3d(0.5, SURFACE, 0.5));
            for (Vec3d p : points) {
                assertEquals(Double.doubleToRawLongBits(r.t(Vecs.mc(p))), Double.doubleToRawLongBits(r.t(p)), p.toString());
                n++;
            }
        }
        assertTrue(n > 100, "points " + n);
    }

    // the list is core's own: cut and bottom change what the effects get
    @Test
    void eventsAreCoresList() throws Exception {
        var r = grid().get(0);
        var f = WaterPath.Result.class.getDeclaredField("path");
        f.setAccessible(true);
        assertSame(((LiquidPath.Result) f.get(r)).events, r.events);
    }

    // WaterTick.cut and fuze on Hits against the same on the old Events (t on their Vec3): the same events left in the
    // same order, the same bottom added, the same fuze hit
    @Test
    void cutBottomAndFuzeAsBefore() {
        int cuts = 0;
        for (var r : grid()) {
            List<Double> stops = new ArrayList<>(List.of(0.0, 0.25, 0.5, 0.75, 1.0));
            for (var h : r.events) stops.add(r.t(h.at()));
            for (double s : stops) {
                Vec3 at = r.from.add(r.to.subtract(r.from).scale(s));
                // old: a list of Events, t on their Vec3
                List<WaterEvents.Event> old = new ArrayList<>();
                for (var h : r.events) old.add(WaterPath.event(h));
                double t = r.t(at);
                old.removeIf(e -> r.t(e.at()) > t + 1e-7);
                // new: core's Hits, t on Vec3d (a copy of the list: the grid's result is not changed)
                List<LiquidEvents.Hit> now = new ArrayList<>(r.events);
                now.removeIf(e -> r.t(e.at()) > t + 1e-7);
                for (Direction face : new Direction[] {Direction.UP, Direction.DOWN, Direction.EAST}) {
                    var b = r.bottom(at, face);
                    List<WaterEvents.Event> o = new ArrayList<>(old);
                    List<LiquidEvents.Hit> n = new ArrayList<>(now);
                    if (b != null) {
                        o.add(WaterPath.event(b));
                        n.add(b);
                    }
                    assertEquals(o, n.stream().map(WaterPath::event).toList(), "cut at " + s);
                    cuts++;
                }
                // fuze: the first entry, at its Vec3, face and cell
                for (int i = 0; i < old.size(); i++) {
                    var e = old.get(i);
                    var h = now.get(i);
                    var was = new net.minecraft.world.phys.BlockHitResult(e.at(), e.face(), e.pos(), false);
                    var is = new net.minecraft.world.phys.BlockHitResult(Vecs.mc(h.at()), Direction.from3DDataValue(h.face()),
                            new BlockPos(h.x(), h.y(), h.z()), false);
                    assertEquals(was.getLocation(), is.getLocation());
                    assertEquals(was.getDirection(), is.getDirection());
                    assertEquals(was.getBlockPos(), is.getBlockPos());
                    assertEquals(was.isInside(), is.isInside());
                    assertEquals(Double.doubleToRawLongBits(r.t(e.at())), Double.doubleToRawLongBits(r.t(h.at())));
                }
            }
        }
        assertTrue(cuts > 300, "cuts " + cuts);
    }

    // TestLog's "at" is the string the old Event's Vec3 gave
    @Test
    void logLinesAsBefore() {
        for (var r : grid())
            for (var h : r.events) assertEquals(String.valueOf(WaterPath.event(h).at()), String.valueOf(Vecs.mc(h.at())));
    }

    // fire's gate stands before any Event is made: not a client, or no listeners, and none is made
    @Test
    void fireMakesEventsPastTheGateOnly() throws Exception {
        MethodNode fire = null;
        for (MethodNode m : node(WaterEvents.class).methods)
            if (m.name.equals("fire") && m.desc.equals("(Lnet/minecraft/world/level/Level;Ljava/util/List;)V")) fire = m;
        assertNotNull(fire);
        List<String> a = accesses(fire);
        int client = a.indexOf("net/minecraft/world/level/Level.isClientSide()Z");
        int empty = a.indexOf("java/util/List.isEmpty()Z");
        int event = a.indexOf("acup/gunfeel/water/WaterPath.event(Lacup/gunfeel/water/LiquidEvents$Hit;)Lacup/gunfeel/water/WaterEvents$Event;");
        assertTrue(client >= 0 && empty > client && event > empty, a.toString());
        // the server's side makes no Event: not in Result, not in the tick
        for (Class<?> c : new Class<?>[] {WaterPath.Result.class, WaterTick.class})
            for (MethodNode m : node(c).methods)
                assertFalse(accesses(m).stream().anyMatch(s -> s.startsWith("acup/gunfeel/water/WaterEvents$Event.<init>")
                        || s.startsWith("acup/gunfeel/water/WaterPath.event(")), c + "." + m.name);
    }
}
