package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.*;
import java.util.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class PortRenderedMeshTest extends RenderedMeshContract {
    private static final sun.misc.Unsafe UNSAFE=unsafe();
    private final Map<Sprite,FakeSprite> sprites=new IdentityHashMap<>();
    private static sun.misc.Unsafe unsafe(){try{var f=sun.misc.Unsafe.class.getDeclaredField("theUnsafe");f.setAccessible(true);return (sun.misc.Unsafe)f.get(null);}catch(Exception e){throw new AssertionError(e);}}
    static <T>T allocate(Class<T> type){try{return type.cast(UNSAFE.allocateInstance(type));}catch(Exception e){throw new AssertionError(e);}}
    static Field field(Class<?> type,String name) throws Exception {
        for(Class<?> c=type;c!=null;c=c.getSuperclass())try{var f=c.getDeclaredField(name);f.setAccessible(true);return f;}catch(NoSuchFieldException ignored){}
        throw new NoSuchFieldException(name);
    }
    @Override protected Pixel image(boolean old,int w,int h,int[] argb,String glass) {
        if(old){var p=new OldRenderedMesh.Image(w,h,argb,glass);return new Pixel(p,p::shown,p::clearIn,p::glassIn,p.window);}
        var p=new RenderedMesh.Image(w,h,argb,glass);return new Pixel(p,p::shown,p::clearIn,p::glassIn,p.window);
    }
    FakeSprite sprite(Sprite data){return sprites.computeIfAbsent(data,s->{
        FakeContents contents=allocate(FakeContents.class);contents.data=s;
        var pixels=new com.mojang.blaze3d.platform.NativeImage(s.w,s.h,false);
        for(int y=0;y<s.h;y++)for(int x=0;x<s.w;x++)pixels.setPixel(x,y,s.argb[y*s.w+x]);
        try{field(SpriteContents.class,"originalImage").set(contents,pixels);}catch(Exception e){pixels.close();throw new AssertionError(e);}
        FakeSprite sprite=allocate(FakeSprite.class);sprite.data=s;sprite.contents=contents;return sprite;
    });}
    @org.junit.jupiter.api.AfterEach void closePixels() throws Exception {
        for(FakeSprite sprite:sprites.values())((com.mojang.blaze3d.platform.NativeImage)field(SpriteContents.class,"originalImage").get(sprite.contents)).close();
        sprites.clear();
    }
    static final class FakeContents extends SpriteContents {
        Sprite data;
        private FakeContents(){super(null,null,null);}
        @Override public int width(){data.read("w");return data.w;}
        @Override public int height(){data.read("h");return data.h;}
        @Override public Identifier name(){data.read("name");return Identifier.fromNamespaceAndPath(data.namespace,data.path);}
        @Override public boolean isTransparent(int frame,int x,int y){data.read("pixel "+x+" "+y);return data.transparent(x,y);}
    }
    static final class FakeSprite extends TextureAtlasSprite {
        Sprite data;FakeContents contents;
        private FakeSprite(){super(null,null,0,0,0,0,0);}
        @Override public SpriteContents contents(){data.read("contents");return contents;}
        @Override public float getU0(){data.read("u0");return data.u0;}@Override public float getU1(){data.read("u1");return data.u1;}
        @Override public float getV0(){data.read("v0");return data.v0;}@Override public float getV1(){data.read("v1");return data.v1;}
    }
    @Override protected WindowResult window(boolean old,Sprite s,float[] uv) {
        var sp=sprite(s);
        return old?new WindowResult(OldRenderedMesh.windowOf(sp,uv),OldRenderedMesh.clearUnder(sp,uv)):
                new WindowResult(RenderedMesh.windowOf(sp,uv),RenderedMesh.clearUnder(sp,uv));
    }
    @Override protected MeshTex atlas(boolean old,List<Sprite> list) {
        try{
            var atlas=allocate(TextureAtlas.class);Map<Identifier,TextureAtlasSprite> byName=new LinkedHashMap<>();
            int i=0;for(Sprite s:list)byName.put(Identifier.parse("k2:"+i++),sprite(s));
            field(TextureAtlas.class,"texturesByName").set(atlas,byName);
            Class<?> type=Class.forName("acup.ntmarms."+(old?"OldRenderedMesh":"RenderedMesh")+"$AtlasTex");
            var constructor=type.getDeclaredConstructor(TextureAtlas.class);constructor.setAccessible(true);
            return (MeshTex)constructor.newInstance(atlas);
        }catch(Exception e){throw new AssertionError(e);}
    }
    @Override protected CaptureResult capture(boolean old,int topology,Pixel texture,int origin,float[][] vertices,int[] alpha) {
        List<Object> out=new ArrayList<>();List<String> dropped=new ArrayList<>();
        try{
            Class<?> type=Class.forName("acup.ntmarms."+(old?"OldRenderedMesh":"RenderedMesh")+"$Capture");
            Object capture=allocate(type);
            Field topologyField=field(type,"topology");
            Object mode=null;String[] names={"QUADS","TRIANGLES","TRIANGLE_STRIP","TRIANGLE_FAN"};
            for(Object value:topologyField.getType().getEnumConstants())if(((Enum<?>)value).name().equals(topology<4?names[topology]:(old?"LINES":"OTHER")))mode=value;
            assertNotNull(mode);topologyField.set(capture,mode);
            field(type,"tex").set(capture,texture.tex());field(type,"cull").setBoolean(capture,true);
            field(type,"origin").set(capture,new BlockPos(origin,-origin,origin));field(type,"out").set(capture,out);
            field(type,"v").set(capture,new float[5*64]);field(type,"alpha").set(capture,new int[64]);
            if(old)OldRenderedMesh.dropped=dropped;else RenderedMesh.dropped=dropped;
            var vertex=type.getMethod("addVertex",float.class,float.class,float.class);vertex.setAccessible(true);
            var uv=type.getMethod("setUv",float.class,float.class);uv.setAccessible(true);
            var rgba=type.getMethod("setColor",int.class,int.class,int.class,int.class);rgba.setAccessible(true);
            var color=type.getMethod("setColor",int.class);color.setAccessible(true);
            for(int i=0;i<vertices.length;i++){
                float[] v=vertices[i];vertex.invoke(capture,v[0],v[1],v[2]);uv.invoke(capture,v[3],v[4]);
                if((i&1)==0)rgba.invoke(capture,0,0,0,alpha[i]);else color.invoke(capture,alpha[i]<<24);
            }
            var finish=type.getDeclaredMethod("finish");finish.setAccessible(true);finish.invoke(capture);
            List<Triangle> tris=new ArrayList<>();for(Object item:out){MeshTri t=(MeshTri)item;tris.add(new Triangle(t.p(),t.uv(),t.tex(),t.oneSided()));}
            return new CaptureResult(tris,dropped.stream().map(s->s.substring(s.indexOf(" alpha ")+7)).toList());
        }catch(Exception e){throw new AssertionError(e);}
        finally {OldRenderedMesh.dropped=null;RenderedMesh.dropped=null;}
    }

    @org.junit.jupiter.api.BeforeAll static void bootstrap() throws Exception {
        Class<?> type=Class.forName("net.neoforged.fml.loading.FMLLoader");
        var currentField=type.getDeclaredField("current");currentField.setAccessible(true);
        @SuppressWarnings("unchecked") var current=(java.util.concurrent.atomic.AtomicReference<Object>)currentField.get(null);
        Object previous=current.get(),loader=UNSAFE.allocateInstance(type);
        field(type,"production").setBoolean(loader,true);
        field(type,"loadingModList").set(loader,net.neoforged.fml.loading.LoadingModList.of(List.of(),List.of(),List.of(),List.of(),List.of(),Map.of()));
        current.set(loader);
        try{net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();}
        finally{current.set(previous);}
    }
    @Override protected double[] oldMoved(double[] p,double[] offset) {
        var b=new net.minecraft.world.phys.AABB(p[0],p[1],p[2],p[3],p[4],p[5]).move(offset[0],offset[1],offset[2]);
        return new double[]{b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ};
    }
    @Override protected int oldFloor(double value){return net.minecraft.util.Mth.floor(value);}
    @Override protected int oldCeil(double value){return net.minecraft.util.Mth.ceil(value);}
    private static final class FakeState extends net.minecraft.world.level.block.state.BlockState {
        State data;World world;
        private FakeState(){super(null,new net.minecraft.world.level.block.state.properties.Property<?>[0],new Comparable<?>[0]);}
        @Override public net.minecraft.world.level.block.RenderShape getRenderShape(){world.read("renderShape");return data.model()?net.minecraft.world.level.block.RenderShape.MODEL:net.minecraft.world.level.block.RenderShape.INVISIBLE;}
        @Override public net.minecraft.world.phys.shapes.VoxelShape getCollisionShape(net.minecraft.world.level.BlockGetter level,BlockPos at){world.read("collision "+at.toShortString());return data.empty()?net.minecraft.world.phys.shapes.Shapes.empty():net.minecraft.world.phys.shapes.Shapes.block();}
        @Override public long getSeed(BlockPos pos){world.read("seed "+pos.toShortString());return pos.asLong();}
        @Override public net.minecraft.world.phys.shapes.VoxelShape getFaceOcclusionShape(net.minecraft.core.Direction dir){world.read("occlusion "+dir);return data.empty()&&data.model()?net.minecraft.world.phys.shapes.Shapes.block():net.minecraft.world.phys.shapes.Shapes.empty();}
        @Override public boolean skipRendering(net.minecraft.world.level.block.state.BlockState other,net.minecraft.core.Direction dir){world.read("skip "+dir);return false;}
    }
    private static final class FakeLevel extends net.minecraft.client.multiplayer.ClientLevel {
        World data;Map<BlockPos,FakeState> states;FakeState air;FakeChunks chunks;
        private FakeLevel(){super(null,null,null,null,0,0,null,false,0,0);}
        @Override public int getMinY(){data.read("minY");return data.y;}
        @Override public int getMaxY(){data.read("maxY");return data.y;}
        @Override public net.minecraft.world.level.block.state.BlockState getBlockState(BlockPos at){data.read("state "+at.toShortString());return states.getOrDefault(at,air);}
        @Override public net.minecraft.client.multiplayer.ClientChunkCache getChunkSource(){data.read("chunkSource");return chunks;}
    }
    private static final class FakeChunks extends net.minecraft.client.multiplayer.ClientChunkCache {
        World data;
        private FakeChunks(){super(null,0);}
        @Override public net.minecraft.world.level.chunk.LevelChunk getChunk(int x,int z,boolean load){data.read("chunk "+x+" "+z+" "+load);return null;}
    }
    private static final class FakeManager extends net.minecraft.client.resources.model.ModelManager {
        World data;net.minecraft.client.renderer.block.BlockStateModelSet models;
        private FakeManager(){super(null,null,null);}
        @Override public net.minecraft.client.renderer.block.BlockStateModelSet getBlockStateModelSet(){data.read("modelSet");return models;}
    }
    // the last scene's fakes, kept by the caches of both sides (they hold its whole journal), are let go of
    private void forget() throws Exception {
        ((Map<?,?>)field(OldRenderedMesh.class,"REACH_OF").get(null)).clear();
        ((Map<?,?>)field(ModelTris.class,"REACH_OF").get(null)).clear();
        ((Map<?,?>)field(OldRenderedMesh.class,"SPRITES").get(null)).clear();
        ((MeshTextures<?,?,?>)field(RenderedMesh.class,"TEXTURES").get(null)).sprites().clear();
        ((Map<?,?>)field(OldRenderedMesh.class,"SPRITE_WINDOWS").get(null)).clear();
        ((Map<?,?>)field(SpriteWindows.class,"cache").get(field(RenderedMesh.class,"SPRITE_WINDOWS").get(null))).clear();
        closePixels();
    }
    @Override protected List<ModelTriangle> models(boolean old,World world,ModelTris.Box box,ModelTris.Box cell,boolean[] reaches,Set<ModelTriangle> plain) {
        Object previous=null;Field instance=null;
        try {
            if(old)forget();
            instance=field(net.minecraft.client.Minecraft.class,"instance");previous=instance.get(null);
            var mc=allocate(net.minecraft.client.Minecraft.class);var manager=allocate(FakeManager.class);manager.data=world;
            field(net.minecraft.client.Minecraft.class,"modelManager").set(mc,manager);instance.set(null,mc);
            var level=allocate(FakeLevel.class);level.data=world;level.states=new HashMap<>();
            var chunks=allocate(FakeChunks.class);chunks.data=world;level.chunks=chunks;
            // NeoForge's shouldRenderFace asks the state's block
            var owner=field(net.minecraft.world.level.block.state.StateHolder.class,"owner");
            var air=allocate(FakeState.class);air.data=world.air;air.world=world;level.air=air;owner.set(air,net.minecraft.world.level.block.Blocks.STONE);
            Map<net.minecraft.world.level.block.state.BlockState,net.minecraft.client.renderer.block.dispatch.BlockStateModel> models=new IdentityHashMap<>();
            for(var entry:world.states.entrySet()){
                State data=entry.getValue();var state=allocate(FakeState.class);state.data=data;state.world=world;owner.set(state,net.minecraft.world.level.block.Blocks.STONE);
                Pos pos=entry.getKey();level.states.put(new BlockPos(pos.x(),pos.y(),pos.z()),state);
                List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> parts=new ArrayList<>();
                for(var source:data.parts()){
                    List<net.minecraft.client.resources.model.geometry.BakedQuad> quads=new ArrayList<>();
                    for(Quad q:source){
                        Sprite spriteData=new Sprite(new Random(42),1){@Override void read(String value){world.read("sprite "+value);}};
                        Arrays.fill(spriteData.argb,q.window()?0:0xff123456);
                        TextureAtlasSprite sp=sprite(spriteData);
                        var p=q.p();var uv=q.uv();
                        quads.add(new net.minecraft.client.resources.model.geometry.BakedQuad(
                                new org.joml.Vector3f(p[0],p[1],p[2]),new org.joml.Vector3f(p[3],p[4],p[5]),
                                new org.joml.Vector3f(p[6],p[7],p[8]),new org.joml.Vector3f(p[9],p[10],p[11]),
                                net.minecraft.client.model.geom.builders.UVPair.pack(uv[0],uv[1]),net.minecraft.client.model.geom.builders.UVPair.pack(uv[2],uv[3]),
                                net.minecraft.client.model.geom.builders.UVPair.pack(uv[4],uv[5]),net.minecraft.client.model.geom.builders.UVPair.pack(uv[6],uv[7]),
                                net.minecraft.core.Direction.UP,new net.minecraft.client.resources.model.geometry.BakedQuad.MaterialInfo(sp,null,null,0,false,0)));
                    }
                    parts.add(new net.minecraft.client.renderer.block.dispatch.BlockStateModelPart(){
                        public List<net.minecraft.client.resources.model.geometry.BakedQuad> getQuads(net.minecraft.core.Direction direction){world.read("quads "+direction);return direction==null||direction==net.minecraft.core.Direction.UP?quads:List.of();}
                        public boolean useAmbientOcclusion(){return true;}
                        public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial(){return null;}
                        public int materialFlags(){return 0;}
                    });
                }
                models.put(state,new net.minecraft.client.renderer.block.dispatch.BlockStateModel(){
                    public void collectParts(net.minecraft.util.RandomSource random,List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> out){world.read("collect "+random.nextLong());out.addAll(parts);}
                    public net.minecraft.client.resources.model.sprite.Material.Baked particleMaterial(){return null;}
                    public int materialFlags(){return 0;}
                });
            }
            manager.models=new net.minecraft.client.renderer.block.BlockStateModelSet(models,null);
            var b=new net.minecraft.world.phys.AABB(box.minX,box.minY,box.minZ,box.maxX,box.maxY,box.maxZ);
            var c=new net.minecraft.world.phys.AABB(cell.minX,cell.minY,cell.minZ,cell.maxX,cell.maxY,cell.maxZ);
            List<? extends MeshTri> drawn;Set<?> rawPlain;
            if(old){Set<OldRenderedMesh.Tri> set=new LinkedHashSet<>();drawn=OldRenderedMesh.models(level,b,BlockPos.ZERO,c,reaches,set);rawPlain=set;}
            else{Set<RenderedMesh.Tri> set=new LinkedHashSet<>();drawn=RenderedMesh.models(level,b,BlockPos.ZERO,c,reaches,set);rawPlain=set;}
            List<ModelTriangle> out=new ArrayList<>();
            for(MeshTri t:drawn){
                BlockPos p=old?((OldRenderedMesh.Tri)t).block():((RenderedMesh.Tri)t).block();
                ModelTriangle made=new ModelTriangle(t.p(),t.uv(),t.tex(),t.oneSided(),new Pos(p.getX(),p.getY(),p.getZ()));
                out.add(made);if(rawPlain.contains(t))plain.add(made);
            }
            return out;
        }catch(Exception e){throw new AssertionError(e);}
        finally{if(instance!=null)try{instance.set(null,previous);}catch(Exception e){throw new AssertionError(e);}}
    }
    @Test void facadeKeepsIdentityAndActualWindowType() throws Exception {
        assertEquals(Object.class,TextureAtlasSprite.class.getMethod("equals",Object.class).getDeclaringClass());
        assertEquals(Object.class,RenderedMesh.Window.class.getMethod("equals",Object.class).getDeclaringClass());
        assertEquals(Object.class,RenderedMesh.Image.class.getMethod("equals",Object.class).getDeclaringClass());
        assertEquals(RenderedMesh.Window.class,RenderedMesh.Image.class.getDeclaredField("window").getType());
        try {
            MachineGlass.use(List.of());var image=new RenderedMesh.Image(1,1,new int[]{0},"hbm:textures/test.png");
            assertInstanceOf(RenderedMesh.Window.class,image.window);assertInstanceOf(MeshPixels.Window.class,image.window);
        } finally {MachineGlass.use(null);}
    }
}
