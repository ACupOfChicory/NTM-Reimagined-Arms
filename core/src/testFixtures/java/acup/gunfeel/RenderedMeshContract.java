package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.function.*;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;

// Frozen algorithms from 8847645. Only their game inputs have interfaces here; the port also runs the literal oracle.
public abstract class RenderedMeshContract {
    static final int SCENES=2000;
    static final long PIXELS_SEED=0x4b320001L,SPRITES_SEED=0x4b320002L,ATLAS_SEED=0x4b320003L,
            CAPTURE_SEED=0x4b320004L,MODELS_SEED=0x4b320005L,STAGED_SEED=0x4b320006L,CACHE_SEED=0x4b320007L;
    interface Shown { boolean at(int x,int y); }
    protected record Pixel(MeshTex tex,Shown shown,Predicate<float[]> clear,Predicate<float[]> glass,MeshTex window) {}
    protected Pixel image(boolean old,int w,int h,int[] argb,String glass) {
        if(old) {
            var p=new OldPixels.Image<>(w,h,argb,glass,OldPixels.Window::new);
            return new Pixel(p,p::shown,p::clearIn,p::glassIn,p.window);
        }
        var p=new MeshPixels.Image<>(w,h,argb,glass,MeshPixels.Window::new);
        return new Pixel(p,p::shown,p::clearIn,p::glassIn,p.window);
    }
    static float[] uv(Random r) {
        float[] uv=new float[6];for(int i=0;i<6;i++)uv[i]=(r.nextInt(97)-32)/16f;return uv;
    }
    static void words(double[] a,double[] b) {
        if(a==null || b==null){assertSame(a,b);return;}assertEquals(a.length,b.length);
        for(int i=0;i<a.length;i++)assertEquals(Double.doubleToRawLongBits(a[i]),Double.doubleToRawLongBits(b[i]),"double word "+i);
    }
    static void tex(MeshTex a,MeshTex b,float[] uv) {
        if(a==null || b==null){assertSame(a,b);return;}
        assertEquals(a.seeThrough(),b.seeThrough());assertEquals(a.glass(),b.glass());words(a.grid(),b.grid());
        for(int i=0;i<uv.length;i+=2){assertEquals(a.opaque(uv[i],uv[i+1]),b.opaque(uv[i],uv[i+1]));assertEquals(a.color(uv[i],uv[i+1]),b.color(uv[i],uv[i+1]));}
    }
    @Test public void pixelsMasksAndWindowsKeepEveryBit() {
        Random r=new Random(PIXELS_SEED);
        try {
            for(int scene=0;scene<SCENES;scene++) {
                int w=scene%17==0?1:1+r.nextInt(12),h=scene%19==0?1:1+r.nextInt(12);
                int[] argb=new int[w*h];int[] alpha={0,25,26,255};
                for(int i=0;i<argb.length;i++)argb[i]=alpha[r.nextInt(4)]<<24 | r.nextInt(1<<24);
                String glass=scene%4==0?null:"hbm:textures/block/models/k2.png";
                MachineGlass.use(switch(scene%4){case 1->List.of(glass+" 0,0,0,0");case 2->List.of(glass+" 0,0,"+(w-1)+","+(h-1));default->List.of();});
                Pixel a=image(true,w,h,argb,glass),b=image(false,w,h,argb,glass);
                float[] uv=uv(r);tex(a.tex,b.tex,uv);tex(a.window,b.window,uv);
                for(int y=-h;y<=h;y++)for(int x=-w;x<=w;x++)assertEquals(a.shown.at(x,y),b.shown.at(x,y));
                for(int k=0;k<4;k++){
                    assertEquals(a.clear.test(uv),b.clear.test(uv));assertEquals(a.glass.test(uv),b.glass.test(uv));
                }
            }
        } finally { MachineGlass.use(null); }
    }
    @Test public void maskCacheKeepsItsEvictionBoundary() {
        boolean[] shown={false,true,true,false};var old=new OldPixels.Mask(2,2,shown);var now=new MeshPixels.Mask(2,2,shown);
        for(int i=0;i<100_003;i++){float[] uv={i/13f,-.1f,.5f,.5f,1.1f,1.1f};assertEquals(old.covers(uv),now.covers(uv));}
    }
    protected static class Sprite {
        final int w,h;final int[] argb;final String namespace,path;final float u0,u1,v0,v1;
        final List<String> reads=new ArrayList<>();
        Sprite(Random r,int scene) {
            w=scene%13==0?1:1+r.nextInt(6);h=scene%17==0?1:1+r.nextInt(6);argb=new int[w*h];
            for(int i=0;i<argb.length;i++)argb[i]=(r.nextBoolean()?255:0)<<24 | r.nextInt(1<<24);
            namespace=scene%11==0?"other":"hbm";path=scene%23==0?"block/other":"block/models/k2_"+scene;
            u0=(r.nextInt(4)-1)/4f;u1=scene%29==0?u0:u0+(1+r.nextInt(4))/4f;
            v0=(r.nextInt(4)-1)/4f;v1=scene%31==0?v0:v0+(1+r.nextInt(4))/4f;
        }
        String texture(){return namespace+":textures/"+path+".png";}
        void read(String value){reads.add(value);}
        boolean transparent(int x,int y){return (argb[y*w+x]>>>24)<26;}
        boolean opaque(float u,float v) {
            read("opaque "+Float.floatToIntBits(u)+" "+Float.floatToIntBits(v));
            float du=u1-u0,dv=v1-v0;if(du==0 || dv==0)return true;
            return !transparent(Math.clamp((int)((u-u0)/du*w),0,w-1),Math.clamp((int)((v-v0)/dv*h),0,h-1));
        }
        int color(float u,float v){read("color "+Float.floatToIntBits(u)+" "+Float.floatToIntBits(v));return 0;}
    }
    static final class SpriteAccess implements SpriteWindows.Access<Sprite,Sprite,Sprite>,OldWindows.Access<Sprite,Sprite,Sprite>,AtlasGrid.Access<Sprite>,OldAtlas.Access<Sprite> {
        public Sprite name(Sprite s){s.read("name");return s;}
        public String namespace(Sprite s){s.read("namespace");return s.namespace;}
        public String path(Sprite s){s.read("path");return s.path;}
        public Sprite contents(Sprite s){s.read("contents");return s;}
        public int width(Sprite s){s.read("w");return s.w;}
        public int height(Sprite s){s.read("h");return s.h;}
        public boolean isTransparent(Sprite s,int x,int y){s.read("pixel "+x+" "+y);return s.transparent(x,y);}
        public float u0(Sprite s){s.read("u0");return s.u0;}public float u1(Sprite s){s.read("u1");return s.u1;}
        public float v0(Sprite s){s.read("v0");return s.v0;}public float v1(Sprite s){s.read("v1");return s.v1;}
        public MeshTex tex(Sprite s){s.read("tex");return new MeshTex(){
            public boolean opaque(float u,float v){return s.opaque(u,v);}
            public boolean seeThrough(){return true;}
            public double[] grid(){return new double[]{s.u0,(s.u1-s.u0)/(double)s.w,s.v0,(s.v1-s.v0)/(double)s.h};}
        };}
        public boolean opaque(Sprite s,float u,float v){return s.opaque(u,v);}
        public int color(Sprite s,float u,float v){return s.color(u,v);}
    }
    private final SpriteAccess spriteAccess=new SpriteAccess();
    private final SpriteWindows<Sprite,Sprite,Sprite,MeshPixels.Window> windows=new SpriteWindows<>(spriteAccess,MeshPixels.Window::new);
    private final OldWindows<Sprite,Sprite,Sprite,OldPixels.Window> oldWindows=new OldWindows<>(spriteAccess,OldPixels.Window::new);
    protected record WindowResult(MeshTex window,boolean clear) {}
    protected WindowResult window(boolean old,Sprite s,float[] uv) {
        return old?new WindowResult(oldWindows.windowOf(s,uv),oldWindows.clearUnder(s,uv)):
                new WindowResult(windows.windowOf(s,uv),windows.clearUnder(s,uv));
    }
    // a sprite's name is asked of any block's now (WindowTextures), and is no pixel
    private static final Set<String> NAMES=Set.of("name","namespace","path","contents");
    private static List<String> besideNames(List<String> reads) {
        return reads.stream().filter(s->!NAMES.contains(s.startsWith("sprite ")?s.substring(7):s)).toList();
    }
    @Test public void spriteWindowsKeepAllReadsIncludingCacheHits() {
        Random r=new Random(SPRITES_SEED);
        try {
            for(int scene=0;scene<SCENES;scene++){
                Sprite s=new Sprite(r,scene);float[] uv=uv(r);
                MachineGlass.use(switch(scene%4){case 1->List.of(s.texture());case 2->List.of(s.texture()+" 0,0,0,0");case 3->List.of(s.texture()+" 0,0,999,999");default->List.of();});
                for(int cached=0;cached<2;cached++){
                    s.reads.clear();var a=window(true,s,uv);List<String> reads=new ArrayList<>(s.reads);s.reads.clear();
                    var b=window(false,s,uv);assertEquals(besideNames(reads),besideNames(s.reads),"sprite seed="+SPRITES_SEED+" scene="+scene);
                    assertEquals(a.clear,b.clear);s.reads.clear();tex(a.window,b.window,uv);
                }
            }
        } finally { MachineGlass.use(null); }
    }
    protected MeshTex atlas(boolean old,List<Sprite> sprites) {return old?new OldAtlas<>(sprites,spriteAccess):new AtlasGrid<>(sprites,spriteAccess);}
    @Test public void atlasKeepsMapOrderAndBoundaryReads() {
        Random r=new Random(ATLAS_SEED);
        for(int scene=0;scene<SCENES;scene++){
            List<Sprite> sprites=new ArrayList<>();for(int i=0;i<1+scene%6;i++)sprites.add(new Sprite(r,scene+i));
            sprites.forEach(s->s.reads.clear());MeshTex a=atlas(true,sprites);List<List<String>> initial=sprites.stream().map(s->new ArrayList<>(s.reads)).map(List::copyOf).toList();
            sprites.forEach(s->s.reads.clear());MeshTex b=atlas(false,sprites);assertEquals(initial,sprites.stream().map(s->List.copyOf(s.reads)).toList());
            float[] uv=uv(r);
            for(int i=0;i<6;i+=2) {
                sprites.forEach(s->s.reads.clear());boolean opaque=a.opaque(uv[i],uv[i+1]);int color=a.color(uv[i],uv[i+1]);
                List<List<String>> reads=sprites.stream().map(s->List.copyOf(s.reads)).toList();
                sprites.forEach(s->s.reads.clear());assertEquals(opaque,b.opaque(uv[i],uv[i+1]));assertEquals(color,b.color(uv[i],uv[i+1]));
                assertEquals(reads,sprites.stream().map(s->List.copyOf(s.reads)).toList(),"atlas scene="+scene);
            }
        }
    }
    protected record Triangle(double[] p,float[] uv,MeshTex tex,boolean oneSided) implements MeshTri {}
    protected record CaptureResult(List<Triangle> tris,List<String> dropped) {}
    protected CaptureResult capture(boolean old,int topology,Pixel texture,int origin,float[][] vertices,int[] alpha) {
        List<Triangle> out=new ArrayList<>();List<String> dropped=new ArrayList<>();
        if(old) {
            OldCapture c=new OldCapture();c.topology=OldCapture.Topology.values()[topology];c.tex=texture.tex;c.cull=true;
            for(int i=0;i<vertices.length;i++){float[] v=vertices[i];c.vertex(v[0],v[1],v[2]);c.uv(v[3],v[4]);if((i&1)==0)c.color(0,0,0,alpha[i]);else c.color(alpha[i]<<24);}
            c.finish(new OldCapture.Sink(){
                public int x(){return origin;}public int y(){return -origin;}public int z(){return origin;}
                public void add(double[] p,float[] uv,MeshTex t,boolean cull){out.add(new Triangle(p,uv,t,cull));}
                public void dropped(MeshTex t,int a,int b,int c){dropped.add(a+"/"+b+"/"+c);}
            });
        } else {
            TriCapture c=new TriCapture();c.topology=TriCapture.Topology.values()[topology];c.tex=texture.tex;c.cull=true;
            for(int i=0;i<vertices.length;i++){float[] v=vertices[i];c.vertex(v[0],v[1],v[2]);c.uv(v[3],v[4]);if((i&1)==0)c.color(0,0,0,alpha[i]);else c.color(alpha[i]<<24);}
            c.finish(new TriCapture.Sink(){
                public int x(){return origin;}public int y(){return -origin;}public int z(){return origin;}
                public void add(double[] p,float[] uv,MeshTex t,boolean cull){out.add(new Triangle(p,uv,t,cull));}
                public void dropped(MeshTex t,int a,int b,int c){dropped.add(a+"/"+b+"/"+c);}
            });
        }
        return new CaptureResult(out,dropped);
    }
    static void triangles(List<? extends MeshTri> a,List<? extends MeshTri> b) {
        assertEquals(a.size(),b.size());
        for(int i=0;i<a.size();i++){
            words(a.get(i).p(),b.get(i).p());assertArrayEquals(a.get(i).uv(),b.get(i).uv());
            assertEquals(a.get(i).oneSided(),b.get(i).oneSided());tex(a.get(i).tex(),b.get(i).tex(),a.get(i).uv());
        }
    }
    @Test public void captureKeepsTopologyAlphaGrowthAndDoubleAddition() {
        Random r=new Random(CAPTURE_SEED);
        try {
            MachineGlass.use(List.of());
            for(int scene=0;scene<SCENES;scene++){
                int count=scene%11==0?65+r.nextInt(45):r.nextInt(18);
                float[][] vertices=new float[count][5];int[] alpha=new int[count];int[] edge={25,26,255};
                for(int i=0;i<count;i++){for(int k=0;k<5;k++)vertices[i][k]=(r.nextInt(97)-32)/16f;alpha[i]=edge[(scene+i/3)%3];}
                int[] colors={0,0xff123456,0x19000000,0x1a654321};String glass="hbm:textures/block/models/k2_capture.png";
                Pixel a=image(true,2,2,colors,glass),b=image(false,2,2,colors,glass);
                int origin=scene%3==0?30000000:scene%3==1?-30000000:17;
                CaptureResult ca=capture(true,scene%5,a,origin,vertices,alpha),cb=capture(false,scene%5,b,origin,vertices,alpha);
                triangles(ca.tris,cb.tris);assertEquals(ca.dropped,cb.dropped,"capture scene="+scene);
                for(int i=1;i<cb.tris.size();i++)if(cb.tris.get(i).tex.glass()){
                    assertSame(cb.tris.get(i-1).p,cb.tris.get(i).p);assertSame(cb.tris.get(i-1).uv,cb.tris.get(i).uv);
                }
            }
        } finally {MachineGlass.use(null);}
    }

    record Pos(int x,int y,int z) {}
    record Quad(float[] p,float[] uv,boolean window) {}
    record State(boolean model,ModelTris.Box reach,boolean empty,List<List<Quad>> parts) {}
    static final MeshTex SOLID=new MeshTex(){public boolean opaque(float u,float v){return true;}public boolean seeThrough(){return false;}};
    static final MeshPixels.Window WINDOW=new MeshPixels.Window(SOLID,null);
    record ModelTriangle(double[] p,float[] uv,MeshTex tex,boolean oneSided,Object block) implements MeshTri {}
    static class World implements ModelTris.World<List<Quad>,Quad,Random,Integer,ModelTriangle>,ModelTris.Bounds<Quad> {
        final int base,y;final Map<Pos,State> states;final List<String> calls=new ArrayList<>();
        Object box,cell;
        final State air=new State(false,ModelTris.INSIDE,true,List.of());
        World(int base,int y,Map<Pos,State> states){this.base=base;this.y=y;this.states=states;}
        void read(String s){calls.add(s);}
        public double minX(Object b){read((b==box?"box":"cell")+".minX");return ((ModelTris.Box)b).minX;}
        public double minY(Object b){read((b==box?"box":"cell")+".minY");return ((ModelTris.Box)b).minY;}
        public double minZ(Object b){read((b==box?"box":"cell")+".minZ");return ((ModelTris.Box)b).minZ;}
        public double maxX(Object b){read((b==box?"box":"cell")+".maxX");return ((ModelTris.Box)b).maxX;}
        public double maxY(Object b){read((b==box?"box":"cell")+".maxY");return ((ModelTris.Box)b).maxY;}
        public double maxZ(Object b){read((b==box?"box":"cell")+".maxZ");return ((ModelTris.Box)b).maxZ;}
        public Object cursor(){read("cursor");return new int[3];}
        public void set(Object c,int x,int y,int z){read("set "+x+" "+y+" "+z);int[] p=(int[])c;p[0]=x;p[1]=y;p[2]=z;}
        public int minY(){read("minY");return y;}public int maxY(){read("maxY");return y;}
        public Random random(){read("random");return new Random(0);}
        public long section(int x,int y,int z){read("section "+x+" "+y+" "+z);return PosLong.section(x,y,z);}
        public boolean sectionReaches(long key){read("reaching "+key);return (key&1)==0;}
        public Object state(Object c){int[] p=(int[])c;read("state "+p[0]+" "+p[1]+" "+p[2]);return states.getOrDefault(new Pos(p[0],p[1],p[2]),air);}
        public boolean model(Object s){read("model");return ((State)s).model;}
        public ModelTris.Box reach(Object s){read("reach");return ((State)s).reach;}
        public boolean collisionEmpty(Object s,Object c){read("collision");return ((State)s).empty;}
        public Object immutable(Object c){read("immutable");int[] p=(int[])c;return new Pos(p[0],p[1],p[2]);}
        public void collect(Object s,Object b,Random r,List<List<Quad>> parts){read("seed "+b);r.setSeed(b.hashCode());read("collect");parts.addAll(((State)s).parts);}
        public Integer direction(int side){read("direction "+side);return side;}
        public boolean shouldRenderFace(Object s,Object b,Integer dir){read("face "+b+" "+dir);return (b.hashCode()+dir)%3!=0;}
        public Iterable<Quad> faces(List<Quad> part,Integer dir){read("quads "+dir);return dir==null || dir==1?part:List.of();}
        public Vector3fc position(Quad q,int i){read("position "+i);return new Vector3f(q.p[i*3],q.p[i*3+1],q.p[i*3+2]);}
        public float u(Quad q,int i){read("u "+i);return q.uv[i*2];}public float v(Quad q,int i){read("v "+i);return q.uv[i*2+1];}
        public MeshTex tex(Quad q){read("tex");return SOLID;}
        public MeshPixels.Window window(Quad q,float[] uv){read("window");return q.window?WINDOW:null;}
        public ModelTriangle tri(double[] p,float[] uv,MeshTex t,boolean cull,boolean moving,Object block){read("tri");return new ModelTriangle(p,uv,t,cull,block);}
        public ModelTriangle windowTri(ModelTriangle t,MeshPixels.Window w){read("windowTri");return new ModelTriangle(t.p,t.uv,w,t.oneSided,t.block);}
        public Iterable<Quad> quads(Object state){read("bounds");List<Quad> out=new ArrayList<>();((State)state).parts.forEach(out::addAll);return out;}
    }
    protected List<ModelTriangle> models(boolean old,World world,ModelTris.Box box,ModelTris.Box cell,boolean[] reaches,Set<ModelTriangle> plain) {
        return old?OldModels.models(world,box,cell,reaches,plain):ModelTris.models(world,box,cell,reaches,plain);
    }
    protected double[] oldMoved(double[] p,double[] offset) {
        double[] out=new double[6];
        for(int i=0;i<3;i++){double a=Math.min(p[i],p[i+3])+offset[i],b=Math.max(p[i],p[i+3])+offset[i];out[i]=Math.min(a,b);out[i+3]=Math.max(a,b);}
        return out;
    }
    protected int oldFloor(double value){return (int)Math.floor(value);}
    protected int oldCeil(double value){return (int)Math.ceil(value);}
    @Test public void boundsAndRoundingKeepEveryWord() {
        Random r=new Random(MODELS_SEED^0xb0L);
        double[] edges={-0.0,0,30000000,-30000000,Integer.MAX_VALUE+2.0,Integer.MIN_VALUE-2.0,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.longBitsToDouble(0x7ff8000000000042L)};
        for(int scene=0;scene<SCENES;scene++){
            double[] p=new double[6],offset=new double[3];for(int i=0;i<6;i++)p[i]=scene%3==0?edges[(scene+i)%edges.length]:r.nextGaussian()*30000000;
            for(int i=0;i<3;i++)offset[i]=(r.nextInt(33)-16)/16.0;
            var b=new ModelTris.Box(p[0],p[1],p[2],p[3],p[4],p[5]).move(offset[0],offset[1],offset[2]);
            words(oldMoved(p,offset),new double[]{b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ});
            for(double value:p){assertEquals(oldFloor(value),ModelTris.floor(value));assertEquals(oldCeil(value),ModelTris.ceil(value));}
        }
    }
    @Test public void modelsKeepAllReadsOutPlainAndReaches() {
        Random r=new Random(MODELS_SEED);
        boolean sawPlain=false,sawReach=false;
        for(int scene=0;scene<SCENES;scene++){
            int base=scene%3==0?30000000:scene%3==1?-30000000:-17,y=scene%7==0?30000000:0;
            Map<Pos,State> states=new HashMap<>();
            for(int i=0;i<5;i++){
                boolean outside=(scene+i)%2==0;
                float[] p={0,0,0,1,0,0,1,1,0,0,1,0};
                for(int k=0;k<p.length;k++)p[k]+=(r.nextInt(5)-2)/16f;
                if(outside)p[0]-=.25f;else for(int k=0;k<p.length;k++)p[k]=Math.clamp(p[k],0,1);
                var q=new Quad(p,new float[]{0,0,1,0,1,1,0,1},r.nextBoolean());
                states.put(new Pos(base+i-2,y,base+(i==2||i==3?0:(i%3)-1)),new State(i!=4,outside?new ModelTris.Box(-2,0,-2,3,2,3):ModelTris.INSIDE,i==3,List.of(List.of(q),List.of(q))));
            }
            var box=new ModelTris.Box(base,y,base,base+1,y+1,base+1);
            var cell=new ModelTris.Box(base-.1,y,base-.1,base+1.1,y+1,base+1.1);
            World a=new World(base,y,states),b=new World(base,y,states);a.box=b.box=box;a.cell=b.cell=cell;
            boolean[] ra={scene%2==0},rb=ra.clone();Set<ModelTriangle> pa=new LinkedHashSet<>(),pb=new LinkedHashSet<>();
            var ta=models(true,a,box,cell,ra,pa);var tb=models(false,b,box,cell,rb,pb);
            assertEquals(besideNames(a.calls),besideNames(b.calls),"models seed="+MODELS_SEED+" scene="+scene);assertArrayEquals(ra,rb);
            sawPlain|=!pa.isEmpty();sawReach|=scene%2!=0&&ra[0];
            triangles(ta,tb);triangles(new ArrayList<>(pa),new ArrayList<>(pb));
            assertEquals(ta.stream().map(ModelTriangle::block).toList(),tb.stream().map(ModelTriangle::block).toList());
            for(State st:states.values()){
                var ba=OldModels.reachOf(st,a);var bb=ModelTris.reachOf(st,b);
                assertEquals(ba==ModelTris.INSIDE,bb==ModelTris.INSIDE);
                words(new double[]{ba.minX,ba.minY,ba.minZ,ba.maxX,ba.maxY,ba.maxZ},new double[]{bb.minX,bb.minY,bb.minZ,bb.maxX,bb.maxY,bb.maxZ});
            }
        }
        assertTrue(sawPlain);assertTrue(sawReach);
    }
    static final class Failure extends RuntimeException {}
    static final class Pieces implements StagedMesh.Pieces<Object,String,String,String,Integer,MeshTex,Integer> {
        final List<String> log=new ArrayList<>();final Map<String,MeshTex> textures=new HashMap<>();
        final int throwAt;final boolean nullSubmit;int event;long clock;
        Pieces(int throwAt,boolean nullSubmit){this.throwAt=throwAt;this.nullSubmit=nullSubmit;textures.put("cached",SOLID);}
        void call(String s){log.add(Thread.currentThread().getName()+" "+s);if(event++==throwAt)throw new Failure();}
        public long nanos(){call("clock");return clock+=100;}
        public Object submitInto(){call("submit");return nullSubmit?null:this;}
        public Iterable<String> types(Object rec){call("types");return Arrays.asList(null,"glass","cached","atlas","dynamic","file","file","empty");}
        public String textureOf(String type){call("texture "+type);return type;}
        public boolean glass(String loc){call("glass "+loc);return loc.equals("glass");}
        public Map<String,MeshTex> textures(){call("textures");return textures;}
        public Object present(String loc){call("present "+loc);return loc;}
        public boolean atlas(Object t){call("atlas "+t);return t.equals("atlas");}
        public MeshTex atlasTex(Object t){call("atlasTex");return SOLID;}
        public boolean dynamic(Object t){call("dynamic "+t);return t.equals("dynamic")||t.equals("empty");}
        public String pixels(Object t){call("pixels "+t);return t.equals("empty")?null:"pixels";}
        public MeshTex read(String loc){call("read "+loc);return SOLID;}
        public MeshTex image(String pixels){call("image "+pixels);return SOLID;}
        public MeshTex opaque(){call("opaque");return SOLID;}
        public List<Integer> parts(Object rec){call("parts");return List.of(0,1,2,3);}
        public boolean shared(Object rec,int i){call("shared "+i);return (i&1)!=0;}
        public void emit(Integer part,List<Integer> out){out.add(part);call("emit "+part);}
        public void fail(Throwable t){call("fail "+t.getClass().getSimpleName());}
        public void cost(long e,long s,int t,long p,int h,long l){call("cost "+e+" "+s+" "+t+" "+p+" "+h+" "+l);}
    }
    interface Stage {void submit();boolean resolve();void prepare();boolean emit();List<Integer> tris();}
    static Stage staged(boolean old,Pieces p) {
        if(old){
            var s=new OldStaged<Object,String,String,String,Integer,MeshTex,Integer>();s.pieces=p;s.extractNanos=31;
            return new Stage(){public void submit(){s.submit();}public boolean resolve(){return s.resolve();}public void prepare(){s.prepare();}public boolean emit(){return s.emit();}public List<Integer> tris(){return s.tris();}};
        }
        var s=new StagedMesh<Object,String,String,String,Integer,MeshTex,Integer>(){};s.pieces=p;s.extractNanos=31;
        return new Stage(){public void submit(){s.submit();}public boolean resolve(){return s.resolve();}public void prepare(){s.prepare();}public boolean emit(){return s.emit();}public List<Integer> tris(){return s.tris();}};
    }
    static List<String> stagedRun(boolean old,int throwAt,boolean nullSubmit) {
        Pieces p=new Pieces(throwAt,nullSubmit);Stage s=staged(old,p);
        try(var worker=java.util.concurrent.Executors.newSingleThreadExecutor(r->new Thread(r,"mesh-worker"))) {
            List<Runnable> script=new ArrayList<>();script.add(()->onWorker(worker,s::submit));for(int i=0;i<7;i++)script.add(()->p.log.add("resolved "+s.resolve()));
            script.add(()->onWorker(worker,s::prepare));for(int i=0;i<6;i++)script.add(()->p.log.add("emitted "+s.emit()));
            script.add(()->p.log.add("tris "+s.tris()));script.add(()->onWorker(worker,s::prepare));script.add(()->p.log.add("emitted "+s.emit()));script.add(()->p.log.add("tris "+s.tris()));
            script.add(()->onWorker(worker,s::submit));script.add(()->p.log.add("resolved again "+s.resolve()));script.add(()->onWorker(worker,s::prepare));script.add(()->p.log.add("emitted again "+s.emit()));script.add(()->p.log.add("tris again "+s.tris()));
            for(Runnable action:script)try{action.run();}catch(Throwable t){p.log.add("thrown "+t.getClass().getSimpleName());}
        }
        return p.log;
    }
    static void onWorker(java.util.concurrent.ExecutorService worker,Runnable action) {
        try{worker.submit(action).get();}
        catch(java.util.concurrent.ExecutionException e){if(e.getCause() instanceof RuntimeException r)throw r;throw new AssertionError(e.getCause());}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError(e);}
    }
    @Test public void stagedKeepsExceptionsCostsAndCallsAfterDone() {
        int events=stagedRun(true,-1,false).size();
        for(boolean failed:List.of(false,true))for(int at=-1;at<=events;at++)
            assertEquals(stagedRun(true,at,failed),stagedRun(false,at,failed),"stage exception "+at+" failed "+failed);
    }
    interface Cache {
        void frame(long f);boolean has(Object p);Map<Integer,Integer> pose(Object p);void trim();
        Map<Integer,Integer> stable(Object p,Map<Integer,Integer> m,MeshCache.Memos<Integer,Integer> factory);
        void pose(Object p,Map<Integer,Integer> m);void expire(long n);List<Integer> get(Object p,long now);
        void put(Object p,long at,List<Integer> t);void clear();
    }
    static Cache cache(boolean old){
        if(old){var c=new OldCache<Integer,Integer,Integer>();return new Cache(){
            public void frame(long f){c.frame(f);}public boolean has(Object p){return c.hasPose(p);}public Map<Integer,Integer> pose(Object p){return c.pose(p);}
            public void trim(){c.trimStable();}public Map<Integer,Integer> stable(Object p,Map<Integer,Integer> m,MeshCache.Memos<Integer,Integer> factory){return c.stable(p,m,factory);}
            public void pose(Object p,Map<Integer,Integer> m){c.pose(p,m);}public void expire(long n){c.expire(n);}
            public List<Integer> get(Object p,long now){var g=c.get(p);return g==null || now-g.at()>OldCache.FRESH?null:g.tris();}
            public void put(Object p,long at,List<Integer> t){c.put(p,new OldCache.Got<>(at,t));}public void clear(){c.clear();}
        };}
        var c=new MeshCache<Integer,Integer,Integer>();return new Cache(){
            public void frame(long f){c.frame(f);}public boolean has(Object p){return c.hasPose(p);}public Map<Integer,Integer> pose(Object p){return c.pose(p);}
            public void trim(){c.trimStable();}public Map<Integer,Integer> stable(Object p,Map<Integer,Integer> m,MeshCache.Memos<Integer,Integer> factory){return c.stable(p,m,factory);}
            public void pose(Object p,Map<Integer,Integer> m){c.pose(p,m);}public void expire(long n){c.expire(n);}
            public List<Integer> get(Object p,long now){var g=c.get(p);return g==null || now-g.at()>MeshCache.FRESH?null:g.tris();}
            public void put(Object p,long at,List<Integer> t){c.put(p,new MeshCache.Got<>(at,t));}public void clear(){c.clear();}
        };
    }
    static List<String> cacheRun(boolean old,long seed) {
        Random r=new Random(seed);Cache c=cache(old);List<String> log=new ArrayList<>();
        MeshCache.Memos<Integer,Integer> factory=key->{log.add("memo "+key);return submitted->{log.add("pose "+key+" "+submitted);return Map.copyOf(submitted);};};
        long now=0;for(int i=0;i<SCENES;i++){
            int key=i<514?i:r.nextInt(700);now+=new long[]{0,1,250_000_000L,250_000_001L,2_000_000_000L,2_000_000_001L}[i%6];
            c.expire(now);var got=c.get(key,now);log.add("get "+key+" "+got);
            if(got==null)c.put(key,now,List.of(i));
            c.frame(i/5);log.add("has "+c.has(key));log.add("pose "+c.pose(key));
            c.trim();Map<Integer,Integer> m=c.stable(key,Map.of(key,i),factory);c.pose(key,m);
            if(i%127==0){c.pose(-1,null);assertTrue(c.has(-1));assertNull(c.pose(-1));}
            if(i%997==996)c.clear();
        }
        c.clear();log.add("end "+c.get(0,now)+" "+c.has(0));return log;
    }
    @Test public void cacheKeepsFreshnessEvictionAndPoseFrames() {
        assertEquals(cacheRun(true,CACHE_SEED),cacheRun(false,CACHE_SEED));
    }
    static List<String> cacheTrace(boolean old,int throwAt) {
        Cache cache=cache(old);List<String> log=new ArrayList<>();int[] event={0};
        Consumer<String> call=value->{log.add(value);if(event[0]++==throwAt)throw new Failure();};
        class Key {
            final int id;Key(int id){this.id=id;}
            public int hashCode(){call.accept("hash "+id);return id;}
            public boolean equals(Object other){call.accept("equals "+id);return other instanceof Key k&&k.id==id;}
            public String toString(){return Integer.toString(id);}
        }
        Object key=new Key(1),equal=new Key(1),other=new Key(2);
        MeshCache.Memos<Integer,Integer> factory=k->{call.accept("memo "+k);return m->{call.accept("memo.frame "+m);return Map.copyOf(m);};};
        List<Runnable> script=List.of(
                ()->cache.expire(0),()->cache.put(key,0,List.of(3)),()->log.add("fresh "+cache.get(equal,250_000_000L)),
                ()->log.add("stale "+cache.get(key,250_000_001L)),()->cache.expire(2_000_000_000L),
                ()->log.add("boundary "+cache.get(key,0)),()->cache.expire(2_000_000_001L),()->log.add("expired "+cache.get(key,0)),
                ()->cache.frame(1),()->cache.pose(key,null),()->log.add("has "+cache.has(equal)),()->log.add("pose "+cache.pose(equal)),
                cache::trim,()->log.add("stable "+cache.stable(key,Map.of(1,2),factory)),
                ()->log.add("stable again "+cache.stable(equal,Map.of(1,3),factory)),()->cache.pose(other,Map.of(2,3)),
                ()->cache.frame(1),()->log.add("same frame "+cache.pose(other)),()->cache.frame(2),()->log.add("next frame "+cache.pose(other)),
                cache::clear,()->log.add("after clear "+cache.get(key,0)),()->log.add("after clear pose "+cache.pose(key)),cache::clear);
        for(Runnable step:script)try{step.run();}catch(Failure e){log.add("thrown");}
        return log;
    }
    @Test public void cacheKeepsEveryKeyReadAndFailurePoint() {
        for(int at=-1;at<cacheTrace(true,-1).size();at++)assertEquals(cacheTrace(true,at),cacheTrace(false,at),"cache exception "+at);
    }
    @Test public void partKeysKeepIdentityPlanesAndAlikeNumbers() {
        record Value(Object v,boolean skip) {}
        PartKeys.Fields<Value> access=new PartKeys.Fields<>(){
            public boolean skip(Value f){return f.skip;}
            public Object get(Value f,Object ignored){return f.v;}
        };
        Object a=new String("same"),b=new String("same");float[][] planes={{1,2,3,4}};
        var ca=PartKeys.captured(null,new Value[]{new Value(a,false),new Value(7,false),new Value(new Object[]{b},false),new Value(planes,false),new Value(b,true)},access);
        var cb=PartKeys.captured(null,new Value[]{new Value(b,false)},access);
        assertTrue(ca.known());assertSame(planes,ca.planes());assertEquals(1,ca.from().size());assertNotEquals(ca.from(),cb.from());
        PartKeys keys=new PartKeys();assertEquals(0,keys.number("type",getClass(),ca.from()));assertEquals(1,keys.number("type",getClass(),ca.from()));assertEquals(0,keys.number("type",getClass(),cb.from()));
        assertFalse(PartKeys.captured(null,(Value[])null,access).known());
        assertFalse(PartKeys.captured(null,new Value[]{new Value(a,false)},new PartKeys.Fields<>(){
            public boolean skip(Value f){return false;}public Object get(Value f,Object ignored){throw new Failure();}
        }).known());
    }

static class OldPixels {
    private OldPixels() {}
    // a texture shows nothing below this alpha (the cutout shaders drop it)
    static final int CLEAR = 26;
    interface WindowFactory<W extends Window> {
        W create(MeshTex of, java.util.function.BiPredicate<Float, Float> empty);
    }
    // a texture of its own (not an atlas): its pixels, which show (alpha CLEAR and up); windowed: its clear pixels are
    // glass, drawn as the second triangle `window` (Capture.tri)
    static class Image<W extends Window> implements MeshTex {
        final int w, h;
        private final boolean[] shown;
        private final int[] argb;
        private final boolean clear;
        private final Mask mask, glassMask;
        final W window;

        Image(int w, int h, int[] argb, String glass, WindowFactory<W> factory) {
            this.w = w;
            this.h = h;
            this.argb = argb;
            shown = new boolean[w * h];
            boolean any = false;
            for (int i = 0; i < w * h; i++) {
                shown[i] = (argb[i] >>> 24) >= CLEAR;
                any |= !shown[i];
            }
            clear = any;
            mask = new Mask(w, h, shown);
            // the window: clear pixels but those in the areas listed as empty
            boolean[] notGlass = shown;
            boolean anyGlass = any;
            java.util.function.BiPredicate<Float, Float> empty = null;
            if (glass != null && !MachineGlass.areas(glass).isEmpty()) {
                notGlass = new boolean[w * h];
                anyGlass = false;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    notGlass[y * w + x] = shown[y * w + x] || MachineGlass.emptyAt(glass, x, y);
                    anyGlass |= !notGlass[y * w + x];
                }
                empty = (u, v) -> MachineGlass.emptyAt(glass, Math.floorMod((int) Math.floor(u * w), w), Math.floorMod((int) Math.floor(v * h), h));
            }
            glassMask = notGlass == shown ? mask : new Mask(w, h, notGlass);
            window = glass != null && anyGlass ? factory.create(this, empty) : null;
        }

        private int at(float u, float v) {
            int x = Math.floorMod((int) Math.floor(u * w), w), y = Math.floorMod((int) Math.floor(v * h), h);
            return y * w + x;
        }

        public boolean opaque(float u, float v) {
            return shown[at(u, v)];
        }

        public int color(float u, float v) {
            return argb[at(u, v)];
        }

        public boolean seeThrough() {
            return clear;
        }

        public double[] grid() {
            return new double[] {0, 1.0 / w, 0, 1.0 / h};
        }

        boolean shown(int x, int y) {
            return shown[Math.floorMod(y, h) * w + Math.floorMod(x, w)];
        }

        // a triangle with these texture coordinates covers a clear pixel (more than a sliver of one)
        boolean clearIn(float[] uv) {
            return mask.covers(uv);
        }

        // ... a clear pixel that is glass
        boolean glassIn(float[] uv) {
            return glassMask.covers(uv);
        }
    }

    // which pixels of a texture show, and the clear ones counted for MachineGlass.covers
    static class Mask {
        final int w, h;
        private final boolean[] shown;
        // clear pixels in the rectangle from (0, 0) to (x, y), x and y not included ((w + 1) x (h + 1))
        private final int[] sum;
        private final Map<UvKey, Boolean> covers = new java.util.concurrent.ConcurrentHashMap<>();

        Mask(int w, int h, boolean[] shown) {
            this.w = w;
            this.h = h;
            this.shown = shown;
            sum = new int[(w + 1) * (h + 1)];
            for (int y = 0; y < h; y++) {
                int row = 0;
                for (int x = 0; x < w; x++) {
                    if (!shown[y * w + x]) row++;
                    sum[(y + 1) * (w + 1) + x + 1] = sum[y * (w + 1) + x + 1] + row;
                }
            }
        }

        // uv: the triangle's coordinates in this texture, 0..1
        boolean covers(float[] uv) {
            UvKey key = new UvKey(uv[0], uv[1], uv[2], uv[3], uv[4], uv[5]);
            Boolean had = covers.get(key);
            if (had != null) return had;
            boolean got = MachineGlass.covers(uv, w, h, shown, sum);
            if (covers.size() > 100_000) covers.clear();
            covers.put(key, got);
            return got;
        }
    }


    private record UvKey(float u0, float v0, float u1, float v1, float u2, float v2) {}
    // a machine's windows: the clear pixels of its texture, as glass (the bullet pierces them as glass, holes stay)
    static class Window implements MeshTex {
        private final MeshTex of;
        // its clear pixels listed as empty (MachineGlass areas), or null: none
        private final java.util.function.BiPredicate<Float, Float> empty;

        Window(MeshTex of, java.util.function.BiPredicate<Float, Float> empty) {
            this.of = of;
            this.empty = empty;
        }

        public boolean opaque(float u, float v) {
            return !of.opaque(u, v) && (empty == null || !empty.test(u, v));
        }

        public boolean seeThrough() {
            return true;
        }

        public double[] grid() {
            return of.grid();
        }

        public boolean glass() {
            return true;
        }
    }

}
static class OldWindows<S,C,N,W extends OldPixels.Window> {
    interface Access<S,C,N> {
        N name(S sprite);
        String namespace(N name);
        String path(N name);
        C contents(S sprite);
        int width(C contents);
        int height(C contents);
        boolean isTransparent(C contents, int x, int y);
        float u0(S sprite);
        float u1(S sprite);
        float v0(S sprite);
        float v1(S sprite);
        MeshTex tex(S sprite);
    }
    private final Access<S,C,N> access;
    private final OldPixels.WindowFactory<W> factory;
    OldWindows(Access<S,C,N> access, OldPixels.WindowFactory<W> factory) {
        this.access = access;
        this.factory = factory;
    }
    // ---- the windows of a machine's block model (NTM bakes a machine's body into the chunk: the chemical plant's
    // window is there, not in what its renderer draws): sprites of NTM's model textures, block/models/...

    // window: null when the texture is listed as really empty (its mask kept for GlassStand)
    // glassMask: its clear pixels but those in areas listed as empty
    record SpriteWindow<W extends OldPixels.Window>(OldPixels.Mask mask, OldPixels.Mask glassMask, W window) {
    }

    // (also read on the thread MeshShapes takes machines on)
    private final Map<S, java.util.Optional<SpriteWindow<W>>> cache = new java.util.concurrent.ConcurrentHashMap<>();

    java.util.Optional<SpriteWindow<W>> spriteWindow(S sp) {
        return cache.computeIfAbsent(sp, k -> {
            N name = access.name(sp);
            if (!access.namespace(name).equals("hbm") || !access.path(name).startsWith("block/models/")) return java.util.Optional.empty();
            String texture = access.namespace(name) + ":textures/" + access.path(name) + ".png";
            boolean empty = MachineGlass.empty(texture);
            C c = access.contents(sp);
            boolean[] shown = new boolean[access.width(c) * access.height(c)];
            boolean any = false;
            for (int y = 0; y < access.height(c); y++) for (int x = 0; x < access.width(c); x++) {
                shown[y * access.width(c) + x] = !access.isTransparent(c, x, y);
                any |= !shown[y * access.width(c) + x];
            }
            if (!any) return java.util.Optional.empty();
            OldPixels.Mask mask = new OldPixels.Mask(access.width(c), access.height(c), shown);
            if (empty) return java.util.Optional.of(new SpriteWindow<>(mask, mask, null));
            if (MachineGlass.areas(texture).isEmpty()) return java.util.Optional.of(new SpriteWindow<>(mask, mask, factory.create(access.tex(sp), null)));
            boolean[] notGlass = new boolean[shown.length];
            boolean anyGlass = false;
            for (int y = 0; y < access.height(c); y++) for (int x = 0; x < access.width(c); x++) {
                notGlass[y * access.width(c) + x] = shown[y * access.width(c) + x] || MachineGlass.emptyAt(texture, x, y);
                anyGlass |= !notGlass[y * access.width(c) + x];
            }
            float u0 = access.u0(sp), v0 = access.v0(sp), du = access.u1(sp) - u0, dv = access.v1(sp) - v0;
            int w = access.width(c), h = access.height(c);
            W win = anyGlass ? factory.create(access.tex(sp), (u, v) -> MachineGlass.emptyAt(texture,
                    Math.clamp((int) Math.floor((u - u0) / du * w), 0, w - 1), Math.clamp((int) Math.floor((v - v0) / dv * h), 0, h - 1))) : null;
            return java.util.Optional.of(new SpriteWindow<>(mask, new OldPixels.Mask(w, h, notGlass), win));
        });
    }

    // the window over a triangle of a block model drawn with this sprite (atlas coordinates uv), or null: not an NTM
    // model texture, or no clear pixel under it
    W windowOf(S sp, float[] uv) {
        var got = spriteWindow(sp);
        if (got.isEmpty() || got.get().window() == null) return null;
        float[] local = local(sp, uv);
        return local != null && got.get().glassMask().covers(local) ? got.get().window() : null;
    }

    float [] local(S sp, float[] uv) {
        float du = access.u1(sp) - access.u0(sp), dv = access.v1(sp) - access.v0(sp);
        if (du == 0F || dv == 0F) return null;
        float[] local = new float[6];
        for (int i = 0; i < 3; i++) {
            local[2 * i] = (uv[2 * i] - access.u0(sp)) / du;
            local[2 * i + 1] = (uv[2 * i + 1] - access.v0(sp)) / dv;
        }
        return local;
    }

    // a triangle of a block model drawn with this NTM model sprite (atlas coordinates uv) covers one of its clear
    // pixels, whether they count as glass or as empty (GlassStand)
    boolean clearUnder(S sp, float[] uv) {
        var got = spriteWindow(sp);
        if (got.isEmpty()) return false;
        float[] local = local(sp, uv);
        return local != null && got.get().mask().covers(local);
    }


}
// custom geometry drawn straight onto an atlas: the sprite under (u, v)
static class OldAtlas<S> implements MeshTex {
    private final List<S>[] grid;
    private static final int G = 32;

    private final Access<S> access;
    interface Access<S> {
        float u0(S sprite);
        float u1(S sprite);
        float v0(S sprite);
        float v1(S sprite);
        boolean opaque(S sprite, float u, float v);
        int color(S sprite, float u, float v);
    }

    @SuppressWarnings("unchecked")
    OldAtlas(Iterable<S> sprites, Access<S> access) {
        this.access = access;
        grid = new List[G * G];
        for (S sp : sprites) {
            int x0 = cell(access.u0(sp)), x1 = cell(access.u1(sp)), y0 = cell(access.v0(sp)), y1 = cell(access.v1(sp));
            for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
                if (grid[y * G + x] == null) grid[y * G + x] = new ArrayList<>();
                grid[y * G + x].add(sp);
            }
        }
    }

    static int cell(float f) {
        return Math.clamp((int) (f * G), 0, G - 1);
    }

    public boolean opaque(float u, float v) {
        List<S> l = grid[cell(v) * G + cell(u)];
        if (l != null) for (S sp : l) {
            if (u >= access.u0(sp) && u <= access.u1(sp) && v >= access.v0(sp) && v <= access.v1(sp)) return access.opaque(sp, u, v);
        }
        return true;
    }

    public int color(float u, float v) {
        List<S> l = grid[cell(v) * G + cell(u)];
        if (l != null) for (S sp : l) {
            if (u >= access.u0(sp) && u <= access.u1(sp) && v >= access.v0(sp) && v <= access.v1(sp)) return access.color(sp, u, v);
        }
        return 0;
    }

    public boolean seeThrough() {
        return true;
    }
}
// collects the vertices a renderer writes (position, texture coordinates), then cuts them into triangles
static class OldCapture {
    enum Topology { QUADS, TRIANGLES, TRIANGLE_STRIP, TRIANGLE_FAN, OTHER }
    interface Sink {
        int x();
        int y();
        int z();
        void add(double[] p, float[] uv, MeshTex tex, boolean cull);
        void dropped(MeshTex tex, int a, int b, int c);
    }
    Topology topology;
    MeshTex tex;
    boolean cull;
    private float[] v = new float[5 * 64];
    // each vertex's alpha (0..255; 255 until the renderer gives a colour)
    private int[] alpha = new int[64];
    private int n;

    void vertex(float x, float y, float z) {
        if ((n + 1) * 5 > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
        if (n + 1 > alpha.length) alpha = java.util.Arrays.copyOf(alpha, alpha.length * 2);
        alpha[n] = 255;
        v[n * 5] = x;
        v[n * 5 + 1] = y;
        v[n * 5 + 2] = z;
        n++;
    }

    void uv(float u, float vv) {
        if (n > 0) {
            v[(n - 1) * 5 + 3] = u;
            v[(n - 1) * 5 + 4] = vv;
        }
    }

    void color(int r, int g, int b, int a) {
        if (n > 0) alpha[n - 1] = a & 255;
    }

    void color(int color) {
        if (n > 0) alpha[n - 1] = color >>> 24;
    }

    private void tri(int a, int b, int c, Sink sink) {
        // drawn (almost) clear at every corner: light, not something there (the solar boiler's mirror beams,
        // alpha 1 %): bullets and holes go through it
        if (alpha[a] < OldPixels.CLEAR && alpha[b] < OldPixels.CLEAR && alpha[c] < OldPixels.CLEAR) {
            sink.dropped(tex, alpha[a], alpha[b], alpha[c]);
            return;
        }
        double[] p = new double[9];
        float[] uv = new float[6];
        int[] idx = {a, b, c};
        for (int i = 0; i < 3; i++) {
            int k = idx[i] * 5;
            // in double: int + float adds in float, and a world number past 16 keeps a few bits of the model's
            // own (the same machine came out one step apart on two spots)
            p[i * 3] = sink.x() + (double) v[k];
            p[i * 3 + 1] = sink.y() + (double) v[k + 1];
            p[i * 3 + 2] = sink.z() + (double) v[k + 2];
            uv[i * 2] = v[k + 3];
            uv[i * 2 + 1] = v[k + 4];
        }
        sink.add(p, uv, tex, cull);
        // a machine's clear pixels are its windows: a second triangle, the same, showing only those as glass
        if (tex instanceof OldPixels.Image<?> img && img.window != null && img.glassIn(uv)) sink.add(p, uv, img.window, cull);
    }

    void finish(Sink sink) {
        switch (topology) {
            case QUADS -> {
                for (int i = 0; i + 3 < n; i += 4) {
                    tri(i, i + 1, i + 2, sink);
                    tri(i, i + 2, i + 3, sink);
                }
            }
            case TRIANGLES -> {
                for (int i = 0; i + 2 < n; i += 3) tri(i, i + 1, i + 2, sink);
            }
            case TRIANGLE_STRIP -> {
                for (int i = 0; i + 2 < n; i++) tri(i, i + 1, i + 2, sink);
            }
            case TRIANGLE_FAN -> {
                for (int i = 1; i + 1 < n; i++) tri(0, i, i + 1, sink);
            }
            default -> {
            }
        }
    }
}
static class OldModels {
    static int floor(double value) { return (int)Math.floor(value); }
    static int ceil(double value) { return (int)Math.ceil(value); }
    static boolean meets(MeshTri t, Object box, ModelTris.BoxAccess access) {
        double[] p=t.p();
        double x0 = Math.min(p[0], Math.min(p[3], p[6])), x1 = Math.max(p[0], Math.max(p[3], p[6]));
        double y0 = Math.min(p[1], Math.min(p[4], p[7])), y1 = Math.max(p[1], Math.max(p[4], p[7]));
        double z0 = Math.min(p[2], Math.min(p[5], p[8])), z1 = Math.max(p[2], Math.max(p[5], p[8]));
        return x1 >= access.minX(box) && x0 <= access.maxX(box) && y1 >= access.minY(box) && y0 <= access.maxY(box) && z1 >= access.minZ(box) && z0 <= access.maxZ(box);
    }
    private static final Map<Object, ModelTris.Box> REACH_OF = new java.util.IdentityHashMap<>();
    static final ModelTris.Box INSIDE = ModelTris.INSIDE;
    private static final int MODEL_REACH = 8;
    private static final class Reaching implements java.util.function.Function<Long,Boolean> {
        private final ModelTris.World<?,?,?,?,?> world;
        Reaching(ModelTris.World<?,?,?,?,?> world) { this.world=world; }
        public Boolean apply(Long key) { return world.sectionReaches(key); }
    }

    // the model's bounds in its block's space; INSIDE when it stays in the block
    static <Q> ModelTris.Box reachOf(Object state, ModelTris.Bounds<Q> bounds) {
        return REACH_OF.computeIfAbsent(state, st -> {
            double x0 = 0, y0 = 0, z0 = 0, x1 = 1, y1 = 1, z1 = 1;
            for (Q q : bounds.quads(st)) for (int i = 0; i < 4; i++) {
                var v = bounds.position(q, i);
                x0 = Math.min(x0, v.x()); y0 = Math.min(y0, v.y()); z0 = Math.min(z0, v.z());
                x1 = Math.max(x1, v.x()); y1 = Math.max(y1, v.y()); z1 = Math.max(z1, v.z());
            }
            boolean out = x0 < -1e-3 || y0 < -1e-3 || z0 < -1e-3 || x1 > 1 + 1e-3 || y1 > 1 + 1e-3 || z1 > 1 + 1e-3;
            return out ? new ModelTris.Box(x0, y0, z0, x1, y1, z1) : INSIDE;
        });
    }


    // The block model triangles in the box: the models of the blocks in it (faces a neighbour hides left out, as the
    // game draws them), and those of blocks around whose model reaches out of their block into the box. reaches[0] is
    // set when one of the latter meets `cell`. The triangles of models that stay in their block go into `plain` too.
    static <P,Q,R,D,TR extends MeshTri> List<TR> models(ModelTris.World<P,Q,R,D,TR> world, Object box, Object cell, boolean[] reaches, java.util.Set<TR> plain) {
        List<TR> out = new ArrayList<>();
        Object at = world.cursor();
        int bx0 = floor(world.minX(box)), bx1 = ceil(world.maxX(box)) - 1, by0 = floor(world.minY(box)), by1 = ceil(world.maxY(box)) - 1;
        int bz0 = floor(world.minZ(box)), bz1 = ceil(world.maxZ(box)) - 1;
        int x0 = bx0 - MODEL_REACH, x1 = bx1 + MODEL_REACH;
        int y0 = Math.max(world.minY(), by0 - MODEL_REACH), y1 = Math.min(world.maxY(), by1 + MODEL_REACH);
        int z0 = bz0 - MODEL_REACH, z1 = bz1 + MODEL_REACH;
        List<P> parts = new ArrayList<>();
        List<TR> made = new ArrayList<>();
        R random = world.random();
        // sections (16 cubed) with no model reaching out of its block are passed by for the blocks round the box
        Map<Long, Boolean> reaching = new HashMap<>();
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            boolean near = x >= bx0 && x <= bx1 && y >= by0 && y <= by1 && z >= bz0 && z <= bz1;
            if (!near && !reaching.computeIfAbsent(world.section(x >> 4, y >> 4, z >> 4), new Reaching(world))) continue;
            world.set(at, x, y, z);
            var st = world.state(at);
            if (!world.model(st)) continue;
            ModelTris.Box r = world.reach(st);
            if (r == INSIDE && !near) continue;
            if (r != INSIDE && !r.move(x, y, z).intersects(box,world)) continue;
            // only what a bullet can hit (it goes by collision): no holes on grass, flowers, crops, torches
            if (r == INSIDE && world.collisionEmpty(st, at)) continue;
            Object block = world.immutable(at);
            parts.clear();
            world.collect(st, block, random, parts);
            for (P part : parts) {
                for (int side = 0; side <= 6; side++) {
                    D dir = side < 6 ? world.direction(side) : null;
                    if (dir != null && !world.shouldRenderFace(st, block, dir)) continue;
                    for (Q q : world.faces(part, dir)) {
                        double[] p = new double[12];
                        float[] uv = new float[8];
                        for (int i = 0; i < 4; i++) {
                            p[i * 3] = x + world.position(q, i).x();
                            p[i * 3 + 1] = y + world.position(q, i).y();
                            p[i * 3 + 2] = z + world.position(q, i).z();
                            uv[i * 2] = world.u(q, i);
                            uv[i * 2 + 1] = world.v(q, i);
                        }
                        made.clear();
                        quad(made, p, uv, world.tex(q), true, false, block, world);
                        for (int k = 0, n = made.size(); k < n; k++) {
                            TR t = made.get(k);
                            MeshPixels.Window win = world.window(q, t.uv());
                            if (win != null) made.add(world.windowTri(t, win));
                        }
                        for (TR t : made) {
                            if (r != INSIDE && !reaches[0] && meets(t, cell,world)) reaches[0] = true;
                            if (!meets(t, box,world)) continue;
                            out.add(t);
                            if (r == INSIDE) plain.add(t);
                        }
                    }
                }
            }
        }
        return out;
    }


    static <TR> void quad(List<TR> out, double[] p, float[] uv, MeshTex tex, boolean cull, boolean moving, Object block, ModelTris.Sink<TR> sink) {
        out.add(sink.tri(new double[] {p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8]}, new float[] {uv[0], uv[1], uv[2], uv[3], uv[4], uv[5]}, tex, cull, moving, block));
        out.add(sink.tri(new double[] {p[0], p[1], p[2], p[6], p[7], p[8], p[9], p[10], p[11]}, new float[] {uv[0], uv[1], uv[4], uv[5], uv[6], uv[7]}, tex, cull, moving, block));
    }


}

// A block entity's drawing taken a piece at a time (MeshShapes, no frame given more than its budget). On the game's
// thread only what reads the world or the game's textures: the renderer's state taken from the block entity
// (stage), the textures it draws with looked up one a piece (resolve), the parts that pose a shared model one a
// piece (emit). The renderer's submit, which reads only that state (submit), the files of its textures, and the
// rest of its parts made into triangles (prepare) go on the worker.
static class OldStaged<R,Y,L,I,P,T extends MeshTex,TR> {
    static String describeCost(long extract, long submit, int textures, long prepare, int here, long longest) {
        return String.format(java.util.Locale.ROOT, "extract %.2f, submit %.2f (worker), %d textures, prepare %.2f (worker), %d parts here, longest %.2f ms",
                extract / 1e6, submit / 1e6, textures, prepare / 1e6, here, longest / 1e6);
    }
    protected StagedMesh.Pieces<R,Y,L,I,P,T,TR> pieces;
    private R rec;
    private final List<L> locs = new ArrayList<>();
    private final List<L> toRead = new ArrayList<>();
    private final Map<L, I> toCopy = new HashMap<>();
    private final List<P> here = new ArrayList<>();
    private final List<TR> out = new ArrayList<>();
    private int resolved, part;
    private volatile boolean failed;
    private long submitNanos, prepareNanos, longestHere;
    protected long extractNanos;

    // on the worker: the renderer's submit into a recorder, the textures it names
    public void submit() {
        long t0 = pieces.nanos();
        rec = pieces.submitInto();
        if (rec == null) failed = true;
        else for (Y type : pieces.types(rec)) {
            L loc = pieces.textureOf(type);
            if (loc == null || pieces.glass(loc) || pieces.textures().containsKey(loc) || locs.contains(loc)) continue;
            locs.add(loc);
        }
        submitNanos = pieces.nanos() - t0;
    }

    // on the game's thread: one texture looked up (an atlas, a texture drawn into, or a file to read); true: all are
    public boolean resolve() {
        if (failed || resolved >= locs.size()) return true;
        L loc = locs.get(resolved++);
        try {
            Object t = pieces.present(loc);
            if (pieces.atlas(t)) pieces.textures().putIfAbsent(loc, pieces.atlasTex(t));
            else if (pieces.dynamic(t) && pieces.pixels(t) != null) toCopy.put(loc, pieces.pixels(t));
            else toRead.add(loc);
        } catch (Exception e) {
            toRead.add(loc);
        }
        return resolved >= locs.size();
    }

    // on the worker: the textures read, the parts that pose nothing shared made into triangles
    public void prepare() {
        if (failed) return;
        long t0 = pieces.nanos();
        for (L loc : toRead) pieces.textures().computeIfAbsent(loc, pieces::read);
        for (var e : toCopy.entrySet()) pieces.textures().computeIfAbsent(e.getKey(), k -> {
            try {
                return pieces.image(e.getValue());
            } catch (Exception x) {
                return pieces.opaque();
            }
        });
        try {
            for (int i = 0; i < pieces.parts(rec).size(); i++) {
                if (pieces.shared(rec, i)) here.add(pieces.parts(rec).get(i));
                else pieces.emit(pieces.parts(rec).get(i), out);
            }
        } catch (Throwable t) {
            fail(t);
        }
        prepareNanos = pieces.nanos() - t0;
    }

    // on the game's thread: one part that poses a shared model made into triangles; true: all are
    public boolean emit() {
        if (failed || part >= here.size()) return done();
        try {
            long t0 = pieces.nanos();
            pieces.emit(here.get(part++), out);
            longestHere = Math.max(longestHere, pieces.nanos() - t0);
        } catch (Throwable t) {
            fail(t);
            return done();
        }
        return part >= here.size() && done();
    }

    private boolean done() {
        pieces.cost(extractNanos, submitNanos, locs.size(), prepareNanos, here.size(), longestHere);
        return true;
    }

    private void fail(Throwable t) {
        pieces.fail(t);
        failed = true;
        synchronized (out) {
            out.clear();
        }
    }

    public List<TR> tris() {
        return failed ? List.of() : out;
    }
}
static class OldCache<K,P,T> {
    private final Map<Object,Map<K,P>> POSES = new HashMap<>();
    private final Map<Object,MeshCache.Memo<K,P>> STABLE_POSES = new HashMap<>();
    private long posesAt;
    // what each block entity drew, kept a moment: one burst into a machine reads it once
    private final Map<Object,Got<T>> CACHE = new HashMap<>();
    static final long FRESH = 250_000_000L;
    record Got<T>(long at, List<T> tris) {}
    void frame(long frame) {
        if (frame != posesAt) {
            POSES.clear();
            posesAt = frame;
        }
    }
    boolean hasPose(Object pos) { return POSES.containsKey(pos); }
    Map<K,P> pose(Object pos) { return POSES.get(pos); }
    void trimStable() {
        if (STABLE_POSES.size()>512) STABLE_POSES.clear();
    }
    Map<K,P> stable(Object immutable, Map<K,P> submitted, MeshCache.Memos<K,P> memos) {
        return STABLE_POSES.computeIfAbsent(immutable,memos).frame(submitted);
    }
    void pose(Object immutable, Map<K,P> got) { POSES.put(immutable,got); }
    void expire(long now) { CACHE.values().removeIf(g -> now - g.at() > 8 * FRESH); }
    Got<T> get(Object pos) { return CACHE.get(pos); }
    void put(Object immutable, Got<T> got) { CACHE.put(immutable,got); }
    void clear() {
        CACHE.clear();
        POSES.clear(); STABLE_POSES.clear(); posesAt=0;
    }
}
}
