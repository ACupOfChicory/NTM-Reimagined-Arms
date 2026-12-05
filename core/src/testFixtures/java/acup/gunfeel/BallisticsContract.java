package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/** K4 differential contract; the test source sets supply unmodified decision bodies from ba5743f. */
public abstract class BallisticsContract {
    protected abstract void oldHit(ClientLevel level, BlockHitResult hit, Vec3 dir, boolean explosive);
    protected abstract Object oldDust(ClientLevel level, BlockState state, double x, double y, double z, double vx, double vy, double vz);
    protected abstract double[] oldBeam(List<double[]> spans, boolean on, double length, double fade, double t);
    protected abstract boolean oldHead(EntityBulletBaseMK4 bullet, Entity target, Vec3 at);
    protected abstract String oldWear(Entity owner);
    protected BeamWaterBase beam(List<double[]> spans,boolean on,double length,double fade) {
        return BeamWaterBase.of(spans,new BeamWaterBase.Settings(on,length,fade));
    }
    protected BeamWaterBase noWater() { return BeamWaterBase.NONE; }
    public static Scene scene;
    public static String bits(double x) { return Long.toHexString(Double.doubleToRawLongBits(x)); }
    public static String bits(float x) { return Integer.toHexString(Float.floatToRawIntBits(x)); }
    private static byte[] randomState(RandomSource r) {
        try {
            var bytes=new java.io.ByteArrayOutputStream();
            new java.io.ObjectOutputStream(bytes).writeObject(r);
            return bytes.toByteArray();
        } catch(java.io.IOException e){throw new AssertionError(e);}
    }
    public static void log(String name, Object... args) {
        StringBuilder b = new StringBuilder(name);
        for (Object v : args) b.append('|').append(v instanceof Double d ? bits(d) : v instanceof Float f ? bits(f) : String.valueOf(v));
        scene.log.add(b.toString());
    }
    public static class Scene {
        public final List<String> log = new ArrayList<>();
        final RandomSource random;
        final BlockState state, rule, iron;
        final ClientLevel level = new ClientLevel();
        final BlockHitResult hit;
        final Vec3 dir;
        final boolean enabled, texture, model, full, drawn, nullParticle, event, testLog, hasConfig, living, applied, head;
        final int steps, family, dustMode;
        final float multiplier;
        int probes;
        long tick;
        Scene(int i, Random input) {
            random = new RandomSource(input.nextLong());
            enabled = i % 17 != 0; texture = i % 3 != 0; model = i % 4 == 0;
            full = i % 5 != 0; drawn = i % 7 < 3; nullParticle = i % 7 == 0; event = i % 11 != 0;
            testLog = i % 2 == 0; hasConfig = i % 7 != 0; living = i % 5 != 0; applied = i % 3 == 0; head = i % 7 < 3;
            multiplier = switch (i % 6) { case 0 -> Float.NaN; case 1 -> 1F; case 2 -> Math.nextUp(1F); default -> 2F; };
            steps = new int[]{0,1,79,80,81}[i % 5]; family = i % 3 == 0 ? 4 : 0; dustMode = i % 4;
            List<BulletRuleText.Particle> particles = i % 13 == 0 ? List.of() : List.of(
                    new BulletRuleText.Particle("block", input.nextInt(5)),
                    new BulletRuleText.Particle(i % 2 == 0 ? "block" : "smoke", input.nextInt(5)),
                    new BulletRuleText.Particle("unknown", 2));
            BulletRuleText.Sound sound = switch (i % 5) {
                case 0 -> null;
                case 1 -> new BulletRuleText.Sound("BlOcK", input.nextFloat() * 2, input.nextFloat() * 2);
                case 2 -> new BulletRuleText.Sound("family", input.nextFloat() * 2, input.nextFloat() * 2);
                default -> new BulletRuleText.Sound("event", i % 19 == 0 ? 0 : input.nextFloat() * 2, input.nextFloat() * 2);
            };
            BulletRuleText.Effect fx = new BulletRuleText.Effect(particles, sound, false, input.nextFloat() * 100);
            state = new BlockState("state"+i, i % 23 == 0, fx);
            rule = new BlockState("machine"+i, false, fx);
            iron = new BlockState("iron", false, fx);
            Vec3 p = i % 9 == 0 ? new Vec3(.5,.5,.5) : new Vec3(input.nextDouble()*10-5,input.nextDouble()*10-5,input.nextDouble()*10-5);
            hit = i % 6 == 0 ? new ModelSurface.GlassHit(p, i % 6) : new BlockHitResult(p, i % 6);
            dir = i % 31 == 0 ? new Vec3(0, -0., 0) : i % 29 == 0 ? new Vec3(1E-6,0,0)
                    : new Vec3(input.nextDouble()*2-1,input.nextDouble()*2-1,input.nextDouble()*2-1);
        }
    }
    public static final class RandomSource extends Random implements GameRandom {
        RandomSource(long seed) { super(seed); }
        public double nextDouble() { double v=super.nextDouble(); log("random.double",v);return v; }
        public float nextFloat() { float v=super.nextFloat();log("random.float",v);return v; }
        public int nextInt(int n) { int v=super.nextInt(n);log("random.int",n,v);return v; }
        public double nextGaussian() { double v=super.nextGaussian();log("random.gaussian",v);return v; }
        public long nextLong() { long v=super.nextLong();log("random.long",v);return v; }
    }
    public static final class Vec3 {
        public final double x,y,z;
        public Vec3(double x,double y,double z){this.x=x;this.y=y;this.z=z;}
        public static final Vec3 ZERO = new Vec3(0,0,0);
        public Vec3 normalize() { double n=Math.sqrt(x*x+y*y+z*z);return n<1.0E-5F?ZERO:new Vec3(x/n,y/n,z/n); }
        public Vec3 scale(double k) { return new Vec3(x*k,y*k,z*k); }
        public Vec3 add(Vec3 b) { return new Vec3(x+b.x,y+b.y,z+b.z); }
        public Vec3 subtract(Vec3 b) { return add(new Vec3(-b.x,-b.y,-b.z)); }
        public double lengthSqr() { return x*x+y*y+z*z; }
        public double distanceToSqr(Vec3 b) { double dx=b.x-x,dy=b.y-y,dz=b.z-z;return dx*dx+dy*dy+dz*dz; }
        public static Vec3 atCenterOf(BlockPos p) { return new Vec3(p.x+.5,p.y+.5,p.z+.5); }
        public String toString() { return bits(x)+","+bits(y)+","+bits(z); }
    }
    public record Direction(int face) {
        static final int[] X={0,0,0,0,-1,1},Y={-1,1,0,0,0,0},Z={0,0,-1,1,0,0};
        public int getStepX() { return X[face]; } public int getStepY() { return Y[face]; } public int getStepZ() { return Z[face]; }
        public static Direction getApproximateNearest(double x,double y,double z) {
            log("nearest",x,y,z);
            double best=Double.MIN_VALUE;int at=2;
            for(int i=0;i<6;i++){double d=x*X[i]+y*Y[i]+z*Z[i];if(d>best){best=d;at=i;}}
            return new Direction(at);
        }
    }
    public record BlockPos(int x,int y,int z) {
        static int floor(double x) { int i=(int)x;return x<i?i-1:i; }
        public static BlockPos containing(double x,double y,double z) { return new BlockPos(floor(x),floor(y),floor(z)); }
        public BlockPos offset(int dx,int dy,int dz) { return new BlockPos(x+dx,y+dy,z+dz); }
        public BlockPos immutable() { return this; }
        public static Iterable<BlockPos> betweenClosed(BlockPos a,BlockPos b) {
            List<BlockPos> out=new ArrayList<>();
            for(int z=a.z;z<=b.z;z++)for(int y=a.y;y<=b.y;y++)for(int x=a.x;x<=b.x;x++)out.add(new BlockPos(x,y,z));
            return out;
        }
    }
    public static class BlockHitResult {
        final Vec3 p;final Direction face;
        BlockHitResult(Vec3 p,int face) { this.p=p;this.face=new Direction(face); }
        public BlockPos getBlockPos() { return BlockPos.containing(p.x,p.y,p.z); }
        public Vec3 getLocation() { return p; }
        public Direction getDirection() { return face; }
    }
    public static final class ModelSurface { public static final class GlassHit extends BlockHitResult {
        GlassHit(Vec3 p,int f){super(p,f);}
    }}
    public enum RenderShape { MODEL, OTHER }
    public static final class BlockState {
        final String id;final boolean air;final BulletRuleText.Effect fx;
        BlockState(String id,boolean air,BulletRuleText.Effect fx) { this.id=id;this.air=air;this.fx=fx; }
        public boolean isAir() { log("air",id);return air; }
        public Object getBlock() { return this; }
        public BlockState defaultBlockState() { return this; }
        public RenderShape getRenderShape() { log("shape",id);return scene.model?RenderShape.MODEL:RenderShape.OTHER; }
        public boolean isCollisionShapeFullBlock(ClientLevel l,BlockPos p) { log("full",id,p);return scene.full; }
        public SoundType getSoundType() { log("soundType",id);return new SoundType(); }
        public String toString(){return id;}
    }
    public static final class Blocks {
        public static final Glass GLASS=new Glass(false),IRON_BLOCK=new Glass(true);
        public static final class Glass {
            private final boolean iron;
            Glass(boolean iron){this.iron=iron;}
            public BlockState defaultBlockState() { return iron?scene.iron:scene.state; }
        }
    }
    public static final class ClientLevel {
        public BlockState getBlockState(BlockPos p) {
            log("state",p);
            if(!dust)return scene.state;
            int cx=BlockPos.floor(scene.hit.p.x),cy=BlockPos.floor(scene.hit.p.y),cz=BlockPos.floor(scene.hit.p.z);
            if(scene.dustMode==0)return scene.iron;
            if(scene.dustMode==1)return p.x==cx&&p.y==cy&&p.z==cz?scene.state:scene.iron;
            if(scene.dustMode==2)return p.y==cy&&p.z==cz&&Math.abs(p.x-cx)==1?scene.state:scene.iron;
            return scene.state;
        }
        boolean dust;
        public RandomSource getRandom() { log("getRandom");return scene.random; }
        public long getGameTime() { log("tick",scene.tick);return scene.tick; }
    }
    public static final class Cells {
        public static BlockState ruleState(ClientLevel l,BlockPos p,BlockState s) { log("ruleState",p,s);return scene.rule; }
    }
    public static final class BulletRules {
        public static BulletRuleText.Effect hit(BlockState s) { log("effect",s);return s.fx; }
    }
    public static final class WorldLog {
        public static String material(ClientLevel l,BlockHitResult h) { log("material",h.getBlockPos());return "material"; }
    }
    public static final class TestLog {
        public static boolean client;
        public static int shot(){return 42;}
        public static void c(int id,String name,Object... kv){log("TestLog "+id+" "+name,kv);}
    }
    public static final class GunFeel {
        public static final Logger LOGGER=new Logger();
        public static final class Logger { public void info(String s,Object... args){log(s,args);} }
    }
    public static final class BuiltInRegistries {
        public static final Registry BLOCK=new Registry();
        public static final class Registry { public Object getKey(Object b){return b;} }
    }
    public interface ParticleOptions {}
    public record BlockParticleOption(String type,BlockState state,BlockPos pos) implements ParticleOptions {
        BlockParticleOption(String type,BlockState state){this(type,state,null);}
        public String getType(){return type;}public BlockState getState(){return state;}
    }
    public record PlainParticle(String id) implements ParticleOptions {}
    public static final class BulletServer {
        public static ParticleOptions particle(String id,BlockState state) {
            log("particle",id,state);
            if(id.equalsIgnoreCase("block"))return scene.nullParticle?null:new BlockParticleOption("block",state);
            return id.equals("unknown")?null:new PlainParticle(id);
        }
    }
    public record SoundEvent(String id) {}
    public static final class SoundType {
        public SoundEvent getHitSound(){log("hitSound");return new SoundEvent("hit");}
    }
    public static class Entity {}
    public static final class LivingEntity extends Entity {
        public double getY(){log("entity.y");return scene.hit.p.y-(scene.dustMode==0?.75:scene.dustMode==1?1.4:1.6);}
        public float getBbHeight(){log("entity.height");return 1.8F;}
        public float getEyeHeight(){log("entity.eyes");return 1.6F;}
        public ItemStack getMainHandItem(){log("mainHand");return new ItemStack();}
    }
    public static final class ItemStack {
        public Object getItem(){log("item");return scene.hasConfig?new ItemGunBaseNT():null;}
    }
    public static final class ItemGunBaseNT {
        public ItemGunBaseNT getConfig(ItemStack s,int i){log("gun.config",i);return this;}
        public float getDurability(ItemStack s){log("durability");return scene.multiplier*100;}
        public static float getWear(ItemStack s,int i){log("wear",i);return scene.multiplier*90;}
    }
    public static final class BulletConfig { public float headshotMult; }
    public static final class EntityBulletBaseMK4 {
        public BulletConfig config;
        public EntityBulletBaseMK4(){if(scene.hasConfig){config=new BulletConfig();config.headshotMult=scene.multiplier;}}
    }
    public static final class HeadDamage {
        public record Result(boolean applied,boolean head){}
        public static Result last(EntityBulletBaseMK4 b,Entity t,Vec3 p){log("precise");return new Result(scene.applied,scene.head);}
    }
    public static final class HeadStaff implements HeadHeight.Staff {
        boolean head;
        public boolean living(Object target){return target instanceof LivingEntity;}
        public Object config(Object bullet){return ((EntityBulletBaseMK4)bullet).config;}
        public float multiplier(Object config){return ((BulletConfig)config).headshotMult;}
        public boolean preciseApplied(Object bullet,Object target,Object at){
            var precise=HeadDamage.last((EntityBulletBaseMK4)bullet,(Entity)target,(Vec3)at);
            if(!precise.applied())return false;head=precise.head();return true;
        }
        public boolean preciseHead(){return head;}
        public double atY(Object p){return ((Vec3)p).y;}
        public double y(Object target){return ((LivingEntity)target).getY();}
        public float height(Object target){return ((LivingEntity)target).getBbHeight();}
        public float eyes(Object target){return ((LivingEntity)target).getEyeHeight();}
    }
    public static final class CrumbPick {
        public static String why="why";
        public record At<T>(T tri) { public float u(){return .25F;}public float v(){return .75F;} }
    }
    public static final class RenderedMesh {
        public static final class Tex {
            public int color(float u,float v){log("color",u,v);return 0xffabcdef;}
            public String toString(){return "drawn";}
        }
        public static final class Tri { public Tex tex(){return new Tex();} }
        public static String texName(Object t){return t.toString();}
    }
    public static final class Minecraft {
        public static Minecraft getInstance(){return new Minecraft();}
        public Minecraft getModelManager(){return this;}public Minecraft getBlockStateModelSet(){return this;}
        public Minecraft getParticleMaterial(BlockState state,ClientLevel level,BlockPos pos){log("texture",state,pos);return this;}
        public Minecraft sprite(){return this;}public Minecraft contents(){return this;}public String name(){return "texture";}
    }
    public static class Particle {}
    public static final class TerrainParticle extends Particle {
        public TerrainParticle(ClientLevel l,double x,double y,double z,double vx,double vy,double vz,BlockState state) {
            log("iron",x,y,z,vx,vy,vz,state);consume();
        }
    }
    public static void consume(){scene.random.nextFloat();scene.random.nextDouble();}
    public static GameRandom rand(RandomSource r){return r;}
    public static boolean noParticleTexture(BlockState s){log("noTexture",s);return !scene.texture;}
    public static boolean insideCollision(ClientLevel l,Vec3 p){log("inside",p);return scene.probes++<scene.steps;}
    public static CrumbPick.At<RenderedMesh.Tri> crumbsAt(ClientLevel l,BlockPos p,Vec3 at,Vec3 dir) {
        CrumbPick.At<RenderedMesh.Tri> got=pick(l,p,at,dir);
        Object block=l.getBlockState(p).getBlock();
        if(!DustCrumbs.note(block))return got;
        String what="none";
        if(got!=null){int c=got.tri().tex().color(got.u(),got.v());
            what=String.format(Locale.ROOT,"%s colour #%08x",RenderedMesh.texName(got.tri().tex()),c);}
        GunFeel.LOGGER.info("Bullet crumbs on {}: {} renderer triangles, {} model triangles near, {}; crumbs from {}",
                BuiltInRegistries.BLOCK.getKey(block),2,3,CrumbPick.why,what);
        return got;
    }
    public static CrumbPick.At<RenderedMesh.Tri> pick(ClientLevel l,BlockPos p,Vec3 at,Vec3 dir){
        log("crumbs",p,at,dir);return scene.drawn?new CrumbPick.At<>(new RenderedMesh.Tri()):null;
    }
    public static void emit(ClientLevel l,ParticleOptions p,BlockPos pos,Vec3 at,double vx,double vy,double vz) {
        log("emit",p,pos,at,vx,vy,vz);consume();
    }
    public static void spawn(CrumbPick.At<RenderedMesh.Tri> c,ClientLevel l,Vec3 at,double vx,double vy,double vz) {
        log("spawn",at,vx,vy,vz);consume();
    }
    public static Particle make(CrumbPick.At<RenderedMesh.Tri> c,ClientLevel l,Vec3 at,double vx,double vy,double vz) {
        log("make",at,vx,vy,vz);consume();return new Particle();
    }
    public static String familyOf(String id,RandomSource r){log("family",id);return scene.family==0?id:id+".f"+r.nextInt(scene.family);}
    public static SoundEvent event(String id){log("event",id);return scene.event?new SoundEvent(id):null;}
    public static void play(ClientLevel l,Vec3 at,SoundEvent event,float volume,float pitch,float range){
        log("play",at,event,volume,pitch,range);scene.random.nextLong();
    }

    public static final class HitStaff implements BulletHitSteps.Staff<ClientLevel,BlockHitResult> {
        Vec3 at,p0;
        public boolean window(BlockHitResult h){return h instanceof ModelSurface.GlassHit;}
        public Object glass(){return Blocks.GLASS.defaultBlockState();}
        public Object state(ClientLevel l,BlockHitResult h){return l.getBlockState(h.getBlockPos());}
        public boolean enabled(){return Config.bulletFx;}
        public boolean air(Object s){return ((BlockState)s).isAir();}
        public Object ruleState(ClientLevel l,BlockHitResult h,Object s){return Cells.ruleState(l,h.getBlockPos(),(BlockState)s);}
        public BulletRuleText.Effect effect(Object s){return BulletRules.hit((BlockState)s);}
        public void logRule(ClientLevel l,BlockHitResult h,Object st,Object rule,BulletRuleText.Effect fx,boolean explosive){
            if(TestLog.client) TestLog.c(TestLog.shot(),"fx","block",rule,"pos",h.getBlockPos(),"material",WorldLog.material(l,h),
                    "sound",fx.sound()==null?"none":fx.sound().id(),"particles",fx.particles().size(),
                    "full",((BlockState)st).isCollisionShapeFullBlock(l,h.getBlockPos()),"explosive",explosive,"fxOn",Config.bulletFx);
        }
        public Object location(BlockHitResult h){return h.getLocation();}
        public double x(Object p){return ((Vec3)p).x;}public double y(Object p){return ((Vec3)p).y;}public double z(Object p){return ((Vec3)p).z;}
        public int face(BlockHitResult h){return h.face.face;}
        public int nearest(double x,double y,double z){return Direction.getApproximateNearest(x,y,z).face;}
        public int nx(int f){return Direction.X[f];}public int ny(int f){return Direction.Y[f];}public int nz(int f){return Direction.Z[f];}
        public boolean inside(ClientLevel l,double x,double y,double z){return insideCollision(l,new Vec3(x,y,z));}
        public Object random(ClientLevel l){return l.getRandom();}
        public GameRandom gameRandom(Object r){return (RandomSource)r;}
        public void place(BlockHitResult h,boolean walked,double ax,double ay,double az,double x,double y,double z){
            at=walked?new Vec3(ax,ay,az):h.p;p0=new Vec3(x,y,z);
        }
        public boolean noTexture(Object s){return noParticleTexture((BlockState)s);}
        public boolean model(Object s){return ((BlockState)s).getRenderShape()==RenderShape.MODEL;}
        public Object block(Object s){return ((BlockState)s).getBlock();}
        public void noteHit(Object o,BulletRuleText.Effect fx){
            BlockState state=(BlockState)o;
            GunFeel.LOGGER.info("Bullet hit effects on {}: render shape {}, particle texture {}, {} particle kinds, sound {}",
                    BuiltInRegistries.BLOCK.getKey(state.getBlock()),state.getRenderShape(),noParticleTexture(state)?"missing":"ok",
                    fx.particles().size(),fx.sound()==null?"none":fx.sound().id());
        }
        public boolean full(ClientLevel l,BlockHitResult h,Object s){return ((BlockState)s).isCollisionShapeFullBlock(l,h.getBlockPos());}
        public Object crumbs(ClientLevel l,BlockHitResult h,Object p,double dx,double dy,double dz){
            return crumbsAt(l,h.getBlockPos(),(Vec3)p,scene.dir);
        }
        public Object particle(String id,Object state,BlockHitResult h){
            ParticleOptions p=BulletServer.particle(id,(BlockState)state);
            if(p instanceof BlockParticleOption b)p=new BlockParticleOption(b.getType(),b.getState(),h.getBlockPos());return p;
        }
        public Object iron(){return Blocks.IRON_BLOCK.defaultBlockState();}
        public void emit(ClientLevel l,BlockHitResult h,Object p,double x,double y,double z,double vx,double vy,double vz){
            BallisticsContract.emit(l,(ParticleOptions)p,h.getBlockPos(),p0,vx,vy,vz);
        }
        @SuppressWarnings("unchecked")
        public void spawn(ClientLevel l,Object d,double x,double y,double z,double vx,double vy,double vz){
            BallisticsContract.spawn((CrumbPick.At<RenderedMesh.Tri>)d,l,p0,vx,vy,vz);
        }
        public void logParticles(ClientLevel l,BlockHitResult h,Object state,int n,boolean full,double x,double y,double z,Object hitAt,Object drawn){
            if(TestLog.client)TestLog.c(TestLog.shot(),"fx_particles","block",state,"pos",h.getBlockPos(),"requested",n,"full",full,"at",p0,"hitAt",hitAt,
                    "texture",drawn!=null?"drawn":Minecraft.getInstance().getParticleMaterial((BlockState)state,l,h.getBlockPos()).name());
        }
        public String family(String id,Object r){return familyOf(id,(RandomSource)r);}
        public Object blockSound(Object s){return ((BlockState)s).getSoundType().getHitSound();}
        public Object event(String id){return BallisticsContract.event(id);}
        public void play(ClientLevel l,double x,double y,double z,Object e,float v,float p,float r){BallisticsContract.play(l,at,(SoundEvent)e,v,p,r);}
    }
    public static final class DustStaff implements DustCrumbs.Staff<ClientLevel>{
        public boolean air(Object s){return ((BlockState)s).isAir();}
        public boolean noTexture(Object s){return noParticleTexture((BlockState)s);}
        public Object point(double x,double y,double z){return new Vec3(x,y,z);}
        public Object state(ClientLevel l,int x,int y,int z){return l.getBlockState(new BlockPos(x,y,z));}
        public Object position(int x,int y,int z){return new BlockPos(x,y,z);}
        public long tick(ClientLevel l){return l.getGameTime();}
        public Object crumbs(ClientLevel l,Object pos,Object at,double x,double y,double z){return crumbsAt(l,(BlockPos)pos,(Vec3)at,new Vec3(x,y,z));}
        @SuppressWarnings("unchecked")
        public Object make(Object c,ClientLevel l,Object at,double x,double y,double z){return BallisticsContract.make((CrumbPick.At<RenderedMesh.Tri>)c,l,(Vec3)at,x,y,z);}
        public Object iron(ClientLevel l,double x,double y,double z,double vx,double vy,double vz){return new TerrainParticle(l,x,y,z,vx,vy,vz,Blocks.IRON_BLOCK.defaultBlockState());}
    }
    private void setup(Scene s){scene=s;s.log.clear();s.probes=0;TestLog.client=s.testLog;}

    @Test public void blockHitsKeepEveryReadDiceAndBits(){
        boolean was=Config.bulletFx;float scale=Config.particleScale;float volume=Config.hitVolume;
        try{
            Random input=new Random(0x4b340001L);
            BulletHitSteps<ClientLevel,BlockHitResult> now=new BulletHitSteps<>(new HitStaff());
            for(int i=0;i<2400;i++){
                long seed=input.nextLong();Scene a=new Scene(i,new Random(seed)),b=new Scene(i,new Random(seed));
                Config.particleScale=(i%5)*.45F;Config.hitVolume=(i%4)*.7F;
                setup(a);Config.bulletFx=a.enabled;
                for(int n=0;n<7;n++){a.probes=0;oldHit(a.level,a.hit,a.dir,i%2==0);}
                long endA=a.random.nextLong();List<String> expected=List.copyOf(a.log);
                setup(b);Config.bulletFx=b.enabled;
                for(int n=0;n<7;n++){b.probes=0;now.blockHit(b.level,b.hit,b.dir.x,b.dir.y,b.dir.z,i%2==0);}
                assertEquals(endA,b.random.nextLong(),"random "+i);assertEquals(expected,b.log,"hit "+i);
                assertArrayEquals(randomState(a.random),randomState(b.random),"complete random state "+i);
            }
        }finally{Config.bulletFx=was;Config.particleScale=scale;Config.hitVolume=volume;scene=null;}
    }
    @Test public void dustKeepsCubeOrderNearestTiesAndTickCache(){
        Random input=new Random(0x4b340002L);
        DustCrumbs<ClientLevel> now=new DustCrumbs<>(new DustStaff());
        for(int i=0;i<2400;i++){
            long seed=input.nextLong();Scene a=new Scene(i,new Random(seed)),b=new Scene(i,new Random(seed));
            setup(a);a.level.dust=true;
            for(int n=0;n<8;n++){a.tick=n/3;Vec3 p=a.hit.p;oldDust(a.level,a.state,p.x+(n%3==2?.6:0),p.y,p.z,-0.,.2,-.3);}
            long endA=a.random.nextLong();List<String> expected=List.copyOf(a.log);
            setup(b);b.level.dust=true;
            for(int n=0;n<8;n++){b.tick=n/3;Vec3 p=b.hit.p;now.missingTextureCrumb(b.level,b.state,p.x+(n%3==2?.6:0),p.y,p.z,-0.,.2,-.3);}
            assertEquals(endA,b.random.nextLong(),"random "+i);assertEquals(expected,b.log,"dust "+i);
            assertArrayEquals(randomState(a.random),randomState(b.random),"complete random state "+i);
        }
        scene=null;
    }
    @Test public void beamWaterKeepsThresholdAndBoundaryBits(){
        Random r=new Random(0x4b340003L);
        for(int i=0;i<2400;i++){
            boolean on=i%13!=0;double length=.05+r.nextDouble()*30,fade=.001+r.nextDouble()*.989;
            double depth=Math.log(1/fade)*length;
            List<double[]> spans=new ArrayList<>();
            if(i%11!=0&&i%7==0)spans.add(new double[]{0,5,0});
            else if(i%11!=0){
                spans.add(new double[]{0,i%3==0?Math.nextDown(depth):i%3==1?depth:Math.nextUp(depth),1});
                spans.add(new double[]{depth+1,depth+2,0});spans.add(new double[]{depth+3,depth+5,.15});
            }
            BeamWaterBase now=beam(spans,on,length,fade);
            if(!on||spans.isEmpty())assertSame(noWater(),now);
            double[] ts={-0.,0,Math.nextDown(depth),depth,Math.nextUp(depth),depth+1,depth+2,depth+3,depth+5,Double.POSITIVE_INFINITY,r.nextDouble()*100};
            for(double t:ts){
                double[] old=oldBeam(spans,on,length,fade,t);
                assertEquals(bits(old[0]),bits(now.k(t)),"k "+i+" "+t);assertEquals(bits(old[1]),bits(now.gone()),"gone "+i);
            }
        }
    }

    @Test public void headAndWearKeepLazyReadsAndText(){
        Random r=new Random(0x4b340004L);HeadStaff staff=new HeadStaff();
        boolean sawHead=false,sawBody=false;
        for(int i=0;i<2400;i++){
            Scene s=new Scene(i,r);setup(s);
            Entity target=s.living?new LivingEntity():new Entity();
            EntityBulletBaseMK4 bullet=new EntityBulletBaseMK4();Vec3 at=i%11==0?null:s.hit.p;
            boolean expected=oldHead(bullet,target,at);String wear=oldWear(target);List<String> reads=List.copyOf(s.log);s.log.clear();
            sawHead|=expected;sawBody|=!expected;
            assertEquals(expected,HeadHeight.head(staff,bullet,target,at));
            String actual="-";
            if(target instanceof LivingEntity le&&le.getMainHandItem().getItem() instanceof ItemGunBaseNT gun){
                ItemStack stack=le.getMainHandItem();float dura=gun.getConfig(stack,0).getDurability(stack),worn=ItemGunBaseNT.getWear(stack,0);
                actual=AmmoStats.wearText(worn,dura);
            }
            assertEquals(wear,actual);assertEquals(reads,s.log,"head/wear "+i);
            float worn=Float.intBitsToFloat(r.nextInt()),dura=Float.intBitsToFloat(r.nextInt());
            assertEquals(String.format(Locale.ROOT,"%.0f/%.0f x%.2f",worn,dura,AmmoStats.wear(worn,dura)),AmmoStats.wearText(worn,dura));
        }
        assertTrue(sawHead);assertTrue(sawBody);
        scene=null;
    }
}
