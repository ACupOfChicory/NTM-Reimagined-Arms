package acup.gunfeel.ai;

import java.lang.reflect.*;
import java.util.*;
import acup.gunfeel.*;
import acup.gunfeel.ai.AiThoughtsBase.Why;
import acup.gunfeel.ai.imitation.Ask;
import acup.gunfeel.host.*;
import org.jspecify.annotations.Nullable;

/** Independent live worlds and seeded random streams for the two soldiers. */
final class SoldierFixture implements AutoCloseable {
    static SoldierFixture current;
    final List<String> journal = new ArrayList<>();
    final IdentityHashMap<Object, Integer> identities = new IdentityHashMap<>();
    final Map<String,Long> coverage=new TreeMap<>();
    final List<Bot> bots = new ArrayList<>();
    final Level level = new Level();
    final MapFake map = new MapFake();
    final AiBotsBase.PerLevelBase<Bot> registry = new AiBotsBase.PerLevelBase<>();
    final Soldier s;
    final BodyControl control;
    final WorldView world;
    final EntityView entities;
    int scenario, step;
    long tick;
    boolean recording = true, free = true, stooping, lying, pinned, fresh, arrived, failed, noWay, water, climb, ground;
    byte dash;
    boolean populated;
    TestPose pose = new TestPose(Stance.STAND, (byte) 0, (byte) 0, (byte) 0, (byte) 0, 0, (short) 0);
    final Random random;

    static final class Vector {
        final double x,y,z;
        Vector(double x,double y,double z){this.x=x;this.y=y;this.z=z;}
        Vector add(double x, double y, double z) { return new Vector(this.x + x, this.y + y, this.z + z); }
        Vector add(Vector v) { return add(v.x, v.y, v.z); }
        Vector subtract(Vector v) { return new Vector(x - v.x, y - v.y, z - v.z); }
        double length() { return Math.sqrt(x * x + y * y + z * z); }
        double dot(Vector v) { return x * v.x + y * v.y + z * v.z; }
        double distanceTo(Vector v) { double a=v.x-x,b=v.y-y,c=v.z-z; return Math.sqrt(a*a+b*b+c*c); }
        double distanceToSqr(Vector v) { double a=v.x-x,b=v.y-y,c=v.z-z;return a*a+b*b+c*c; }
        Vector scale(double n){return new Vector(x*n,y*n,z*n);}
        static Vector directionFromRotation(float x,float y){double[] out=new double[3];GameMath.direction(x,y,out);return new Vector(out[0],out[1],out[2]);}
        static Vector atBottomCenterOf(Block p) { return new Vector(Block.getX(p.cell)+0.5,Block.getY(p.cell),Block.getZ(p.cell)+0.5); }
    }
    static final AiGrenadesBase.Vectors<Vector> VECTORS = new AiGrenadesBase.Vectors<>() {
        public Vector make(double x,double y,double z) { return new Vector(x,y,z); }
        public double x(Vector v) { return v.x; }
        public double y(Vector v) { return v.y; }
        public double z(Vector v) { return v.z; }
        public double distanceTo(Vector a,Vector b) { return a.distanceTo(b); }
        public double distanceToSqr(Vector a,Vector b) { double x=b.x-a.x,y=b.y-a.y,z=b.z-a.z; return x*x+y*y+z*z; }
    };
    static final class OldVectors {
        static Vec3d of(Vector v) { return new Vec3d(v.x,v.y,v.z); }
        static List<Vec3d> of(List<Vector> list) { List<Vec3d> out=new ArrayList<>(list.size());for(Vector v:list)out.add(of(v));return out; }
    }
    enum Posture { STANDING, CROUCHING, SWIMMING, OTHER }
    record Block(long cell) {
        static Block of(long c) { return new Block(c); }
        static int getX(long c) { return PosLong.blockX(c); }
        static int getY(long c) { return PosLong.blockY(c); }
        static int getZ(long c) { return PosLong.blockZ(c); }
        static long asLong(int x,int y,int z){return PosLong.block(x,y,z);}
        long asLong() { return cell; }
    }
    record Box(double minX,double minY,double minZ,double maxX,double maxY,double maxZ) {
        Box deflate(double d) { double v=-d; return new Box(minX-v,minY-v,minZ-v,maxX+v,maxY+v,maxZ+v); }
        Box inflate(double x,double y,double z) { return new Box(minX-x,minY-y,minZ-z,maxX+x,maxY+y,maxZ+z); }
    }
    record Dimensions(Pawn pawn, Posture pose) {
        float eyeHeight() { pawn.dimensions=false;return pawn.body.eyeHeight((byte) pose.ordinal()); }
        float height() { pawn.dimensions=false;return pawn.body.height((byte) pose.ordinal()); }
        Box makeBoundingBox(Vector at) {
            double[] b=new double[6]; current.control.stanceBox(pawn.body,(byte)pose.ordinal(),b);
            return new Box(b[0],b[1],b[2],b[3],b[4],b[5]);
        }
    }
    final class Pawn {
        final int id;
        final Body body;
        double x=0.5,y=4,z=0.5;
        float yaw,head;
        byte stance=Stance.STAND;
        boolean removed, alive=true;
        boolean dimensions;
        Boolean climbing;
        Pawn(int id) {
            this.id=id;
            body=(Body)Proxy.newProxyInstance(Body.class.getClassLoader(),new Class<?>[]{Body.class},(p,m,a)->read(p,m,a));
        }
        Object read(Object p,Method m,Object[] a) {
            String n=m.getName();
            if(n.equals("equals")) return p==a[0];
            if(n.equals("hashCode")) return id;
            log("body."+n,id,a==null?List.of():Arrays.asList(a));
            return switch(n) {
                case "id","typeNumber" -> id;
                case "x" -> x; case "y" -> y; case "z" -> z;
                case "blockX" -> (int)Math.floor(x); case "blockY" -> (int)Math.floor(y); case "blockZ" -> (int)Math.floor(z);
                case "level" -> level; case "stance" -> stance;
                case "living" -> true; case "alive" -> alive; case "removed" -> removed;
                case "climbing" -> climbing==null?climb:climbing; case "onGround" -> ground;
                case "inWater","eyeInWater" -> water;
                case "speed" -> scenario%11==0?0.0:0.25;
                case "bbHeight" -> 1.8F;
                case "yHeadRot" -> head;case "yRot" -> yaw;
                case "eyeHeight" -> a==null?1.62F:((byte)a[0]==Stance.CROUCH?1.27F:1.62F);
                case "height" -> (byte)a[0]==Stance.CROUCH?1.5F:1.8F;
                case "random" -> rng;
                case "team" -> "a";
                case "motion","eye","view","look","box" -> {
                    double[] out=(double[])a[a.length-1];
                    if(n.equals("box")) { out[0]=x-0.3;out[1]=y;out[2]=z-0.3;out[3]=x+0.3;out[4]=y+1.8F;out[5]=z+0.3; }
                    else { out[0]=n.equals("eye")?x:0;out[1]=n.equals("eye")?y+1.62F:n.equals("motion")?(step%2==0?0.07:-0.07):0;out[2]=n.equals("eye")?z:1; }
                    yield null;
                }
                default -> defaultValue(m.getReturnType());
            };
        }
        double getX(){return body.x();} double getY(){return body.y();} double getZ(){return body.z();}
        int getId(){return body.id();} boolean isLeftHanded(){return body.leftHanded();}
        float getYHeadRot(){return body.yHeadRot();}
        void setYHeadRot(float v){control.yHeadRot(body,v);} void setYRot(float v){control.yRot(body,v);}
        Vector getLookAngle(){double[] a=new double[3];body.look(a);return new Vector(a[0],a[1],a[2]);}
        int getBlockX(){return body.blockX();} int getBlockY(){return body.blockY();} int getBlockZ(){return body.blockZ();}
        float getEyeHeight(){return body.eyeHeight();} float getBbHeight(){return body.bbHeight();}
        GameRandom getRandom(){return body.random();} Level level(){body.level();return level;}
        boolean onClimbable(){return body.climbing();} boolean onGround(){return body.onGround();}
        boolean isRemoved(){return body.removed();} boolean isAlive(){return body.alive();}
        Posture getPose(){byte s=body.stance();return Posture.values()[s<0?3:s];}
        Dimensions getDimensions(Posture p){dimensions=true;return new Dimensions(this,p);}
        void setPose(Posture p){control.stance(body,(byte)p.ordinal());}
        double getAttributeValue(int ignored){return body.speed();}
        Vector position(){if(dimensions){dimensions=false;return new Vector(x,y,z);}return new Vector(body.x(),body.y(),body.z());}
        Vector getEyePosition(){double[] a=new double[3];body.eye(a);return new Vector(a[0],a[1],a[2]);}
        Vector getViewVector(float t){double[] a=new double[3];body.view(t,a);return new Vector(a[0],a[1],a[2]);}
        Vector getDeltaMovement(){double[] a=new double[3];body.motion(a);return new Vector(a[0],a[1],a[2]);}
        double distanceToSqr(double x,double y,double z){double a=body.x()-x,b=body.y()-y,c=body.z()-z;return a*a+b*b+c*c;}
        Block blockPosition(){return Block.of(PosLong.block(body.blockX(),body.blockY(),body.blockZ()));}
        Box getBoundingBox(){double[] a=new double[6];body.box(a);return new Box(a[0],a[1],a[2],a[3],a[4],a[5]);}
    }
    final GameRandom rng = new GameRandom() {
        public int nextInt(int n){int v=random.nextInt(n);log("random.int",n,v);return v;}
        public float nextFloat(){float v=random.nextFloat();log("random.float",v);return v;}
        public boolean nextBoolean(){boolean v=random.nextBoolean();log("random.boolean",v);return v;}
        public double nextDouble(){double v=random.nextDouble();log("random.double",v);return v;}
        public long nextLong(){long v=random.nextLong();log("random.long",v);return v;}
        public double nextGaussian(){double v=random.nextGaussian();log("random.gaussian",v);return v;}
    };
    final class Level {
        long getGameTime(){return world.gameTime();}
        Pawn getEntity(int id){Body b=entities.byId(id);return pawn(b);}
        boolean noCollision(Pawn p,Box b){return world.free(p.body,b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ);}
        List<Pawn> getEntitiesOfClass(Class<Pawn> type,Box b,java.util.function.Predicate<Pawn> filter){
            Body[] out=new Body[16];int n=entities.near(EntityView.MOB,b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ,out);
            List<Pawn> selected=new ArrayList<>();for(int i=0;i<n;i++){Pawn p=pawn(out[i]);if(filter.test(p))selected.add(p);}return selected;
        }
    }
    final class Bot extends AiBotBase {
        final Pawn mob;
        final Mover mover;
        final Gunner gunner;
        final Prone prone;
        final Stoop stoop=new Stoop();
        final Dash dash=new Dash();
        Soldier brain;
        Bot(int id){this(new Pawn(id));}
        Bot(Pawn p){super(p.body,AiProfile.SOLDIER);mob=p;mover=new Mover(body);gunner=new Gunner(body);prone=new Prone(body);}
        public AiRole role(){return AiRole.RIFLE;}
        public boolean soldier(){return true;} public boolean onTheMove(){return brain.mode==AiSoldierBase.Mode.TO_COVER;}
        public boolean inCover(){return brain.spot!=null && brain.mode!=AiSoldierBase.Mode.TO_COVER;}
        public boolean searching(){return brain.mode==AiSoldierBase.Mode.SEARCH;}
        public boolean fightsFallen(int id){return false;} public boolean fallingBack(){return brain.fallingBack();}
        public boolean marksman(){return false;} public boolean perched(){return false;} public boolean atPerch(){return false;}
        public boolean grenadier(){return false;} public Object serverLevel(){return level;} public WorldView world(){return world;}
        public AiMoverBase mover(){return mover;} public AiGunnerBase gunner(){return gunner;}
        public AiProneBase prone(){return prone;} public AiStoopBase stoop(){return stoop;} public AiDashBase dash(){return dash;}
        static boolean gestures(){return AiBotBase.gestures();}
    }
    final class Mover extends AiMoverBase {
        long goal=Long.MIN_VALUE;
        Mover(Body b){super(b);}
        public long goal(){log("goal");return goal;} public boolean goalIs(long cell){log("goalIs",cell);return goal==cell;}
        public boolean arrived(){log("arrived");return arrived;} public boolean failed(){log("failed");return failed;}
        public boolean noWay(){log("noWay");return noWay;}
        public boolean wantsRun(){return false;}
        public void stop(){log("stop");goal=Long.MIN_VALUE;}
        public void goTo(long c,double r,double speed){log("goTo",c,r,speed);goal=c;}
        public void goTo(long c,double r,double speed,double ox,double oz){log("goTo",c,r,speed,ox,oz);goal=c;}
        public void costs(PathSearch.Cost c){log("costs",cost(c));}
        public void avoid(PathSearch.Cost c){log("avoid",cost(c));}
    }
    final class Prone extends AiProneBase {
        boolean wanted;
        Prone(Body b){super(b,()->true);}
        public boolean lying(){log("lying");return lying;} public boolean fresh(long t){log("fresh",t);return fresh;}
        public boolean pinned(long t){log("pinned",t);return pinned;} public boolean upright(long t){log("upright",t);return !lying;}
        public void want(){log("prone.want");wanted=true;}
    }
    final class Stoop extends AiStoopBase {
        boolean want(Body b,Stride m,boolean lying,VoxelRay.Source v,long t){log("stoop.want",lying,t);return stooping;}
        boolean want(Pawn p,Mover m,boolean lying,VoxelRay.Source v,long t){return want(p.body,m,lying,v,t);}
        void follow(Vector v){followEye(OldVectors.of(v));} void from(Vector v){fromEye(v==null?null:OldVectors.of(v));}
        void followEye(Vec3d v){log("stoop.follow",v);super.followEye(v);}
        void fromEye(Vec3d v){log("stoop.from",v);super.fromEye(v);}
    }
    final class Dash extends AiDashBase {
        public byte kind(long t){log("dash.kind",t);return dash;}
        public boolean on(long t){log("dash.on",t);return dash!=0;}
        public long since(){log("dash.since");return tick-2;}
        byte consider(WorldView w,Body b,long c,double x,double y,double z,boolean low,boolean busy,long t){log("dash.consider",c,x,y,z,low,busy,t);return dash;}
        byte consider(Level l,Pawn p,long c,Vector at,boolean low,boolean busy,long t){return consider(world,p.body,c,at.x,at.y,at.z,low,busy,t);}
    }
    final class Gunner extends AiGunnerBase {
        Vector aim;
        int loaded=25, capacity=30, reloadTicks=20;
        boolean reload;
        Gunner(Body b){super(b,new AiAmmo(60));}
        void aim(Vector v){log("aim",v);aim=v;} Vector aimPoint(){log("aimPoint");return aim;}
        void fire(boolean on){log("fire",on);wantFire=on;} void reload(){log("reload");wantReload=true;}
        boolean wantsFire(){log("wantsFire");return wantFire;}
        void track(int id,Vector v,double up,double half,long t){log("track",id,v,up,half,t);aim=v;halfHeight=half;}
        public int loaded(){log("loaded");return loaded;} public int capacity(){log("capacity");return capacity;}
        public int reloadTicks(){log("reloadTicks");return reloadTicks;} public boolean reloading(){log("reloading");return reload;}
        public boolean dry(){log("dry");return loaded==0&&!ammo.any();} public double fightAt(){log("fightAt");return 20;}
        boolean clearCrouched(Object l){log("clearCrouched");return scenario%2==0;}
        boolean swims(){return water;} boolean lobsOnly(){return false;} void traceLine(boolean s,boolean f){}
        void countSuppressHold(){} boolean recoilLying(){return lying;} void leanEye(double[] out){body.eye(out);}
        float[] rubberDrift(){return null;} boolean proneBlocks(){return false;}
    }
    final class MapFake extends TacticalMapBase {
        final SectionCells cells;
        MapFake(){
            super(0,1);short[] pos=new short[256],flags=new short[256],starts=new short[257];int[] covers=new int[256];
            for(int i=0;i<256;i++){pos[i]=(short)((4<<8)|i);covers[i]=-1;starts[i]=(short)i;}starts[256]=256;
            cells=new SectionCells(0,1,pos,covers,flags,starts,0);
        }
        public SectionCells cells(long key){return populated&&scenario%2==0&&key==0?cells:null;}
        protected SectionSnapshot copy(long key,int x,int y,int z,int version){return null;}
    }
    record TestPose(byte stance,byte lean,byte arms,byte alert,byte action,int actionTick,short actionTicks) {
        static final byte STAND=Stance.STAND,CROUCH=Stance.CROUCH,PRONE=Stance.PRONE,HOLD=0,AIM=1,BLIND=2,STACK=4,CALM=0,FIGHT=1,NONE=0,THROW=2,RELOAD=1;
        static TestPose of(Pawn p){return (TestPose)current.call("pose",p.body);}
        static void set(Pawn p,TestPose v){current.call("poseSet",p.body,v);}
        TestPose withStance(byte v){current.log("poseStance",this,v);return new TestPose(v,lean,arms,alert,action,actionTick,actionTicks);}
        TestPose withLean(byte v,long t){current.log("poseLean",this,v,t);return new TestPose(stance,v,arms,alert,action,actionTick,actionTicks);}
        TestPose withArms(byte v){current.log("poseArms",this,v);return new TestPose(stance,lean,v,alert,action,actionTick,actionTicks);}
        TestPose withAlert(byte v){current.log("poseAlert",this,v);return new TestPose(stance,lean,arms,v,action,actionTick,actionTicks);}
        TestPose withAction(byte v,int t,short n){current.log("poseAction",this,v,t,n);return new TestPose(stance,lean,arms,alert,v,t,n);}
    }

    SoldierFixture(boolean old,int size,long seed){
        random=new Random(seed);
        control=(BodyControl)Proxy.newProxyInstance(BodyControl.class.getClassLoader(),new Class<?>[]{BodyControl.class},(p,m,a)->{
            if(m.getName().equals("stanceBox")){
                Body b=(Body)a[0];Pawn pawn=pawn(b);double[] o=(double[])a[2];
                log("stanceBox",b,a[1]);o[0]=pawn.x-0.3;o[1]=pawn.y;o[2]=pawn.z-0.3;o[3]=pawn.x+0.3;o[4]=pawn.y+1.8F;o[5]=pawn.z+0.3;return null;
            }
            log("control."+m.getName(),Arrays.asList(a));if(m.getName().equals("stance"))pawn((Body)a[0]).stance=(byte)a[1];
            if(m.getName().equals("yHeadRot"))pawn((Body)a[0]).head=(float)a[1];
            if(m.getName().equals("yRot"))pawn((Body)a[0]).yaw=(float)a[1];return defaultValue(m.getReturnType());
        });
        world=(WorldView)Proxy.newProxyInstance(WorldView.class.getClassLoader(),new Class<?>[]{WorldView.class},(p,m,a)->{
            log("world."+m.getName(),a==null?List.of():Arrays.asList(a));return switch(m.getName()){
                case "free"->free;case "gameTime"->tick;case "minY"->0;case "state"->0;default->defaultValue(m.getReturnType());};
        });
        entities=new EntityView(){
            public Body byId(int id){log("byId",id);if(id==99)return enemy.body;for(Bot b:bots)if(b.mob.id==id)return b.body;return null;}
            public int players(Body[] out){return 0;} public int tagged(String tag,Body[] out){return 0;}
            public int near(int kind,double x,double y,double z,double u,double v,double w,Body[] out){log("near",kind,x,y,z,u,v,w);if(out.length<bots.size())return -bots.size();for(int i=0;i<bots.size();i++)out[i]=bots.get(i).body;return bots.size();}
        };
        s=old?new OldSoldier(this):new Soldier(this);
        for(int i=0;i<size;i++){Bot b=new Bot(i+1);b.brain=i==0?s:new Soldier(this);bots.add(b);registry.bots.put(i+1,b);}
        AiBotsBase.LEVELS.put(level,registry);
        recording=false;
        AiSquadsBase.make(new AiSquadsBase.Staff<Bot>(){
            public AiSquadsBase.Squad<Bot> squad(){return new AiSquadsBase.Squad<>();}
            public void supply(List<Bot> b,long t){}
            public boolean leashed(Bot b,int target,long t){return false;}
            public boolean presses(Bot b,long t){return false;}
        },level,world,bots);
        recording=true;
    }
    final Pawn enemy=new Pawn(99);
    Pawn pawn(Body b){if(b==null)return null;if(b==enemy.body)return enemy;for(Bot bot:bots)if(bot.body==b)return bot.mob;throw new AssertionError();}
    static Object defaultValue(Class<?> c){if(!c.isPrimitive()||c==void.class)return null;if(c==boolean.class)return false;if(c==byte.class)return (byte)0;if(c==short.class)return (short)0;if(c==int.class)return 0;if(c==long.class)return 0L;if(c==float.class)return 0F;if(c==double.class)return 0D;throw new AssertionError(c);}
    String cost(PathSearch.Cost c){
        if(c==PathSearch.Cost.NONE)return "NONE";
        try{List<String> out=new ArrayList<>();for(Field v:c.getClass().getDeclaredFields())if(!Modifier.isStatic(v.getModifiers())){v.setAccessible(true);Object o=v.get(c);out.add(v.getName()+"="+(o instanceof PathSearch.Cost p?cost(p):o instanceof VoxelRay.Source?"voxels":encode(o)));}return c.getClass().getName()+out;}catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    void log(String name,Object...args){if(recording)journal.add(name+encode(Arrays.asList(args)));}
    String encode(Object o){
        if(o==null)return "null";if(o instanceof Double d)return "d"+Long.toHexString(Double.doubleToRawLongBits(d));if(o instanceof Float f)return "f"+Integer.toHexString(Float.floatToRawIntBits(f));
        if(o instanceof Vector v)return "v"+identities.computeIfAbsent(v,k->identities.size())+"("+encode(v.x)+","+encode(v.y)+","+encode(v.z)+")";
        if(o instanceof Vec3d v)return "("+encode(v.x())+","+encode(v.y())+","+encode(v.z())+")";
        if(o instanceof Body b)return "body"+pawn(b).id;if(o instanceof Bot b)return "bot"+b.mob.id;
        if(o instanceof Pawn p)return "entity"+p.id;
        if(o instanceof AiGrenadesBase.Throw<?> t)return "throw"+identities.computeIfAbsent(t,k->identities.size())+"("+encode(t.yaw())+","+encode(t.pitch())+","+encode(t.burst())+","+encode(t.share())+")";
        if(o instanceof Danger d)return "danger"+identities.computeIfAbsent(d,k->identities.size())+"("+encode(d.burst())+","+encode(d.clear())+","+d.own()+")";
        if(o instanceof CoverQuery.Spot v)return "spot("+v.cell()+","+encode(v.score())+","+v.height()+","+v.hard()+","+v.peek()+","+Arrays.toString(v.peeks())+")";
        if(o instanceof WayUpTries)return fields(o);
        if(o==level||o==world)return "level";if(o==map)return "map";if(o instanceof double[])return "out";
        if(o instanceof long[] a)return Arrays.toString(a);if(o instanceof Collection<?> c)return c.stream().map(this::encode).toList().toString();
        if(o instanceof AiGunnerBase)return "gunner";if(o instanceof TargetMemory.Contact)return fields(o);
        if(o instanceof TargetMemory.Noise n)return "noise("+encode(n.x)+","+encode(n.y)+","+encode(n.z)+","+n.tick+","+n.loud+","+n.hurt+")";
        return String.valueOf(o);
    }
    String fields(Object o){
        try{StringBuilder out=new StringBuilder();for(Field v:o.getClass().getDeclaredFields())if(!Modifier.isStatic(v.getModifiers())){v.setAccessible(true);out.append(v.getName()).append('=').append(encode(v.get(o))).append(';');}return out.toString();}catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    String baseFields(Object o,Class<?> type) throws Exception{
        StringBuilder out=new StringBuilder();for(Field v:type.getDeclaredFields())if(!Modifier.isStatic(v.getModifiers())){v.setAccessible(true);out.append(v.getName()).append('=').append(encode(v.get(o))).append(';');}return out.toString();
    }
    Object call(String name,Object...a){
        log(name,a);
        return switch(name){
            case "grenadesOn","proneOn","clearingOn","hatchOn"->scenario%2==0;
            case "grenadePlan"->scenario%3==0?null:throwToken;
            case "grenadeToss"->{if(a[2]!=throwToken)throw new AssertionError("throw identity");yield enemy;}
            case "grenadeId"->((Pawn)a[0]).body.id();
            case "grenadeDanger"->scenario==17||scenario==22?danger:null;
            case "dangerBurst"->{if(a[0]!=danger)throw new AssertionError("danger identity");yield danger.burst;}
            case "dangerOwn"->danger.own;case "dangerClear"->danger.clear;
            case "grenadeOthersReach"->scenario%3==0;
            case "grenadeRefuge"->scenario%3==0?Long.MIN_VALUE:PosLong.block(14,4,14);
            case "blindMuzzle"->new Vector(0.2,1.7,0.3);case "crouchEyeHeight"->1.27F;
            case "squadFlanks"->scenario%3==0;case "squadMiddle"->new Vector(0.5,4,0.5);
            case "bunkerSlitFor"->scenario==10?new Vector(9,5,8):null;
            case "commanderHas"->scenario==12||scenario==18;case "commanderStep"->true;
            case "commanderGivenSince","clipMiss"->scenario%2==0;
            case "entryStep"->scenario==2?new Vector(4,5,6):null;
            case "clearingStep"->scenario%3==0?AiClearingBase.NONE:PosLong.block(8,4,8);
            case "hatchStep"->scenario==11?new Vector(5,8,4):null;
            case "hatchWayUp"->scenario==21?PosLong.block(0,10,0):Long.MIN_VALUE;
            case "climbableAbove"->scenario==21;
            case "poseName"->Posture.values()[pawn((Body)a[0]).stance<0?3:pawn((Body)a[0]).stance].toString();
            case "smoke"->false;
            case "serverLevel"->level;case "map"->map;case "voxels"->voxels;
            case "thoughtsOn","grenadeTrace","leanMay","underFireOn","terrainOn","entryOn"->scenario%2==0;
            case "entryEntering"->scenario==2?new EntryLook(new Vector(4,5,6),Why.ENTRY_CORNER):null;
            case "entrySheltered"->scenario==3?Long.valueOf(22):null;
            case "entryThrowing"->scenario==4?new Vector(5,4,3):null;
            case "entryHolds"->scenario==5;case "bunkerHolds"->scenario==6;
            case "supplyStep"->scenario==7;case "medicStep"->scenario==8;
            case "crossingStep"->scenario==9;case "bunkerStep"->scenario==10;case "hatchOnLadder"->scenario==11;
            case "goesRound"->scenario==12;case "breaksContact"->scenario==13;
            case "grenadierStep"->scenario==14;case "marksmanStep"->scenario==15;case "medicWaits"->scenario==16;
            case "entryRoomed","squadSuppresses"->false;case "squadMayHunt"->true;
            case "ask"->a[2];case "rank"->0;
            case "leanFrac"->scenario%3==0?0.5F:0F;
            case "leanPoint"->{Pawn p=pawn((Body)a[0]);yield new Vector(p.x+0.25,p.y+(double)a[1],p.z);}
            case "leanEye"->{Pawn p=pawn((Body)a[0]);yield new Vector(p.x,p.y+1.62F,p.z);}
            case "eyeOffset"->AiLeanBase.eyeOffset((byte)a[0],(float)a[1],(float)a[2],(float)a[3],Vector::new);
            case "leanBoxes"->tick;case "leanDrop"->Long.MIN_VALUE;
            case "offLadder"->a.length==4&&scenario==21?PosLong.block(2,4,2):Long.MIN_VALUE;
            case "bunkerAside"->Long.MIN_VALUE;
            case "pose"->pose;case "poseSet"->{pose=(TestPose)a[1];yield null;}
            case "terrainPeek"->null;case "bunkerAvoid","hatchAvoid","fireLines"->PathSearch.Cost.NONE;
            case "friendInLine"->scenario%3==0;case "own"->scenario!=27;
            case "soldier"->((Bot)a[0]).brain;
            case "contactSits"->{TargetMemory.Contact c=(TargetMemory.Contact)a[0];yield c.parts!=0&&(c.parts&SensesBase.LEGS)==0&&c.vx*c.vx+c.vz*c.vz<=AiSoldierBase.SITS*AiSoldierBase.SITS;}
            case "dodge"->{boolean on=scenario==17;if(on){s.dodgeFrom=new Vector(2,3,4);s.dodges++;}yield on;}
            case "ordered"->{boolean on=scenario==12||scenario==18;if(on){s.orderedNow=true;bots.get(0).mover.goal=31;bots.get(0).gunner.aim(new Vector(8,9,10));}yield on;}
            case "fallBack","breakContact","grenade","flank","fought","blindFire"->false;
            case "alert"->{s.why=Why.ALERT_SOUND;yield null;}
            case "idle"->{s.mode(AiSoldierBase.Mode.IDLE,tick);s.why=Why.IDLE;yield null;}
            default->null;
        };
    }
    final VoxelRay.Source voxels=(x,y,z)->(scenario%4==0&&x==2)?Voxel.SIGHT:0;
    record Danger(Vector burst,double clear,boolean own){}
    final Danger danger=new Danger(new Vector(3,4,3),10,true);
    final AiGrenadesBase.Throw<Vector> throwToken=new AiGrenadesBase.Throw<>(30,-20,new Vector(10,4,8),1);
    record EntryLook(Vector at,Why why) implements AiSoldierBase.Look<Vector>{}
    void prepare(int history,int t){
        current=this;recording=false;step=t;tick=500+t;scenario=(history*23+t/5)%28;
        populated=history%50==0;
        AiSkill.override=switch(history%3){case 0->AiSkill.RECRUIT;case 1->AiSkill.REGULAR;default->AiSkill.VETERAN;};
        arrived=(t+history)%4!=0;failed=(t+history)%23==0;noWay=(t+history)%17==0;
        lying=(t+history)%11==0;pinned=(t+history)%3==0;fresh=lying&&t%2==0;stooping=t%13==0;
        dash=(byte)(t%19==0?AiPoseBase.SLIDE:0);free=t%3!=0;water=scenario==20;climb=scenario==21;ground=t%2==0;
        for(Bot b:bots){
            b.grenades=(history+t)%4;
            b.mob.x=0.5+t/40.0;b.mob.stance=(byte)((history+t)%4==3?-1:(history+t)%3);
            b.gunner.loaded=(t+history)%9==0?0:(t+history)%7==0?2:25;b.gunner.reload=t%17==0;b.gunner.reloadTicks=t%2==0?45:20;
            b.gunner.blockedTicks=t%29==0?25:t%7;b.gunner.coverTicks=t%31==0?25:0;b.gunner.ammo.set(t%37==0?0:60);
            b.memory.contacts().clear();b.memory.quiet();
            if(scenario!=0&&scenario!=1&&scenario!=18){TargetMemory.Contact c=new TargetMemory.Contact(99);c.state=TargetMemory.State.values()[1+(history+t/10)%3];c.x=c.lostX=history%3==0?7.5:history%3==1?20:50;c.y=c.lostY=4;c.z=c.lostZ=8;c.parts=1+(t%7);c.lostTick=400+t/40;c.vx=t%2==0?0:0.1;b.memory.contacts().add(c);}
            if(t%7==0||scenario==1)b.memory.heard(10,4,7,tick,t%2==0,t%3==0);
        }
        if(t%10==0){s.mode=AiSoldierBase.Mode.values()[(history+t/10)%7];s.spot=(history+t)%3==0?null:new CoverQuery.Spot(PosLong.block(1,4,1),1,(t%20==0?2:1),true,PosLong.block(t%20==0?2:1,4,1),new long[]{PosLong.block(2,4,1),PosLong.block(1,4,2)});s.hideUntil=tick-1;s.nextQuery=tick+3;s.nextExposedCheck=tick+4;s.lastCombat=tick-101;s.burstUntil=0;}
        if(t%41==0){s.downGrenade=99;s.downUntil=tick+60;s.downLying=t%2==0;}
        if(t%43==0)s.throwUntil=tick+2;
        journal.clear();recording=true;
    }
    String snapshot() throws Exception{
        StringBuilder b=new StringBuilder();
        for(Field f:AiSoldierBase.class.getDeclaredFields()){
            if(Modifier.isStatic(f.getModifiers())||Set.of("vectors","control","thoughts","scratch","stanceBox","ladderBox","ladderBodies").contains(f.getName()))continue;
            Object v=f.get(s);b.append(f.getName()).append('=').append(encode(v)).append(';');
        }
        for(Bot bot:bots)b.append(bot.mob.stance).append(':').append(bot.mover.goal).append(':').append(encode(bot.gunner.aim)).append(':').append(bot.gunner.wantFire).append(':').append(bot.gunner.wantReload).append(':').append(bot.prone.wanted).append(':').append(bot.gunner.low).append(':').append(bot.gunner.blind).append(':').append(encode(bot.gunner.halfHeight));
        for(Bot bot:bots){
            b.append(baseFields(bot.confidence,AiConfidence.class)).append(baseFields(bot.memory,TargetMemory.class));
            for(Field v:AiBotBase.class.getDeclaredFields())if(!Modifier.isStatic(v.getModifiers())&&!Set.of("body","profile","memory","confidence","grenadeShell").contains(v.getName())){v.setAccessible(true);b.append(v.getName()).append('=').append(encode(v.get(bot))).append(';');}
            b.append(encode(bot.mob.head)).append(':').append(encode(bot.mob.yaw));
        }
        return b.append(pose).toString();
    }
    public void close(){AiBotsBase.LEVELS.remove(level);AiSquadsBase.forgetLevel(level);AiGrenadesBase.forgetLevel(level);Worlds.forget(level);}

    static class Soldier extends AiSoldierBase<Bot,Vector> {
        final SoldierFixture f;
        Soldier(SoldierFixture f){super(VECTORS,f.control,new AiThoughtsBase());this.f=f;}
        void counted(String name){f.coverage.merge(name+":"+why+":"+mode,1L,Long::sum);}
        @Override void decide(Bot bot,long t){super.decide(bot,t);counted("decide");}
        @Override void combat(Bot bot,Object level,TargetMemory.Contact c,long t){super.combat(bot,level,c,t);counted("combat");}
        @Override void coverCycle(Bot bot,TargetMemory.Contact c,long t){super.coverCycle(bot,c,t);counted("coverCycle");}
        WorldView world(Object l){return f.world;} EntityView entities(Object l){return f.entities;}
        MapFake map(Level l){return (MapFake)map((Object)l);}
        float leanFrac(Pawn p){return leanFrac(p.body);} Vector leanPoint(Pawn p,double up){return leanPoint(p.body,up);}
        Vector leanEye(Pawn p){return leanEye(p.body);} long leanBoxes(Level l,Pawn p,boolean a,long put,long t){return leanBoxes(l,p.body,a,put,t);}
        long leanDrop(Level l,Pawn p,long put){return leanDrop(l,p.body,put);}
        boolean own(Pawn p,Pawn o){return own(p.body,o.body);} long offLadder(Level l,Pawn p){return offLadder(l,p.body);}
        PathSearch.Cost fireLines(Level l,Pawn p){return fireLines(l,f.bots.get(0));}
        boolean friendInLine(Object l,Pawn p,Vector from,Vector at,double cone){return friendInLine(l,p.body,from,at,cone);}
        boolean waterSwims(Pawn p){return AiWaterBase.swims(p.body);} long waterAshore(MapFake m,Pawn p,long bad){return AiWaterBase.ashore(m,p.body,bad);}
        boolean clearLine(VoxelRay.Source v,Object smoke,Vector eye,Vector at){return SensesBase.clearLine(v,null,eye.x,eye.y,eye.z,at.x,at.y,at.z);}
        @Override Object serverLevel(Bot bot) { return bot.mob.level(); }
        @Override MapFake map(Object level) { return (MapFake)f.call("map" ,level); }
        @Override VoxelRay.Source voxels(Object level) { return (VoxelRay.Source)f.call("voxels" ,level); }
        @Override boolean thoughtsOn() { return (boolean)f.call("thoughtsOn"); }
        @Override void thoughtsNote(Bot bot, long tick) { f.call("thoughtsNote" ,bot,tick); }
        @Override boolean grenadeTrace() { return (boolean)f.call("grenadeTrace"); }
        @Override PathSearch.Cost bunkerAvoid(Bot bot, Object level, long tick) { return (PathSearch.Cost)f.call("bunkerAvoid" ,bot,level,tick); }
        @Override PathSearch.Cost hatchAvoid(Bot bot, Object level, long tick) { return (PathSearch.Cost)f.call("hatchAvoid" ,bot,level,tick); }
        @Override boolean supplyStep(Bot bot, Object level, long tick) { return (boolean)f.call("supplyStep" ,bot,level,tick); }
        @Override boolean medicStep(Bot bot, Object level, long tick) { return (boolean)f.call("medicStep" ,bot,level,tick); }
        @Override boolean crossingStep(Bot bot, Object level, long tick) { return (boolean)f.call("crossingStep" ,bot,level,tick); }
        @Override boolean bunkerStep(Bot bot, Object level, long tick) { return (boolean)f.call("bunkerStep" ,bot,level,tick); }
        @Override boolean hatchOnLadder(Bot bot, Object level, long tick) { return (boolean)f.call("hatchOnLadder" ,bot,level,tick); }
        @Override boolean entryOn() { return (boolean)f.call("entryOn"); }
        @Override Look<Vector> entryEntering(Bot bot, Object level, long tick) { return (Look<Vector>)f.call("entryEntering" ,bot,level,tick); }
        @Override boolean entryHolds(Bot bot, Object level) { return (boolean)f.call("entryHolds" ,bot,level); }
        @Override boolean bunkerHolds(Bot bot, Object level) { return (boolean)f.call("bunkerHolds" ,bot,level); }
        @Override Long entrySheltered(Bot bot, Object level) { return (Long)f.call("entrySheltered" ,bot,level); }
        @Override Vector entryThrowing(Bot bot, Object level, long tick) { return (Vector)f.call("entryThrowing" ,bot,level,tick); }
        @Override boolean goesRound(Bot bot, TargetMemory.Contact c, long tick) { return (boolean)f.call("goesRound" ,bot,c,tick); }
        @Override boolean breaksContact(Bot bot, long tick) { return (boolean)f.call("breaksContact" ,bot,tick); }
        @Override boolean entryRoomed(Bot bot, Object level, TargetMemory.Contact c, long tick) { return (boolean)f.call("entryRoomed" ,bot,level,c,tick); }
        @Override boolean grenadierStep(Bot bot, Object level, TargetMemory.Contact c, long tick) { return (boolean)f.call("grenadierStep" ,bot,level,c,tick); }
        @Override boolean marksmanStep(Bot bot, Object level, TargetMemory.Contact c, long tick) { return (boolean)f.call("marksmanStep" ,bot,level,c,tick); }
        @Override boolean squadSuppresses(Bot bot, TargetMemory.Contact c, long tick) { return (boolean)f.call("squadSuppresses" ,bot,c,tick); }
        @Override boolean squadMayHunt(Bot bot, int id) { return (boolean)f.call("squadMayHunt" ,bot,id); }
        @Override boolean medicWaits(Bot bot) { return (boolean)f.call("medicWaits" ,bot); }
        @Override long offLadder(Object level, Body m) { return (long)f.call("offLadder" ,level,m); }
        @Override long bunkerAside(Object level, Bot bot, long tick) { return (long)f.call("bunkerAside" ,level,bot,tick); }
        @Override boolean ask(Bot bot, Ask ask, boolean answer, long tick) { return (boolean)f.call("ask" ,bot,ask,answer,tick); }
        @Override int rank(Bot bot, List<CoverQuery.Spot> found, long tick) { return (int)f.call("rank" ,bot,found,tick); }
        @Override void say(Object level, Bot bot, AiVoiceBase.Line line, long tick) { f.call("say" ,level,bot,line,tick); }
        @Override boolean leanMay() { return (boolean)f.call("leanMay"); }
        @Override float leanFrac(Body seen) { return (float)f.call("leanFrac" ,seen); }
        @Override Vector leanPoint(Body seen, double up) { return (Vector)f.call("leanPoint" ,seen,up); }
        @Override Vector leanEye(Body m) { return (Vector)f.call("leanEye" ,m); }
        @Override Vector eyeOffset(byte stance, float side, float yaw, float height) { return (Vector)f.call("eyeOffset" ,stance,side,yaw,height); }
        @Override long leanBoxes(Object level, Body m, boolean aiming, long put, long tick) { return (long)f.call("leanBoxes" ,level,m,aiming,put,tick); }
        @Override long leanDrop(Object level, Body m, long put) { return (long)f.call("leanDrop" ,level,m,put); }
        @Override Object pose(Body m) { return (Object)f.call("pose" ,m); }
        @Override void poseSet(Body m, Object pose) { f.call("poseSet" ,m,pose); }
        @Override void gAim(AiGunnerBase g, Vector at) { ((Gunner)g).aim(at); }
        @Override Vector gAimPoint(AiGunnerBase g) { return ((Gunner)g).aimPoint(); }
        @Override void gTrack(AiGunnerBase g, int id, Vector at, double up, double half, long tick) { ((Gunner)g).track(id,at,up,half,tick); }
        @Override void gFire(AiGunnerBase g, boolean on) { ((Gunner)g).fire(on); }
        @Override void gReload(AiGunnerBase g) { ((Gunner)g).reload(); }
        @Override boolean gWantsFire(AiGunnerBase g) { return ((Gunner)g).wantsFire(); }
        @Override boolean underFireOn() { return (boolean)f.call("underFireOn"); }
        @Override boolean terrainOn() { return (boolean)f.call("terrainOn"); }
        @Override Skyline.Tiles terrainPeek(Object level) { return (Skyline.Tiles)f.call("terrainPeek" ,level); }
        @Override PathSearch.Cost fireLines(Object level, Bot bot) { return (PathSearch.Cost)f.call("fireLines" ,level,bot); }
        @Override boolean friendInLine(Object level, Body m, Vector from, Vector at, double cone) { return (boolean)f.call("friendInLine" ,level,m,from,at,cone); }
        @Override boolean own(Body m, Body o) { return (boolean)f.call("own" ,m,o); }
        @Override AiSoldierBase<?, Vector> soldier(AiBotBase bot) { return ((Bot)bot).brain; }
        @Override void event(Bot bot, long tick, String what) { f.call("event" ,bot,tick,what); }
        @Override Object poseStance(Object pose, byte stance) { return ((TestPose)pose).withStance(stance); }
        @Override Object poseLean(Object pose, byte lean, long tick) { return ((TestPose)pose).withLean(lean,tick); }
        @Override Object poseArms(Object pose, byte arms) { return ((TestPose)pose).withArms(arms); }
        @Override Object poseAlert(Object pose, byte alert) { return ((TestPose)pose).withAlert(alert); }
        @Override Object poseAction(Object pose, byte action, int tick, short ticks) { return ((TestPose)pose).withAction(action,tick,ticks); }

        boolean proneMay(Pawn p){return AiProneBase.may(p.body,proneOn());}
        @SuppressWarnings("unchecked") Collection<Bot> oldBots(Object l){return (Collection<Bot>)(Collection<?>)AiBotsBase.bots(l);}
        long offLadder(Object l,Pawn p,int way,int reach){return offLadder(l,p.body,way,reach);}
        AiGrenadesBase.Throw<Vector> grenadePlan(Object l,Pawn p,Vector at,boolean smoke,double down){return grenadePlan(l,p.body,at,smoke,down);}
        Object grenadeToss(Object l,Pawn p,AiGrenadesBase.Throw<Vector> t){return grenadeToss(l,p.body,t);}
        boolean grenadeOthersReach(Object l,Pawn p,Vector b,long c){return grenadeOthersReach(l,p.body,b,c);}
        long grenadeRefuge(Object l,Pawn p,Vector b,double clear,boolean own,it.unimi.dsi.fastutil.longs.LongOpenHashSet tried){return grenadeRefuge(l,p.body,b,clear,own,tried);}
        void lookAt(Pawn p,double x,double y,double z,float yMax,float xMax){control.lookAt(p.body,x,y,z,yMax,xMax);}
        @Override boolean grenadesOn() { return (boolean)f.call("grenadesOn"); }
        @Override AiGrenadesBase.Throw<Vector> grenadePlan(Object level, Body m, Vector at, boolean smoke, double down) { return (AiGrenadesBase.Throw<Vector>)f.call("grenadePlan", level,m,at,smoke,down); }
        @Override Object grenadeToss(Object level, Body m, AiGrenadesBase.Throw<Vector> t) { return (Object)f.call("grenadeToss", level,m,t); }
        @Override int grenadeId(Object g) { return (int)f.call("grenadeId", g); }
        @Override void keepGrenades(Bot bot) { f.call("keepGrenades", bot); }
        @Override Object grenadeDanger(Object level, Bot bot, double within) { return (Object)f.call("grenadeDanger", level,bot,within); }
        @Override Vector dangerBurst(Object danger) { return (Vector)f.call("dangerBurst", danger); }
        @Override boolean dangerOwn(Object danger) { return (boolean)f.call("dangerOwn", danger); }
        @Override double dangerClear(Object danger) { return (double)f.call("dangerClear", danger); }
        @Override boolean grenadeOthersReach(Object level, Body m, Vector b, long cell) { return (boolean)f.call("grenadeOthersReach", level,m,b,cell); }
        @Override long grenadeRefuge(Object level, Body m, Vector b, double clear, boolean own, it.unimi.dsi.fastutil.longs.LongOpenHashSet tried) { return (long)f.call("grenadeRefuge", level,m,b,clear,own,tried); }
        @Override Vector blindMuzzle(byte stance, float lean, float yaw, boolean left) { return (Vector)f.call("blindMuzzle", stance,lean,yaw,left); }
        @Override float crouchEyeHeight() { return (float)f.call("crouchEyeHeight"); }
        @Override boolean smoke(Bot bot, Object level, Vector threat, long tick) { return (boolean)f.call("smoke", bot,level,threat,tick); }
        @Override boolean squadFlanks(Bot bot, int id) { return (boolean)f.call("squadFlanks", bot,id); }
        @Override Vector squadMiddle(Bot bot) { return (Vector)f.call("squadMiddle", bot); }
        @Override Vector bunkerSlitFor(Object level, Bot bot, TargetMemory.Contact c, long tick) { return (Vector)f.call("bunkerSlitFor", level,bot,c,tick); }
        @Override boolean commanderHas(Bot bot, long tick) { return (boolean)f.call("commanderHas", bot,tick); }
        @Override boolean commanderGivenSince(Bot bot, long since) { return (boolean)f.call("commanderGivenSince", bot,since); }
        @Override boolean commanderStep(Bot bot, Object level, long tick) { return (boolean)f.call("commanderStep", bot,level,tick); }
        @Override Vector entryStep(Bot bot, Object level, TargetMemory.Contact c, long tick) { return (Vector)f.call("entryStep", bot,level,c,tick); }
        @Override boolean clearingOn() { return (boolean)f.call("clearingOn"); }
        @Override long clearingStep(Bot bot, Object level, TargetMemory.Contact c, it.unimi.dsi.fastutil.longs.LongOpenHashSet cleared, long tick) { return (long)f.call("clearingStep", bot,level,c,cleared,tick); }
        @Override boolean hatchOn() { return (boolean)f.call("hatchOn"); }
        @Override Vector hatchStep(Bot bot, Object level, TargetMemory.Contact c, long tick) { return (Vector)f.call("hatchStep", bot,level,c,tick); }
        @Override long hatchWayUp(Object level, Bot bot, TargetMemory.Contact c) { return (long)f.call("hatchWayUp", level,bot,c); }
        @Override void hatchWayUpFailed(Bot bot, Object level, long up, int misses) { f.call("hatchWayUpFailed", bot,level,up,misses); }
        @Override boolean clipMiss(Object level, Vector eye, Vector at, Bot bot) { return (boolean)f.call("clipMiss", level,eye,at,bot); }
        @Override boolean climbableAbove(Body m, int above) { return (boolean)f.call("climbableAbove", m,above); }
        @Override long offLadder(Object level, Body m, int way, int reach) { return (long)f.call("offLadder", level,m,way,reach); }
        @Override String poseName(Body m) { return (String)f.call("poseName", m); }
        @Override boolean proneOn() { return (boolean)f.call("proneOn"); }
        @Override double atan2(double y, double x) { return Math.atan2(y,x); }
    }
}
