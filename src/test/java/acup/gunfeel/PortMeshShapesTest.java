package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;
import java.util.*;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;

// The shared scenes also meet the unmodified 26.2 implementation, including its actual MutableBlockPos lookups.
class PortMeshShapesTest extends MeshShapesContract {
    private final IdentityHashMap<Sprite,FakeSprite> sprites=new IdentityHashMap<>();
    private final IdentityHashMap<Tex,RenderedMesh.Tex> textures=new IdentityHashMap<>();
    private static final sun.misc.Unsafe UNSAFE=unsafe();
    private static sun.misc.Unsafe unsafe(){try{var f=sun.misc.Unsafe.class.getDeclaredField("theUnsafe");f.setAccessible(true);return (sun.misc.Unsafe)f.get(null);}catch(Exception e){throw new AssertionError(e);}}
    private static <T>T allocate(Class<T> type){try{return type.cast(UNSAFE.allocateInstance(type));}catch(Exception e){throw new AssertionError(e);}}
    @BeforeAll static void bootstrap() throws Exception {
        // The same empty loader as BulletBlocks26Test: vanilla registries, without starting a client or NTM.
        Class<?> type=Class.forName("net.neoforged.fml.loading.FMLLoader");
        var field=type.getDeclaredField("current");field.setAccessible(true);
        @SuppressWarnings("unchecked") var current=(java.util.concurrent.atomic.AtomicReference<Object>)field.get(null);
        Object previous=current.get(),loader=UNSAFE.allocateInstance(type);
        var production=type.getDeclaredField("production");production.setAccessible(true);production.setBoolean(loader,true);
        var list=type.getDeclaredField("loadingModList");list.setAccessible(true);
        list.set(loader,net.neoforged.fml.loading.LoadingModList.of(List.of(),List.of(),List.of(),List.of(),List.of(),Map.of()));
        current.set(loader);
        try{net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();}
        finally{current.set(previous);}
    }
    private static Object invoke(String method,Class<?>[] types,Object... args){
        try{Method m=OldMeshShapes.class.getDeclaredMethod(method,types);m.setAccessible(true);return m.invoke(null,args);}catch(Exception e){throw new AssertionError(e);}
    }
    private FakeSprite sprite(Sprite data){return sprites.computeIfAbsent(data,s->{
        var contents=allocate(FakeContents.class);contents.data=s;
        var sprite=allocate(FakeSprite.class);sprite.data=s;sprite.contents=contents;return sprite;
    });}
    private static final class FakeContents extends SpriteContents {
        Sprite data;int names;
        private FakeContents(){super(null,null,null);}
        @Override public int width(){return data.width();}
        @Override public int height(){return data.height();}
        @Override public Identifier name(){if((names++&1)==0)data.texture();String value=data.texture;return Identifier.parse(value.substring(0,value.indexOf(':'))+":"+value.substring(value.indexOf(':')+10,value.length()-4));}
        @Override public boolean isTransparent(int frame,int x,int y){return data.isTransparent(x,y);}
    }
    private static final class FakeSprite extends TextureAtlasSprite {
        Sprite data;FakeContents contents;
        private FakeSprite(){super(null,null,0,0,0,0,0);}
        @Override public SpriteContents contents(){return contents;}
        @Override public float getU0(){return data.u0();}@Override public float getU1(){return data.u1();}
        @Override public float getV0(){return data.v0();}@Override public float getV1(){return data.v1();}
    }
    private static final class FakeShape extends VoxelShape {
        final List<AABB> boxes;FakeShape(List<AABB> boxes){super(null);this.boxes=boxes;}
        @Override public List<AABB> toAabbs(){return boxes;}
        @Override public it.unimi.dsi.fastutil.doubles.DoubleList getCoords(Direction.Axis axis){throw new AssertionError("not used");}
    }
    private static final class FakeState extends BlockState {
        VoxelShape shape;private FakeState(){super(null,new Property<?>[0],new Comparable<?>[0]);}
        @Override public VoxelShape getCollisionShape(BlockGetter level,BlockPos pos){return shape;}
    }
    private BakedQuad quad(ShapeFill.Quad q){
        var p=q.p();
        return new BakedQuad(new org.joml.Vector3f(p[0],p[1],p[2]),new org.joml.Vector3f(p[3],p[4],p[5]),new org.joml.Vector3f(p[6],p[7],p[8]),new org.joml.Vector3f(p[9],p[10],p[11]),
                net.minecraft.client.model.geom.builders.UVPair.pack(q.u()[0],q.v()[0]),net.minecraft.client.model.geom.builders.UVPair.pack(q.u()[1],q.v()[1]),net.minecraft.client.model.geom.builders.UVPair.pack(q.u()[2],q.v()[2]),net.minecraft.client.model.geom.builders.UVPair.pack(q.u()[3],q.v()[3]),Direction.UP,null);
    }
    @Override protected void oldFill(long[] bits,double[] p,boolean behind,ShapeFill.PixelShown shown){OldMeshShapes.fill(bits,p,behind,shown::at);}
    @Override protected String oldPlane(float[] p,boolean flipped){
        BakedQuad q=quad(new ShapeFill.Quad(p,new float[4],new float[4],new Object()));
        return (String)invoke("planeKey",new Class<?>[]{BakedQuad.class,boolean.class},q,flipped);
    }
    @Override protected boolean oldShell(List<double[]> boxes,List<ShapeFill.Quad> quads){
        var identity=new IdentityHashMap<double[],AABB>();List<AABB> converted=new ArrayList<>();
        for(var box:boxes)converted.add(identity.computeIfAbsent(box,b->new AABB(b[0],b[1],b[2],b[3],b[4],b[5])));
        var state=allocate(FakeState.class);state.shape=new FakeShape(converted);
        return OldMeshShapes.shell(state,quads.stream().map(this::quad).toList());
    }
    private static final class Lookup extends HashMap<BlockPos,long[]> {
        final Storage source;BlockPos.MutableBlockPos first;
        Lookup(Storage source){this.source=source;source.cells.forEach((p,v)->put(new BlockPos(p.x(),p.y(),p.z()),v));}
        @Override public long[] get(Object key){
            var at=assertInstanceOf(BlockPos.MutableBlockPos.class,key);
            if(first==null)first=at;else assertSame(first,at);
            source.reads.add(new Position(at.getX(),at.getY(),at.getZ()));return super.get(key);
        }
    }
    @Override protected void oldSample(double[] p,float[] uv,Storage bits,int ox,int oy,int oz,ShapeSampler.Shown shown){
        assertTrue(new OldMeshShapes.Sample(p,shown::at,uv,new Lookup(bits),new BlockPos(ox,oy,oz)).step(Long.MAX_VALUE));
    }
    @Override protected ModelSurfaceBase.Face oldSprite(double[] p,float[] u,float[] v,Sprite sprite,boolean glass){
        return (ModelSurfaceBase.Face)invoke("surface",new Class<?>[]{double[].class,float[].class,float[].class,TextureAtlasSprite.class,boolean.class},p,u,v,sprite(sprite),glass);
    }
    private record AdapterTex(Tex tex,boolean negate) implements RenderedMesh.Tex {
        public boolean seeThrough(){return tex.seeThrough();}
        public double[] grid(){return tex.grid();}
        public boolean opaque(float u,float v){boolean shown=tex.opaque(u,v);return negate?!shown:shown;}
    }
    @Override protected ModelSurfaceBase.Face oldMask(double[] p,float[] uv,Tex tex,boolean glass){
        RenderedMesh.Tex old=textures.computeIfAbsent(tex,t->glass?new RenderedMesh.Window(new AdapterTex(t,true),null):new AdapterTex(t,false));
        return (ModelSurfaceBase.Face)invoke("surface",new Class<?>[]{RenderedMesh.Tri.class},new RenderedMesh.Tri(p,uv,old,true,false,null,null));
    }
    @Override protected void clearOld(){
        super.clearOld();sprites.clear();textures.clear();
        for(String name:List.of("MASKS","SPRITES"))try{var f=OldMeshShapes.class.getDeclaredField(name);f.setAccessible(true);((Map<?,?>)f.get(null)).clear();}catch(Exception e){throw new AssertionError(e);}
    }
    @Override protected Access access(int rotation,boolean old){
        var turn=net.minecraft.world.level.block.Rotation.values()[rotation];
        return new Access(rotation){
            @Override public int[] turn(int x,int z){return Structures.turn(x,z,turn);}
            @Override public boolean overlaps(ModelSurfaceBase.Face f,int x,int y,int z){return ModelSurface.overlaps(f,new BlockPos(x,y,z));}
            @Override public ModelSurfaceBase.Face local(ModelSurfaceBase.Face f,int x,int y,int z){return ModelSurface.local(f,new BlockPos(x,y,z),turn);}
            @Override public ModelSurfaceBase.Face surface(double[] p,float[] u,float[] v,Object sprite,boolean glass){return old?oldSprite(p,u,v,(Sprite)sprite,glass):super.surface(p,u,v,sprite,glass);}
        };
    }
    @Test void keysUseTheSameEqualityAsTheOriginalRecords() throws Exception {
        assertEquals(Object.class,TextureAtlasSprite.class.getMethod("equals",Object.class).getDeclaringClass());
        assertEquals(Object.class,RenderedMesh.Window.class.getMethod("equals",Object.class).getDeclaringClass());
        var a=new AdapterTex(new Tex(1,false),false);var b=new AdapterTex(a.tex(),false);
        assertEquals(a,b);
        assertEquals(Object.class,Class.forName("acup.gunfeel.RenderedMesh$Image").getMethod("equals",Object.class).getDeclaringClass());
    }
}
