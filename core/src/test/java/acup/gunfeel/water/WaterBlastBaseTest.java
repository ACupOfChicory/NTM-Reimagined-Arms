package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.*;
import acup.gunfeel.water.LiquidEvents.Liquid;
import acup.gunfeel.water.LiquidPath.Cell;
import acup.gunfeel.water.LiquidPath.Fluids;

class WaterBlastBaseTest {
    record Point(double x, double y, double z) {
        Point add(Point p) { return new Point(x + p.x, y + p.y, z + p.z); }
    }
    record TestPlace(boolean inWater, double above, Point surface, Liquid liquid) implements WaterBlastBase.Found {}
    static final class World implements Fluids {
        final Map<List<Integer>, Cell> cells = new HashMap<>();
        World put(int x, int y, int z, Liquid liquid, float height) {
            cells.put(List.of(x, y, z), new Cell(liquid, height, false)); return this;
        }
        @Override public Cell at(int x, int y, int z) { return cells.get(List.of(x, y, z)); }
        @Override public Vec3d flow(int x, int y, int z) { throw new AssertionError("unexpected flow"); }
    }
    static final class Factory implements WaterBlastBase.Factory<TestPlace> {
        int surfaces, places;
        @Override public Object surface(double x, double y, double z) { surfaces++; return new Point(x,y,z); }
        @Override public TestPlace place(boolean wet, double above, Object surface, Liquid liquid) {
            places++; return new TestPlace(wet, above, (Point)surface, liquid);
        }
    }
    static final Factory FACTORY = new Factory();
    static final Object LEVEL = new Object(), ENTITY = new Object(), EXPLOSION = new Object(), BULLET = new Object();
    static final class Fake implements WaterShots, WaterBlastBase.Settings {
        @Override public Object location(Object hit) { throw new AssertionError("unexpected location"); }
        @Override public LiquidPath.Fluids liquids(Object level) { throw new AssertionError("unexpected liquids"); }
        @Override public acup.gunfeel.Vec3d of(Object point) { throw new AssertionError("unexpected of"); }
        @Override public boolean miss(Object hit) { throw new AssertionError("unexpected miss"); }
        @Override public int face(Object hit) { throw new AssertionError("unexpected face"); }
        @Override public Object blockHit(double x, double y, double z, int face, int bx, int by, int bz) { throw new AssertionError("unexpected blockHit"); }
        @Override public void effects(Object level, Object bullet, LiquidPath.Result r) { throw new AssertionError("unexpected effects"); }
        @Override public Object goneAt(Object bullet) { throw new AssertionError("unexpected goneAt"); }
        @Override public void goneAt(Object bullet, Object point) { throw new AssertionError("unexpected goneAt"); }
        @Override public long shot(Object bullet) { throw new AssertionError("unexpected shot"); }
        @Override public boolean met(Object bullet) { throw new AssertionError("unexpected met"); }
        @Override public WaterClass.Fuze fuze(Object config) { throw new AssertionError("unexpected fuze"); }
        @Override public boolean incendiaryConfig(Object config) { throw new AssertionError("unexpected incendiaryConfig"); }
        @Override public Object position(Object bullet) { throw new AssertionError("unexpected position"); }
        @Override public void discard(Object bullet) { throw new AssertionError("unexpected discard"); }
        @Override public boolean surfaceHit(Object bullet, Object hit) { throw new AssertionError("unexpected surfaceHit"); }
        @Override public Object touchArea(Object from, Object to) { throw new AssertionError("unexpected touchArea"); }
        @Override public List<?> candidates(Object level, Object bullet, Object area) { throw new AssertionError("unexpected candidates"); }
        @Override public Object touchPoint(Object other, Object from, Object to) { throw new AssertionError("unexpected touchPoint"); }
        @Override public void touchImpact(Object bullet, Object other, Object point) { throw new AssertionError("unexpected touchImpact"); }
        @Override public void weakBlast(Object bullet, Object hit) { throw new AssertionError("unexpected weakBlast"); }
        @Override public void logWeak(Object bullet, Object hit) { throw new AssertionError("unexpected logWeak"); }
        @Override public void logDoused(Object bullet, Object hit) { throw new AssertionError("unexpected logDoused"); }
        @Override public void logTouch(Object bullet, Object other, Object point, boolean mine, boolean theirs) { throw new AssertionError("unexpected logTouch"); }
        final List<String> log = new ArrayList<>();
        boolean old, client, on = true, water, server = true, burning, observer = true, failWatch;
        float radius = 1.7F, size = 3F;
        int inWaterCalls, calcCalls, radiusCalls;
        World fluids = new World().put(0, 0, 0, Liquid.WATER, 1);
        Point centre = new Point(.5,.5,.5);
        Fake(boolean old) { this.old = old; }
        @Override public boolean clientLevel(Object level) { assertSame(LEVEL,level); log.add("client"); return client; }
        @Override public boolean ballistics() { log.add("ballistics"); return on; }
        @Override public float blastRadius() { log.add("radius"); radiusCalls++; return radius; }
        @Override public boolean inWater(Object e) { assertSame(ENTITY,e); inWaterCalls++; log.add("inWater"); return water; }
        @Override public Object point(double x, double y, double z) { log.add("point"); return new Point(x,y,z); }
        @Override public TestPlace place(Object world, Object at) {
            assertSame(LEVEL,world); log.add("place");
            Point p = (Point)at;
            return old ? Old.place(fluids,p) : WaterBlastBase.place(fluids,p.x,p.y,p.z,FACTORY);
        }
        @Override public void watch(Object e) {
            assertSame(EXPLOSION,e); log.add("watch.read");
            if (observer) { log.add("watch.accept"); if(failWatch) throw new IllegalStateException("watch"); }
        }
        Object world(Object e) { assertSame(EXPLOSION,e); log.add("world"); return LEVEL; }
        @Override public boolean serverLevel(Object level) { assertSame(LEVEL,level); log.add("server"); return server; }
        @Override public Object origin(Object e) {
            assertSame(EXPLOSION,e); log.addAll(List.of("posX","posY","posZ")); return centre;
        }
        @Override public boolean incendiary(Object b) { assertSame(BULLET,b); log.add("incendiary"); return burning; }
        float size() { log.add("size"); return size++; }
        @Override public void send(Object e, Object level, Object at, WaterBlastBase.Found place, boolean fire) {
            assertSame(EXPLOSION,e); assertSame(LEVEL,level); assertSame(centre,at);
            float payloadSize = size();
            TestPlace p = (TestPlace)place;
            log.add("payload:" + bits(payloadSize) + ":" + fire + ":" + p);
            double range = 128 + size() * 2;
            log.add("send:" + bits(range));
        }
        float calc(float s, double k) {
            calcCalls++; log.add("calc:" + bits(s) + ":" + bits(k)); return (float)(s * 7 + k * 3);
        }
        ExplosiveShots explosions() {
            return (ExplosiveShots)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{ExplosiveShots.class},
                    (p,m,a) -> { if(m.getName().equals("world"))return world(a[0]); throw new AssertionError(m); });
        }
    }
    static long bits(double x) { return Double.doubleToRawLongBits(x); }
    static int bits(float x) { return Float.floatToRawIntBits(x); }
    static void same(TestPlace a, TestPlace b) {
        if(a == null) { assertNull(b); return; }
        assertNotNull(b); assertEquals(a.inWater,b.inWater); assertEquals(bits(a.above),bits(b.above));
        assertSame(a.liquid,b.liquid);
        if(a.surface == null)assertNull(b.surface);
        else { assertNotNull(b.surface); assertEquals(bits(a.surface.x),bits(b.surface.x));
            assertEquals(bits(a.surface.y),bits(b.surface.y)); assertEquals(bits(a.surface.z),bits(b.surface.z)); }
    }
    @AfterEach void clear() {
        // Clear directly so mutations of end cannot corrupt the next test.
        try {
            var f = WaterBlastBase.class.getDeclaredField("PROCESS"); f.setAccessible(true);
            ((ArrayDeque<?>)((ThreadLocal<?>)f.get(null)).get()).clear();
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
        Old.PROCESS.get().clear(); Old.BULLET.remove(); WaterBlastBase.BULLET.remove();
    }

    @Test void placeMatchesFrozenCodeAcrossGridAndBoundaries() {
        List<World> worlds = new ArrayList<>();
        worlds.add(new World());
        for(float h : new float[]{0,.25F,.875F, .9989989F, .999F,1}) {
            World w = new World();
            for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)w.put(x,0,z,Liquid.WATER,h);
            worlds.add(w);
        }
        for(int depth : new int[]{6,7,8,9,10}) {
            World w = new World();
            for(int y=0;y<=depth;y++)w.put(0,y,0,Liquid.WATER,1);
            worlds.add(w);
        }
        worlds.add(new World().put(0,0,0,Liquid.WATER,1).put(0,1,0,Liquid.LAVA,1));
        worlds.add(new World().put(1,0,0,Liquid.WATER,.5F).put(0,1,0,Liquid.LAVA,1));
        double[] xs = {-1.02,-1,-.02,-0.0,0,.019999999999,.02,.5,.98,.999,1,1.02};
        double[] ys = {-.02,-0.0,0,.02,.25,.3,Math.nextDown(.3),Math.nextUp(.3),.5,.8,.98,.999,1,1.02,1.3,1.5,1.875,2,2.02,7.5,8.5};
        for(World w:worlds)for(double x:xs)for(double y:ys)for(double z:new double[]{-.02,-0.0,.5,.999,1.02}) {
            Point p = new Point(x,y,z);
            same(Old.place(w,p),WaterBlastBase.place(w,x,y,z,FACTORY));
        }
    }
    @Test void surfaceIsBuiltBeforeNearRejection() {
        Factory f = new Factory();
        assertNull(WaterBlastBase.place(new World().put(0,0,0,Liquid.WATER,0),.5,1.5,.5,f));
        assertEquals(1,f.surfaces); assertEquals(0,f.places);
    }
    @Test void neighboursKeepXThenZThenYAndGapIsInclusive() {
        World w = new World().put(1,0,0,Liquid.WATER,.5F).put(0,1,0,Liquid.LAVA,1);
        same(Old.place(w,new Point(.999,.999,.5)),WaterBlastBase.place(w,.999,.999,.5,FACTORY));
        assertTrue(WaterBlastBase.place(new World().put(0,0,0,Liquid.WATER,0),.5,.3,.5,FACTORY).inWater());
    }
    private static void begin(Fake f) {
        if(f.old)Old.begin(LEVEL,.5,.5,.5,f);
        else WaterBlastBase.begin(LEVEL,.5,.5,.5,f,f);
    }
    private static void end(Fake f) { if(f.old)Old.end();else WaterBlastBase.end(); }
    private static List<Long> sample(Fake f) {
        List<Long> out = new ArrayList<>();
        for(float s:new float[]{-0F,0F,.3F,8F,Float.MIN_VALUE,Float.MAX_VALUE,Float.POSITIVE_INFINITY})
            for(double k:new double[]{-0.0,0,.2,7,Double.MIN_VALUE,Double.POSITIVE_INFINITY}) {
                out.add((long)bits(f.old?Old.size(s):WaterBlastBase.size(s)));
                out.add(bits(f.old?Old.distance(k,ENTITY,f):WaterBlastBase.distance(k,ENTITY,f)));
                out.add(bits(f.old?Old.knockback(k,ENTITY,f):WaterBlastBase.knockback(k,ENTITY,f)));
                out.add((long)bits(f.old?Old.damage(s,k,ENTITY,f::calc,f):WaterBlastBase.damage(s,k,ENTITY,f::calc,f)));
            }
        return out;
    }
    private static void samples(Fake a, Fake b) {
        var expected = sample(a);
        var actual = sample(b);
        assertEquals(expected.size(), actual.size());
        for(int i=0;i<expected.size();i++)assertEquals(expected.get(i),actual.get(i),"sample " + i);
    }
    @Test void dryWetNestingAndAllDamageReadsMatch() {
        Fake a = new Fake(true), b = new Fake(false);
        samples(a,b); assertEquals(0,b.inWaterCalls);
        for(float radius:new float[]{.25F,1F,1.7F,Float.NaN})for(boolean water:new boolean[]{false,true}) {
            a.radius=b.radius=radius; a.water=b.water=water;
            begin(a);begin(b); samples(a,b);
            // DRY must hide the outer Wet and must not read radius or inWater.
            a.client=b.client=true;
            int n = b.inWaterCalls, r = b.radiusCalls;
            begin(a);begin(b); samples(a,b);
            assertEquals(n,b.inWaterCalls);assertEquals(r,b.radiusCalls);
            end(a);end(b);samples(a,b);
            a.client=b.client=false; end(a);end(b);
        }
        assertEquals(a.log,b.log);assertEquals(a.calcCalls,b.calcCalls);assertEquals(a.inWaterCalls,b.inWaterCalls);
        end(a);end(b);end(a);end(b);
        samples(a,b);
    }
    @Test void wetOverWetAndWetOverDryRestoreEachOuterState() {
        Fake a = new Fake(true), b = new Fake(false);
        a.on=b.on=false;begin(a);begin(b);samples(a,b);
        a.on=b.on=true;begin(a);begin(b);samples(a,b);
        a.radius=b.radius=2.75F;begin(a);begin(b);samples(a,b);
        end(a);end(b);samples(a,b);
        RuntimeException failure=new RuntimeException("calc");
        WaterBlastBase.Damage throwing=(s,k)->{throw failure;};
        assertSame(failure,assertThrows(RuntimeException.class,()->Old.damage(3,2,ENTITY,throwing,a)));
        assertSame(failure,assertThrows(RuntimeException.class,()->WaterBlastBase.damage(3,2,ENTITY,throwing,b)));
        end(a);end(b);samples(a,b);end(a);end(b);samples(a,b);
        assertEquals(a.log,b.log);
    }
    @Test void beginGuardsAvoidPlaceAndRadiusReads() {
        for(int scenario=0;scenario<6;scenario++) {
            Fake a = new Fake(true), b = new Fake(false);
            if(scenario==0)a.client=b.client=true;
            if(scenario==1)a.on=b.on=false;
            if(scenario==2)a.fluids=b.fluids=new World();
            if(scenario==3)a.fluids=b.fluids=new World().put(0,0,0,Liquid.LAVA,1);
            if(scenario==4)a.fluids=b.fluids=new World().put(0,0,0,Liquid.WATER,0);
            begin(a);begin(b);
            assertEquals(a.log,b.log);
            assertEquals(scenario==5?1:0,b.radiusCalls);
            assertEquals(bits(Old.size(3)),bits(WaterBlastBase.size(3)));
            end(a);end(b);
        }
    }
    @Test void announceMatchesObserverGuardsBulletAndSizeReadOrder() {
        for(int scenario=0;scenario<7;scenario++) {
            Fake a = new Fake(true), b = new Fake(false);
            if(scenario==0)a.server=b.server=false;
            if(scenario==1)a.fluids=b.fluids=new World();
            if(scenario==3)a.burning=b.burning=true;
            if(scenario==4)a.observer=b.observer=false;
            if(scenario==5)a.failWatch=b.failWatch=true;
            if(scenario==6) { a.server=b.server=false; a.failWatch=b.failWatch=true; }
            if(scenario>=3) { Old.BULLET.set(BULLET);WaterBlastBase.BULLET.set(BULLET); }
            else { Old.BULLET.remove();WaterBlastBase.BULLET.remove(); }
            if(a.failWatch) {
                assertThrows(IllegalStateException.class,()->Old.announce(EXPLOSION,a));
                assertThrows(IllegalStateException.class,()->WaterBlastBase.announce(EXPLOSION,b,b.explosions()));
            } else {
                Old.announce(EXPLOSION,a);
                WaterBlastBase.announce(EXPLOSION,b,b.explosions());
            }
            assertEquals(a.log,b.log,"scenario "+scenario);
            assertEquals(a.size,b.size);
        }
    }

    // Frozen pre-W1a implementation; only game reads and types are replaced by fakes.
    static final class Old {
        static final double GAP = 0.3, NEAR = 1.0;
        static final int DEPTH = 8;
        static final float ABOVE = 0.5F;
        static int floor(double v) { return (int) Math.floor(v); }
    public static TestPlace place(LiquidPath.Fluids w, Point p) {
        TestPlace at = place0(w, p);
        if (at != null) return at;
        final double e = 0.02;
        for (Point d : new Point[] {new Point(e, 0, 0), new Point(-e, 0, 0), new Point(0, 0, e), new Point(0, 0, -e), new Point(0, e, 0), new Point(0, -e, 0)}) {
            Point q = p.add(d);
            if (w.at(floor(q.x), floor(q.y), floor(q.z)) == null) continue;
            at = place0(w, q);
            if (at != null) return at;
        }
        return null;
    }

    private static TestPlace place0(LiquidPath.Fluids w, Point p) {
        int x = floor(p.x), y = floor(p.y), z = floor(p.z);
        LiquidPath.Cell c = w.at(x, y, z);
        int cy = y;
        if (c == null || p.y > y + c.height() + 1e-9) {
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
            LiquidPath.Cell up = w.at(x, cy + 1, z);
            if (up == null || up.liquid() != c.liquid()) break;
            c = up;
            cy++;
            top = cy + c.height();
            k++;
        }
        Point surface = k >= DEPTH ? null : new Point(p.x, top, p.z);
        double above = Math.max(0, p.y - top);
        if (above > NEAR) return null;
        return new TestPlace(above <= GAP, above, surface, c.liquid());
    }


        record Wet(float mult) {}
        static final ThreadLocal<ArrayDeque<Object>> PROCESS = ThreadLocal.withInitial(ArrayDeque::new);
        static final Object DRY = new Object();
        static final ThreadLocal<Object> BULLET = new ThreadLocal<>();
        static void begin(Object world, double x, double y, double z, Fake f) {
            Object state = DRY;
            if (!f.clientLevel(world) && f.ballistics()) {
                TestPlace p = (TestPlace) f.place(world, f.point(x, y, z));
                if (p != null && p.inWater() && p.liquid() == Liquid.WATER) state = new Wet(Math.max(1F, f.blastRadius()));
            }
            PROCESS.get().push(state);
        }
        static void end() {
            ArrayDeque<Object> s = PROCESS.get();
            if (!s.isEmpty()) s.pop();
        }
        static Wet wet() {
            Object s = PROCESS.get().peek();
            return s instanceof Wet w ? w : null;
        }
        static float size(float size) {
            Wet w = wet();
            return w == null ? size : size * w.mult;
        }
        static double distance(double scaled, Object e, Fake f) {
            Wet w = wet();
            return w == null || f.inWater(e) ? scaled : scaled * w.mult;
        }
        static double knockback(double knockback, Object e, Fake f) {
            Wet w = wet();
            return w == null || f.inWater(e) ? knockback : knockback * ABOVE;
        }
        static float damage(float size, double knockback, Object e, WaterBlastBase.Damage calc, Fake f) {
            Wet w = wet();
            if (w == null || f.inWater(e)) return calc.of(size, knockback);
            return calc.of(size / w.mult, knockback / ABOVE) * ABOVE;
        }
        static void announce(Object e, Fake f) {
            f.watch(e);
            Object level = f.world(e);
            if (!f.serverLevel(level)) return;
            Object at = f.origin(e);
            TestPlace p = (TestPlace) f.place(level, at);
            if (p == null) return;
            Object b = BULLET.get();
            boolean incendiary = b != null && f.incendiary(b);
            f.send(e, level, at, p, incendiary);
        }
    }
}
