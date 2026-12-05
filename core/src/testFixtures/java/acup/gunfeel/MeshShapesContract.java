package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

// Fixed seeds and whole words: a port runs exactly the same scenes as core, with its old implementation as oracle
// wherever it needs game objects. The frozen oracle keeps the pre-extraction arithmetic available without a game.
public abstract class MeshShapesContract {
    static final int SCENES=2000;
    static final long FILL_SEED=0x4b310001L,PLANE_SEED=0x4b310002L,SHELL_SEED=0x4b310003L,
            SAMPLE_SEED=0x4b310004L,SPRITE_SEED=0x4b310005L,MASK_SEED=0x4b310006L,
            CELLS_SEED=0x4b310007L,BLOCK_SEED=0x4b310008L;

    protected void oldFill(long[] bits,double[] p,boolean behind,ShapeFill.PixelShown shown){MeshShapesReference.Fill.fill(bits,p,behind,shown::at);}
    protected String oldPlane(float[] p,boolean flipped){return MeshShapesReference.Fill.planeKey(p,flipped);}
    protected boolean oldShell(List<double[]> boxes,List<ShapeFill.Quad> quads){return MeshShapesReference.Fill.shell(boxes,quads);}
    protected void oldSample(double[] p,float[] uv,Storage bits,int ox,int oy,int oz,ShapeSampler.Shown shown){
        assertTrue(new MeshShapesReference.Sampler.Sample(p,shown,uv,bits,ox,oy,oz).step(Long.MAX_VALUE));
    }
    protected ModelSurfaceBase.Face oldSprite(double[] p,float[] u,float[] v,Sprite sprite,boolean glass){return MeshShapesReference.Masks.surface(p,u,v,sprite,glass);}
    protected ModelSurfaceBase.Face oldMask(double[] p,float[] uv,Tex tex,boolean glass){return MeshShapesReference.Masks.surface(p,uv,tex,glass);}
    protected void clearOld(){MeshShapesReference.Masks.clear();}
    protected Access access(int rotation,boolean old){return old?new OldAccess(rotation):new Access(rotation);}

    static double coordinate(Random r){
        double v=(r.nextInt(25)-4)/16.0;
        return v+new double[]{0,1e-4,-1e-4,1e-9,-1e-9,1e-7,-1e-7}[r.nextInt(7)];
    }
    static double[] triangle(Random r,int scene){
        double[] p=new double[9];for(int k=0;k<9;k++)p[k]=coordinate(r);
        if(scene%7==0)for(int k=0;k<3;k++)p[3*k]=.5;
        if(scene%13==0)System.arraycopy(p,0,p,3,6);
        if(scene%17==0){p[3]=p[0];p[4]=p[1];p[5]=p[2];}
        return p;
    }
    static float[] uv(Random r){float[] uv=new float[6];for(int i=0;i<6;i++)uv[i]=(r.nextInt(33)-8)/16f;return uv;}
    static void words(double[] want,double[] got){
        assertEquals(want.length,got.length);
        for(int i=0;i<want.length;i++)assertEquals(Double.doubleToLongBits(want[i]),Double.doubleToLongBits(got[i]),"double word "+i);
    }
    static void face(ModelSurfaceBase.Face a,ModelSurfaceBase.Face b){
        words(a.p(),b.p());words(a.uv(),b.uv());assertEquals(a.width(),b.width());assertEquals(a.height(),b.height());
        assertEquals(a.glass(),b.glass());assertArrayEquals(a.alpha(),b.alpha());
    }
    @Test public void fillMatchesEveryWord(){
        Random r=new Random(FILL_SEED);
        for(int scene=0;scene<SCENES;scene++){
            double[] p=triangle(r,scene);boolean behind=r.nextBoolean();int pattern=scene%5;
            ShapeFill.PixelShown shown=(a,b,c)->pattern==0 || ((int)Math.floor(a*32)+(int)Math.floor(b*32)+pattern)%3!=0;
            long[] a=new long[65],b=new long[65];
            oldFill(a,p,behind,shown);ShapeFill.fill(b,p,behind,shown);assertArrayEquals(a,b,"fill seed="+FILL_SEED+" scene="+scene);
        }
    }
    @Test public void planeAndGridKeepFloatRounding(){
        Random r=new Random(PLANE_SEED);
        for(int scene=0;scene<SCENES;scene++){
            float[] p=new float[12];double origin=scene%3==0?30000000:scene%3==1?-30000000:0;
            for(int i=0;i<12;i++)p[i]=(float)(coordinate(r)+origin);
            if(scene%11==0)Arrays.fill(p,0);
            assertEquals(oldPlane(p,false),ShapeFill.planeKey(p,false));assertEquals(oldPlane(p,true),ShapeFill.planeKey(p,true));
            double c=coordinate(r);
            assertEquals(Double.doubleToLongBits(MeshShapesReference.Fill.grid(c)),Double.doubleToLongBits(ShapeFill.grid(c)));
        }
    }
    static List<ShapeFill.Quad> boxQuads(double[] b,Random r){
        List<ShapeFill.Quad> out=new ArrayList<>();
        for(int ax=0;ax<3;ax++)for(int side=0;side<2;side++){
            if(r.nextInt(8)==0)continue;
            float[] p=new float[12];int a1=(ax+1)%3,a2=(ax+2)%3;
            for(int k=0;k<4;k++){
                p[k*3+ax]=(float)b[ax+side*3];
                p[k*3+a1]=(float)b[a1+((k==1||k==2)?3:0)];
                p[k*3+a2]=(float)b[a2+(k>=2?3:0)];
            }
            out.add(new ShapeFill.Quad(p,new float[]{0,1,1,0},new float[]{0,0,1,1},new Sprite(r.nextInt(),false)));
        }
        return out;
    }
    @Test public void shellKeepsIdentityAndBoundaryTests(){
        Random r=new Random(SHELL_SEED);
        for(int scene=0;scene<SCENES;scene++){
            List<double[]> boxes=new ArrayList<>();List<ShapeFill.Quad> quads=new ArrayList<>();
            for(int k=0;k<scene%4;k++){
                double[] b={r.nextInt(4)/16.0,r.nextInt(4)/16.0,r.nextInt(4)/16.0,.5+r.nextInt(9)/16.0,.5+r.nextInt(9)/16.0,.5+r.nextInt(9)/16.0};
                boxes.add(b);quads.addAll(boxQuads(b,r));
                if(scene%9==0)boxes.add(b);
                if(scene%19==0)boxes.add(b.clone());
            }
            assertEquals(oldShell(boxes,quads),ShapeFill.shell(boxes,quads),"shell scene="+scene);
        }
    }

    record Position(int x,int y,int z) {}
    static class Storage implements MachineCells.Bits,MeshShapesReference.Cells.Bits {
        final Map<Position,long[]> cells=new HashMap<>();
        final List<Position> reads=new ArrayList<>();
        public long[] at(int x,int y,int z){reads.add(new Position(x,y,z));return cells.get(new Position(x,y,z));}
        public boolean contains(int x,int y,int z){return cells.containsKey(new Position(x,y,z));}
        Storage copy(){Storage out=new Storage();cells.forEach((p,v)->out.cells.put(p,v.clone()));return out;}
    }
    static Storage storage(Random r,int ox,int oy,int oz){
        Storage bits=new Storage();
        for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++)if(r.nextInt(5)!=0){
            long[] cells=new long[65];if(r.nextBoolean())cells[r.nextInt(64)]=r.nextLong();
            bits.cells.put(new Position(x+ox,y+oy,z+oz),cells);
        }
        return bits;
    }
    static void sameCells(Storage a,Storage b){
        assertEquals(a.cells.keySet(),b.cells.keySet());a.cells.forEach((p,v)->assertArrayEquals(v,b.cells.get(p),p.toString()));
    }
    @Test public void samplerKeepsCellsAndEveryMapRead(){
        Random r=new Random(SAMPLE_SEED);
        try{
            GunClock.use(()->0L);
            for(int scene=0;scene<SCENES;scene++){
                int ox=scene%4==0?30000000:scene%4==1?-30000000:scene%4==2?-17:0;
                int oy=scene%7==0?30000000:scene%3==0?-1:0,oz=scene%5==0?-30000000:-16;
                double[] p=triangle(r,scene);
                for(int k=0;k<3;k++){p[3*k]+=ox;p[3*k+1]+=oy;p[3*k+2]+=oz;}
                float[] uv=uv(r);Storage a=storage(r,ox,oy,oz),b=a.copy();
                List<Long> shownA=new ArrayList<>(),shownB=new ArrayList<>();
                ShapeSampler.Shown sa=(u,v)->{shownA.add((long)Float.floatToIntBits(u)<<32 | Float.floatToIntBits(v)&0xffffffffL);return ((int)(u*16)+(int)(v*16))%3!=0;};
                ShapeSampler.Shown sb=(u,v)->{shownB.add((long)Float.floatToIntBits(u)<<32 | Float.floatToIntBits(v)&0xffffffffL);return ((int)(u*16)+(int)(v*16))%3!=0;};
                oldSample(p,uv,a,ox,oy,oz,sa);
                var sample=new ShapeSampler.Sample(p,sb,uv,b,ox,oy,oz);
                assertFalse(sample.step(0));assertTrue(sample.step(Long.MAX_VALUE));
                sameCells(a,b);assertEquals(a.reads,b.reads,"sampler map scene="+scene);assertEquals(shownA,shownB,"sampler pixels scene="+scene);
            }
        } finally{GunClock.use(null);}
    }

    static class Sprite implements FaceMasks.Sprite {
        final int salt,w,h;final boolean solid;final Object identity;final String texture;
        final List<String> reads=new ArrayList<>();
        Sprite(int salt,boolean area){this.salt=salt;this.solid=(salt&7)==0;w=area?160:1+Math.floorMod(salt,16);h=area?80:1+Math.floorMod(salt>>4,16);identity=this;texture=area?"hbm:textures/block/models/machines/orbus.png":"k1:textures/sprite.png";}
        public Object key(){return identity;}
        public int width(){reads.add("w");return w;}
        public int height(){reads.add("h");return h;}
        public String texture(){reads.add("texture");return texture;}
        boolean transparent(int x,int y){return !solid && Math.floorMod(x*17+y*31+salt,5)<2;}
        public boolean isTransparent(int x,int y){reads.add("pixel "+x+" "+y);return transparent(x,y);}
        public float u0(){reads.add("u0");return .125f;}public float u1(){reads.add("u1");return .625f;}
        public float v0(){reads.add("v0");return .25f;}public float v1(){reads.add("v1");return .75f;}
    }
    static class Tex implements MeshTex {
        final int salt;final boolean window;final List<String> reads=new ArrayList<>();
        Tex(int salt,boolean window){this.salt=salt;this.window=window;}
        public boolean seeThrough(){if(window)return true;reads.add("see");return (salt&7)!=0;}
        public double[] grid(){reads.add("grid");return (salt&1)==0?null:new double[]{-.125,1/16.0,.25,1/8.0};}
        public boolean opaque(float u,float v){reads.add("pixel "+Float.floatToIntBits(u)+" "+Float.floatToIntBits(v));boolean value=(salt&7)==0 || Math.floorMod((int)Math.floor(u*16)*17+(int)Math.floor(v*8)*31+salt,5)>=2;return window?!value:value;}
    }
    @Test public void spriteMasksKeepWordsCacheKeysAndReadOrder(){
        Random r=new Random(SPRITE_SEED);
        try{
            for(int scene=0;scene<SCENES;scene++){
                clearOld();FaceMasks.clear();Sprite sprite=new Sprite(r.nextInt(),scene%127==0);
                double[] p=triangle(r,scene);float[] uv=uv(r),u={uv[0],uv[2],uv[4]},v={uv[1],uv[3],uv[5]};boolean glass=scene%2==0;
                var a=oldSprite(p,u,v,sprite,glass);List<String> reads=new ArrayList<>(sprite.reads);sprite.reads.clear();
                var b=FaceMasks.surface(p,u,v,sprite,glass);face(a,b);assertEquals(reads,sprite.reads);
                sprite.reads.clear();a=oldSprite(p,u,v,sprite,glass);reads=new ArrayList<>(sprite.reads);sprite.reads.clear();
                b=FaceMasks.surface(p,u,v,sprite,glass);face(a,b);assertEquals(reads,sprite.reads,"sprite cache scene="+scene);
                assertFalse(reads.stream().anyMatch(s->s.startsWith("pixel")));
            }
        }finally{clearOld();FaceMasks.clear();}
    }
    @Test public void textureMasksKeepWordsGridsAndReadOrder(){
        Random r=new Random(MASK_SEED);
        try{
            for(int scene=0;scene<SCENES;scene++){
                clearOld();FaceMasks.clear();Tex tex=new Tex(r.nextInt(),scene%3==0);
                double[] p=triangle(r,scene);float[] uv=uv(r);boolean glass=scene%3==0;
                var a=oldMask(p,uv,tex,glass);List<String> reads=new ArrayList<>(tex.reads);tex.reads.clear();
                var b=FaceMasks.surface(p,uv,tex,glass);face(a,b);assertEquals(reads,tex.reads);
                tex.reads.clear();a=oldMask(p,uv,tex,glass);reads=new ArrayList<>(tex.reads);tex.reads.clear();
                b=FaceMasks.surface(p,uv,tex,glass);face(a,b);assertEquals(reads,tex.reads,"texture cache scene="+scene);
                assertFalse(reads.stream().anyMatch(s->s.startsWith("pixel")));
            }
        }finally{clearOld();FaceMasks.clear();}
    }

    static class Access implements MachineCells.Access,MeshShapesReference.Cells.Access,MeshShapesReference.Fill.Pixels {
        final int rotation;Access(int rotation){this.rotation=rotation;}
        public boolean glass(MeshTex tex){return tex instanceof Tex t && t.window;}
        public boolean window(Object sprite,float[] uv){return (((Sprite)sprite).salt&3)==0;}
        public boolean opaque(Object sprite,float u,float v){Sprite s=(Sprite)sprite;int x=Math.clamp((int)((u-.125f)/.5f*s.w),0,s.w-1),y=Math.clamp((int)((v-.25f)/.5f*s.h),0,s.h-1);return !s.transparent(x,y);}
        public ModelSurfaceBase.Face surface(double[] p,float[] u,float[] v,Object sprite,boolean glass){return FaceMasks.surface(p,u,v,(Sprite)sprite,glass);}
        public int[] turn(int x,int z){return switch(rotation){case 1->new int[]{15-z,x};case 2->new int[]{15-x,15-z};case 3->new int[]{z,15-x};default->new int[]{x,z};};}
        public String key(int x,int y,int z){return x+" "+y+" "+z;}
        public boolean overlaps(ModelSurfaceBase.Face f,int x,int y,int z){
            for(int axis=0;axis<3;axis++){
                double min=Math.min(f.p()[axis],Math.min(f.p()[axis+3],f.p()[axis+6])),max=Math.max(f.p()[axis],Math.max(f.p()[axis+3],f.p()[axis+6]));
                double lo=axis==0?x:axis==1?y:z;if(max<lo-1e-7 || min>lo+1+1e-7)return false;
            }return true;
        }
        public ModelSurfaceBase.Face local(ModelSurfaceBase.Face f,int px,int py,int pz){
            double[] p=f.p().clone();
            for(int i=0;i<9;i+=3){double x=p[i]-px,z=p[i+2]-pz;
                p[i]=switch(rotation){case 1->1-z;case 2->1-x;case 3->z;default->x;};p[i+1]-=py;
                p[i+2]=switch(rotation){case 1->x;case 2->1-z;case 3->1-x;default->z;};
            }return new ModelSurfaceBase.Face(p,f.uv(),f.width(),f.height(),f.alpha(),f.glass());
        }
    }
    static final class OldAccess extends Access {
        OldAccess(int rotation){super(rotation);}
        @Override public ModelSurfaceBase.Face surface(double[] p,float[] u,float[] v,Object sprite,boolean glass){return MeshShapesReference.Masks.surface(p,u,v,(Sprite)sprite,glass);}
    }
    record Tri(double[] p,float[] uv,MeshTex tex) implements MeshTri {public boolean oneSided(){return true;}}
    @Test public void blockCellsKeepTwinsAndAttachedFaceOrder(){
        Random r=new Random(BLOCK_SEED);
        try{
            for(int scene=0;scene<SCENES;scene++){
                List<double[]> boxes=scene%3==0?List.of(new double[]{0,0,0,1,1,1}):List.of();
                List<ShapeFill.Quad> quads=new ArrayList<>();
                double[] p=triangle(r,scene);float[] q=new float[12];for(int k=0;k<9;k++)q[k]=(float)p[k];System.arraycopy(q,6,q,9,3);
                Sprite sprite=new Sprite(r.nextInt(),false);float[] u={.125f,.625f,.625f,.125f},v={.25f,.25f,.75f,.75f};
                quads.add(new ShapeFill.Quad(q,u,v,sprite));
                if(scene%2==0){float[] twin=q.clone();System.arraycopy(q,6,twin,3,3);System.arraycopy(q,3,twin,6,3);quads.add(new ShapeFill.Quad(twin,u,v,sprite));}
                clearOld();FaceMasks.clear();
                assertArrayEquals(MeshShapesReference.Fill.cells(quads,boxes,access(scene%4,true)),ShapeFill.cells(quads,boxes,access(scene%4,false)),"block cells scene="+scene);
            }
        }finally{clearOld();FaceMasks.clear();}
    }
    @Test public void machineCellsKeepFacesWindowsBlocksAndAllTurns(){
        Random r=new Random(CELLS_SEED);
        try{
            GunClock.use(()->0L);
            for(int scene=0;scene<SCENES;scene++){
                int ox=scene%3==0?30000000:scene%3==1?-30000000:-17,oy=scene%11==0?30000000:-1,oz=scene%2==0?-30000000:16;
                var origin=new MachineCells.Pos(ox,oy,oz);var oldOrigin=new MeshShapesReference.Cells.Pos(ox,oy,oz);
                List<MachineCells.Pos> blocks=List.of(origin,new MachineCells.Pos(ox+1,oy,oz),new MachineCells.Pos(ox,oy+1,oz));
                List<MeshShapesReference.Cells.Pos> oldBlocks=blocks.stream().map(p->new MeshShapesReference.Cells.Pos(p.x(),p.y(),p.z())).toList();
                Storage a=storage(r,ox,oy,oz),b=a.copy();
                List<MeshTri> drawn=new ArrayList<>();
                for(int t=0;t<scene%3;t++){
                    double[] p=triangle(r,scene+t);for(int k=0;k<3;k++){p[3*k]+=ox;p[3*k+1]+=oy;p[3*k+2]+=oz;}
                    drawn.add(new Tri(p,uv(r),new Tex(r.nextInt(),(scene+t)%3==0)));
                }
                float[] qp={0,.5f,0,.5f,.5f,0,.5f,.5f,.5f,0,.5f,.5f};
                List<ShapeFill.Quad> qs=List.of(new ShapeFill.Quad(qp,new float[]{.125f,.625f,.625f,.125f},new float[]{.25f,.25f,.75f,.75f},new Sprite(r.nextInt(),scene%127==0)));
                List<MachineCells.BlockQuads> quads=List.of(new MachineCells.BlockQuads(origin,qs));
                List<MeshShapesReference.Cells.BlockQuads> oldQuads=List.of(new MeshShapesReference.Cells.BlockQuads(oldOrigin,qs));
                Map<String,long[]> expected=new TreeMap<>(),actual=new TreeMap<>();boolean rendered=scene%5!=0;
                clearOld();FaceMasks.clear();
                new MeshShapesReference.Cells(oldOrigin,oldBlocks,rendered,a,access(scene%4,true),drawn,oldQuads,expected).cells();
                new MachineCells(origin,blocks,rendered,b,access(scene%4,false),drawn,quads,actual).cells();
                assertEquals(expected.keySet(),actual.keySet());expected.forEach((key,value)->assertArrayEquals(value,actual.get(key),key));sameCells(a,b);
            }
        }finally{GunClock.use(null);clearOld();FaceMasks.clear();}
    }
    @Test public void packedNearKeysNeverAliasOutsideTheirFields(){
        assertNotEquals(MachineCells.key(0,0,0),MachineCells.key(0,4096,0));
        assertNotEquals(MachineCells.key(0,0,0),MachineCells.key(1<<26,0,0));
        assertEquals(MachineCells.key(30000000,-2048,-30000000),MachineCells.key(30000000,-2048,-30000000));
        assertInstanceOf(Long.class,MachineCells.key(30000000,-2048,-30000000));
        assertInstanceOf(MachineCells.Pos.class,MachineCells.key(30000000,30000000,-30000000));
    }
}
