package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

/** Общий контракт двух модулей. Эталон ниже перенесён из c6ab042, входы игры заменены фактами. */
public abstract class TerrainMapContract {
    static final int SCENES = 2000;
    static Context context;
    static final String[] MATERIALS = {"NONE", "GLASS", "SOFT", "WOOD", "TOUGH_GLASS", "SOIL", "STONE", "METAL",
            "MACHINE", "REINFORCED_GLASS", "CONCRETE", "STEEL", "LAMINATE", "UNBREAKABLE"};
    static final double[] EDGES = {Math.nextDown(.2), .2, Math.nextUp(.2), Math.nextDown(.5), .5, Math.nextUp(.5),
            Math.nextDown(1.), 1., Math.nextUp(1.), Math.nextDown(.6), .6, Math.nextUp(.6), Math.nextDown(.3), .3, Math.nextUp(.3)};
    static void read(String s) { context.log.add(s); }
    static void bits(double a, double b) { assertEquals(Double.doubleToRawLongBits(a), Double.doubleToRawLongBits(b)); }
    static final class Context {
        final List<String> log = new ArrayList<>();
        int generation;
    }
    static class Block { }
    static class BlockFluidFiniteBase extends Block { }
    static class Corium extends BlockFluidFiniteBase { }
    static class DoorDecor extends Block { }
    static class TallGrassBlock extends Block { }
    static class DoublePlantBlock extends Block { }
    static class BushBlock extends Block { }
    static class DryVegetationBlock extends Block { }
    static final class BlockTags {
        static final String LEAVES="leaves", DOORS="doors", FENCE_GATES="gates", TRAPDOORS="hatches", CLIMBABLE="climb";
    }
    static final class FluidTags { static final String WATER="water"; }
    static final class BlockStateProperties { static final String OPEN="OPEN"; }
    static final class Direction { enum Axis { Y } }
    static final class EmptyBlockGetter { static final Object INSTANCE=new Object(); }
    static final class FluidState {
        final int kind;
        FluidState(int kind) { this.kind=kind; }
        boolean isEmpty() { read("fluid.empty "+kind); return kind==0; }
        boolean is(String tag) { read("fluid.tag "+kind+" "+tag); return kind==1; }
    }
    static final class AABB {
        final double minX,minY,minZ,maxX,maxY,maxZ;
        AABB(double x,double y,double z,double xx,double yy,double zz) { minX=x;minY=y;minZ=z;maxX=xx;maxY=yy;maxZ=zz; }
        double getXsize() { return maxX-minX; }
        double getYsize() { return maxY-minY; }
        double getZsize() { return maxZ-minZ; }
    }
    static final class VoxelShape {
        final String name;
        final List<AABB> boxes;
        final double top;
        VoxelShape(String name,List<AABB> boxes,double top) { this.name=name;this.boxes=boxes;this.top=top; }
        boolean isEmpty() { read(name+".empty");return boxes.isEmpty(); }
        double max(Direction.Axis axis) { read(name+".top "+Long.toHexString(Double.doubleToRawLongBits(top)));return top; }
        List<AABB> toAabbs() {
            read(name+".boxes");
            for(AABB b:boxes) read("box "+Long.toHexString(Double.doubleToRawLongBits(b.minX))+" "+Long.toHexString(Double.doubleToRawLongBits(b.minY))
                    +" "+Long.toHexString(Double.doubleToRawLongBits(b.minZ))+" "+Long.toHexString(Double.doubleToRawLongBits(b.maxX))
                    +" "+Long.toHexString(Double.doubleToRawLongBits(b.maxY))+" "+Long.toHexString(Double.doubleToRawLongBits(b.maxZ)));
            return boxes;
        }
    }
    enum Material {
        NONE,GLASS,SOFT,WOOD,TOUGH_GLASS,SOIL,STONE,METAL,MACHINE,REINFORCED_GLASS,CONCRETE,STEEL,LAMINATE,UNBREAKABLE;
        boolean glass() { return acup.gunfeel.Materials.Material.valueOf(name()).glass(); }
    }
    record MaterialRule(Material material) { }
    static final class BlockState {
        final int id;
        final Block block;
        final FluidState fluid;
        final Set<String> tags;
        final boolean hasOpen,open,through,occlude,hand,throwsShape,throwsLook;
        final VoxelShape collision,look;
        final Material material;
        BlockState(int id,Block block,FluidState fluid,Set<String> tags,boolean hasOpen,boolean open,boolean through,
                boolean occlude,boolean hand,boolean throwsShape,boolean throwsLook,VoxelShape collision,VoxelShape look,Material material) {
            this.id=id;this.block=block;this.fluid=fluid;this.tags=tags;this.hasOpen=hasOpen;this.open=open;this.through=through;
            this.occlude=occlude;this.hand=hand;this.throwsShape=throwsShape;this.throwsLook=throwsLook;
            this.collision=collision;this.look=look;this.material=material;
        }
        FluidState getFluidState() { read(id+".fluid");return fluid; }
        Block getBlock() { read(id+".block");return block; }
        boolean is(String tag) { read(id+".tag "+tag);return tags.contains(tag); }
        boolean hasProperty(String property) { read(id+".has "+property);return hasOpen; }
        boolean getValue(String property) { read(id+".get "+property);return open; }
        boolean canOcclude() { read(id+".occlude");return occlude; }
        VoxelShape getCollisionShape(Object getter,BlockPos pos) {
            read(id+".collision");if(throwsShape)throw new IllegalStateException();return collision;
        }
        VoxelShape getShape(Object getter,BlockPos pos) {
            read(id+".look");if(throwsLook)throw new IllegalStateException();return look;
        }
        @Override public boolean equals(Object other) { return other instanceof BlockState s&&s.id==id; }
        @Override public int hashCode() { return id; }
    }
    static final class BulletRules {
        static int generation() { read("generation "+context.generation);return context.generation; }
        static boolean through(BlockState s) { read(s.id+".through");return s.through; }
        static MaterialRule material(BlockState s) { read(s.id+".material");return new MaterialRule(s.material); }
    }
    static final class BlockStates {
        static int number(BlockState s) { read(s.id+".number");return s.id; }
    }
    static final class AiDoors {
        static boolean byHand(BlockState s) { read(s.id+".hand");return s.hand; }
    }
    static final class BlockClasses {
        static byte of(BlockState s) { read(s.id+".voxel");return (byte)s.id; }
        static int live(BlockState s) { read(s.id+".live");return s.id&1023; }
    }
    static final class AiBlockKinds {
        static void refresh() { read("refresh"); }
        static byte of(BlockState s) { read(s.id+".kind");return (byte)(s.id&3); }
    }
    static class BlockPos {
        static final BlockPos ZERO=new BlockPos();
        int x,y,z;
        static final class MutableBlockPos extends BlockPos {
            MutableBlockPos() { read("cursor"); }
            void set(int x,int y,int z) { read("set "+x+" "+y+" "+z);this.x=x;this.y=y;this.z=z; }
            void setY(int y) { read("setY "+y);this.y=y; }
        }
    }
    static final class Heightmap {
        enum Types { MOTION_BLOCKING_NO_LEAVES,MOTION_BLOCKING,OCEAN_FLOOR }
        final Types type;
        final int[] heights=new int[256];
        Heightmap(Types type) { this.type=type; }
        int getFirstAvailable(int x,int z) { read("height "+type+" "+x+" "+z);return heights[z<<4|x]; }
        static void primeHeightmaps(LevelChunk c,EnumSet<Types> kinds) { read("prime "+kinds);c.primed.addAll(kinds); }
    }
    static final class LevelChunkSection {
        final BlockState[] states=new BlockState[4096];
        boolean air;
        boolean hasOnlyAir() { read("air "+air);return air; }
        BlockState getBlockState(int x,int y,int z) { read("state "+x+" "+y+" "+z);return states[y<<8|z<<4|x]; }
    }
    static final class LevelChunk {
        final EnumMap<Heightmap.Types,Heightmap> maps=new EnumMap<>(Heightmap.Types.class);
        final EnumSet<Heightmap.Types> primed=EnumSet.noneOf(Heightmap.Types.class);
        final LevelChunkSection section=new LevelChunkSection();
        final int[] depths=new int[256],bottomLeaves=new int[256];
        final FluidState empty=new FluidState(0),water=new FluidState(1),other=new FluidState(2);
        final BlockState leaf=simple(1024,Set.of(BlockTags.LEAVES)),plain=simple(1025,Set.of());
        LevelChunk() { for(var t:Heightmap.Types.values())maps.put(t,new Heightmap(t)); }
        boolean hasPrimedHeightmap(Heightmap.Types t) { read("primed "+t);return primed.contains(t); }
        Heightmap getOrCreateHeightmapUnprimed(Heightmap.Types t) { read("map "+t);return maps.get(t); }
        int getSectionIndexFromSectionY(int y) { read("sectionY "+y);return y; }
        int getSectionIndex(int y) { read("sectionIndex "+y);return y>>4; }
        LevelChunkSection getSection(int index) { read("section "+index);return section; }
        FluidState getFluidState(BlockPos at) {
            read("fluidAt "+at.x+" "+at.y+" "+at.z);
            int i=(at.z&15)<<4|(at.x&15),top=maps.get(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES).heights[i]-1;
            return depths[i]<0?other:at.y<=top&&at.y>top-depths[i]?water:empty;
        }
        BlockState getBlockState(BlockPos at) {
            read("blockAt "+at.x+" "+at.y+" "+at.z);
            int i=(at.z&15)<<4|(at.x&15);
            return at.y>=bottomLeaves[i]?leaf:plain;
        }
    }
    static final class ServerLevel {
        final LevelChunk chunk=new LevelChunk();
        LevelChunk alternate;
        int min=-64,max=319;
        boolean missing;
        ServerLevel getChunkSource() { read("chunkSource");return this; }
        LevelChunk getChunkNow(int x,int z) { read("chunkNow "+x+" "+z);return missing?null:alternate!=null&&((x^z)&1)!=0?alternate:chunk; }
        int getMinY() { read("minY");return min; }
        int getMaxY() { read("maxY");return max; }
    }
    static BlockState simple(int id,Set<String> tags) {
        var shape=new VoxelShape("empty",List.of(),0);
        return new BlockState(id,new Block(),new FluidState(0),tags,false,false,false,false,false,false,false,shape,shape,Material.NONE);
    }
    static final class ClassesStaff implements BlockClassesBase.Staff<BlockState> {
        List<AABB> boxes;
        public int generation(){return BulletRules.generation();}
        public int number(BlockState s){return BlockStates.number(s);}
        public Object fluid(BlockState s){return s.getFluidState();}
        public boolean fluidEmpty(Object f){return ((FluidState)f).isEmpty();}
        public boolean water(Object f){return ((FluidState)f).is(FluidTags.WATER);}
        public boolean finite(BlockState s){return BlockClassesBase.finiteFluid(s.getBlock().getClass(),Block.class);}
        public boolean door(BlockState s){return s.is(BlockTags.DOORS)||s.is(BlockTags.FENCE_GATES)||s.is(BlockTags.TRAPDOORS)||s.getBlock().getClass().getSimpleName().contains("Door");}
        public boolean climb(BlockState s){return s.is(BlockTags.CLIMBABLE);}
        public Object collision(BlockState s){return s.getCollisionShape(EmptyBlockGetter.INSTANCE,BlockPos.ZERO);}
        public boolean empty(Object s){return ((VoxelShape)s).isEmpty();}
        public double top(Object s){return ((VoxelShape)s).max(Direction.Axis.Y);}
        public Object look(BlockState s){return s.getShape(EmptyBlockGetter.INSTANCE,BlockPos.ZERO);}
        public int boxes(Object s){boxes=((VoxelShape)s).toAabbs();return boxes.size();}
        public void box(int i,double[] out){var b=boxes.get(i);out[0]=b.minX;out[1]=b.minY;out[2]=b.minZ;out[3]=b.maxX;out[4]=b.maxY;out[5]=b.maxZ;}
        public boolean hasOpen(BlockState s){return s.hasProperty(BlockStateProperties.OPEN);}
        public boolean open(BlockState s){return s.getValue(BlockStateProperties.OPEN);}
        public boolean through(BlockState s){return BulletRules.through(s);}
        public acup.gunfeel.Materials.Material material(BlockState s){return acup.gunfeel.Materials.Material.valueOf(BulletRules.material(s).material().name());}
        public boolean canOcclude(BlockState s){return s.canOcclude();}
        public boolean leaves(BlockState s){return s.is(BlockTags.LEAVES);}
        public boolean grass(BlockState s){Block b=s.getBlock();return b instanceof TallGrassBlock||b instanceof DoublePlantBlock||b instanceof BushBlock||b instanceof DryVegetationBlock;}
        public boolean byHand(BlockState s){return AiDoors.byHand(s);}
    }
    static final TacticalSnapshots.Section<BlockState> SNAPSHOTS=new TacticalSnapshots.Section<>() {
        public boolean hasOnlyAir(Object s){return ((LevelChunkSection)s).hasOnlyAir();}
        public void refresh(){AiBlockKinds.refresh();}
        public BlockState state(Object s,int x,int y,int z){return ((LevelChunkSection)s).getBlockState(x,y,z);}
        public byte voxel(BlockState s){return BlockClasses.of(s);}
        public byte kind(BlockState s){return AiBlockKinds.of(s);}
    };
    static final TerrainColumns.Staff COLUMNS=new TerrainColumns.Staff() {
        public int height(Object m,int x,int z){return ((Heightmap)m).getFirstAvailable(x,z);}
        public void set(Object a,int x,int y,int z){((BlockPos.MutableBlockPos)a).set(x,y,z);}
        public void setY(Object a,int y){((BlockPos.MutableBlockPos)a).setY(y);}
        public Object fluid(Object c,Object a){return ((LevelChunk)c).getFluidState((BlockPos)a);}
        public boolean empty(Object f){return ((FluidState)f).isEmpty();}
        public boolean water(Object f){return ((FluidState)f).is(FluidTags.WATER);}
        public boolean leaves(Object c,Object a){return ((LevelChunk)c).getBlockState((BlockPos)a).is(BlockTags.LEAVES);}
    };
    static final class LiveStaff implements LiveVoxelsBase.Staff {
        final ServerLevel level;
        LiveStaff(ServerLevel l){level=l;}
        public Object chunk(int x,int z){return level.getChunkSource().getChunkNow(x,z);}
        public Object section(Object c,int y){LevelChunk chunk=(LevelChunk)c;return chunk.getSection(chunk.getSectionIndex(y));}
        public boolean hasOnlyAir(Object s){return ((LevelChunkSection)s).hasOnlyAir();}
        public int live(Object s,int x,int y,int z){return BlockClasses.live(((LevelChunkSection)s).getBlockState(x,y,z));}
    }

    static final class LiveSelf extends LiveVoxelsBase implements LiveVoxelsBase.Staff {
        final ServerLevel level;
        LiveSelf(ServerLevel level) { super(level.getMinY(),level.getMaxY());this.level=level; }
        public Object chunk(int x,int z){return level.getChunkSource().getChunkNow(x,z);}
        public Object section(Object c,int y){LevelChunk chunk=(LevelChunk)c;return chunk.getSection(chunk.getSectionIndex(y));}
        public boolean hasOnlyAir(Object s){return ((LevelChunkSection)s).hasOnlyAir();}
        public int live(Object s,int x,int y,int z){return BlockClasses.live(((LevelChunkSection)s).getBlockState(x,y,z));}
    }

    static BlockState randomState(Random r,int scene,int index) {
        int[] ids={0,1,1023,1024,5003,5004,20031,20032,20033,45001,45002,45003,45004,45005};
        Block[] blocks={new Block(),new Corium(),new DoorDecor(),new TallGrassBlock(),new DoublePlantBlock(),new BushBlock(),new DryVegetationBlock()};
        Set<String> tags=new HashSet<>();
        if(r.nextBoolean())tags.add(BlockTags.LEAVES);
        if(r.nextBoolean())tags.add(BlockTags.CLIMBABLE);
        switch((scene+index)%5){case 0->tags.add(BlockTags.DOORS);case 1->tags.add(BlockTags.FENCE_GATES);case 2->tags.add(BlockTags.TRAPDOORS);default->{}}
        double top=EDGES[(scene+index)%EDGES.length];
        var collision=new ArrayList<AABB>();var look=new ArrayList<AABB>();
        if((scene+index)%11!=0) {
            // Отдельные границы объёма, площади лица и толщины, затем несколько коробок в исходном порядке.
            double width=EDGES[(scene/3+index)%EDGES.length];
            collision.add(new AABB(0,0,0,1,top,(scene+index)%3==0?EDGES[(scene+index)%EDGES.length]:1));
            look.add(new AABB(0,0,0,width,1,EDGES[(scene/7+index)%EDGES.length]));
            if(scene%7==0) {
                collision.add(new AABB(-.25,-.5,.125,r.nextDouble(),r.nextDouble()+.25,r.nextDouble()+.25));
                look.add(new AABB(-.25,-.5,.125,r.nextDouble(),r.nextDouble()+1,r.nextDouble()+.25));
            }
        }
        return new BlockState(ids[index],blocks[(scene+index)%blocks.length],new FluidState((scene+index)%3),tags,
                r.nextBoolean(),r.nextBoolean(),r.nextBoolean(),r.nextBoolean(),r.nextBoolean(),
                (scene+index)%17==0,(scene+index)%13==0,new VoxelShape("collision",collision,top),
                new VoxelShape("look",look,top),Material.values()[index]);
    }

    protected void resetOldClasses() { OldBlockClasses.values=new int[0];OldBlockClasses.rulesGeneration=Integer.MIN_VALUE; }
    protected int oldClassLive(BlockState s) { return OldBlockClasses.live(s); }
    protected byte oldClassify(BlockState s) { return OldBlockClasses.classify(s); }
    protected String oldDescribe(int v) { return OldBlockClasses.describe(v); }
    protected boolean oldFinite(Class<?> c) { return OldBlockClasses.finiteFluid(c); }
    protected record Copied(SectionSnapshot snapshot,long snapshots) { }
    protected Copied oldCopy(ServerLevel level,long key,int sx,int sy,int sz,int version) {
        var copy=new OldTacticalCopy(level);SectionSnapshot snap=copy.copy(key,sx,sy,sz,version);
        return new Copied(snap,copy.snapshots);
    }
    protected boolean oldRead(ServerLevel level,int cx,int cz,short[] ground,byte[] canopy,byte[] under,byte[] water) {
        return new OldTerrainRead(level).read(cx,cz,ground,canopy,under,water);
    }
    protected VoxelRay.Source oldLiveSource(ServerLevel level) { return new OldLiveVoxels(level); }

    @Test public void classificationCacheAndLazyReadsMatchFrozenCode() {
        Random r=new Random(0x4d310001L);
        try {
            for(int scene=0;scene<SCENES;scene++) {
                context=new Context();
                resetOldClasses();
                BlockState[] states=new BlockState[14];
                for(int i=0;i<states.length;i++)states[i]=randomState(r,scene,i);
                int[] a=new int[84],b=new int[84];
                for(int i=0;i<a.length;i++) {
                    context.generation=i/28;
                    a[i]=oldClassLive(states[i%14]);
                }
                var expected=List.copyOf(context.log);context.log.clear();
                var core=new BlockClassesBase<>(new ClassesStaff());
                for(int i=0;i<b.length;i++) {
                    context.generation=i/28;
                    b[i]=core.live(states[i%14]);
                }
                assertArrayEquals(a,b,"сцена "+scene);assertEquals(expected,context.log,"чтения сцены "+scene);
                // Кеши эталона не переживают сцену и не накапливают состояния при -Xmx512m.
                resetOldClasses();
            }
            for(int v=-256;v<1024;v++)assertEquals(oldDescribe(v),BlockClassesBase.describe(v));
            for(Class<?> c:new Class<?>[]{null,Block.class,BlockFluidFiniteBase.class,Corium.class,DoorDecor.class})
                assertEquals(oldFinite(c),BlockClassesBase.finiteFluid(c,Block.class));
        } finally { resetOldClasses();context=null; }
    }

    // Принудительно проходим все материалы и каждую точную границу без жидкостей, лестниц и through.
    @Test public void exactThresholdsAndEveryMaterialMatch() {
        context=new Context();
        try {
            for(Material material:Material.values())for(double edge:EDGES)for(int axis=0;axis<5;axis++) {
                double x=axis==3?edge:1,z=axis==4?edge:1,h=axis==0?edge:1;
                var shape=new VoxelShape("collision",List.of(new AABB(0,0,0,1,h,axis==1?edge:1)),h);
                var look=new VoxelShape("look",List.of(new AABB(0,0,0,x,axis==2?edge:1,z)),1);
                BlockState state=new BlockState(1,new Block(),new FluidState(0),Set.of(),false,false,false,false,true,false,false,shape,look,material);
                byte a=oldClassify(state);var expected=List.copyOf(context.log);context.log.clear();
                byte b=new BlockClassesBase<>(new ClassesStaff()).classify(state);
                assertEquals(a,b);assertEquals(expected,context.log);context.log.clear();
                BlockState ladder=new BlockState(2,new Block(),new FluidState(0),Set.of(BlockTags.CLIMBABLE),false,false,false,true,false,false,false,shape,look,material);
                a=oldClassify(ladder);expected=List.copyOf(context.log);context.log.clear();
                b=new BlockClassesBase<>(new ClassesStaff()).classify(ladder);
                assertEquals(a,b);assertEquals(expected,context.log);context.log.clear();
            }
        } finally { context=null; }
    }

    static SectionSnapshot copyNew(ServerLevel level,long key,int sy,int version) {
        if(!(level.getChunkSource().getChunkNow(-2,3) instanceof LevelChunk chunk))return null;
        LevelChunkSection section=chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
        return TacticalSnapshots.copy(key,version,section,SNAPSHOTS);
    }
    static void snapshot(SectionSnapshot a,SectionSnapshot b) {
        if(a==null||b==null){assertSame(a,b);return;}
        assertEquals(a.key,b.key);assertEquals(a.version,b.version);assertEquals(a.uniform(),b.uniform());assertEquals(a.allAir(),b.allAir());
        try {
            for(String name:new String[]{"voxels","kinds"}) {
                var field=SectionSnapshot.class.getDeclaredField(name);field.setAccessible(true);
                assertArrayEquals((byte[])field.get(a),(byte[])field.get(b),name);
            }
            var field=SectionSnapshot.class.getDeclaredField("kind");field.setAccessible(true);
            assertEquals(field.getByte(a),field.getByte(b));
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
        for(int i=0;i<4096;i++) {
            assertEquals(a.at(i),b.at(i));assertEquals(a.kind(i&15,i>>8,i>>4&15),b.kind(i&15,i>>8,i>>4&15));
        }
    }
    @Test public void sectionsKeepIdentityPackingAndReadOrder() {
        Random r=new Random(0x4d310002L);
        try {
            for(int scene=0;scene<SCENES;scene++) {
                context=new Context();var level=new ServerLevel();level.missing=scene%17==0;
                level.chunk.section.air=scene%7==0;
                BlockState[] states={simple(0,Set.of()),simple(4,Set.of()),simple(9,Set.of()),simple(14,Set.of()),simple(14,Set.of()),simple(255,Set.of())};
                for(int i=0;i<4096;i++)level.chunk.section.states[i]=states[switch(scene%5){case 0->0;case 1->1;case 2->i&1;case 3->3+(i&1);default->r.nextInt(states.length);}];
                Copied old=oldCopy(level,scene,-2,-4,3,scene+11);
                SectionSnapshot a=old.snapshot();var expected=List.copyOf(context.log);context.log.clear();
                SectionSnapshot b=copyNew(level,scene,-4,scene+11);
                snapshot(a,b);assertEquals(expected,context.log,"чтения секции "+scene);
                assertEquals(level.missing?0:1,old.snapshots());
            }
        } finally { context=null; }
    }
    static boolean readNew(ServerLevel level,int cx,int cz,short[] ground,byte[] canopy,byte[] under,byte[] water) {
        if(!(level.getChunkSource().getChunkNow(cx,cz) instanceof LevelChunk chunk))return false;
        for(Heightmap.Types kind:OldTerrainRead.KINDS)if(!chunk.hasPrimedHeightmap(kind))Heightmap.primeHeightmaps(chunk,EnumSet.of(kind));
        Heightmap noLeaves=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);
        Heightmap all=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING);
        Heightmap bed=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR);
        BlockPos.MutableBlockPos at=new BlockPos.MutableBlockPos();
        TerrainColumns.read(cx,cz,level.getMinY(),chunk,noLeaves,all,bed,at,ground,canopy,under,water,COLUMNS);
        return true;
    }
    @Test public void terrainKeepsDepthCanopyAndEveryCursorRead() {
        Random r=new Random(0x4d310003L);
        int[] depths={0,1,32,33,-1},crowns={0,1,127,128,-1};
        try {
            for(int scene=0;scene<SCENES;scene++) {
                context=new Context();var level=new ServerLevel();level.missing=scene%29==0;
                var chunk=level.chunk;
                for(var type:Heightmap.Types.values())if(r.nextBoolean())chunk.primed.add(type);
                var primed=chunk.primed.clone();
                for(int i=0;i<256;i++) {
                    int over=i%11==0?level.min:i%13==0?level.min+1:r.nextInt(128)-32;
                    chunk.maps.get(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES).heights[i]=over;
                    chunk.maps.get(Heightmap.Types.MOTION_BLOCKING).heights[i]=over+crowns[i%crowns.length];
                    chunk.maps.get(Heightmap.Types.OCEAN_FLOOR).heights[i]=i%7==0?over:over-r.nextInt(40)-1;
                    chunk.depths[i]=depths[i%depths.length];
                    chunk.bottomLeaves[i]=over+(i%9==0?0:r.nextInt(140));
                }
                short[] ga=new short[256],gb=new short[256];
                byte[] ca=new byte[256],cb=new byte[256],ua=new byte[256],ub=new byte[256],wa=new byte[256],wb=new byte[256];
                int cx=-1-r.nextInt(300),cz=r.nextInt(600)-300;
                boolean a=oldRead(level,cx,cz,ga,ca,ua,wa);
                var expected=List.copyOf(context.log);context.log.clear();chunk.primed.clear();chunk.primed.addAll(primed);
                boolean b=readNew(level,cx,cz,gb,cb,ub,wb);
                assertEquals(a,b);assertArrayEquals(ga,gb);assertArrayEquals(ca,cb);assertArrayEquals(ua,ub);assertArrayEquals(wa,wb);
                assertEquals(expected,context.log,"чтения колонок "+scene);
            }
        } finally { context=null; }
    }
    static int[][] positions(Random r) {
        int[][] p=new int[48][3];
        int[] ys={-65,-64,-63,319,320,0,15,16};
        for(int i=0;i<p.length;i++) {
            p[i][0]=i<16?-17+i%3:r.nextInt(257)-128;p[i][1]=ys[i%ys.length];p[i][2]=i<16?-1:r.nextInt(257)-128;
        }
        return p;
    }
    static void liveReads(VoxelRay.Source source,ServerLevel level,int[][] points,int[] out,double[] rays) {
        for(int i=0;i<points.length;i++) {
            level.missing=i%7<2;level.chunk.section.air=i%5==0;
            int[] p=points[i];out[i]=source.voxel(p[0],p[1],p[2]);
        }
        level.missing=false;level.chunk.section.air=false;
        rays[0]=VoxelRay.blocked(source,-17.25,-63.5,-.25,33.75,18.25,19.5,Voxel.SIGHT);
        rays[1]=VoxelRay.veil(source,-17.25,-63.5,-.25,33.75,18.25,19.5,.3,128);
    }
    @Test public void liveChunksBoundsNegativeCoordinatesAndRaysMatch() {
        Random r=new Random(0x4d310004L);
        try {
            for(int scene=0;scene<SCENES;scene++) {
                context=new Context();var level=new ServerLevel();
                level.alternate=new LevelChunk();level.alternate.section.air=scene%3==0;
                for(int i=0;i<4096;i++) {
                    level.chunk.section.states[i]=simple(r.nextInt(1024),Set.of());
                    level.alternate.section.states[i]=simple(1024+r.nextInt(1024),Set.of());
                }
                int[][] p=positions(r);int[] a=new int[p.length],b=new int[p.length];double[] ra=new double[2],rb=new double[2];
                liveReads(oldLiveSource(level),level,p,a,ra);var expected=List.copyOf(context.log);context.log.clear();
                VoxelRay.Source now=scene%2==0?new LiveSelf(level):new LiveVoxelsBase(level.getMinY(),level.getMaxY(),new LiveStaff(level));
                liveReads(now,level,p,b,rb);
                assertArrayEquals(a,b);bits(ra[0],rb[0]);bits(ra[1],rb[1]);assertEquals(expected,context.log,"чтения лучей "+scene);
            }
        } finally { context=null; }
    }

    @Test public void underFireGeometryKeepsDoubleBits() {
        Random r=new Random(0x4d310005L);
        for(int i=0;i<SCENES;i++) {
            double ax=r.nextDouble()*200-100,ay=r.nextDouble()*200-100,az=r.nextDouble()*200-100;
            double dx=r.nextDouble()*100,dy=r.nextDouble()*100,dz=r.nextDouble()*100;
            double ex=r.nextDouble()*200-100,ey=r.nextDouble()*200-100,ez=r.nextDouble()*200-100;
            double k=switch(i%5){case 0->0;case 1->1;case 2->Math.nextDown(0.);case 3->Math.nextUp(1.);default->r.nextDouble()*4-2;};
            double kk=Math.clamp(k,0.,1.);
            double nx=ax+dx*kk-ex,ny=ay+dy*kk-ey,nz=az+dz*kk-ez;
            bits(nx*nx+ny*ny+nz*nz,AiUnderFireBase.distanceSqr(ax,ay,az,dx,dy,dz,ex,ey,ez,k));
        }
    }

    @Test public void legsLogKeepsFormattingAndLazyOpen() throws ReflectiveOperationException {
        String property=System.getProperty(AiLegsLogBase.PROPERTY);
        try {
            System.clearProperty(AiLegsLogBase.PROPERTY);
            var disabled=new AiLegsLogBase();assertFalse(disabled.open());
            System.setProperty(AiLegsLogBase.PROPERTY,"этот-файл-не-должен-создаваться");
            assertFalse(disabled.open()); // После первого открытия свойство больше не читается.
        } finally {
            if(property==null)System.clearProperty(AiLegsLogBase.PROPERTY);else System.setProperty(AiLegsLogBase.PROPERTY,property);
        }
        var log=new AiLegsLogBase();var text=new java.io.StringWriter();
        var out=AiLegsLogBase.class.getDeclaredField("out");out.setAccessible(true);out.set(log,new java.io.PrintWriter(text));
        var expected=new StringBuilder();Random r=new Random(0x4d310006L);int fight=0;
        for(int i=0;i<SCENES;i++) {
            if(i%37==0){log.begin();fight++;}
            long tick=r.nextLong(),leanTick=r.nextLong(),actionTick=r.nextLong();int id=r.nextInt(),ticks=r.nextInt(300);
            double x=r.nextDouble()*1e5-5e4,z=r.nextDouble()*1e5-5e4,spot=r.nextDouble()*300-1;float yaw=r.nextFloat()*720-360;
            byte stance=(byte)(i%3),lean=(byte)(i%3-1),prev=(byte)(i%5-2),arms=(byte)(i%4),action=(byte)(i%7);
            String mode="mode"+i,why="why"+i,stage="stage"+i;
            // Дословная строка printf из AiLegsLog c6ab042.
            expected.append(String.format(Locale.ROOT,"%d\t%d\t%d\t%.4f\t%.4f\t%.2f\t%d\t%d\t%d\t%d\t%d\t%d\t%d\t%d\t%s\t%.2f\t%s\t%s%n",
                    fight,tick,id,x,z,yaw,stance,lean,prev,leanTick,arms,action,actionTick,ticks,mode,spot,why,stage));
            log.row(tick,id,x,z,yaw,stance,lean,prev,leanTick,arms,action,actionTick,ticks,mode,spot,why,stage);
        }
        log.flush();assertEquals(expected.toString(),text.toString());
    }

    static double blastDistance(double[] a,double[] b,List<String> log) {
        double x=a[0]-b[0],y=a[1]-b[1],z=a[2]-b[2];
        double d=x*x+y*y+z*z;
        log.add(Long.toHexString(Double.doubleToRawLongBits(d)));
        return d;
    }

    @Test public void repeatedBlastsKeepHistoryAndLazyDistanceReads() {
        Random r=new Random(0x4d310007L);
        for(int scene=0;scene<SCENES;scene++) {
            double[][] points=new double[40][3];long[] ticks=new long[40];float[] sizes=new float[40];
            long tick=scene%17==0?Long.MAX_VALUE-3:r.nextLong();
            for(int i=0;i<40;i++) {
                points[i]=new double[]{i%3==0?0:i%3==1?1:Math.nextUp(1.),r.nextInt(2),r.nextInt(2)};
                ticks[i]=tick+=r.nextInt(9)-4;sizes[i]=i%3==0?1:i%3==1?Math.nextDown(1f):Math.nextUp(1f);
            }
            boolean[] expected=new boolean[40],actual=new boolean[40];
            var oldReads=new ArrayList<String>();var nowReads=new ArrayList<String>();
            double[] last=null;long lastTick=Long.MIN_VALUE/2;float lastSize=0;
            for(int i=0;i<40;i++) {
                // Условие и обновление из AiUnderFire c6ab042, без игровых событий вокруг него.
                if(last!=null&&Math.abs(ticks[i]-lastTick)<=2&&blastDistance(last,points[i],oldReads)<=1.0&&sizes[i]<=lastSize)expected[i]=true;
                else {last=points[i];lastTick=ticks[i];lastSize=sizes[i];}
            }
            var history=new AiUnderFireBase.BlastHistory<double[]>();
            AiUnderFireBase.Positions<double[]> positions=(a,b)->blastDistance(a,b,nowReads);
            for(int i=0;i<40;i++)actual[i]=history.repeated(points[i],ticks[i],sizes[i],positions);
            assertArrayEquals(expected,actual);assertEquals(oldReads,nowReads);
        }
    }

static final class OldBlockClasses {
    private OldBlockClasses() {
    }

    /** each state's byte and the marks a live look reads ({@link Voxel#LEAVES}, {@link Voxel#GRASS}); 0: not worked out yet */
    private static int[] values = new int[0];
    private static final int KNOWN = 1 << 16;
    private static int rulesGeneration = Integer.MIN_VALUE;

    /** server thread only */
    public static byte of(BlockState state) {
        return (byte) live(state);
    }

    /** the byte (as unsigned) with the marks a live look reads: {@link LiveVoxels}; server thread only */
    public static int live(BlockState state) {
        int generation = BulletRules.generation();
        if (generation != rulesGeneration) {
            rulesGeneration = generation;
            values = new int[0];
        }
        // by our number for the state (BlockStates), not the game's: NeoForge renumbers the game's states when a client
        // joins a server, ours stay the same all the game's run
        int id = BlockStates.number(state);
        if (id >= values.length) values = java.util.Arrays.copyOf(values, Math.max(id + 1, Math.max(1024, values.length * 2)));
        int v = values[id];
        if (v == 0) values[id] = v = classify(state) & 0xFF | veil(state) | KNOWN;
        return v & ~KNOWN;
    }

    /**
     * Leaves, and grass, ferns and bushes (short and tall, dry ones too, a dead bush) and the tall flowers: a look goes
     * some way through them (Senses)
     */
    static int veil(BlockState state) {
        if (state.is(BlockTags.LEAVES)) return Voxel.LEAVES;
        Block b = state.getBlock();
        return b instanceof TallGrassBlock || b instanceof DoublePlantBlock || b instanceof BushBlock || b instanceof DryVegetationBlock ? Voxel.GRASS : 0;
    }

    /** a block covering this much of a side, seen along x or z, hides what is behind it and stops bullets in full */
    static final double COVERS = 0.6;
    /** a part this thin or thinner along the look is seen through (a fence's outline is a quarter thick, a stone wall's three eighths) */
    static final double THICK = 0.3;
    /** a climbable block taking less than this of its space is stood in (a ladder, vines), more is a block (scaffolding) */
    static final double CLIMB_PLATE = 0.5;

    static byte classify(BlockState state) {
        FluidState fluid = state.getFluidState();
        boolean water = !fluid.isEmpty() && fluid.is(FluidTags.WATER);
        // lava and every other liquid (NTM's acids, mud, toxic and radioactive ones, corium): a wall, never walked into
        boolean liquid = !fluid.isEmpty() && !water || finiteFluid(state.getBlock().getClass());
        boolean door = state.is(BlockTags.DOORS) || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.TRAPDOORS)
                || state.getBlock().getClass().getSimpleName().contains("Door");
        boolean climb = state.is(BlockTags.CLIMBABLE);
        VoxelShape shape;
        try {
            shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException e) {
            // a block that needs its world to tell its shape: a stone wall, as unknown
            return Voxel.UNKNOWN;
        }
        int move;
        double volume = 0, face = 0;
        if (liquid) move = Voxel.TALL;
        else if (shape.isEmpty()) move = Voxel.OPEN;
        else {
            double top = shape.max(Direction.Axis.Y);
            for (AABB box : shape.toAabbs()) volume += box.getXsize() * box.getYsize() * box.getZsize();
            // what covers a side is what is drawn, not what is bumped into (a fence's collision is a solid board
            // a block and a half high, its look a post and two rails)
            VoxelShape look;
            try {
                look = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            } catch (RuntimeException e) {
                look = shape;
            }
            double fx = 0, fz = 0;
            for (AABB box : look.toAabbs()) {
                // only parts thicker than THICK along the look count (a pane, bars or a fence are seen through), and
                // only their height within the block (a fence's post stands taller)
                double h = Math.max(0, Math.min(1, box.maxY) - Math.max(0, box.minY));
                if (box.getXsize() >= THICK) fx += h * box.getZsize();
                if (box.getZsize() >= THICK) fz += h * box.getXsize();
            }
            // how much of a side it covers, seen along x or along z, whichever more (a row of sandbags half a block
            // thick covers a whole side; a lone sandbag's post half of one)
            face = Math.min(1, Math.max(fx, fz));
            move = top <= 0.2 ? Voxel.OPEN : top <= 0.5 ? Voxel.LOW : top <= 1.0 ? Voxel.SOLID : Voxel.TALL;
        }
        if (door && state.hasProperty(BlockStateProperties.OPEN) && state.getValue(BlockStateProperties.OPEN)) move = Voxel.OPEN;
        // a ladder (a plate on a wall, its shape a board a block high) is stood in and climbed, not bumped into
        if (climb && !liquid && volume < CLIMB_PLATE) move = Voxel.OPEN;
        boolean blocks = move == Voxel.SOLID || move == Voxel.TALL;
        int protect = 0;
        boolean glass = false;
        if (blocks && !liquid && !BulletRules.through(state)) {
            var material = BulletRules.material(state).material();
            glass = material.glass();
            protect = switch (material) {
                case NONE, GLASS, SOFT -> 0;
                case WOOD, TOUGH_GLASS -> 1;
                case SOIL, STONE, METAL, MACHINE, REINFORCED_GLASS -> 2;
                case CONCRETE, STEEL, LAMINATE, UNBREAKABLE -> 3;
            };
            // a pane, a post, a fence: covering little of a side, it stops less
            if (face < COVERS) protect = Math.max(0, protect - 1);
        }
        // hides: an opaque block, leaves, or a solid one with a model of its own that stops bullets (sandbags, NTM's
        // machines: the game does not take their models as hiding); glass of any kind, bars, panes and fences do not
        boolean sight = blocks && face >= COVERS && (state.canOcclude() || state.is(BlockTags.LEAVES) || protect >= 1 && !glass);
        return Voxel.of(move, sight, protect, water, climb, AiDoors.byHand(state));
    }

    /**
     * NTM's finite fluids (corium) are blocks with no fluid of the game's in them: known by the class they come of,
     * by name (the mod's list of what it needs of NTM, NtmApiTest, stays as it is)
     */
    static boolean finiteFluid(Class<?> c) {
        for (; c != null && c != Block.class; c = c.getSuperclass())
            if (c.getSimpleName().equals("BlockFluidFiniteBase")) return true;
        return false;
    }

    /** for the tests and /armsai: the name of a voxel byte */
    public static String describe(int v) {
        String move = switch (Voxel.move(v)) {
            case Voxel.OPEN -> "open";
            case Voxel.SOLID -> "solid";
            case Voxel.TALL -> "tall";
            default -> "low";
        };
        return move + (Voxel.sight(v) ? " sight" : "") + " protect" + Voxel.protect(v)
                + ((v & Voxel.WATER) != 0 ? " water" : "") + ((v & Voxel.CLIMB) != 0 ? " climb" : "")
                + ((v & Voxel.DOOR) != 0 ? " door" : "");
    }
}

static final class OldLiveVoxels implements VoxelRay.Source {
    private static final int BELOW = Voxel.of(Voxel.SOLID, true, 3, false, false, false);
    private final ServerLevel level;
    private final int minY, maxY;
    private int lastX = Integer.MIN_VALUE, lastZ;
    private LevelChunk last;

    public OldLiveVoxels(ServerLevel level) {
        this.level = level;
        this.minY = level.getMinY();
        this.maxY = level.getMaxY();
    }

    @Override
    public int voxel(int x, int y, int z) {
        if (y < minY) return BELOW;
        if (y > maxY) return Voxel.AIR;
        int cx = x >> 4, cz = z >> 4;
        if (cx != lastX || cz != lastZ) {
            lastX = cx;
            lastZ = cz;
            last = level.getChunkSource().getChunkNow(cx, cz);
        }
        if (last == null) return Voxel.UNKNOWN;
        LevelChunkSection s = last.getSection(last.getSectionIndex(y));
        if (s.hasOnlyAir()) return Voxel.AIR;
        return BlockClasses.live(s.getBlockState(x & 15, y & 15, z & 15));
    }
}

static final class OldTacticalCopy {
 final ServerLevel level;
 long snapshots,snapshotNanos;
 OldTacticalCopy(ServerLevel level) { this.level=level; }
     SectionSnapshot copy(long key, int sx, int sy, int sz, int version) {
        if (!(level.getChunkSource().getChunkNow(sx, sz) instanceof LevelChunk chunk)) return null;
        long t0 = System.nanoTime();
        LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
        SectionSnapshot snap;
        if (section.hasOnlyAir()) snap = SectionSnapshot.air(key, version);
        else {
            byte[] v = new byte[SectionSnapshot.SIZE], kinds = new byte[SectionSnapshot.SIZE / 4];
            AiBlockKinds.refresh();
            BlockState last = null;
            byte lastV = 0, lastK = 0;
            int i = 0, mixed = 0, firstK = -1;
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        BlockState st = section.getBlockState(x, y, z);
                        if (st != last) {
                            last = st;
                            lastV = BlockClasses.of(st);
                            lastK = AiBlockKinds.of(st);
                            if (firstK < 0) firstK = lastK;
                            mixed |= lastK ^ firstK;
                        }
                        kinds[i >> 2] |= (byte) (lastK << ((i & 3) << 1));
                        v[i++] = lastV;
                    }
            snap = mixed != 0 ? SectionSnapshot.of(key, version, v, kinds, (byte) 0) : SectionSnapshot.of(key, version, v, null, (byte) firstK);
        }
        snapshots++;
        snapshotNanos += System.nanoTime() - t0;
        return snap;
    }
}
static final class OldTerrainRead {
 final ServerLevel level;
 static final int MAX_WATER=32;
 OldTerrainRead(ServerLevel level) { this.level=level; }
    private static final java.util.EnumSet<Heightmap.Types> KINDS = java.util.EnumSet.of(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.OCEAN_FLOOR);

    private boolean read(int cx, int cz, short[] ground, byte[] canopy, byte[] under, byte[] water) {
        if (!(level.getChunkSource().getChunkNow(cx, cz) instanceof LevelChunk chunk)) return false;
        for (Heightmap.Types kind : KINDS) if (!chunk.hasPrimedHeightmap(kind)) Heightmap.primeHeightmaps(chunk, java.util.EnumSet.of(kind));
        Heightmap noLeaves = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);
        Heightmap all = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING);
        Heightmap bed = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int bx = cx << 4, bz = cz << 4, minY = level.getMinY();
        for (int z = 0; z < 16; z++)
            for (int x = 0; x < 16; x++) {
                int i = z << 4 | x;
                // the first block over the top one that stops a mob or holds a fluid, leaves aside; and with leaves
                int over = noLeaves.getFirstAvailable(x, z), leaves = all.getFirstAvailable(x, z);
                int depth = 0;
                if (bed.getFirstAvailable(x, z) != over && over > minY) {
                    int top = over - 1;
                    at.set(bx + x, top, bz + z);
                    FluidState fluid = chunk.getFluidState(at);
                    if (!fluid.isEmpty() && fluid.is(FluidTags.WATER)) {
                        depth = 1;
                        while (depth < MAX_WATER && top - depth >= minY) {
                            at.setY(top - depth);
                            FluidState below = chunk.getFluidState(at);
                            if (below.isEmpty() || !below.is(FluidTags.WATER)) break;
                            depth++;
                        }
                    }
                }
                ground[i] = (short) (over - depth);
                water[i] = (byte) depth;
                canopy[i] = (byte) Math.max(0, Math.min(127, leaves - over));
                // the lowest leaves over the ground: a crown one looks under, or underwood in the way
                int u = 0;
                if (canopy[i] > 0) {
                    at.set(bx + x, over, bz + z);
                    while (u < canopy[i] - 1 && !chunk.getBlockState(at).is(BlockTags.LEAVES)) at.setY(over + ++u);
                }
                under[i] = (byte) u;
            }
        return true;
    }
}

}
