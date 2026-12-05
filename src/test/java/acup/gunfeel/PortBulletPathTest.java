package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.*;

// The shared journal contract plus the unabstracted c6ab042 oracle, on the actual game's types.
class PortBulletPathTest extends BulletPathContract {
    private static final sun.misc.Unsafe UNSAFE=unsafe();
    private static sun.misc.Unsafe unsafe(){
        try{var f=sun.misc.Unsafe.class.getDeclaredField("theUnsafe");f.setAccessible(true);return (sun.misc.Unsafe)f.get(null);}
        catch(Exception e){throw new AssertionError(e);}
    }
    static Block[] owners;
    @org.junit.jupiter.api.io.TempDir static java.nio.file.Path configDir;
    private static final Map<Object,Map<Field,Object>> paths=new IdentityHashMap<>();
    private final Map<Field,Object> saved=new LinkedHashMap<>();

    @BeforeAll static void bootstrap() throws Exception {
        Class<?> type=Class.forName("net.neoforged.fml.loading.FMLLoader");
        var currentField=type.getDeclaredField("current");currentField.setAccessible(true);
        @SuppressWarnings("unchecked") var current=(java.util.concurrent.atomic.AtomicReference<Object>)currentField.get(null);
        Object previous=current.get(),loader=UNSAFE.allocateInstance(type);
        field(type,"production").setBoolean(loader,true);
        Method of=Arrays.stream(net.neoforged.fml.loading.LoadingModList.class.getMethods())
                .filter(m->m.getName().equals("of")&&Modifier.isStatic(m.getModifiers())).findFirst().orElseThrow();
        Object[] args=new Object[of.getParameterCount()];
        Arrays.fill(args,List.of());args[args.length-1]=Map.of();
        field(type,"loadingModList").set(loader,of.invoke(null,args));
        current.set(loader);
        try{net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();}
        finally{current.set(previous);}
        for(Object path:net.neoforged.fml.loading.FMLPaths.class.getEnumConstants()){
            Map<Field,Object> fields=new LinkedHashMap<>();
            for(Field f:path.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())&&f.getType()==java.nio.file.Path.class){
                f.setAccessible(true);fields.put(f,f.get(path));f.set(path,configDir);
            }
            paths.put(path,fields);
        }
        assertEquals(configDir,GameDirs.get().config());
        owners=new Block[]{Blocks.STONE,Blocks.DIRT,Blocks.GLASS,Blocks.TINTED_GLASS,Blocks.IRON_BARS,
                Blocks.OAK_FENCE,Blocks.OAK_FENCE_GATE,Blocks.BAMBOO_FENCE,Blocks.COBBLESTONE_WALL,
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.Identifier.parse("minecraft:copper_grate")).orElse(Blocks.STONE)};
    }
    @AfterAll static void restoreDirs() throws Exception {
        for(var entry:paths.entrySet())for(var f:entry.getValue().entrySet())f.getKey().set(entry.getKey(),f.getValue());
        paths.clear();
    }
    private static Field field(Class<?> type,String name) throws Exception {
        for(Class<?> c=type;c!=null;c=c.getSuperclass())try{Field f=c.getDeclaredField(name);f.setAccessible(true);return f;}catch(NoSuchFieldException ignored){}
        throw new NoSuchFieldException(name);
    }
    private static <T> T allocate(Class<T> type) {
        try{return type.cast(UNSAFE.allocateInstance(type));}catch(Exception e){throw new AssertionError(e);}
    }

    private void remember(Field f) throws Exception { if(!saved.containsKey(f))saved.put(f,f.get(null)); }
    private void table(Map<String,long[]> shapes) throws Exception {
        for(String n:List.of("local","remote","loaded"))remember(field(ShapeTable.class,n));
        field(ShapeTable.class,"local").set(null,shapes);
        field(ShapeTable.class,"remote").set(null,null);
        field(ShapeTable.class,"loaded").setBoolean(null,true);
    }
    private void forget() throws Exception {
        ((Map<?,?>)field(OldPassableClip.class,"SHAPE_OF").get(null)).clear();
        ((Map<?,?>)field(OldStructures.class,"WORLD").get(null)).clear();
        Object shapes=field(PassableClip.class,"SHAPES").get(null);
        ((Map<?,?>)field(BulletShapes.class,"SHAPE_OF").get(shapes)).clear();
        Structures.clear();
    }
    @AfterEach void restore() throws Exception {
        forget();
        for(var e:saved.entrySet())e.getKey().set(null,e.getValue());
        saved.clear();
    }

    static final class FakeState extends BlockState {
        State data;Scene journal;
        private FakeState(){super(null,new net.minecraft.world.level.block.state.properties.Property<?>[0],new Comparable<?>[0]);}
        @Override public boolean isAir(){journal.read("air");return data.empty;}
        @Override public VoxelShape getCollisionShape(BlockGetter level,BlockPos p){journal.read("collision "+p.toShortString());return data.empty?Shapes.empty():Shapes.block();}
        @Override public VoxelShape getShape(BlockGetter level,BlockPos p){journal.read("outline "+p.toShortString());return data.empty?Shapes.empty():Shapes.block();}
        @Override public VoxelShape getInteractionShape(BlockGetter level,BlockPos p){journal.read("interaction "+p.toShortString());return Shapes.empty();}
        @Override public boolean isCollisionShapeFullBlock(BlockGetter level,BlockPos p){journal.read("full");return data.full;}
        @Override public VoxelShape getFaceOcclusionShape(Direction f){journal.read("occlusion "+f);return data.hidden?Shapes.block():Shapes.empty();}
        @Override public boolean skipRendering(BlockState other,Direction f){journal.read("skip "+f);return false;}
    }
    static final class FakeLevel extends net.minecraft.client.multiplayer.ClientLevel {
        Scene data;Map<BlockPos,FakeState> states;FakeState air;
        private FakeLevel(){super(null,null,null,null,0,0,null,false,0,0);}
        @Override public BlockState getBlockState(BlockPos p){data.read("state "+p.toShortString());return states.getOrDefault(p,air);}
        @Override public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos p){data.read("entity "+p.toShortString());return null;}
    }
    private FakeState state(Scene w,State data,Block owner) throws Exception {
        FakeState s=allocate(FakeState.class);
        // Copy the real state's property arrays and NeoForge owner, including inherited cached state.
        BlockState base=owner.defaultBlockState();
        for(Class<?> c=BlockState.class;c!=Object.class;c=c.getSuperclass())for(Field f:c.getDeclaredFields()){
            if(Modifier.isStatic(f.getModifiers()))continue;
            f.setAccessible(true);f.set(s,f.get(base));
        }
        s.data=data;s.journal=w;
        assertSame(owner,field(net.minecraft.world.level.block.state.StateHolder.class,"owner").get(s));
        return s;
    }
    private FakeLevel level(Scene w) throws Exception {
        forget();
        FakeLevel l=allocate(FakeLevel.class);l.data=w;l.states=new HashMap<>();l.air=state(w,w.air,Blocks.AIR);
        Map<String,long[]> shapes=new HashMap<>();int i=0;
        for(var e:new TreeMap<Pos,State>(Comparator.comparingInt(Pos::x).thenComparingInt(Pos::y).thenComparingInt(Pos::z)){{putAll(w.states);}}.entrySet()){
            State data=e.getValue();FakeState s=state(w,data,owners[i++%owners.length]);Pos p=e.getKey();l.states.put(new BlockPos(p.x(),p.y(),p.z()),s);
            if(data.vox!=null)shapes.put(PassableClip.key(s),Arrays.copyOf(data.vox,65));
        }
        table(shapes);
        return l;
    }
    static Vec3 v(Point p){return new Vec3(p.x(),p.y(),p.z());}
    static Hit h(BlockHitResult h){
        var at=h.getLocation();var p=h.getBlockPos();
        return new Hit(new Point(at.x,at.y,at.z),FACES[h.getDirection().ordinal()],new Pos(p.getX(),p.getY(),p.getZ()),h.isInside(),
                h instanceof ModelSurface.GlassHit,h.getType()==net.minecraft.world.phys.HitResult.Type.MISS?Type.MISS:Type.BLOCK);
    }
    @Override protected Hit bullet(boolean old,Scene w,Point from,Point to,boolean passed){
        try {
            FakeLevel l=level(w);
            java.util.function.Consumer<BlockHitResult> told=x->w.read("passed "+point(h(x).at));
            BlockHitResult hit=old?(passed?OldPassableClip.clip(l,v(from),v(to),told):OldPassableClip.clip(l,v(from),v(to))):
                    (passed?PassableClip.clip(l,v(from),v(to),told):PassableClip.clip(l,v(from),v(to)));
            return h(hit);
        }catch(Exception e){throw new AssertionError(e);}
    }
    @Override protected Hit exit(boolean old,Scene w,Hit in,Point dir){
        try {
            FakeLevel l=level(w);
            BlockHitResult hit=new BlockHitResult(v(in.at),Direction.values()[in.face.ordinal()],new BlockPos(in.pos.x(),in.pos.y(),in.pos.z()),in.inside);
            if(in.glass){
                var glass=allocate(ModelSurface.GlassHit.class);
                for(Class<?> c=BlockHitResult.class;c!=Object.class;c=c.getSuperclass())for(Field f:c.getDeclaredFields()){
                    if(Modifier.isStatic(f.getModifiers()))continue;
                    f.setAccessible(true);f.set(glass,f.get(hit));
                }
                hit=glass;
            }
            BlockHitResult out=old?OldPassableClip.exit(l,hit,v(dir)):PassableClip.exit(l,hit,v(dir));
            return out==null?null:h(out);
        }catch(Exception e){throw new AssertionError(e);}
    }
    @Test public void literalLaserShortPathAndStructures() throws Exception {
        for(int i=0;i<SCENES;i++){
            Scene a=scene(LASER_SEED,i),b=scene(LASER_SEED,i);Point from=new Point(-1,0.5,0.5),to=new Point(25,0.5,0.5);
            FakeLevel la=level(a);BlockHitResult old=OldBeamLasers.clip(la,null,v(from),v(to));
            FakeLevel lb=level(b);BlockHitResult now=BeamLasers.clip(lb,null,v(from),v(to));
            same(h(old),h(now));assertEquals(a.journal,b.journal,"literal laser scene "+i);
            a.journal.clear();b.journal.clear();
            BlockPos p=BlockPos.ZERO;BlockState sa=la.getBlockState(p),sb=lb.getBlockState(p);
            assertArrayEquals(OldStructures.cells(la,p,sa),Structures.cells(lb,p,sb));
            assertNull(OldStructures.solid(la,p,sa,v(from),v(to)));assertNull(Structures.solid(lb,p,sb,v(from),v(to)));
            assertEquals(a.journal,b.journal,"literal structures scene "+i);
        }
    }
    @Test public void literalBeamPathWaterAndIdentity() throws Exception {
        Field before=field(OldBeamServer.Path.class,"steps"),after=field(BeamServer.Path.class,"steps");
        for(int i=0;i<SCENES;i++){
            Random r=new Random(BEAM_SEED+i);Vec3 from=new Vec3(r.nextDouble(),r.nextDouble(),r.nextDouble());float damage=r.nextFloat()*100;
            BeamWater water=BeamWater.of(List.of(new double[]{1,3,1},new double[]{4,9,0.15}),new BeamWater.Settings(i%3!=0,0.05+r.nextDouble()*4,0.001+r.nextDouble()*0.98));
            var old=new OldBeamServer.Path(from,damage,water);var now=new BeamServer.Path(from,damage,water);
            @SuppressWarnings("unchecked") List<double[]> os=(List<double[]>)before.get(old);
            @SuppressWarnings("unchecked") List<double[]> ns=(List<double[]>)after.get(now);
            for(int j=0;j<20;j++){double[] s={j*0.5,r.nextFloat()*100};os.add(s);ns.add(s.clone());}
            for(double d:new double[]{0,0.5,1,2,4,8,20})assertEquals(Float.floatToRawIntBits(old.at(d)),Float.floatToRawIntBits(now.at(d)));
            Vec3 at=new Vec3(3,4,5);assertEquals(Float.floatToRawIntBits(old.at(at)),Float.floatToRawIntBits(now.at(at)));
            BlockHitResult hit=new BlockHitResult(at,Direction.UP,BlockPos.ZERO,false);old.gone=hit;now.gone=hit;
            assertTrue(old.gone(hit));assertTrue(now.gone(hit));assertFalse(now.gone(new BlockHitResult(at,Direction.UP,BlockPos.ZERO,false)));
        }
    }
    @Test public void originalMonitorsAndFieldsRemain() throws Exception {
        for(String name:List.of("putShapes","useRemoteShapes","masks")){
            Method m=Arrays.stream(PassableClip.class.getDeclaredMethods()).filter(x->x.getName().equals(name)).findFirst().orElseThrow();
            assertTrue(Modifier.isStatic(m.getModifiers()));assertTrue(Modifier.isSynchronized(m.getModifiers()));
        }
        assertEquals(String[][].class,field(BeamLasers.class,"FIELDS").getType());
        assertEquals(float.class,field(BeamServer.Path.class,"damage").getType());
    }
}
