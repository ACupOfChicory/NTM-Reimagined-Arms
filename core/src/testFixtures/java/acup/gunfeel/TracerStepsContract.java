package acup.gunfeel;

import java.util.*;
import java.util.function.*;
import acup.gunfeel.water.LiquidPath;
import acup.gunfeel.water.LiquidEvents;
import acup.gunfeel.water.WaterClass;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** K6 differential contract. Both paths use the same game fakes and complete observable journal. */
public abstract class TracerStepsContract {
    protected abstract void oldStep(Shot shot, ClientLevel level, double t);
    protected abstract void oldStrike(Shot shot);
    public static Scene scene;
    public static float waterHole = 1F;
    public static Vec3 scratch;
    public static final double[] VEC = new double[3];
    public static final Set<String> PANELS = Set.of("hbm:steel_corner", "hbm:steel_wall");
    /** the game's TracerShots as the flight staff sees it (K7): the pieces begun this frame, BOUNCED here */
    public static final class Shots {
        public java.lang.Iterable<Shot> bounced() { return BOUNCED; }
        public void bounce(Shot s) { BOUNCED.add(s); }
    }
    public static final Shots SHOTS = new Shots();
    public static final List<Shot> BOUNCED = new ArrayList<>() {
        @Override public boolean add(Shot s) { log("BOUNCED.add", shotValue(s)); return super.add(s); }
    };

    public static String value(Object o) {
        if (o == null) return "null";
        if (o instanceof Double n) return Long.toHexString(Double.doubleToRawLongBits(n));
        if (o instanceof Float n) return Integer.toHexString(Float.floatToRawIntBits(n));
        if (o.getClass().isArray()) {
            StringBuilder b = new StringBuilder("[");
            for (int i = 0; i < java.lang.reflect.Array.getLength(o); i++) b.append(value(java.lang.reflect.Array.get(o, i))).append(',');
            return b.append(']').toString();
        }
        if (o instanceof Collection<?> c) { StringBuilder b = new StringBuilder("["); for (Object e : c) b.append(value(e)).append(','); return b.append(']').toString(); }
        if (o.getClass().isRecord()) {
            StringBuilder b = new StringBuilder(o.getClass().getSimpleName()).append('[');
            try { for (var c : o.getClass().getRecordComponents()) b.append(value(c.getAccessor().invoke(o))).append(','); }
            catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            return b.append(']').toString();
        }
        return o.toString();
    }
    public static void log(String event, Object... args) { scene.log.add(event + value(args)); scene.coverage.add(event); }
    public static void dbg(String fmt, Object... args) { if (scene.debug) log("dbg:" + fmt, args); }

    public static final class Scene {
        final int index;
        final long seed;
        final boolean logging, debug;
        final List<String> log = new ArrayList<>();
        final Set<String> coverage = new HashSet<>();
        final ClientLevel level = new ClientLevel();
        final BulletConfig config = new BulletConfig();
        final List<BlockHitResult> blocks = new ArrayList<>();
        final List<Entity> entities = new ArrayList<>();
        final List<HitReports.Met> met = new ArrayList<>();
        final Vec3 velocity;
        final double checked, confirmed, waterF;
        final long life;
        int cursor;
        Shot active;
        Random rng;
        final boolean failHole;
        Scene(int index, long seed) {
            this.index = index; this.seed = seed;
            Random r = new Random(seed);
            logging = index % 3 != 0; debug = index % 4 == 0; failHole = index % 137 == 0;
            config.doesPenetrate = index % 7 == 0;
            config.onImpact = index % 13 == 0 ? "impact" : null;
            config.onRicochet = index % 5 != 0 ? BulletConfig.LAMBDA_STANDARD_RICOCHET : null;
            config.maxRicochetCount = 1 + index % 4;
            config.ricochetAngle = index % 2 == 0 ? 90F : r.nextFloat() * 90F;
            config.selfDamageDelay = index % 3;
            double vy = index % 10 == 4 ? -.03 : -.2 - r.nextDouble();
            velocity = index % 97 == 0 ? Vec3.ZERO : index % 101 == 0 ? new Vec3(Double.longBitsToDouble(0x7ff8000000000001L), 0, 0)
                    : new Vec3(2 + r.nextDouble() * 18, vy, (r.nextDouble() - .5) * .4);
            checked = index % 17 == 0 ? .2 : 0;
            confirmed = index % 19 == 0 ? r.nextDouble() * 2 : Double.NaN;
            life = index % 29 == 0 ? 1 : 3 + index % 8;
            waterF = index % 31 == 0 ? 0 : index % 23 == 0 ? .4 : 1;
            int count = index % 23 == 0 ? 18 : index % 6;
            for (int i = 0; i < count; i++) {
                double x = .2 + i * (.25 + r.nextDouble() * .3);
                Vec3 p = new Vec3(x, .8, .5);
                Direction face = Direction.values()[(index + i) % 6];
                blocks.add(new BlockHitResult(p, face, new BlockPos(i, 0, 0), (index + i) % 2 == 0));
            }
            entities.add(new Entity(11, new Vec3(.1 + r.nextDouble(), .8, .5)));
            entities.add(new Entity(12, new Vec3(9 + r.nextDouble(), .8, .5)));
            for (int i = 0; i < index % 4; i++) met.add(new HitReports.Met(.1 + i * 2 + r.nextDouble() * .2,
                    entities.get(i % 2), "zone" + i, new Vec3(i, .8, .5)));
        }
        Shot reset() {
            scene = this; log.clear(); coverage.clear(); cursor = 0; rng = new Random(seed); waterHole = 1F; scratch = null; BOUNCED.clear();
            Shot s = new Shot();
            if (index % 13 == 1) s.pierced.add(new BlockPos(0, 0, 0));
            if (index % 37 == 0) { Shot b = new Shot(); b.born = s.born + 1; BOUNCED.add(b); }
            if (index % 41 == 0) s.waterCut = s.checked;
            if (index % 43 == 0) s.end = .1;
            log.clear();
            return s;
        }
    }

    public static final class Shot {
        int id = scene.index % 3 == 0 ? -1 : scene.index;
        BulletConfig config = scene.config;
        int owner = 7;
        Vec3 start = new Vec3(0, scene.index % 10 == 4 ? 1.01 : 1.2, .5), v = scene.velocity, eye = scene.index % 8 == 0 ? new Vec3(-.2, 1.3, .5) : null;
        float g = scene.index % 97 == 0 ? 0 : .03F;
        double speed = TracerFlight.speed(v.x, v.y, v.z), born = .25, rootBorn = scene.index % 2 == 0 ? 0 : .25;
        long lifeTicks = scene.life;
        double checked = scene.checked, end = Double.NaN, confirmedEnd = scene.confirmed;
        boolean reports = scene.index % 2 == 0, struck, whizzed = scene.index % 5 == 0, suppressed = scene.index % 7 == 0;
        float damage = scene.index % 71 == 0 ? Float.intBitsToFloat(0x7fc00001) : 5 + scene.index % 9;
        final Object penetration = "penetration";
        final Set<BlockPos> pierced = new HashSet<>() {
            @Override public boolean contains(Object pos) { boolean known = super.contains(pos); log("known",pos,known); if(known)scene.coverage.add("known:true"); return known; }
            @Override public boolean add(BlockPos pos) { log("pierced.add",pos); return super.add(pos); }
        };
        int ricochets = scene.index / 4 % 4;
        double waterF = scene.waterF, waterOpened;
        int waterSkips = scene.index % 3, waterTick = -1;
        double waterCut = Double.NaN;
        LiquidPath.Result waterPath;
        boolean waterFuzed;
        Shot waterNext;
        ArrayList<Object[]> waterFx;
        Shot() {}
        Shot(Shot from, Vec3 start, Vec3 v, double born, long life) {
            copy(from, start, v, born, life); ricochets = from.ricochets + 1; checked = TracerFlight.BOUNCED_CHECKED;
            log("new Shot:bounce", shotValue(this));
        }
        Shot(Shot from, Vec3 start, Vec3 v, double born, long life, double f, int skips, float damage) {
            copy(from, start, v, born, life); waterF = f; waterSkips = skips; this.damage = damage;
            waterOpened = from.waterPath != null ? from.waterPath.opened : from.waterOpened;
            log("new Shot:water", shotValue(this));
        }
        void copy(Shot from, Vec3 start, Vec3 v, double born, long life) {
            id = from.id; config = from.config; owner = from.owner; this.start = start; this.v = v; this.born = born;
            rootBorn = from.rootBorn; lifeTicks = life; g = from.g; speed = TracerFlight.speed(v.x, v.y, v.z); damage = from.damage;
            pierced.addAll(from.pierced); ricochets = from.ricochets; whizzed = from.whizzed; suppressed = from.suppressed;
            reports = from.reports; waterF = from.waterF; waterSkips = from.waterSkips; waterOpened = from.waterOpened;
            confirmedEnd = Double.NaN; checked = 0; eye = null;
        }
        Vec3 at(double t) {
            log("Shot.at", id, t);
            return new Vec3(start.x + v.x * t, start.y + (v.y * t - .5 * g * t * t), start.z + v.z * t);
        }
    }
    public static String shotValue(Shot s) {
        return value(new Object[]{s.id,s.owner,s.start,s.v,s.g,s.speed,s.born,s.rootBorn,s.lifeTicks,s.checked,s.end,s.confirmedEnd,
                s.reports,s.damage,s.ricochets,s.waterF,s.waterSkips,s.waterOpened,s.waterTick,s.waterCut,s.waterFuzed,s.struck,s.whizzed,s.suppressed,
                new TreeSet<>(s.pierced.stream().map(Object::toString).toList()),s.waterFx,pathValue(s.waterPath)});
    }
    private static Object pathValue(LiquidPath.Result p) {
        return p==null?null:new Object[]{p.from,p.to,p.water,p.f,p.opened,p.stop,p.skip,p.events};
    }
    public static final class Vec3 {
        public final double x, y, z;
        public static final Vec3 ZERO = new Vec3(0, 0, 0);
        public Vec3(double x, double y, double z) { this.x=x; this.y=y; this.z=z; }
        public Vec3 add(double x, double y, double z) { return new Vec3(this.x+x,this.y+y,this.z+z); }
        public Vec3 add(Vec3 p) { return add(p.x,p.y,p.z); }
        public Vec3 subtract(Vec3 p) { return add(-p.x,-p.y,-p.z); }
        public Vec3 subtract(double x,double y,double z) { return add(-x,-y,-z); }
        public Vec3 scale(double k) { return new Vec3(x*k,y*k,z*k); }
        public double length() { return Math.sqrt(x*x+y*y+z*z); }
        public Vec3 normalize() { double l=length(); return l<1.0E-5F?ZERO:new Vec3(x/l,y/l,z/l); }
        public double distanceToSqr(Vec3 p) { double a=p.x-x,b=p.y-y,c=p.z-z; return a*a+b*b+c*c; }
        public double distanceTo(Vec3 p) { return Math.sqrt(distanceToSqr(p)); }
        public String toString() { return "v"+value(new Object[]{x,y,z}); }
    }
    public record BlockPos(int getX,int getY,int getZ) {
        public static BlockPos containing(Vec3 p) { return new BlockPos(floor(p.x),floor(p.y),floor(p.z)); }
        static int floor(double d) { int i=(int)d; return d<i?i-1:i; }
        public BlockPos immutable() { return this; }
    }
    public enum Direction {
        DOWN(1,0,-1,0),UP(1,0,1,0),NORTH(2,0,0,-1),SOUTH(2,0,0,1),WEST(0,-1,0,0),EAST(0,1,0,0);
        final int axis,x,y,z;
        Direction(int a,int x,int y,int z) { axis=a;this.x=x;this.y=y;this.z=z; }
        public enum Axis { X,Y,Z }
        public Axis getAxis() { return Axis.values()[axis]; }
        public int getStepX() { return x; } public int getStepY() { return y; } public int getStepZ() { return z; }
        public int get3DDataValue() { return ordinal(); }
    }
    public static final class HitResult { public enum Type { MISS,BLOCK } }
    public record BlockHitResult(Vec3 getLocation,Direction getDirection,BlockPos getBlockPos,boolean isInside,HitResult.Type getType) {
        public BlockHitResult(Vec3 p,Direction f,BlockPos b,boolean i) { this(p,f,b,i,HitResult.Type.BLOCK); }
        public static BlockHitResult miss(Vec3 p,Direction f,BlockPos b) { return new BlockHitResult(p,f,b,false,HitResult.Type.MISS); }
    }
    public static final class BulletConfig {
        public static final Object LAMBDA_STANDARD_RICOCHET = "standard";
        Object onImpact,onRicochet; boolean doesPenetrate; int selfDamageDelay,maxRicochetCount; float ricochetAngle;
    }
    public enum NoteBlockInstrument { HAT,OTHER }
    public static final class Blocks { public static final String GLOWSTONE = "glowstone"; }
    public static final class BlockState {
        final BlockPos pos;
        BlockState(BlockPos p) { pos=p; }
        public BlockState getBlock() { return this; }
        public boolean isAir() { log("isAir",pos); return scene.index%53==0; }
        public NoteBlockInstrument instrument() { log("instrument",pos); return scene.index%17==0?NoteBlockInstrument.HAT:NoteBlockInstrument.OTHER; }
        public boolean is(Object block) { log("is",pos,block); return scene.index%19==0; }
        public VoxelShape getCollisionShape(ClientLevel l,BlockPos p) { log("collision",p); return new VoxelShape(); }
        public String toString() { return "state:"+value(pos); }
    }
    public static final class BuiltInRegistries {
        public static final BuiltInRegistries BLOCK = new BuiltInRegistries();
        public String getKey(BlockState s) { log("key",s); return scene.index%3==0?"hbm:steel_corner":scene.index%3==1?"hbm:steel_wall":"stone"; }
    }
    public static final class VoxelShape {
        public boolean isEmpty() { log("shape.empty"); return scene.index%17==0; }
        public List<AABB> toAabbs() { log("shape.boxes"); return List.of(new AABB(Vec3.ZERO,new Vec3(1,1,1))); }
    }
    public static class Entity {
        final int id; final Vec3 point;
        Entity(int id,Vec3 p) { this.id=id;point=p; }
        public int getId() { log("entity.id",id);return id; }
        public boolean isAlive() { log("alive",id);return true; }
        public boolean isPickable() { log("pickable",id);return true; }
        public AABB getBoundingBox() { log("bounds",id);return new AABB(point,point); }
        public String toString() { return "entity:"+id; }
    }
    public static final class Projectile extends Entity { Projectile(int id,Vec3 p) { super(id,p); } }
    public static final class AABB {
        final Vec3 a,b;
        public AABB(Vec3 a,Vec3 b) { this.a=a;this.b=b; }
        public AABB inflate(double f) { log("inflate",a,b,f);return this; }
        public Optional<Vec3> clip(Vec3 from,Vec3 to) { log("entity.clip",a,b,from,to);return scene.index%23==0?Optional.empty():Optional.of(a); }
        public boolean contains(Vec3 p) { log("contains",p);return p.x>=0&&p.x<1&&p.y>=0&&p.y<1&&p.z>=0&&p.z<1; }
        public String toString() { return "box"+value(new Object[]{a,b}); }
    }
    public static final class ClientLevel {
        public BlockState getBlockState(BlockPos p) { log("state",p);return new BlockState(p); }
        public List<Entity> getEntities(Entity e,AABB box,Predicate<Entity> filter) { log("getEntities",e,box); List<Entity> out=new ArrayList<>();for(Entity x:scene.entities)if(filter.test(x))out.add(x);return out; }
    }
    public static final class ModelHits {
        public static List<Entity> candidates(ClientLevel l,Object owner,List<Entity> es,AABB a,Predicate<Entity> filter) { log("candidates",owner,es,a);return es; }
    }
    public static final class HitReports {
        public record Met(double distance,Entity entity,String zone,Vec3 point) {}
        public static List<Met> meet(ClientLevel l,int owner,boolean self,boolean first,Vec3 a,Vec3 b) { log("meet",owner,self,first,a,b);return scene.met; }
        public static void hit(int id,Met met,double t) { log("HitReports.hit",id,met,t); }
        public static void tested(int id,double t) { log("HitReports.tested",id,t); }
    }
    public static final class BeamLasers {
        public static BlockHitResult clip(ClientLevel l,BulletConfig c,Vec3 a,Vec3 b,Consumer<BlockHitResult> through) {
            log("clip",a,b);
            if(scene.index%4==0)through.accept(new BlockHitResult(new Vec3(.05,.8,.5),Direction.WEST,new BlockPos(-1,0,0),false));
            if(scene.cursor<scene.blocks.size())return scene.blocks.get(scene.cursor++);
            return BlockHitResult.miss(b,Direction.WEST,BlockPos.containing(b));
        }
    }
    public static final class PassableClip {
        // a moving build's block (Sable): none in these scenes
        public static boolean moving(BlockHitResult h) { return false; }
        // a model's sloping face: every face of these scenes is a block's side
        public static Slope slope(BlockHitResult h) { return null; }
        public static boolean paidOnce(BlockHitResult h) { log("paidOnce",h);boolean once=(scene.index+h.getBlockPos.getX)%2==0;scene.coverage.add("once:"+once);return once; }
        public static BlockHitResult exit(ClientLevel l,BlockHitResult h,Vec3 unit) { log("exit",h,unit);return scene.index%11==0?null:new BlockHitResult(h.getLocation.add(unit.scale(.15)),h.getDirection,h.getBlockPos,false); }
        public static float pierced(ClientLevel l,BlockHitResult h,BlockHitResult out,float damage,BulletConfig c,Object p) { log("pierce",h,out,damage,p);return scene.index%5==0?-1F:damage-.3F; }
    }
    public static final class Cells { public static BlockState ruleState(ClientLevel l,BlockPos p,BlockState st) { log("ruleState",p,st);return st; }
        public static BlockState ruleState(ClientLevel l,BlockHitResult h,BlockState st) { return ruleState(l,h.getBlockPos(),st); } }
    public static final class BulletRules { public static boolean ricochet(BlockState s) { log("ricochetRule",s);return scene.index%7!=0; } }
    public static final class ExplosiveAmmo { public static boolean heavy(BulletConfig c) { log("heavy");return scene.index%31==0; } }
    public static final class WorldLog { public static Object material(ClientLevel l,Object hit) { log("material",hit);return "material"; } }
    public static final class TestLog {
        public static boolean client;
        public static void shot(int id) { log("TestLog.shot",id); }
        public static void c(int id,String event,Object... args) {
            log("TestLog.c:"+event,id,args);
            for(int i=0;i+1<args.length;i++)if("why".equals(args[i]))scene.coverage.add("stop:"+args[i+1]);
        }
    }
    public static final class Trace { public static boolean ON; }
    public static final class BulletFx {
        public record Pass(Vec3 near,double d) {}
        public static Pass pass(int owner,Vec3 a,Vec3 b) { log("pass",owner,a,b);return scene.index%13==0?null:new Pass(b,.7); }
        public static boolean whizz(ClientLevel l,Pass p,double speed) { log("whizz",p,speed);random("whizz");return scene.index%3!=0; }
        public static void blockHit(ClientLevel l,BlockHitResult h,Vec3 dir,boolean explosive) { log("blockHit",h,dir,explosive);random("blockHit"); }
    }
    public static final class Suppression {
        public static boolean pass(int owner,BulletConfig c,double d,double speed) { log("Suppression.pass",owner,d,speed);return scene.index%5!=0; }
        public static void impact(int owner,BulletConfig c,Vec3 at,double speed) { log("Suppression.impact",owner,at,speed); }
    }
    static void random(String at) { log("Rng:"+at,scene.rng.nextDouble()); }
    public static boolean holes(BulletConfig c) { log("holes");return scene.index%7!=0; }
    public static void addHole(ClientLevel l,BlockHitResult h,BulletConfig c,Vec3 dir) {
        log("addHole",h,dir,scratch,waterHole);random("addHole");
        if(scratch!=null)scene.coverage.add(scene.active.ricochets>=c.maxRicochetCount?"ricochet:exhausted":"ricochet:continues");
        if(scene.failHole)throw new HoleFailure();
    }
    public static void hit(ClientLevel l,BlockHitResult h,BulletConfig c,Vec3 dir,boolean explosive) { log("hit",h,dir,explosive,waterHole);random("hit"); }
    public static void standBlock(Shot s,BlockPos p) { log("standBlock",s.id,p); }
    public static final class HoleFailure extends RuntimeException {}

    public static final class Vecs {
        public static Vec3d of(Vec3 p) { log("Vecs.of",p);return new Vec3d(p.x,p.y,p.z); }
        public static Vec3 mc(Vec3d p) { log("Vecs.mc",p);return new Vec3(p.x(),p.y(),p.z()); }
    }
    public static final class WaterClasses {
        public static WaterClass of(BulletConfig c) { log("waterClass");return scene.index%2==0?WaterClass.RIFLE:WaterClass.PISTOL; }
        public record Fuze(boolean any) {}
        public static Fuze fuze(BulletConfig c) { log("fuze");return new Fuze(scene.index%10==6); }
        public static WaterClass.Expansion expansion(BulletConfig c) { log("expansion");return scene.index%3==0?WaterClass.Expansion.JHP:null; }
    }
    public static final class WaterTick { public static long seed(int id,int skips) { log("waterSeed",id,skips);return id*31L+skips; } }
    public static final class WaterEvents extends LiquidEvents {}
    public static final class WaterPath {
        public static final class Settings {
            public static LiquidPath.Settings current() { log("waterSettings");return new LiquidPath.Settings(scene.index%10!=0,scene.index%10==3?.95:.01,1,scene.index%10==4?90:0,0,8); }
        }
        public static double holeScale(double f) { return LiquidPath.holeScale(f); }
        public static LiquidPath.Result trace(ClientLevel l,Vec3 a,Vec3 b,double f,WaterClass cls,WaterClass.Expansion expansion,double opened,int skips,long seed,LiquidPath.Settings settings,Object bullet) {
            log("waterTrace",a,b,f,cls,expansion,opened,skips,seed,settings,bullet);
            return LiquidPath.trace(new LiquidPath.Fluids() {
                public LiquidPath.Cell at(int x,int y,int z) { log("fluid",x,y,z);return scene.index%10==1||y>=1?null:new LiquidPath.Cell(LiquidEvents.Liquid.WATER,1,false); }
                public Vec3d flow(int x,int y,int z) { log("flow",x,y,z);return Vec3d.ZERO; }
            },Vecs.of(a),Vecs.of(b),f,cls,expansion,opened,skips,seed,settings,bullet);
        }
    }
    public static final class WaterFx { public static void tracerTick(ClientLevel l,LiquidPath.Result r) { log("WaterFx.tracerTick",r.f,r.stop,r.skip,r.events);random("WaterFx"); } }

    public static final TracerSteps<ClientLevel, Shot, BlockHitResult, Vec3, BulletConfig, BlockPos, Direction, BlockState, HitReports.Met, BulletFx.Pass> STEPS = new TracerSteps<>(new FlightStaff());

    public static final class FlightStaff implements TracerSteps.Staff<ClientLevel, Shot, BlockHitResult, Vec3, BulletConfig, BlockPos, Direction, BlockState, HitReports.Met, BulletFx.Pass> {
        public int id(Shot s) { return s.id; }
        public BulletConfig config(Shot s) { return s.config; }
        public int owner(Shot s) { return s.owner; }
        public Vec3 v(Shot s) { return s.v; }
        public float g(Shot s) { return s.g; }
        public double speed(Shot s) { return s.speed; }
        public double born(Shot s) { return s.born; }
        public double rootBorn(Shot s) { return s.rootBorn; }
        public long lifeTicks(Shot s) { return s.lifeTicks; }
        public double checked(Shot s) { return s.checked; }
        public double end(Shot s) { return s.end; }
        public double confirmedEnd(Shot s) { return s.confirmedEnd; }
        public boolean reports(Shot s) { return s.reports; }
        public float damage(Shot s) { return s.damage; }
        public int ricochets(Shot s) { return s.ricochets; }
        public double waterF(Shot s) { return s.waterF; }
        public int waterSkips(Shot s) { return s.waterSkips; }
        public int waterTick(Shot s) { return s.waterTick; }
        public double waterCut(Shot s) { return s.waterCut; }
        public LiquidPath.Result waterPath(Shot s) { return s.waterPath; }
        public boolean waterFuzed(Shot s) { return s.waterFuzed; }
        public boolean struck(Shot s) { return s.struck; }
        public boolean whizzed(Shot s) { return s.whizzed; }
        public boolean suppressed(Shot s) { return s.suppressed; }
        public void checked(Shot s, double value) { s.checked = value; }
        public void end(Shot s, double value) { s.end = value; }
        public void damage(Shot s, float value) { s.damage = value; }
        public void waterF(Shot s, double value) { s.waterF = value; }
        public void waterOpened(Shot s, double value) { s.waterOpened = value; }
        public void waterTick(Shot s, int value) { s.waterTick = value; }
        public void waterCut(Shot s, double value) { s.waterCut = value; }
        public void waterPath(Shot s, LiquidPath.Result value) { s.waterPath = value; }
        public void waterFuzed(Shot s, boolean value) { s.waterFuzed = value; }
        public void struck(Shot s, boolean value) { s.struck = value; }
        public void whizzed(Shot s, boolean value) { s.whizzed = value; }
        public void suppressed(Shot s, boolean value) { s.suppressed = value; }
        public boolean trace() { return Trace.ON; }
        public Vec3 point(double x, double y, double z) { return new Vec3(x, y, z); }
        public Vec3 zero() { return Vec3.ZERO; }
        public double x(Vec3 p) { return p.x; }
        public double y(Vec3 p) { return p.y; }
        public double z(Vec3 p) { return p.z; }
        // the point of the tested path at t ticks. The first tick runs straight from the shooter's eyes to where the
        // bullet is after it, as the server tests it (a bend at the muzzle would cut corners the server's bullet passes)
        public Vec3 tested(Shot s, double t) {
            Vec3 e = s.eye;
            TracerFlight.tested(s.start.x, s.start.y, s.start.z, s.v.x, s.v.y, s.v.z, s.g, e != null,
                    e == null ? 0 : e.x, e == null ? 0 : e.y, e == null ? 0 : e.z, t, VEC);
            return new Vec3(VEC[0], VEC[1], VEC[2]);
        }
        public Vec3 at(Shot s, double t) { return s.at(t); }
        public boolean penetrates(BulletConfig config) { return config.doesPenetrate; }
        public boolean explosive(BulletConfig config) { return config.onImpact != null; }
        public int delay(BulletConfig config) { return config.selfDamageDelay; }
        public int maxRicochets(BulletConfig config) { return config.maxRicochetCount; }
        public boolean heavy(BulletConfig config) { return ExplosiveAmmo.heavy(config); }
        public boolean holes(BulletConfig config) { return TracerStepsContract.holes(config); }
        public double entityHit(Shot s, ClientLevel level, Vec3 ra, Vec3 rb) {
            double hitEntity = Double.NaN;
            AABB area = new AABB(ra, rb).inflate(1.0);
            java.util.function.Predicate<Entity> filter = e -> e.isPickable() && e.isAlive() && e.getId() != s.owner && !(e instanceof Projectile);
            for (Entity e : ModelHits.candidates(level, null, level.getEntities((Entity) null, area, filter), area, filter)) {
                var hit = e.getBoundingBox().inflate(0.3).clip(ra, rb);
                if (hit.isPresent()) {
                    double d = hit.get().distanceTo(ra);
                    if (Double.isNaN(hitEntity) || d < hitEntity) hitEntity = d;
                }
            }
            return hitEntity;
        }
        public java.util.List<HitReports.Met> meet(ClientLevel level, int owner, boolean self, boolean first, Vec3 a, Vec3 b) { return HitReports.meet(level, owner, self, first, a, b); }
        public double distance(HitReports.Met met) { return met.distance(); }
        public void report(int id, HitReports.Met met, double time) { HitReports.hit(id, met, time); }
        public void testedReport(int id, double time) { HitReports.tested(id, time); }
        public BlockHitResult clip(ClientLevel level, BulletConfig config, Vec3 a, Vec3 b, java.util.function.Consumer<BlockHitResult> through) { return BeamLasers.clip(level, config, a, b, through); }
        public boolean miss(BlockHitResult hit) { return hit.getType() == HitResult.Type.MISS; }
        public Vec3 location(BlockHitResult hit) { return hit.getLocation(); }
        public BlockPos block(BlockHitResult hit) { return hit.getBlockPos(); }
        public BlockPos immutable(BlockPos pos) { return pos.immutable(); }
        public Direction direction(BlockHitResult hit) { return hit.getDirection(); }
        public int axis(Direction face) { return face.getAxis().ordinal(); }
        public int nx(Direction face) { return face.getStepX(); }
        public int ny(Direction face) { return face.getStepY(); }
        public int nz(Direction face) { return face.getStepZ(); }
        public BlockHitResult miss(Vec3 at, Direction face, BlockPos pos) { return BlockHitResult.miss(at, face, pos); }
        public BlockPos containing(Vec3 p) { return BlockPos.containing(p); }
        public boolean paidOnce(BlockHitResult hit) { return PassableClip.paidOnce(hit); }
        public boolean known(Shot s, BlockPos pos) { return s.pierced.contains(pos); }
        public void pierced(Shot s, BlockPos pos) { s.pierced.add(pos); }
        public BlockHitResult exit(ClientLevel level, BlockHitResult hit, Vec3 unit) { return PassableClip.exit(level, hit, unit); }
        public float pierce(ClientLevel level, BlockHitResult hit, BlockHitResult out, float damage, Shot s) { return PassableClip.pierced(level, hit, out, damage, s.config, s.penetration); }
        public void standBlock(Shot s, BlockPos pos) { TracerStepsContract.standBlock(s, pos); }
        public void hit(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 unit, boolean explosive) { TracerStepsContract.hit(level, hit, config, unit, explosive); }
        public void addHole(ClientLevel level, BlockHitResult hit, BulletConfig config, Vec3 unit) { TracerStepsContract.addHole(level, hit, config, unit); }
        public void scratch(Vec3 direction) { scratch = direction; }
        public void waterHole(float value) { waterHole = value; }
        public java.lang.Iterable<Shot> bounced() { return SHOTS.bounced(); }
        public void bounce(Shot s) { SHOTS.bounce(s); }
        public Shot newBounce(Shot s, Vec3 stop, Vec3 v, double born, long left) { return new Shot(s, stop, v, born, left); }
        public Shot newWater(Shot s, Vec3 from, Vec3 v, double born, long left, double f, int skips, float damage) { return new Shot(s, from, v, born, left, f, skips, damage); }
        public BulletFx.Pass pass(int owner, Vec3 a, Vec3 b) { return BulletFx.pass(owner, a, b); }
        public boolean whizz(ClientLevel level, BulletFx.Pass pass, double speed) { return BulletFx.whizz(level, pass, speed); }
        public double passDistance(BulletFx.Pass pass) { return pass.d(); }
        public boolean suppress(int owner, BulletConfig config, double d, double speed) { return Suppression.pass(owner, config, d, speed); }
        public void impact(int owner, BulletConfig config, Vec3 at, double speed) { Suppression.impact(owner, config, at, speed); }
        public void blockHit(ClientLevel level, BlockHitResult hit, Vec3 dir, boolean explosive) { BulletFx.blockHit(level, hit, dir, explosive); }
        public boolean inside(BlockHitResult hit) { return hit.isInside(); }
        public BlockState state(ClientLevel level, BlockPos pos) { return level.getBlockState(pos); }
        public boolean panel(BlockState state) { return PANELS.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()); }
        public boolean covers(BlockState state, ClientLevel level, BlockPos pos, Vec3 p) {
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) return false;
            Vec3 local = p.subtract(pos.getX(), pos.getY(), pos.getZ());
            for (AABB b : shape.toAabbs()) if (b.contains(local)) return true;
            return false;
        }
        public void debugAgainst(BlockHitResult hit, BlockPos n) {
            TracerStepsContract.dbg("  no hole at {}: its face lies against {}", hit.getLocation(), n);
        }
        public boolean standardRicochet(BulletConfig config) { return config.onRicochet == BulletConfig.LAMBDA_STANDARD_RICOCHET; }
        public boolean air(BlockState state) { return state.isAir(); }
        public boolean hat(BlockState state) { return state.instrument() == NoteBlockInstrument.HAT; }
        public boolean glowstone(BlockState state) { return state.is(Blocks.GLOWSTONE); }
        public boolean ricochetRule(ClientLevel level, BlockHitResult hit, BlockState state) { return !PassableClip.moving(hit) && BulletRules.ricochet(Cells.ruleState(level, hit, state)); }
        public Slope slope(BlockHitResult hit) { return PassableClip.slope(hit); }
        public float angle(BulletConfig config) { return config.ricochetAngle; }
        public LiquidPath.Settings settings() { return WaterPath.Settings.current(); }
        public WaterClass waterClass(BulletConfig config) { return WaterClasses.of(config); }
        public boolean fuze(BulletConfig config) { return WaterClasses.fuze(config).any(); }
        public LiquidPath.Result waterTrace(ClientLevel level, Vec3 a, Vec3 b, Shot s, WaterClass cls, LiquidPath.Settings settings) {
            return WaterPath.trace(level, a, b, s.waterF, cls,
                    WaterClasses.expansion(s.config), s.waterOpened, s.waterSkips,
                    WaterTick.seed(s.id, s.waterSkips), settings, null);
        }
        public java.util.ArrayList<Object[]> waterEvents(Shot s) { return s.waterFx; }
        public void waterEvents(Shot s, java.util.ArrayList<Object[]> events) { s.waterFx = events; }
        public void waterFx(ClientLevel level, LiquidPath.Result path) { WaterFx.tracerTick(level, path); }
        public boolean logging() { return TestLog.client; }
        public void shot(int id) { TestLog.shot(id); }
        public void logPierce(Shot s, ClientLevel level, BlockHitResult block, BlockHitResult out, BlockPos pos, float left) {
            TestLog.c(s.id, "block", "block", level.getBlockState(pos), "pos", pos, "at", block.getLocation(),
                    "material", WorldLog.material(level, block), "result", "pierce", "damage", s.damage, "left", left,
                    "path", block.getLocation().distanceTo(out.getLocation()));
        }
        public void logClientHit(Shot s, HitReports.Met m) {
            TestLog.c(s.id, "client_hit", "target", m.entity().getId(), "zone", m.zone(), "at", m.point());
        }
        public void logEntityEnd(Shot s, Vec3 stop) { TestLog.c(s.id, "end", "by", "entity", "at", stop); }
        public void logBlockEnd(Shot s, ClientLevel level, BlockHitResult block, Vec3 stop) { TestLog.c(s.id, "end", "by", "block", "block", level.getBlockState(block.getBlockPos()), "pos", block.getBlockPos(), "at", stop); }
        public void logRicochet(Shot s, ClientLevel level, BlockHitResult block) {
            TestLog.c(s.id, "ricochet", "block", level.getBlockState(block.getBlockPos()), "pos", block.getBlockPos(),
                        "material", WorldLog.material(level, block.getBlockPos()), "result", "bounced", "bounce", s.ricochets + 1);
        }
        public void logThrough(Shot s, ClientLevel level, BlockHitResult h) { TestLog.c(s.id, "through", "block", level.getBlockState(h.getBlockPos()), "pos", h.getBlockPos(), "at", h.getLocation()); }
        public void logWaterEnd(Shot s) { TestLog.c(s.id, "end", "by", "water", "at", s.at(s.end)); }
        public void logStop(Shot s, ClientLevel level, BlockHitResult hit, String why, float path) {
            BlockPos pos = hit.getBlockPos();
            TestLog.c(s.id, "block", "block", level.getBlockState(pos), "pos", pos, "at", hit.getLocation(), "material", WorldLog.material(level, hit),
                    "result", "stop", "why", why, "damage", s.damage, "path", Float.isNaN(path) ? null : path);
        }
        public Vec3d of(Vec3 point) { return Vecs.of(point); }
        public Vec3 mc(Vec3d point) { return Vecs.mc(point); }
        public int face(BlockHitResult hit) { return hit.getDirection().get3DDataValue(); }
    }

    private List<String> run(Scene sc,boolean old) {
        Shot shot=sc.reset(); TestLog.client=sc.logging; Trace.ON=sc.index%2==0;
        List<Shot> flown=new ArrayList<>(); flown.add(shot);
        int next=0;
        for(int piece=0;piece<12 && piece<flown.size();piece++) {
            Shot s=flown.get(piece);
            sc.active=s;
            for (double t:new double[]{.5,1,2,3}) {
                try { if(old)oldStep(s,sc.level,t);else STEPS.flyStep(s,sc.level,t); }
                catch(HoleFailure e) { log("holeFailure"); }
                finally { waterHole=1F; log("step.finally",shotValue(s),scratch,waterHole); }
                if(s.waterFuzed)sc.coverage.add("water:fuze");
                if(s.waterPath!=null) {
                    if(s.waterPath.skip!=null)sc.coverage.add("water:skip");
                    if(s.waterPath.stop!=null)sc.coverage.add("water:stop");
                    for(var e:s.waterPath.events)sc.coverage.add("water:"+e.type());
                }
            }
            if(old)oldStrike(s);else STEPS.strike(s);
            while(next<BOUNCED.size())flown.add(BOUNCED.get(next++));
        }
        log("final",flown.stream().map(TracerStepsContract::shotValue).toList(),BOUNCED.stream().map(TracerStepsContract::shotValue).toList(),scratch,waterHole);
        return List.copyOf(sc.log);
    }
    @Test public void randomFlightScenesMatchBitForBit() {
        Random r=new Random(0x4b365f666c696768L);
        Set<String> covered=new TreeSet<>();
        for(int i=0;i<1800;i++) {
            Scene sc=new Scene(i,r.nextLong());
            List<String> expected=run(sc,true),actual=run(sc,false);
            assertEquals(expected,actual,"scene "+i+" seed "+sc.seed);
            covered.addAll(sc.coverage);
        }
        for(String event:List.of("clip","meet","HitReports.hit","HitReports.tested","Suppression.impact","Suppression.pass",
                "hit","addHole","blockHit","whizz","WaterFx.tracerTick","BOUNCED.add","new Shot:bounce","new Shot:water",
                "water:ENTER","water:stop","water:skip","water:fuze","known:true","pierced.add","contains","holeFailure",
                "stop:explosive","stop:no_exit","stop:held","once:true","once:false","ricochet:exhausted","ricochet:continues"))
            assertTrue(covered.contains(event),"Missing coverage: "+event+"; saw "+covered);
    }
}
