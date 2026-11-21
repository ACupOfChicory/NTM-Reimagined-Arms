package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.function.*;
import org.junit.jupiter.api.*;
import acup.gunfeel.TestLog;
import acup.gunfeel.host.*;
import acup.gunfeel.water.LiquidEvents.Liquid;

/** Frozen impact code against the same read-counting fake objects as the base. */
class WaterImpactBaseTest {
    static Fake F;
    record Point(double x, double y, double z) {
        @Override public String toString() { return Long.toHexString(Double.doubleToRawLongBits(x)) + ":" +
                Long.toHexString(Double.doubleToRawLongBits(y)) + ":" + Long.toHexString(Double.doubleToRawLongBits(z)); }
    }
    static final Point FROM = new Point(-0.0, Double.MIN_VALUE, -3.5), TO = new Point(4, 2, -0.0);
    static final Point AT = new Point(Math.nextUp(1.0), -.0, Double.MAX_VALUE);
    static final class Config {
        final WaterClass.Fuze kind;
        final boolean fire;
        Config(WaterClass.Fuze kind, boolean fire) { this.kind=kind; this.fire=fire; }
        WaterClass.Fuze fuze() { F.log.add("fuze"); return kind; }
        boolean incendiary() { F.log.add("incendiary"); return fire; }
        @Override public boolean equals(Object o) { return o instanceof Config; }
        @Override public int hashCode() { return 1; }
    }
    static final class Hit {
        final Point at;
        Hit(Point at) { this.at=at; }
        Point getLocation() { F.log.add("location"); return at; }
    }
    static final class Bullet {
        final String name;
        Config config;
        Object owner;
        long shot=5;
        boolean removed, alive=true, met=true;
        Point gone;
        int geometry=2;
        Bullet(String name, Config c, Object owner) { this.name=name;this.config=c;this.owner=owner; }
        Config config() { F.log.add(name+".config"); return config; }
        World level() { F.log.add(name+".level"); return F.world; }
        Object getThrower() {
            F.log.add(name+".owner");
            if(F.ownerEffect) config=null;
            return owner;
        }
        boolean isRemoved() { F.log.add(name+".removed"); return removed; }
        boolean isAlive() { F.log.add(name+".alive"); return alive; }
        Point position() { F.log.add(name+".position"); return TO; }
        Point gunfeel$goneAt() { F.log.add(name+".gone"); return gone; }
        void gunfeel$goneAt(Point at) { F.log.add(name+".gone="+at); gone=at; }
        long gunfeel$shot() { F.log.add(name+".shot"); return shot; }
        void discard() { F.log.add(name+".discard"); removed=true; }
        int getId() { F.log.add(name+".id"); return name.hashCode(); }
        Box getBoundingBox() { F.log.add(name+".box"); return new Box(this); }
    }
    static final class Box {
        final Bullet other;
        Box(Bullet other) { this.other=other; }
        Box inflate(double n) { F.log.add("inflate:"+Double.doubleToRawLongBits(n)); return this; }
        boolean contains(Point p) {
            F.log.add("contains:"+(p==FROM?"from":p==TO?"to":"gone"));
            return p==FROM ? other.geometry==1 : other.geometry==3;
        }
        Optional<Point> clip(Point from, Point to) {
            F.log.add("clip");return other.geometry==2?Optional.of(AT):Optional.empty();
        }
    }
    static final class AABB {
        AABB(Point from, Point to) { F.log.add("area:"+from+":"+to); }
        AABB inflate(double n) { F.log.add("area.inflate:"+Double.doubleToRawLongBits(n));return this; }
    }
    static final class Place implements WaterBlastBase.Found {
        public boolean inWater() { F.log.add("inWater");return F.wet; }
        public Liquid liquid() { F.log.add("liquid");return F.liquid; }
    }
    static final class World {
        boolean isClientSide() { F.log.add("client");return F.client; }
        Place place(Point at) { F.log.add("place:"+at);return F.noPlace?null:new Place(); }
        List<Bullet> getEntitiesOfClass(Class<Bullet> type, AABB area, Predicate<Bullet> predicate) {
            F.log.add("candidates");
            List<Bullet> selected=new ArrayList<>();
            for(Bullet b:F.pool)if(predicate.test(b))selected.add(b);
            return selected;
        }
    }
    static final class EntityHitResult {
        final Bullet other; final Point point;
        EntityHitResult(Bullet other, Point point) {
            F.log.add("entityHit:"+other.name+":"+point);this.other=other;this.point=point;
        }
    }
    interface Hits { void gunfeel$impact(EntityHitResult hit); }
    static final class Fake implements WaterImpactBase.Settings {
        final List<String> log=new ArrayList<>();
        final World world=new World();
        final Object owner=new Object();
        final Bullet b=new Bullet("b",new Config(WaterClass.Fuze.IMPACT,false),owner);
        final Bullet o=new Bullet("o",new Config(WaterClass.Fuze.IMPACT,false),new Object());
        final List<Bullet> pool=new ArrayList<>();
        final Hit hit=new Hit(AT);
        boolean client, on=true, fuzeOn=true, wet=true, noPlace, surface, ownerEffect, removeOnHit=true, failHit;
        Liquid liquid=Liquid.WATER;
        final WaterShots water=proxy(WaterShots.class,this::water);
        final ExplosiveShots shots=proxy(ExplosiveShots.class,this::shots);
        // the bullet's own operations: the same answers as before, through NtmBullets (discard was WaterShots')
        final acup.gunfeel.host.NtmBullets bullets=proxy(acup.gunfeel.host.NtmBullets.class,(n,a)->n.equals("discard")?water(n,a):shots(n,a));
        @Override public boolean ballistics() { log.add("ballistics");return on; }
        @Override public boolean fuze() { log.add("fuzeSetting");return fuzeOn; }
        boolean met(Bullet b) { log.add(b.name+".met");return b.met; }
        boolean surfaceHit(Bullet b, Hit h) { log.add("surface");return surface; }
        void weakBlast(Bullet b, Hit h) { log.add("weakBlast"); h.getLocation(); b.level(); b.getThrower(); b.config(); b.config(); }
        void log(int id, String event, Object... values) { log.add("log:"+id+":"+event+":"+Arrays.toString(values)); }
        void impact(Bullet b, EntityHitResult hit) {
            log.add("impact:"+b.name);
            if(failHit)throw new IllegalStateException("impact");
            if(removeOnHit)b.removed=true;
        }
        Object shots(String n,Object[] a) {
            Bullet b=(Bullet)a[0];
            return switch(n) {
                case "client" -> b.level().isClientSide();
                case "config" -> b.config();
                case "level" -> b.level();
                case "thrower" -> b.getThrower();
                case "removed" -> b.isRemoved();
                default -> throw new AssertionError(n);
            };
        }
        Object water(String n,Object[] a) {
            return switch(n) {
                case "location" -> ((Hit)a[0]).getLocation();
                case "goneAt" -> {
                    Bullet b=(Bullet)a[0];
                    if(a.length==1)yield b.gunfeel$goneAt();
                    b.gunfeel$goneAt((Point)a[1]);yield null;
                }
                case "shot" -> ((Bullet)a[0]).gunfeel$shot();
                case "met" -> met((Bullet)a[0]);
                case "fuze" -> ((Config)a[0]).fuze();
                case "incendiaryConfig" -> ((Config)a[0]).incendiary();
                case "position" -> ((Bullet)a[0]).position();
                case "discard" -> { ((Bullet)a[0]).discard();yield null; }
                case "surfaceHit" -> surfaceHit((Bullet)a[0],(Hit)a[1]);
                case "place" -> ((World)a[0]).place((Point)a[1]);
                case "touchArea" -> new AABB((Point)a[0],(Point)a[1]).inflate(1.0);
                case "candidates" -> {
                    Bullet b=(Bullet)a[1];
                    yield ((World)a[0]).getEntitiesOfClass(Bullet.class,(AABB)a[2],
                        o -> o!=b && o.isAlive() && o.config()!=null && met(o));
                }
                case "touchPoint" -> {
                    Box box=((Bullet)a[0]).getBoundingBox().inflate(0.1);
                    Point from=(Point)a[1],to=(Point)a[2];
                    yield box.contains(from)?from:box.clip(from,to).orElse(box.contains(to)?to:null);
                }
                case "touchImpact" -> {
                    assertTrue(a[2]==FROM || a[2]==TO || a[2]==AT, "the original point token");
                    impact((Bullet)a[0],new EntityHitResult((Bullet)a[1],(Point)a[2]));yield null;
                }
                case "weakBlast" -> { weakBlast((Bullet)a[0],(Hit)a[1]);yield null; }
                case "logWeak", "logDoused" -> {
                    Bullet b=(Bullet)a[0];Hit h=(Hit)a[1];
                    log(b.getId(),"water",n.equals("logWeak")?"weak":"doused","at",h.getLocation());yield null;
                }
                case "logTouch" -> {
                    Bullet b=(Bullet)a[0],o=(Bullet)a[1];
                    log(b.getId(),"water","touch","other",o.getId(),"at",a[2],"mine",a[3],"theirs",a[4]);yield null;
                }
                default -> throw new AssertionError(n);
            };
        }
    }
    interface Call { Object invoke(String name,Object[] args); }
    static <T> T proxy(Class<T> type,Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},
                (p,m,a)->call.invoke(m.getName(),a)));
    }
    @AfterEach void clear() { TestLog.server=false;WaterBlastBase.BULLET.remove();Old.BULLET.remove();F=null; }
    record Result(List<String> log, boolean removed, Point gone, int searches, int sameShots, int touches, String result) {}
    static Result run(boolean old,Consumer<Fake> setup,Consumer<Boolean> action) {
        Fake f=new Fake();F=f;setup.accept(f);
        Old.searches=Old.sameShots=Old.touches=0;
        WaterImpactBase.searches=WaterImpactBase.sameShots=WaterImpactBase.touches=0;
        Old.BULLET.remove();WaterBlastBase.BULLET.remove();
        String result="ok";
        try { action.accept(old); }catch(IllegalStateException e) { result=e.getMessage(); }
        return new Result(List.copyOf(f.log),f.b.removed,f.b.gone,
            old?Old.searches:WaterImpactBase.searches,old?Old.sameShots:WaterImpactBase.sameShots,
            old?Old.touches:WaterImpactBase.touches,result);
    }
    static void compare(Consumer<Fake> setup,Consumer<Boolean> action) {
        assertEquals(run(true,setup,action),run(false,setup,action));
    }
    static void impact(boolean old,Bullet b,Hit h,Runnable r) {
        if(old)Old.impact(b,h,r);else WaterImpactBase.impact(b,h,r,F.water,F.shots,F.bullets,F);
    }
    static Object context(boolean old) { return old?Old.BULLET.get():WaterBlastBase.BULLET.get(); }
    @Test void impactGuardsGoneAtExceptionsAndNestedContextMatch() {
        for(int i=0;i<16;i++) {
            final int s=i;
            compare(f->{f.client=s==1;f.on=s!=2;if(s==3)f.b.config=null;if(s==4)f.b.gone=TO;},old-> {
                Bullet prior=s>=8?F.o:null;
                if(old)Old.BULLET.set(prior);else WaterBlastBase.BULLET.set(prior);
                try {
                    impact(old,F.b,F.hit,()-> {
                        F.log.add("callback:"+(context(old)==F.b));
                        if(s==5||s==9)throw new IllegalStateException("callback");
                        if(s>=6)try {
                            impact(old,F.o,F.hit,()-> {
                                F.log.add("nested:"+(context(old)==F.o));
                                if(s==10)throw new IllegalStateException("nested");
                            });
                        } finally { assertSame(F.b,context(old)); }
                        F.log.add("afterNested:"+(context(old)==F.b));
                        F.b.removed=s!=7;
                    });
                } finally { assertSame(prior,context(old)); }
            });
        }
    }
    @Test void lambdaBranchesGuardsSavedConfigAndLogReadsMatch() {
        for(WaterClass.Fuze kind:WaterClass.Fuze.values())for(int i=0;i<16;i++) {
            final int s=i;
            compare(f-> {
                f.b.config=new Config(kind,(s&1)!=0);f.client=s==2;f.on=s!=3;
                if(s==4)f.b.config=null;
                f.wet=s!=5;f.noPlace=s==6;f.liquid=s==7?Liquid.LAVA:s==8?Liquid.OTHER:Liquid.WATER;
                f.surface=s==9;f.ownerEffect=s==10;TestLog.server=(s&2)==0;
            },old-> {
                BiConsumer<Object,Object> c=old?Old.lambda(F.b,F.hit):
                    WaterImpactBase.lambda(F.b,F.hit,F.water,F.shots,F.bullets,F);
                F.log.add("lambda:"+(c!=null));
                if(c!=null)c.accept(new Object(),new Object());
            });
        }
    }
    @Test void touchAllGuardsGeometryOwnershipRemovalAndCountersMatch() {
        for(int i=0;i<160;i++) {
            final int s=i;
            compare(f-> {
                f.b.config=new Config(s%3==0?WaterClass.Fuze.WEAK:s%3==1?WaterClass.Fuze.NONE:WaterClass.Fuze.IMPACT,false);
                f.o.config=new Config(s%4==0?WaterClass.Fuze.NONE:WaterClass.Fuze.IMPACT,false);
                f.o.geometry=s%4;f.wet=s%5!=0;f.b.removed=s%7==0;f.b.gone=s%2==0?AT:null;
                f.removeOnHit=s%3==0;f.failHit=s==11;f.ownerEffect=s==13;
                if(s%6==0) { f.o.config=f.b.config;f.o.owner=f.b.owner; }
                if(s%9==0)f.o.shot++;
                if(s>=145) { f.client=s==145;f.on=s!=146;f.fuzeOn=s!=147;f.b.met=s!=148;if(s==149)f.b.config=null; }
                TestLog.server=s%2==0;
                f.pool.add(f.b);
                Bullet dead=new Bullet("dead",f.o.config,f.owner);dead.alive=false;f.pool.add(dead);
                Bullet noConfig=new Bullet("null",null,f.owner);f.pool.add(noConfig);
                Bullet dry=new Bullet("dry",f.o.config,f.owner);dry.met=false;f.pool.add(dry);
                if(s!=150)f.pool.add(f.o);
                if(s%10==0 && s!=150) {
                    Bullet next=new Bullet("next",new Config(WaterClass.Fuze.IMPACT,false),new Object());
                    next.geometry=1;f.pool.add(next);
                }
            },old-> {
                if(old)Old.touch(F.b,FROM);else WaterImpactBase.touch(F.b,FROM,F.water,F.shots,F.bullets,F);
            });
        }
    }
    @Test void sameShotUsesIdentityAndShortCircuitsEveryGetter() {
        for(int i=0;i<6;i++) {
            final int s=i;
            compare(f-> {
                if(s!=0)f.o.config=f.b.config;
                if(s==2)f.o.shot++;
                if(s>=3)f.o.owner=f.b.owner;
                f.ownerEffect=s==5;
            },old->F.log.add("same:"+ (old?Old.sameShot(F.b,F.o):WaterImpactBase.sameShot(F.b,F.o,F.water,F.shots,F.bullets))));
        }
    }
    @Test void missingWaterOperationsAllThrow() throws Exception {
        for(var m:WaterShots.class.getDeclaredMethods()) {
            Object[] args=new Object[m.getParameterCount()];
            Class<?>[] types=m.getParameterTypes();
            for(int i=0;i<types.length;i++) {
                if(types[i]==boolean.class)args[i]=false;
                else if(types[i]==double.class)args[i]=0.0;
                else if(types[i]==int.class)args[i]=0;
            }
            var e=assertThrows(java.lang.reflect.InvocationTargetException.class,()->m.invoke(WaterShots.MISSING,args));
            assertInstanceOf(UnsupportedOperationException.class,e.getCause(),m.getName());
        }
    }

    static final class Old {
        static final float WEAK_RANGE=2.5F, WEAK_DAMAGE=.25F, WEAK_PUSH=.25F;
        static final double TOUCH=.1;
        static final ThreadLocal<Bullet> BULLET=new ThreadLocal<>();
    // NTM's onImpact (MixinWaterImpact): `original` runs it as it is; what water changes is its onImpact lambda (lambda)
    public static void impact(Bullet bullet, Hit hit, Runnable original) {
        if (bullet.level().isClientSide() || bullet.config() == null || !F.ballistics()) {
            original.run();
            return;
        }
        Bullet previous = BULLET.get();
        BULLET.set(bullet);
        try {
            original.run();
            if (bullet.isRemoved() && bullet.gunfeel$goneAt() == null) bullet.gunfeel$goneAt(hit.getLocation());
        } finally {
            if (previous == null) BULLET.remove();
            else BULLET.set(previous);
        }
    }

    // NTM's onImpact calls the config's onImpact lambda (MixinExplosiveBullet): in water b75_inc's goes off as a small
    // blast, and what sets alight does not (the rest of NTM's impact, onRicochet and onEntityHit, goes on as for a
    // plain bullet). The lambda to call instead, or null for NTM's own. Inside NTM's onImpact, so the mod's own steps
    // around it (the damage × f² where the creature is, the piercing, the block rules) count these too.
    public static java.util.function.@org.jspecify.annotations.Nullable BiConsumer<Object, Object> lambda(Bullet bullet, Hit hit) {
        if (bullet.level().isClientSide() || bullet.config() == null || !F.ballistics()) return null;
        Config c = bullet.config();
        WaterClass.Fuze fuze = c.fuze();
        if (fuze == WaterClass.Fuze.WEAK && wet(bullet, hit)) return (x, h) -> {
            if (TestLog.server) F.log(bullet.getId(), "water", "weak", "at", hit.getLocation());
            weakBlast(bullet, hit);
            bullet.discard();
        };
        if (fuze == WaterClass.Fuze.NONE && c.incendiary() && wet(bullet, hit)) return (x, h) -> {
            if (TestLog.server) F.log(bullet.getId(), "water", "doused", "at", hit.getLocation());
        };
        return null;
    }

    // the point hit is in water or on its surface (or the surface fuze's own hit)
    public static boolean wet(Bullet bullet, Hit hit) {
        if (F.surfaceHit(bullet, hit)) return true;
        return wet(bullet, hit.getLocation());
    }

    public static boolean wet(Bullet e, Point at) {
        Place p = e.level().place(at);
        return p != null && p.inWater() && p.liquid() != Liquid.LAVA;
    }

    static void weakBlast(Bullet bullet, Hit hit) { F.weakBlast(bullet, hit); }

    // does this bullet go off at a touch where it is now: an explosive one always, b75_inc in water
    static boolean goesOff(Bullet b) {
        WaterClass.Fuze f = b.config().fuze();
        return f == WaterClass.Fuze.IMPACT || f == WaterClass.Fuze.WEAK && wet(b, b.position());
    }

    // pellets of one shot: the same shooter, the same config, made the same tick (WaterBullet.gunfeel$shot). Not the
    // ticks they lived: one pellet's touch runs after its own tick and before the next one's, a tick apart
    public static boolean sameShot(Bullet a, Bullet b) {
        return a.config() == b.config() && a.gunfeel$shot() == b.gunfeel$shot() && a.getThrower() == b.getThrower();
    }

    // for ExplosiveCheck: the searches for other bullets, the pairs of one shot left alone and the touches that set one
    // off, since the server started
    public static int searches, sameShots, touches;

    // after the bullet's tick (MixinThrowableHit), the server: did its path from `from` touch another bullet, and was
    // either an explosive. Only bullets that have met water touch: in the air NTM's bullets pass each other, and the
    // search is not made
    public static void touch(Bullet b, Point from) {
        // a bullet gone this tick (water stopped it, it hit a block) still met what lay on its path
        if (b.level().isClientSide() || b.config() == null || !F.ballistics() || !F.fuze() || !F.met(b)) return;
        // one gone at an impact: up to where it hit (NTM has moved it on past it), not up to where it is
        Point gone = b.gunfeel$goneAt();
        Point to = b.isRemoved() && gone != null ? gone : b.position();
        AABB area = new AABB(from, to).inflate(1.0);
        boolean mine = !b.isRemoved() && goesOff(b);
        searches++;
        for (Bullet o : b.level().getEntitiesOfClass(Bullet.class, area,
                o -> o != b && o.isAlive() && o.config() != null && F.met(o))) {
            boolean theirs = goesOff(o);
            if (!mine && !theirs) continue;
            Box box = o.getBoundingBox().inflate(TOUCH);
            Point at = box.contains(from) ? from : box.clip(from, to).orElse(box.contains(to) ? to : null);
            if (at == null) continue;
            if (sameShot(b, o)) {
                sameShots++;
                continue;
            }
            touches++;
            if (TestLog.server) F.log(b.getId(), "water", "touch", "other", o.getId(), "at", at, "mine", mine, "theirs", theirs);
            if (mine) F.impact(b, new EntityHitResult(o, at));
            if (theirs && !o.isRemoved()) F.impact(o, new EntityHitResult(b, at));
            if (b.isRemoved()) return;
        }
    }


    }
}
