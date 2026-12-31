package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.function.*;
import org.junit.jupiter.api.Test;

// The literal 26.2 oracle runs in PortBulletPathTest; these frozen bodies have only game inputs replaced.
public abstract class BulletPathContract {
    static final int SCENES = 2000;
    static final long BULLET_SEED=0x4b330001L, LASER_SEED=0x4b330002L, BEAM_SEED=0x4b330003L, STRUCTURE_SEED=0x4b330004L;
    enum Type { MISS, BLOCK }
    enum Face {
        DOWN,UP,NORTH,SOUTH,WEST,EAST;
        Face getOpposite() { return values()[ordinal() ^ 1]; }
        static Face getApproximateNearest(double x,double y,double z) {
            Face best=NORTH;double dot=Double.MIN_VALUE;
            for(Face f:values()) { double d=x*DX[f.ordinal()]+y*DY[f.ordinal()]+z*DZ[f.ordinal()];if(d>dot){dot=d;best=f;} }
            return best;
        }
    }
    static final Face[] FACES=Face.values();
    static final int[] DX={0,0,0,0,-1,1},DY={-1,1,0,0,0,0},DZ={0,0,-1,1,0,0};
    protected record Point(double x,double y,double z) {
        Point subtract(Point b){return new Point(x-b.x,y-b.y,z-b.z);}
        Point add(Point b){return new Point(x+b.x,y+b.y,z+b.z);}
        Point scale(double k){return new Point(x*k,y*k,z*k);}
        double length(){return Math.sqrt(x*x+y*y+z*z);}
        Point normalize(){double d=length();return d<1e-4?new Point(0,0,0):new Point(x/d,y/d,z/d);}
        double distanceToSqr(Point b){double dx=b.x-x,dy=b.y-y,dz=b.z-z;return dx*dx+dy*dy+dz*dz;}
        double distanceTo(Point b){return Math.sqrt(distanceToSqr(b));}
        @Override public boolean equals(Object o){return o instanceof Point p&&Double.compare(x,p.x)==0&&Double.compare(y,p.y)==0&&Double.compare(z,p.z)==0;}
        @Override public int hashCode(){return Objects.hash(x,y,z);}
    }
    protected record Pos(int x,int y,int z) {
        int getX(){return x;}int getY(){return y;}int getZ(){return z;}
        Pos immutable(){return this;}
        Pos relative(Face f){int n=f.ordinal();return new Pos(x+DX[n],y+DY[n],z+DZ[n]);}
        static Pos containing(Point p){return new Pos((int)Math.floor(p.x),(int)Math.floor(p.y),(int)Math.floor(p.z));}
    }
    protected static final class Hit {
        final Point at;final Face face;final Pos pos;final boolean inside,glass;final Type type;
        Hit(Point at,Face face,Pos pos,boolean inside){this(at,face,pos,inside,false,Type.BLOCK);}
        Hit(Point at,Face face,Pos pos,boolean inside,boolean glass,Type type){this.at=at;this.face=face;this.pos=pos;this.inside=inside;this.glass=glass;this.type=type;}
        Point getLocation(){return at;}Pos getPos(){return pos;}Face getFace(){return face;}boolean isInside(){return inside;}Type getType(){return type;}
        static Hit miss(Point to,Face face,Pos pos){return new Hit(to,face,pos,false,false,Type.MISS);}
    }
    protected static final class State {
        long[] vox,cells;long[][] mask;boolean full,hidden,passable,through,empty,door,elevator;
        int doorState,turn;double extension;boolean pending;long[] north;
    }
    protected static final class BoxShape {
        final double x0,y0,z0,x1,y1,z1;
        BoxShape(double a,double b,double c,double d,double e,double f){x0=Math.min(a,d);y0=Math.min(b,e);z0=Math.min(c,f);x1=Math.max(a,d);y1=Math.max(b,e);z1=Math.max(c,f);}
        boolean empty(){return x0==x1||y0==y1||z0==z1;}
    }
    protected static final class Scene {
        final List<String> journal=new ArrayList<>();final Map<Pos,State> states=new HashMap<>();final List<Hit> hits=new ArrayList<>();
        final State air=new State();boolean debug,log,anyThrough;int calls;Water water=new Water(1,Double.POSITIVE_INFINITY);
        Scene(){air.empty=true;}
        void read(String s){journal.add(s);}
        State state(Pos p){read("state "+p);return states.getOrDefault(p,air);}
    }
    static String word(double d){return Long.toHexString(Double.doubleToRawLongBits(d));}
    static String point(Point p){return word(p.x)+","+word(p.y)+","+word(p.z);}
    static void same(Hit a,Hit b){
        if(a==null||b==null){assertSame(a,b);return;}
        assertEquals(a.type,b.type);assertEquals(a.pos,b.pos);assertEquals(a.face,b.face);assertEquals(a.inside,b.inside);assertEquals(a.glass,b.glass);
        assertEquals(point(a.at),point(b.at));
    }
    static class ClipAccess implements BulletClip.Access<Scene,State,Pos,Point,Hit,BoxShape> {
        final Scene w;ClipAccess(Scene w){this.w=w;}
        public Point location(Hit h){return h.at;}public Pos pos(Hit h){return h.pos;}public int face(Hit h){return h.face.ordinal();}
        public boolean inside(Hit h){return h.inside;}public boolean miss(Hit h){return h.type==Type.MISS;}public boolean glass(Hit h){return h.glass;}
        public int x(Pos p){return p.x;}public int y(Pos p){return p.y;}public int z(Pos p){return p.z;}
        public double vx(Point p){return p.x;}public double vy(Point p){return p.y;}public double vz(Point p){return p.z;}
        public Point subtract(Point a,Point b){return a.subtract(b);}public Point addScaled(Point at,Point d,double k){return at.add(d.scale(k));}
        public double distanceSqr(Point a,Point b){return a.distanceToSqr(b);}public Pos relative(Pos p,int f){return p.relative(FACES[f]);}
        public Pos immutable(Pos p){return p.immutable();}public Hit hit(double x,double y,double z,int f,Pos p){return hit(new Point(x,y,z),f,p);}
        public Hit hit(Point at,int f,Pos p){return new Hit(at,FACES[f],p,false);}
        public Point makePoint(double x,double y,double z){return new Point(x,y,z);}
        public Hit miss(Point to,double x,double y,double z){return Hit.miss(to,Face.getApproximateNearest(x,y,z),Pos.containing(to));}
        public Hit walk(Scene l,Point from,Point to,Set<Pos> skip){
            l.read("walk "+point(from)+" "+point(to)+" "+skip.size());
            for(Hit h:l.hits)if(!skip.contains(h.pos))return h;
            Point d=from.subtract(to);return miss(to,d.x,d.y,d.z);
        }
        public State state(Scene l,Pos p){return l.state(p);}
        public long[] shape(State s){w.read("shape");return s.vox;}
        public long[] cells(Scene l,Pos p,State s){l.read("cells "+p);return s.cells;}
        public boolean present(long[] b){w.read("present");return b.length>65;}
        public Hit model(long[] b,Pos p,Point from,Point to,boolean exit,boolean cells,int hidden){
            w.read("model "+p+" "+exit+" "+cells+" "+hidden);
            return b[65]==0?null:new Hit(new Point(p.x+0.25,p.y+0.5,p.z+0.5),Face.WEST,p,false);
        }
        public Hit solid(Scene l,Pos p,State s,Point from,Point to){l.read("solid "+p);return s.full?new Hit(new Point(p.x+0.125,p.y+0.5,p.z+0.5),Face.WEST,p,false):null;}
        public long[][] mask(State s){w.read("mask");return s.mask;}
        public boolean fullCube(State s){w.read("full");return s.full;}
        public boolean shown(State s,State n,int f){w.read("shown "+f);return !s.hidden;}
        public Object[] faces(){return Face.values();}
        public int ordinal(Object face){return ((Face)face).ordinal();}
        public void step(Scene l,int step,Hit h,State s){if(l.debug){l.read("step "+step);shape(s);cells(l,h.pos,s);}}
        public void modelStep(Scene l,Hit in,Hit solid){if(l.debug)l.read("modelStep");}
        public void gap(Scene l,State s,Hit h,long[] cells,long[] vox){if(l.log){l.read("gap "+(cells!=null?"cells":vox!=null?(ShapeCells.shell(vox)?"shell":"model"):mask(s)!=null?"mask":"open"));}}
        public boolean anyThrough(){w.read("anyThrough");return w.anyThrough;}
        public double glassPath(){return 0.0625;}
        public Pos cursor(){return new Pos(0,0,0);}
        public Pos set(Pos p,int x,int y,int z){return new Pos(x,y,z);}
        public boolean air(State s){w.read("air");return s.empty;}
        public ThroughWalk.Visit<Pos> throughVisit(Scene l,Point from,Point end,Consumer<Hit> passed){
            return (cursor,x,y,z)->{
                Pos p=set(cursor,x,y,z);State s=state(l,p);if(air(s)||!through(s))return;
                Hit in=shapeClip(outline(l,p,s),from,end,p);if(in!=null)passed.accept(in);
            };
        }
        public void through(Scene l,Point from,Point end,Consumer<Hit> passed){
            Pos at=cursor();ThroughWalk.walk(from.x,from.y,from.z,end.x,end.y,end.z,at,throughVisit(l,from,end,passed));
        }
        public BoxShape collision(Scene l,Pos p,State s){l.read("collision "+p);return s.empty?new BoxShape(0,0,0,0,0,0):blockShape();}
        public BoxShape outline(Scene l,Pos p,State s){l.read("outline "+p);return s.empty?new BoxShape(0,0,0,0,0,0):blockShape();}
        public boolean empty(BoxShape q){return q.empty();}public BoxShape blockShape(){return new BoxShape(0,0,0,1,1,1);}
        public Hit shapeClip(BoxShape q,Point from,Point to,Pos p){w.read("shapeClip "+point(from));return new Hit(new Point(p.x+1,p.y+0.5,p.z+0.5),Face.EAST,p,false);}
        public boolean passable(State s){w.read("passable");return s.passable;}public boolean through(State s){w.read("throughRule");return s.through;}
        public boolean isLevel(Scene l){return true;}
        public Hit interaction(Scene l,Object context,State s,Pos p,Point from,Point to){l.read("interaction");return null;}
        public Point contextFrom(Object context){return (Point)context;}
        public Point contextTo(Object context){return (Point)context;}
    }
    protected Hit bullet(boolean old,Scene w,Point from,Point to,boolean passed){
        return coreBullet(old,w,from,to,passed);
    }
    private static Hit coreBullet(boolean old,Scene w,Point from,Point to,boolean passed){
        ClipAccess a=new ClipAccess(w);
        if(old){FrozenBullet f=new FrozenBullet(a);Hit h=f.clip0(w,from,to);if(passed){if(a.anyThrough())a.through(w,from,h.type==Type.MISS?to:h.at,x->w.read("passed "+point(x.at)));}return h;}
        var f=new BulletClip<>(a);Hit h=f.clip0(w,from,to);return passed?f.passed(w,from,to,h,x->w.read("passed "+point(x.at))):h;
    }
    protected Hit exit(boolean old,Scene w,Hit h,Point dir){
        ClipAccess a=new ClipAccess(w);return old?new FrozenBullet(a).exit(w,h,dir):new BulletClip<>(a).exit(w,h,dir);
    }
    static Scene scene(long seed,int index){
        Random r=new Random(seed+index);Scene w=new Scene();w.debug=index%7==0;w.log=index%3==0;w.anyThrough=(index&1)==0;
        int base=index%11==0?30000000:0,n=r.nextInt(21);
        for(int i=0;i<n;i++){
            Pos p=new Pos(base+i,0,0);State s=new State();int kind=r.nextInt(9);
            if(kind<=3){s.vox=new long[kind==3?66:65];if(kind==1)s.vox[r.nextInt(64)]=r.nextLong();if(kind==2)s.vox[64]=1;if(kind==3)s.vox[65]=r.nextBoolean()?1:0;}
            if(kind==4){s.cells=new long[66];s.cells[65]=r.nextBoolean()?1:0;}
            if(kind>=5&&kind<=7){s.mask=new long[4][];s.mask[r.nextInt(4)]=new long[]{r.nextLong(),r.nextLong(),r.nextLong(),r.nextLong()};}
            s.hidden=kind==6;s.full=kind==7;s.empty=kind==8;s.through=r.nextInt(5)==0;
            w.states.put(p,s);w.hits.add(new Hit(new Point(p.x,0.5,0.5),Face.WEST,p,r.nextInt(7)==0,false,Type.BLOCK));
        }return w;
    }
    @Test public void randomBulletsAndExits(){
        for(int i=0;i<SCENES;i++){
            Scene a=scene(BULLET_SEED,i),b=scene(BULLET_SEED,i);double base=i%11==0?30000000:0;
            Point from=new Point(base-1,0.5,0.5),to=i%17==0?from:new Point(base+24,0.5,0.5);
            same(bullet(true,a,from,to,true),bullet(false,b,from,to,true));assertEquals(a.journal,b.journal,"bullet seed "+BULLET_SEED+" scene "+i);
            if(!a.hits.isEmpty()){
                a.journal.clear();b.journal.clear();Hit h=a.hits.getFirst();Point d=new Point(i%5==0?0:1,i%7==0?1:0,0).normalize();
                same(exit(true,a,h,d),exit(false,b,b.hits.getFirst(),d));assertEquals(a.journal,b.journal,"exit scene "+i);
                Hit glass=new Hit(h.at,h.face,h.pos,false,true,Type.BLOCK);a.journal.clear();b.journal.clear();
                same(exit(true,a,glass,d),exit(false,b,glass,d));assertEquals(a.journal,b.journal);
            }
        }
    }

    // Frozen from c6ab042 PassableClip; only the game's values and calls are substituted. Not its limit of 16 see-through
    // blocks, past which it answered a miss with a wall standing ahead (limit: as it was, SeeThroughRowTest).
    static final class FrozenBullet {
        final ClipAccess a;int limit=Integer.MAX_VALUE;FrozenBullet(ClipAccess a){this.a=a;}
        long[] shape(State s){return a.shape(s);}long[][] maskOf(State s){return a.mask(s);}
        boolean shown(State s,State n,Face f){return a.shown(s,n,f.ordinal());}
        Hit model(long[] b,Pos p,Point f,Point t,boolean exit){return a.model(b,p,f,t,exit,false,0);}
        Hit model(long[] b,Pos p,Point f,Point t,boolean exit,boolean cells){return a.model(b,p,f,t,exit,cells,0);}
        Hit model(long[] b,Pos p,Point f,Point t,boolean exit,boolean cells,int hidden){return a.model(b,p,f,t,exit,cells,hidden);}
Hit clip0(Scene level, Point from, Point to) {
        Set<Pos> skip = new HashSet<>();
        for (int i = 0; i < limit; i++) {
            Hit met = a.walk(level, from, to, skip);
            if (met.getType() == Type.MISS) return met;
            Hit hit = owner(met);
            State state = a.state(level, hit.getPos());
            a.step(level, i, hit, state);
            long[] vox = shape(state);
            long[] cells = vox == null ? a.cells(level, hit.getPos(), state) : null;
            if (cells != null) {
                // a block of a big model (NTM's cargo door): its cells as drawn, then its solid parts (an elevator's
                // platform) as NTM has them
                // whichever the bullet meets first: the elevator's platform lies over its base, in the same block
                Hit in = a.present(cells) ? model(cells, hit.getPos(), from, to, false, true)
                        : march(cells, hit, to.subtract(from), 64);
                Hit solid = a.solid(level, hit.getPos(), state, from, to);
                a.modelStep(level, in, solid);
                if (solid != null && (in == null || solid.getLocation().distanceToSqr(from) < in.getLocation().distanceToSqr(from))) in = solid;
                if (in != null) return in;
            } else if (vox != null) {
                // a shell (its model closes the hitbox all round: a door, a trapdoor, a lantern) is decided where the
                // bullet comes in, as a mask block is: a shown pixel stops it there, a see-through one lets it through
                // the whole block (not onto its far inner face, seen through the window). Already inside it (came in
                // through a see-through pixel the last tick): flies on.
                Hit in = a.present(vox) ? model(vox, hit.getPos(), from, to, false, false, hiddenSides(level, hit.getPos(), state))
                        : !ShapeCells.shell(vox) ? march(vox, hit, to.subtract(from), 64)
                        : hit.isInside() ? null : march(vox, hit, to.subtract(from), 1);
                if (in != null) return in;
            } else if (hit.isInside() && maskOf(state) != null) {
                // already inside a see-through block (the last tick or frame ended there after it came in through a
                // clear pixel): its faces were passed, it flies on
            } else if (maskOf(state) != null && hiddenFace(level, hit, state)) {
                // came in through a face its neighbour hides (two copper grates or iron bars side by side are drawn as
                // one thick grate, with no face between them): no pixel there to meet
            } else if (solid(state, hit)) {
                return hit;
            }
            a.gap(level,state,hit,cells,vox);
            if (!skip.add(hit.getPos().immutable())) skip.add(met.getPos().immutable());
        }
        Point d = to.subtract(from);
        return Hit.miss(to, Face.getApproximateNearest(d.x, d.y, d.z), Pos.containing(to));
    }
Hit owner(Hit hit) {
        Face f = hit.getFace();
        Pos pos = hit.getPos();
        Point at = hit.getLocation();
        if (!HitOwner.moves(f.ordinal(), at.x, at.y, at.z, pos.getX(), pos.getY(), pos.getZ(), hit.isInside())) return hit;
        return new Hit(at, f, pos.relative(f.getOpposite()), false);
    }
Hit march(long[] bits, Hit hit, Point way, int cells) {
        Pos pos = hit.getPos();
        double len = way.length();
        if (len < 1e-9) return hit;
        double dx = way.x / len, dy = way.y / len, dz = way.z / len;
        double px = (hit.getLocation().x - pos.getX()) * 16, py = (hit.getLocation().y - pos.getY()) * 16, pz = (hit.getLocation().z - pos.getZ()) * 16;
        double[] t = new double[1];
        int face = ShapeCells.march(bits, px, py, pz, dx, dy, dz, cells, t);
        if (face < 0) return null;
        Point at = new Point(pos.getX() + (px + dx * t[0]) / 16, pos.getY() + (py + dy * t[0]) / 16, pos.getZ() + (pz + dz * t[0]) / 16);
        return new Hit(at, face == ShapeCells.KEPT ? hit.getFace() : FACES[face], pos, false);
    }
Hit leave(long[] bits, Hit in, Point dir) {
        Pos pos = in.getPos();
        // a little into the cell it met: on its boundary the floor may name the empty one before it
        double px = (in.getLocation().x - pos.getX()) * 16 + dir.x * 1e-3, py = (in.getLocation().y - pos.getY()) * 16 + dir.y * 1e-3,
                pz = (in.getLocation().z - pos.getZ()) * 16 + dir.z * 1e-3;
        double[] t = new double[1];
        int face = ShapeCells.leave(bits, px, py, pz, dir.x, dir.y, dir.z, t);
        Point at = new Point(pos.getX() + (px + dir.x * t[0]) / 16, pos.getY() + (py + dir.y * t[0]) / 16, pos.getZ() + (pz + dir.z * t[0]) / 16);
        return new Hit(at, face == ShapeCells.KEPT ? in.getFace().getOpposite() : FACES[face], pos, false);
    }
Hit exit(Scene level, Hit in, Point dir) {
        Pos pos = in.getPos();
        // a machine's window: out a pixel further on, into the machine (what is inside it is met on its own)
        if (a.glass(in))
            return new Hit(in.getLocation().add(dir.scale(a.glassPath())), in.getFace().getOpposite(), pos, false);
        State state = a.state(level, pos);
        // a model's cells (a scaffold's post, a board): out where its pixels end along the way, not through the
        // whole hitbox
        long[] vox = shape(state);
        long[] cells = vox != null ? (ShapeCells.shell(vox) ? null : vox) : a.cells(level, pos, state);
        if (vox != null && a.present(vox)) {
            Hit out = model(vox, pos, in.getLocation(), in.getLocation().add(dir.scale(2)), true);
            if (out != null) return out;
        }
        if (cells != null) return leave(cells, in, dir);
        BoxShape shape = a.collision(level,pos,state);
        if (a.empty(shape)) shape = a.outline(level,pos,state);
        if (a.empty(shape)) shape = a.blockShape();
        Point far = in.getLocation().add(dir.scale(2.0));
        Hit out = a.shapeClip(shape,far,in.getLocation(),pos);
        return out == null || out.isInside() ? null : out;
    }
int hiddenSides(Scene level, Pos pos, State state) {
        int out = 0;
        for (Face d : Face.values())
            if (!shown(state, a.state(level, pos.relative(d)), d)) out |= 1 << d.ordinal();
        return out;
    }
boolean hiddenFace(Scene level, Hit hit, State state) {
        Face face = hit.getFace();
        Pos pos = hit.getPos();
        Point at = hit.getLocation();
        if (!MaskPixels.onFace(face.ordinal(), at.x - pos.getX(), at.y - pos.getY(), at.z - pos.getZ())) return false;
        return !shown(state, a.state(level, pos.relative(face)), face);
    }
boolean solid(State state, Hit hit) {
        long[][] m = maskOf(state);
        if (m == null) return true;
        Face face = hit.getFace();
        long[] bits = MaskPixels.side(m, face.ordinal());
        if (bits == null) return true;
        Point at = hit.getLocation();
        Pos pos = hit.getPos();
        return MaskPixels.shown(bits, face.ordinal(), at.x - pos.getX(), at.y - pos.getY(), at.z - pos.getZ(),
                a.fullCube(state));
    }

    }

    static final class Config { boolean laser,plain; }
    static class LaserAccess implements LaserSteps.Access<Scene,Config,Point,Hit> {
        final Scene w;final Map<String,Config> fields=new HashMap<>();LaserAccess(Scene w){this.w=w;}
        public Config field(String owner,String name){w.read("field "+owner+" "+name);return fields.get(name);}
        public boolean throughGlass(Config c){w.read("laser");return c!=null&&c.laser;}
        public Consumer<Hit> told(Scene l,Consumer<Hit> passed){return h->{if(!glass(l,h))passed.accept(h);};}
        public Hit clip(Scene l,Point f,Point t,Consumer<Hit> passed){Hit h=next(l,f,t,true);if(h.type==Type.BLOCK)passed.accept(h);return h;}
        public Hit clip(Scene l,Point f,Point t){return next(l,f,t,false);}
        Hit next(Scene l,Point f,Point t,boolean passed){
            l.read("clip "+point(f)+" "+point(t)+" "+passed);
            return l.calls<l.hits.size()?l.hits.get(l.calls++):Hit.miss(t,Face.WEST,Pos.containing(t));
        }
        public boolean block(Hit h){return h.type==Type.BLOCK;}
        public boolean glass(Scene l,Hit h){l.read("glass "+h.pos);return h.glass;}
        public Point subtractNormalize(Point to,Point from){return to.subtract(from).normalize();}
        public double distanceSqr(Point f,Point t){return f.distanceToSqr(t);}
        public Hit exit(Scene l,Hit h,Point d){l.read("exit "+h.pos);return h.inside?null:new Hit(h.at.add(d.scale(0.5)),h.face.getOpposite(),h.pos,false);}
        public Point location(Hit h){return h.at;}
        public Point addScaled(Point p,Point d,double k){return p.add(d.scale(k));}
        public Hit miss(Point t,Hit h){return Hit.miss(t,h.face,Pos.containing(t));}
    }
    protected Hit laser(boolean old,Scene w,Config c,Point from,Point to){
        LaserAccess a=new LaserAccess(w);Consumer<Hit> passed=h->w.read("passed "+point(h.at));
        return old?new FrozenLaser(a).clip(w,c,from,to,passed):new LaserSteps<>(a).clip(w,c,from,to,passed);
    }
    static Scene laserScene(int i){
        Scene w=new Scene();Random r=new Random(LASER_SEED+i);int n=i%5==0?65+r.nextInt(20):r.nextInt(65);
        for(int j=0;j<n;j++)w.hits.add(new Hit(new Point(j+1,0.5,0.5),Face.WEST,new Pos(j+1,0,0),r.nextBoolean(),true,Type.BLOCK));
        return w;
    }
    @Test public void randomLaserSteps(){
        for(int i=0;i<SCENES;i++){
            Scene a=laserScene(i),b=laserScene(i);Config c=new Config();c.laser=i%7!=0;
            Point from=new Point(0,0.5,0.5),to=new Point(i%13==0?0:i%3==0?5:100,0.5,0.5);
            same(laser(true,a,c,from,to),laser(false,b,c,from,to));assertEquals(a.journal,b.journal,"laser seed "+LASER_SEED+" scene "+i);
        }
    }
    @Test public void laserCacheFullPartialAndEmpty(){
        String[][] fields={{"owner","a","b","c"}};
        for(int mode=0;mode<3;mode++){
            Scene w=new Scene();LaserAccess a=new LaserAccess(w);var cache=new LaserSteps<>(a);
            Config one=new Config();if(mode!=2)a.fields.put("a",one);if(mode==0){a.fields.put("b",new Config());a.fields.put("c",new Config());}
            for(int i=0;i<70;i++){
                w.journal.clear();Set<Config> got=cache.lasers(fields);
                assertEquals(mode==0?3:mode==1?1:0,got.size());
                assertEquals(mode==0&&i>0||mode==1&&i>=64?0:3,w.journal.size(),"cache mode "+mode+" attempt "+i);
            }
        }
    }
    static final class FrozenLaser {
        static final int STEPS=64;final LaserAccess a;FrozenLaser(LaserAccess a){this.a=a;}
Hit clip(Scene level, Config round, Point from, Point to, Consumer<Hit> passed) {
        if (!a.throughGlass(round)) return a.clip(level, from, to, passed);
        Consumer<Hit> told = h -> {
            if (!a.glass(level, h)) passed.accept(h);
        };
        Point dir = to.subtract(from).normalize(), at = from;
        double len = from.distanceToSqr(to);
        for (int i = 0; i < STEPS; i++) {
            Hit hit = a.clip(level, at, to, told);
            if (hit.getType() != Type.BLOCK || !a.glass(level, hit)) return hit;
            at = past(level, hit, dir);
            if (at.distanceToSqr(from) >= len) return Hit.miss(to, hit.getFace(), Pos.containing(to));
        }
        return a.clip(level, at, to);
    }
Point past(Scene level, Hit hit, Point dir) {
        Hit out = a.exit(level, hit, dir);
        Point p = out != null ? out.getLocation() : hit.getLocation().add(dir.scale(0.05));
        return p.add(dir.scale(1e-3));
    }
    }

    static final class Water {
        final double length,gone;
        Water(double length,double gone){this.length=length;this.gone=gone;}
        double k(double d){return length==1?1.0:Math.exp(-Math.max(0,d-1)/length);}
        double gone(){return gone;}
    }
    static final class Trace implements BeamPath.Path<Scene,Creature,Point,Hit,Water> {
        final Point from;final float damage;final Water water;final List<double[]> steps=new ArrayList<>();Hit gone;
        Trace(Point f,float d,Water w){from=f;damage=d;water=w;}
        public Point from(){return from;}public float damage(){return damage;}public Water water(){return water;}
        public List<double[]> steps(){return steps;}public void setGone(Hit h){gone=h;}
        public boolean isGlass(Scene l,Hit h){l.read("glass "+h.pos);return h.glass;}
        public float damageAtHit(Hit h){return at(h.at);}
        public void wearBlock(Scene l,int id,Creature owner,float damage,Hit h){l.read("wear "+id+" "+h.pos+" "+Float.floatToRawIntBits(damage));}
        float at(double d){float out=damage;for(double[] s:steps)if(s[0]<d)out=(float)s[1];return (float)(out*water.k(d));}
        float at(Point p){return at(p.distanceTo(from));}
    }
    static final class Creature {
        boolean alive,pickable,coin,thrower;Point at;
    }
    static final class Shot {
        Scene world;float damage=100;Config config;boolean impact,penetrate;Trace path;final List<Creature> creatures=new ArrayList<>();
        boolean doesImpactEntities(){world.read("impact");return impact;}
        boolean doesPenetrate(){world.read("penetrate");return penetrate;}
        int getId(){world.read("id");return 7;}
        Creature getThrower(){world.read("owner");return null;}
    }
    static class BeamAccess implements BeamPath.Access<Scene,Pos,Point,Hit,Config,Creature,Shot,Water,Trace> {
        final Scene w;BeamAccess(Scene w){this.w=w;}
        public double distance(Point a,Point b){return a.distanceTo(b);}public double distanceSqr(Point a,Point b){return a.distanceToSqr(b);}
        public Point subtract(Point a,Point b){return a.subtract(b);}public Point normalize(Point p){return p.normalize();}
        public Point scale(Point p,double k){return p.scale(k);}public Point add(Point a,Point b){return a.add(b);}public double length(Point p){return p.length();}
        public Point location(Hit h){return h.at;}public Pos pos(Hit h){return h.pos;}public Pos immutable(Pos p){return p;}
        public boolean miss(Hit h){return h.type==Type.MISS;}public boolean block(Hit h){return h.type==Type.BLOCK;}
        public Hit miss(Point t,Hit h){return Hit.miss(t,h.face,Pos.containing(t));}
        public Hit stop(Point t,Hit h){return new Hit(t,h.face,Pos.containing(t),false);}
        public Hit clip(Scene l,Point f,Point t,Consumer<Hit> through){return next(l,f,t,through);}
        public Hit clip(Scene l,Point f,Point t){return next(l,f,t,null);}
        Hit next(Scene l,Point f,Point t,Consumer<Hit> through){
            l.read("clip "+point(f)+" "+point(t)+" "+(through!=null));
            if(l.calls>=l.hits.size())return Hit.miss(t,Face.WEST,Pos.containing(t));
            Hit h=l.hits.get(l.calls++);if(h.at.x>t.x)return Hit.miss(t,Face.WEST,Pos.containing(t));
            if(through!=null&&h.glass)through.accept(h);return h;
        }
        public Hit laserClip(Scene l,Config c,Point f,Point t,Consumer<Hit> through){l.read("laserClip");return clip(l,f,t,through);}
        public Hit exit(Scene l,Hit h,Point dir){l.read("exit "+h.pos);return h.inside?null:new Hit(h.at.add(dir.scale(0.2)),h.face.getOpposite(),h.pos,false);}
        public boolean paidOnce(Hit h){w.read("paidOnce "+h.pos);return !h.glass;}
        public boolean glass(Scene l,Hit h){l.read("glass "+h.pos);return h.glass;}
        public boolean laser(Config c){w.read("laser");return c!=null&&c.laser;}
        public boolean lasersOn(){w.read("lasersOn");return true;}
        public boolean plain(Config c){w.read("plain");return c!=null&&c.plain;}
        public Materials.Penetration penetration(){return new Materials.Penetration();}
        public float pierced(Scene l,Hit h,Hit out,float damage,Config c,Materials.Penetration p){
            l.read("pierced "+h.pos+" "+Float.floatToRawIntBits(damage));
            return h.pos.x%4==0?-1:damage-2;
        }
        public void wear(Scene l,int id,Creature owner,float damage,Hit h){l.read("wear "+id+" "+h.pos+" "+Float.floatToRawIntBits(damage));}
        public int blockHit(Scene l,int id,Creature owner,float damage,Hit h){l.read("blockHit "+h.pos);return Math.floorMod(h.pos.x,3);}
        public void blockHit(Shot b,Creature owner,float damage,Hit h){w.read("beamHit "+h.pos+" "+Float.floatToRawIntBits(damage));}
        public void log(Scene l,int id,boolean apply,Hit h,float damage,float left,int result){if(l.log&&(result!=-1||apply))l.read("log "+id+" "+h.pos+" "+Float.floatToRawIntBits(damage)+" "+Float.floatToRawIntBits(left)+" "+result);}
        public Water water(Scene l,Point f,Point t){l.read("water "+point(f)+" "+point(t));return l.water;}
        public double k(Water water,double d){return water.k(d);}public double gone(Water water){return water.gone();}
        public Trace path(Point from,float damage,Water water){return new Trace(from,damage,water);}
        public void path(Shot shot,Trace trace){w.read("path");shot.path=trace;}
        public float damage(Shot b){return b.damage;}public Config config(Shot b){return b.config;}
        public int id(Shot b){return b.getId();}public Creature owner(Shot b){return b.getThrower();}
        public boolean impactEntities(Shot b){return b.doesImpactEntities();}public boolean penetrate(Shot b){return b.doesPenetrate();}
        public Object area(Shot b,Point from,Point to){w.read("area "+point(to.subtract(from)));return b;}
        public Iterable<Creature> candidates(Shot b,Scene l,Object area){l.read("candidates");return b.creatures;}
        public boolean alive(Creature e){w.read("alive");return e.alive;}
        public boolean coin(Creature e){w.read("coin");return e.coin;}
        public boolean pickable(Creature e){w.read("pickable");return e.pickable;}
        public boolean thrower(Shot b,Creature e){w.read("thrower");return e.thrower;}
        public Point entityClip(Creature e,Point from,Point to){w.read("entityClip");return e.at;}
    }

    static final class FrozenBeam {
        static final int STEPS=64;final BeamAccess a;FrozenBeam(BeamAccess a){this.a=a;}
Hit clip(Shot beam, Scene level, Point from, Point to) {
        double length = from.distanceTo(to), met = met(beam, level, from, to);
        // the water up to the creature or coin that takes it: none past it counts
        Water water = a.water(level, from, met < length ? from.add(to.subtract(from).normalize().scale(met)) : to);
        Trace path = new Trace(from, beam.damage, water);
        a.path(beam, path);
        double gone = water.gone();
        double cut = Math.min(length, Math.min(met, gone));
        Point end = cut < length ? from.add(to.subtract(from).normalize().scale(cut)) : to;
        Hit hit = blocks(beam, level, from, end, path);
        if (hit.getType() != Type.MISS) return hit;
        if (gone < length && gone <= met) {
            path.gone = new Hit(end, hit.getFace(), Pos.containing(end), false);
            return path.gone;
        }
        return Hit.miss(to, hit.getFace(), Pos.containing(to));
    }
double met(Shot beam, Scene level, Point from, Point to) {
        if (!beam.doesImpactEntities()) return Double.POSITIVE_INFINITY;
        Object area = a.area(beam, from, to);
        boolean through = beam.doesPenetrate();
        double best = Double.POSITIVE_INFINITY;
        for (Creature e : a.candidates(beam, level, area)) {
            if (!a.alive(e)) continue;
            if (!(a.coin(e)) && (through || !a.pickable(e) || a.thrower(beam, e))) continue;
            var at = Optional.ofNullable(a.entityClip(e,from,to));
            if (at.isPresent()) best = Math.min(best, from.distanceTo(at.get()));
        }
        return best;
    }
Hit blocks(Shot beam, Scene level, Point from, Point to, Trace path) {
        boolean laser = a.laser(beam.config);
        if (!a.plain(beam.config)) {
            // it wears and breaks the block as a bullet would, and still goes off there (an explosive bullet); a laser
            // goes on through glass first
            Hit hit = a.laserClip(level, beam.config, from, to, through(level, beam.getId(), beam.getThrower(), path, laser));
            if (hit.getType() == Type.BLOCK) a.blockHit(beam, beam.getThrower(), path.at(hit.getLocation()), hit);
            return hit;
        }
        return walk(level, beam.getId(), beam.getThrower(), from, to, beam.config, path, true, null, laser);
    }
java.util.function.Consumer<Hit> through(Scene level, int id, Creature owner, Trace path, boolean laser) {
        return hit -> {
            if (laser && a.glass(level, hit)) return;
            a.wear(level, id, owner, path.at(hit.getLocation()), hit);
        };
    }
Hit walk(Scene level, int id, Creature owner, Point from, Point to, Config config, Trace path,
            boolean apply, java.util.function.Predicate<Pos> own, boolean laser) {
        java.util.function.Consumer<Hit> through = apply ? through(level, id, owner, path, laser) : hit -> {
        };
        Materials.Penetration penetration = new Materials.Penetration();
        // blocks it already pierced (a fence's post and then its rail): paid for once, as a bullet's
        java.util.Set<Pos> paid = new java.util.HashSet<>();
        // as if there were no water on the way (Trace's steps)
        float damage = path.damage;
        Point at = from;
        Hit last = null;
        // a bullet goes on next tick, a beam has one go: more blocks on its way than a bullet's tick
        for (int i = 0; i < STEPS; i++) {
            Hit hit = a.clip(level, at, to, through);
            if (hit.getType() == Type.MISS) return hit;
            last = hit;
            Point d = to.subtract(at);
            double len = d.length();
            if (len < 1e-6) return hit;
            Point dir = d.scale(1.0 / len);
            Hit out = a.exit(level, hit, dir);
            Pos pos = hit.getPos().immutable();
            boolean once = a.paidOnce(hit);
            if (own != null && own.test(pos) || out != null && once && paid.contains(pos) || laser && a.glass(level, hit)) {
                Point past = out != null ? out.getLocation() : hit.getLocation().add(dir.scale(0.05));
                if (past.distanceToSqr(at) >= len * len) return Hit.miss(to, hit.getFace(), Pos.containing(to));
                at = past.add(dir.scale(1e-3));
                continue;
            }
            double t = hit.getLocation().distanceTo(path.from), k = path.water.k(t);
            // what it has here, the water's share on it
            float has = (float) (damage * k);
            float left = out == null ? -1F : a.pierced(level, hit, out, has, config, penetration);
            if (left >= 0F) {
                if (once) paid.add(pos);
                if (apply) a.wear(level, id, owner, has, hit);
                a.log(level,id,apply,hit,has,left,-1);
                damage = (float) (left / k);
                path.steps.add(new double[] {t, damage});
                if (out.getLocation().distanceToSqr(at) >= len * len) return Hit.miss(to, hit.getFace(), Pos.containing(to));
                at = out.getLocation().add(dir.scale(1e-3));
                continue;
            }
            if (!apply) return hit;
            // it does not pierce it: a block whose break rule lets the shot on ("pass") breaks and the beam goes on
            int got = a.blockHit(level, id, owner, has, hit);
            a.log(level,id,true,hit,has,0F,got);
            if (got != 2) return hit;
            at = hit.getLocation().add(dir.scale(1e-3));
        }
        // more on its way: it stops where it met the last, not flies on through the rest unlooked at (a look only: what it
        // would fly through past the last is not worn); the way clear after them: a miss, through what it flies through
        if (last != null && a.clip(level, at, to).getType() != Type.MISS) return last;
        return a.clip(level, at, to, through);
    }
float reach(Scene level, Creature owner, Point from, Point to, float damage, Config round, boolean apply,
            java.util.function.Predicate<Pos> own, boolean laser) {
        Water water = a.water(level, from, to);
        double length = from.distanceTo(to), gone = water.gone();
        Trace path = new Trace(from, damage, water);
        // gone in the water: the blocks up to there are still met (worn, with apply), the target is not reached
        Point end = gone < length ? from.add(to.subtract(from).normalize().scale(gone)) : to;
        Hit hit = walk(level, -1, owner, from, end, round, path, apply, own, laser && a.lasersOn());
        return hit.getType() == Type.MISS && !(gone < length) ? path.at(to) : -1F;
    }

    }
    static Shot shot(Scene w,int i){
        Random r=new Random(BEAM_SEED+i);Shot b=new Shot();b.world=w;b.config=new Config();b.config.plain=(i&1)==0;b.config.laser=i%3==0;
        b.impact=i%4!=0;b.penetrate=i%5==0;b.damage=r.nextInt(100)+1;
        int n=i%13==0?70:r.nextInt(22);
        for(int j=0;j<n;j++){Pos p=new Pos(j/2,0,0);w.hits.add(new Hit(new Point(j*0.4+0.25,0.5,0.5),Face.WEST,p,r.nextInt(9)==0,r.nextInt(5)==0,Type.BLOCK));}
        for(int j=0;j<5;j++){Creature e=new Creature();e.alive=r.nextBoolean();e.pickable=r.nextBoolean();e.coin=r.nextInt(4)==0;e.thrower=r.nextBoolean();e.at=r.nextBoolean()?new Point(r.nextInt(35)+0.1,0.5,0.5):null;b.creatures.add(e);}
        w.water=new Water(i%3==0?2:1,i%7==0?1.5:i%11==0?8:Double.POSITIVE_INFINITY);w.log=(i&1)==0;return b;
    }
    protected Hit beam(boolean old,Scene w,Shot shot,Point from,Point to){
        BeamAccess a=new BeamAccess(w);return old?new FrozenBeam(a).clip(shot,w,from,to):new BeamPath<>(a).clip(shot,w,from,to);
    }
    protected float reach(boolean old,Scene w,Point from,Point to,int i){
        BeamAccess a=new BeamAccess(w);Config c=new Config();c.plain=true;
        Predicate<Pos> own=i%3==0?p->p.x==1:null;
        return old?new FrozenBeam(a).reach(w,null,from,to,100,c,i%5!=0,own,i%7==0):
            new BeamPath<>(a).reach(w,null,from,to,100,c,i%5!=0,own,i%7==0);
    }
    @Test public void randomBeamsAndWater(){
        for(int i=0;i<SCENES;i++){
            Scene a=new Scene(),b=new Scene();Shot sa=shot(a,i),sb=shot(b,i);Point f=new Point(0,0.5,0.5),t=new Point(i%17==0?0:30,0.5,0.5);
            same(beam(true,a,sa,f,t),beam(false,b,sb,f,t));assertEquals(a.journal,b.journal,"beam seed "+BEAM_SEED+" scene "+i);
            assertEquals(sa.path.steps.size(),sb.path.steps.size());
            for(int j=0;j<sa.path.steps.size();j++){assertEquals(word(sa.path.steps.get(j)[0]),word(sb.path.steps.get(j)[0]));assertEquals(word(sa.path.steps.get(j)[1]),word(sb.path.steps.get(j)[1]));}
            same(sa.path.gone,sb.path.gone);
            for(double d:new double[]{0,0.25,1,1.5,8,30})assertEquals(Float.floatToRawIntBits(sa.path.at(d)),Float.floatToRawIntBits(new BeamPath<>(new BeamAccess(b)).at(sb.path,d)));
            a.journal.clear();b.journal.clear();a.calls=b.calls=0;
            assertEquals(Float.floatToRawIntBits(reach(true,a,f,t,i)),Float.floatToRawIntBits(reach(false,b,f,t,i)));
            assertEquals(a.journal,b.journal,"reach scene "+i);
        }
    }

    enum Turn { NONE,CLOCKWISE_90,CLOCKWISE_180,COUNTERCLOCKWISE_90 }
    static final class StructureAccess implements StructureCells.Access<Scene,State,Pos,Point,Hit,Turn,String,State,BoxShape,String> {
        final Scene w;boolean mesh;final Map<String,long[]> byKey=new HashMap<>();boolean pending;StructureAccess(Scene w){this.w=w;}
        public java.io.InputStream listedFile(){return null;}
        public String identifier(String id){w.read("id "+id);return id.contains(":")&&!id.contains(" ")?id:null;}
        public String resolve(String id){w.read("resolve "+id);return id.startsWith("test:")?id:null;}
        public void listedFailed(Exception e){w.read("listedFailed");}
        public boolean door(State s){w.read("door");return s.door;}public boolean elevator(State s){w.read("elevator");return s.elevator;}
        public State entity(Scene l,Pos p){l.read("entity "+p);return l.states.get(p);}
        public boolean doorEntity(State s){return s!=null&&s.door;}
        public int doorState(State s){w.read("doorState");return s.doorState;}
        public boolean elevatorEntity(State s){return s!=null&&s.elevator;}public double extension(State s){return s.extension;}
        public Pos core(Scene l,Pos p,State s){l.read("core "+p);Pos core=new Pos(0,0,0);l.state(core);return core;}
        public State state(Scene l,Pos p){return l.state(p);}
        public int x(Pos p){return p.x;}public int y(Pos p){return p.y;}public int z(Pos p){return p.z;}
        public Turn toNorth(State s){w.read("toNorth");return Turn.values()[s.turn];}
        public Pos rotate(int x,int y,int z,Turn r){w.read("offset "+x+" "+y+" "+z+" "+r);return switch(r){case CLOCKWISE_90->new Pos(-z,y,x);case CLOCKWISE_180->new Pos(-x,y,-z);case COUNTERCLOCKWISE_90->new Pos(z,y,-x);default->new Pos(x,y,z);};}
        public String northKey(State s){w.read("northKey");return "test:machine[skin=0]";}
        public int ordinal(Turn r){return r.ordinal();}
        public Turn back(Turn r){return switch(r){case CLOCKWISE_90->Turn.COUNTERCLOCKWISE_90;case COUNTERCLOCKWISE_90->Turn.CLOCKWISE_90;default->r;};}
        public long[] wood(Scene l,Pos p,State s){l.read("wood "+p);return s.vox;}
        public boolean meshAvailable(){w.read("meshAvailable");return mesh;}
        public Hit meshHit(Pos core,State elevator,Pos pos,Point from,Point to){double extension=elevator.extension;w.read("meshHit "+word(extension));return new Hit(new Point(pos.x,extension,pos.z),Face.UP,pos,false);}
        public long[] byKey(String key){w.read("byKey "+key);return byKey.get(key);}
        public boolean pending(String key){w.read("pending "+key);return pending;}
        public long[] rotate(long[] b,Turn r){w.read("rotate "+r);return b.clone();}
        public BoxShape box(double x0,double y0,double z0,double x1,double y1,double z1){w.read("box "+word(y0)+" "+word(y1));return new BoxShape(x0,y0,z0,x1,y1,z1);}
        public BoxShape move(BoxShape b,double x,double y,double z){w.read("move "+word(x)+" "+word(y)+" "+word(z));return new BoxShape(b.x0+x,b.y0+y,b.z0+z,b.x1+x,b.y1+y,b.z1+z);}
        public double minX(BoxShape b){return b.x0;}public double minY(BoxShape b){return b.y0;}public double minZ(BoxShape b){return b.z0;}
        public double maxX(BoxShape b){return b.x1;}public double maxY(BoxShape b){return b.y1;}public double maxZ(BoxShape b){return b.z1;}
        public BoxShape intersect(BoxShape b,BoxShape c){w.read("intersect");return new BoxShape(Math.max(b.x0,c.x0),Math.max(b.y0,c.y0),Math.max(b.z0,c.z0),Math.min(b.x1,c.x1),Math.min(b.y1,c.y1),Math.min(b.z1,c.z1));}
        public Hit clip(List<BoxShape> boxes,Point from,Point to,Pos p){BoxShape b=boxes.getFirst();w.read("boxClip "+word(b.x0)+" "+word(b.y0)+" "+word(b.z0)+" "+word(b.x1)+" "+word(b.y1)+" "+word(b.z1));return new Hit(new Point(p.x+b.x0,p.y+b.y0,p.z+b.z0),Face.UP,p,false);}
    }
    static final class FrozenStructure {
        final StructureAccess a;final Map<String,long[]> WORLD=new HashMap<>();final long[] NONE=new long[0];FrozenStructure(StructureAccess a){this.a=a;}
boolean atRest(Scene level, Pos core, State coreState) {
        if (a.door(coreState)) {
            State door = a.entity(level,core); return a.doorEntity(door) && (a.doorState(door) == 0 || a.doorState(door) == 1);
        }
        return true;
    }
int layer(State coreState, int dy) {
        return a.elevator(coreState) ? Math.min(dy, 1) : dy;
    }
String key(State coreState, int dx, int dy, int dz) {
        Turn r = a.toNorth(coreState);
        Pos o = a.rotate(dx, layer(coreState, dy), dz, r);
        // a door's skins are one model with other colours: skin 0 stands for all
        return a.northKey(coreState) + "@" + o.getX() + "," + o.getY() + "," + o.getZ();
    }
long [] cells(Scene level, Pos pos, State state) {
        // NTM's wooden trench blocks: their boards as drawn, joined with their neighbours
        long[] wood = a.wood(level, pos, state);
        if (wood != null) return wood;
        Pos core = a.core(level, pos, state);
        if (core == null) return null;
        State coreState = a.state(level, core);
        if (!atRest(level, core, coreState)) return null;
        // the elevator's base layer: its cells too when the platform is known as drawn (it lies over the base at the
        // bottom; Structures.solid meets it there), else NTM's hitbox
        if (a.elevator(coreState) && pos.getY() == core.getY() && !a.meshAvailable()) return null;
        String key = key(coreState, pos.getX() - core.getX(), pos.getY() - core.getY(), pos.getZ() - core.getZ());
        Turn r = a.toNorth(coreState);
        String world = key + "/" + r.ordinal();
        long[] got = WORLD.get(world);
        if (got != null) return got == NONE ? null : got;
        long[] north = a.byKey(key);
        // the jar's pack has the machine but is still reading or unpacking it: asked again later, nothing kept meanwhile
        if (north == null) {
            if (a.pending(key)) return null;
            north = a.byKey(key);
        }
        Turn back = switch (r) {
            case CLOCKWISE_90 -> Turn.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Turn.CLOCKWISE_90;
            default -> r;
        };
        long[] out = north == null ? NONE : a.rotate(north, back);
        WORLD.put(world, out);
        return out == NONE ? null : out;
    }
Hit solid(Scene level, Pos pos, State state, Point from, Point to) {
        Pos core = a.core(level, pos, state);
        if (core == null) return null;
        State elevator = a.entity(level,core);
        if (!a.elevatorEntity(elevator)) return null;
        // the platform and piston as drawn: only their shown pixels
        if (a.meshAvailable()) return a.meshHit(core, elevator, pos, from, to);
        // BlockEntityCargoElevator.shape(): the platform, from the core
        BoxShape platform = a.move(a.box(-1.0,0.75 + elevator.extension,-1.0,2.0,1.0 + elevator.extension,2.0),core.getX()-pos.getX(),core.getY()-pos.getY(),core.getZ()-pos.getZ());
        // not in this block: checked before intersect(), whose new BoxShape swaps min and max of boxes that miss each
        // other into a box ending on this block's face
        if (platform.x1 <= 0 || platform.x0 >= 1 || platform.y1 <= 0 || platform.y0 >= 1 || platform.z1 <= 0 || platform.z0 >= 1) return null;
        BoxShape in = a.intersect(platform, a.box(0,0,0,1,1,1));
        return a.clip(List.of(in), from, to, pos);
    }

    }
    @Test public void randomStructures(){
        for(int i=0;i<SCENES;i++){
            Scene old=new Scene(),now=new Scene();State so=new State(),sn=new State();Random r=new Random(STRUCTURE_SEED+i);
            so.door=sn.door=i%3==0;so.doorState=sn.doorState=i%4;so.elevator=sn.elevator=!so.door;
            so.extension=sn.extension=r.nextInt(5)+r.nextDouble();so.turn=sn.turn=i%4;old.states.put(new Pos(0,0,0),so);now.states.put(new Pos(0,0,0),sn);
            if(i%13==0){so.vox=new long[65];sn.vox=new long[65];}
            StructureAccess a=new StructureAccess(old),b=new StructureAccess(now);a.mesh=b.mesh=i%5==0;a.pending=b.pending=i%7==0;
            var f=new FrozenStructure(a);var n=new StructureCells<>(b);
            Pos p=new Pos(r.nextInt(5)-2,r.nextInt(7)-2,r.nextInt(5)-2);
            String ko=f.key(so,p.x,p.y,p.z),kn=n.key(sn,p.x,p.y,p.z);assertEquals(ko,kn);assertEquals(old.journal,now.journal);
            if(i%2==0){long[] cells=new long[65];cells[0]=r.nextLong();a.byKey.put(ko,cells);b.byKey.put(kn,cells);}
            old.journal.clear();now.journal.clear();
            for(int j=0;j<2;j++)assertArrayEquals(f.cells(old,p,so),n.cells(now,p,sn));
            Point from=new Point(-2,0.8,0.5),to=new Point(2,0.8,0.5);same(f.solid(old,p,so,from,to),n.solid(now,p,sn,from,to));
            assertEquals(old.journal,now.journal,"structures seed "+STRUCTURE_SEED+" scene "+i);
        }
    }

    static final class MaskAccess implements BulletShapes.Access<State,String,String> {
        final List<String> journal=new ArrayList<>();
        public int generation(){return 0;}public String path(State s){return null;}public String key(State s){return "test:block";}
        public String block(State s){return "test:block";}public String classFamily(String b){return null;}
        public Map<String,String> properties(State s){return Map.of();}
        public java.io.InputStream masksFile(){return null;}
        public String identifier(String id){journal.add("id "+id);return id.startsWith("bad")?null:id;}
        public String resolve(String id){journal.add("resolve "+id);return id.startsWith("test:")?id:null;}
        public Map<String,long[][]> masks(){return Map.of();}
        public void masksFailed(Exception e){journal.add(e.getClass().getName());}
        public void clearStructures(){}
    }
    static void frozenMasks(Properties p,Map<String,long[][]> out,MaskAccess a){
        for(String key:p.stringPropertyNames()){
            int dot=key.lastIndexOf('.');
            String axis=key.substring(dot+1),hex=p.getProperty(key).trim();
            String id=a.identifier(key.substring(0,dot));
            if(id==null||hex.length()!=64)continue;
            String block=a.resolve(id);
            if(block==null)continue;
            long[] bits=new long[4];
            for(int j=0;j<4;j++)bits[j]=Long.parseUnsignedLong(hex.substring(j*16,j*16+16),16);
            int slot=switch(axis){case "x"->0;case "y"->1;case "z"->2;default->3;};
            out.computeIfAbsent(block,k->new long[4][])[slot]=bits;
        }
    }
    @Test public void masksKeepPropertyOrderAndFailureBoundary(){
        for(int i=0;i<SCENES;i++){
            Random r=new Random(0x4b330005L+i);List<String> keys=new ArrayList<>(List.of("test:a.x","test:a.y","test:a.z","test:b.all","foreign:a.x","bad:id.x","test:broken.z"));
            Collections.shuffle(keys,r);
            Properties p=new Properties(){@Override public Set<String> stringPropertyNames(){return new LinkedHashSet<>(keys);}};
            for(String k:keys)p.setProperty(k,k.contains("broken")?(i%2==0?"g".repeat(64):"0"):" "+String.format("%016x%016x%016x%016x",r.nextLong(),r.nextLong(),r.nextLong(),r.nextLong())+" ");
            MaskAccess a=new MaskAccess(),b=new MaskAccess();Map<String,long[][]> left=new HashMap<>(),right=new HashMap<>();
            try{frozenMasks(p,left,a);}catch(Exception e){a.masksFailed(e);}
            try{new BulletShapes<>(b).readMasks(p,right);}catch(Exception e){b.masksFailed(e);}
            assertEquals(left.keySet(),right.keySet());for(String k:left.keySet())for(int j=0;j<4;j++)assertArrayEquals(left.get(k)[j],right.get(k)[j]);
            assertEquals(a.journal,b.journal,"mask scene "+i);
        }
    }
    interface Hurt { boolean hurt(float damage); }
    static final class Turret {
        boolean maxwell,noLevel;float left,multiplier;boolean met,living;
    }
    static final class TurretAccess implements BeamTurretMath.Access<Scene,Turret,Creature,Point,Hurt> {
        final Scene w;final Turret t;TurretAccess(Scene w,Turret t){this.w=w;this.t=t;}
        public boolean maxwell(Turret t){w.read("maxwell");return t.maxwell;}
        public Scene level(Turret t){w.read("level");return t.noLevel?null:w;}
        public Point pivot(Turret t){w.read("pivot");return new Point(1,2,3);}
        public Point middle(Turret t,Creature e){w.read("middle");return new Point(10,3,4);}
        public Point subtract(Point a,Point b){return a.subtract(b);}public Point normalize(Point p){return p.normalize();}
        public Point scale(Point p,double k){return p.scale(k);}public Point add(Point a,Point b){return a.add(b);}
        public float width(Creature e){w.read("width");return 0.6F;}public float height(Creature e){w.read("height");return 1.8F;}
        public Optional<Point> met(Creature e,Point pivot,Point far){w.read("met "+point(pivot)+" "+point(far));return t.met?Optional.of(new Point(9,3,4)):Optional.empty();}
        public float reach(Turret t,Scene l,Point pivot,Point at,float d){w.read("reach "+point(at)+" "+Float.floatToRawIntBits(d));return t.left;}
        public boolean living(Creature e){w.read("living");return t.living;}
        public float multiplier(Creature e,Point at){w.read("multiplier "+point(at));return t.multiplier;}
        public boolean attack(Creature e,float left,float multiplier,Hurt hurt){w.read("attack "+Float.floatToRawIntBits(left)+" "+Float.floatToRawIntBits(multiplier));return hurt.hurt(left);}
        public boolean hurt(Hurt hurt,float left){return hurt.hurt(left);}
    }
    static final class FrozenTurret {
        final TurretAccess a;float lastMultiplier=1F;FrozenTurret(TurretAccess a){this.a=a;}
        float hit(Turret turret,Creature target,float damage){
            Scene level=a.level(turret);if(level==null)return damage;
            Point pivot=a.pivot(turret),middle=a.middle(turret,target);
            Point far=middle.add(middle.subtract(pivot).normalize().scale(a.width(target)+a.height(target)));
            var met=a.met(target,pivot,far);Point at=met.orElse(middle);
            float left=a.reach(turret,level,pivot,at,damage);lastMultiplier=1F;
            if(left<0F)return -1F;
            if(met.isPresent()&&a.living(target))lastMultiplier=a.multiplier(target,at);
            return left;
        }
        boolean hurt(Creature target,float left,Hurt hurt){float multiplier=lastMultiplier;lastMultiplier=1F;return a.living(target)?a.attack(target,left,multiplier,hurt):a.hurt(hurt,left);}
    }
    @Test public void turretHitAndHurtOrder(){
        for(int i=0;i<SCENES;i++){
            Scene x=new Scene(),y=new Scene();Turret t=new Turret();t.maxwell=(i&1)==0;t.left=i%3==0?-1:27;t.multiplier=i%5==0?1.75F:0.5F;t.met=i%7!=0;t.living=i%11!=0;
            TurretAccess a=new TurretAccess(x,t),b=new TurretAccess(y,t);FrozenTurret old=new FrozenTurret(a);var now=new BeamTurretMath<>(b);Creature e=new Creature();
            int red=i%9,black=i%5;float damage=t.maxwell?(black*10+red+1)*0.25F:30F;
            assertEquals(Float.floatToRawIntBits(damage),Float.floatToRawIntBits(now.damage(t,red,black)));y.journal.clear();
            for(int j=0;j<3;j++){
                if(j==1){t.noLevel=i%2==0;t.left=-1;}
                assertEquals(Float.floatToRawIntBits(old.hit(t,e,damage)),Float.floatToRawIntBits(now.hit(t,e,damage)));
                assertEquals(old.hurt(e,t.left,d->{x.read("hurt "+Float.floatToRawIntBits(d));return true;}),now.hurt(e,t.left,d->{y.read("hurt "+Float.floatToRawIntBits(d));return true;}));
            }
            assertEquals(x.journal,y.journal,"turret scene "+i);
            float health=Float.intBitsToFloat(new Random(0x4b330006L+i).nextInt());float expected=Math.min(Math.max(health*0.5F,3F),20F)/Math.max(1,i%5-2);
            assertEquals(Float.floatToRawIntBits(expected),Float.floatToRawIntBits(BeamTurretMath.arc(health,i%5-2)));
        }
    }

    @Test public void limitsPaidOwnAndOwnerFaces(){
        Scene a=new Scene(),b=new Scene();
        for(int i=0;i<20;i++){
            Pos p=new Pos(i,0,0);State x=new State(),y=new State();x.vox=new long[65];y.vox=new long[65];
            a.states.put(p,x);b.states.put(p,y);a.hits.add(new Hit(new Point(i,0.5,0.5),Face.WEST,p,false));b.hits.add(new Hit(new Point(i,0.5,0.5),Face.WEST,p,false));
        }
        Point from=new Point(-1,0.5,0.5),to=new Point(25,0.5,0.5);
        same(coreBullet(true,a,from,to,false),coreBullet(false,b,from,to,false));assertEquals(a.journal,b.journal);
        // each of the twenty, then the way clear to its end (it was 16, the rest unlooked at)
        assertEquals(21,b.journal.stream().filter(s->s.startsWith("walk ")).count());
        for(boolean own:new boolean[]{false,true})for(boolean clear:new boolean[]{false,true}){
            a=new Scene();b=new Scene();int count=clear?64:70;
            for(int i=0;i<count;i++){Hit h=new Hit(new Point(i+0.25,0.5,0.5),Face.WEST,new Pos(1,0,0),false);a.hits.add(h);b.hits.add(h);}
            var aa=new BeamAccess(a);var ba=new BeamAccess(b);var old=new FrozenBeam(aa);var now=new BeamPath<>(ba);
            Trace op=new Trace(from,1000,a.water),np=new Trace(from,1000,b.water);Config c=new Config();c.plain=true;
            Predicate<Pos> predicate=own?p->true:null;
            same(old.walk(a,7,null,from,new Point(100,0.5,0.5),c,op,true,predicate,false),
                    now.walk(b,7,null,from,new Point(100,0.5,0.5),c,np,true,predicate,false));
            assertEquals(a.journal,b.journal,"beam limit own="+own+" clear="+clear);
            assertEquals(own?0:1,np.steps.size());
            assertEquals(clear?66:65,b.journal.stream().filter(s->s.startsWith("clip ")).count());
        }
        for(int face=0;face<6;face++)for(boolean inside:new boolean[]{false,true}){
            Scene w=new Scene();ClipAccess access=new ClipAccess(w);FrozenBullet old=new FrozenBullet(access);var now=new BulletClip<>(access);
            Pos p=new Pos(3,4,5);Point at=new Point(3+(face==4?1:0),4+(face==0?1:0),5+(face==2?1:0));
            Hit h=new Hit(at,FACES[face],p,inside);same(old.owner(h),now.owner(h));
            if(inside)assertSame(h,now.owner(h));
        }
    }
    @Test public void blockShapeShortCircuitAndListedOrder(){
        for(int i=0;i<64;i++){
            Scene w=new Scene();State s=new State();s.passable=(i&1)!=0;s.through=(i&2)!=0;if((i&4)!=0)s.vox=new long[65];if((i&8)!=0&&s.vox!=null)s.vox[64]=1;if((i&16)!=0)s.cells=new long[65];
            Pos p=new Pos(0,0,0);Set<Pos> skip=(i&32)!=0?Set.of(p):Set.of();var a=new ClipAccess(w);
            int result=new BulletClip<>(a).blockShape(s,w,p,skip);
            int expected=s.passable||skip.contains(p)||s.through?-1:s.vox!=null&&!ShapeCells.shell(s.vox)||s.cells!=null?1:0;
            assertEquals(expected,result);
            if(s.passable)assertEquals(List.of("passable"),w.journal);
            else if(!skip.isEmpty())assertEquals(List.of("passable"),w.journal);
        }
        Scene a=new Scene(),b=new Scene();StructureAccess left=new StructureAccess(a),right=new StructureAccess(b);
        Properties p=new Properties();p.setProperty("structures"," test:a,foreign:b,test:a,broken, test:c ");
        Set<String> x=new HashSet<>(),y=new HashSet<>();
        for(String id:p.getProperty("structures","").split(",")){String i=left.identifier(id.trim());if(i!=null){String block=left.resolve(i);if(block!=null)x.add(block);}}
        new StructureCells<>(right).readListed(p,y);assertEquals(x,y);assertEquals(a.journal,b.journal);
    }
}
