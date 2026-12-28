package acup.gunfeel;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.FMLPaths;

// Client: the 3D shapes bullets meet in blocks whose model sits inside their hitbox (NTM's steel scaffold and
// poles). The server has no models, so on joining a world the client turns the models of the blocks listed under
// "generate" in ntmgunfeel-bullet-shapes.properties into 16 x 16 x 16 cells (set where the model shows a pixel) and
// Помимо сетки сохраняются точные грани и прозрачность пикселей. Данные пишутся
// в config/ntm-gunfeel-bullet-shapes.properties; сервер передаёт их клиентам вместе с сеткой.
// The queue and writable stand counters are inherited: assignments by a stand reach the frame loop itself.
public final class MeshShapes extends CaptureSteps {
    private static boolean done;

    private MeshShapes() {
    }

    // for ModelShapes
    static List<ShapeFill.Quad> bare(List<BakedQuad> quads) {
        return coreQuads(quads);
    }

    static List<double[]> hitbox(BlockState state) {
        return boxes(state);
    }

    public static List<Block> listed() {
        List<Block> out = new ArrayList<>();
        try (var in = MeshShapes.class.getResourceAsStream("/ntmgunfeel-bullet-shapes.properties")) {
            if (in == null) return out;
            Properties p = new Properties();
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String id : p.getProperty("generate", "").split(",")) {
                Identifier i = Identifier.tryParse(id.trim());
                if (i != null) BuiltInRegistries.BLOCK.getOptional(i).ifPresent(out::add);
            }
        } catch (Exception e) {
            GunFeel.LOGGER.warn("Could not read the bullet shape list", e);
        }
        // and the blocks a "path ... model" bullet rule names
        for (Block b : BuiltInRegistries.BLOCK) {
            if (!out.contains(b) && ("model".equals(BulletRules.path(b.defaultBlockState()))
                    || PassableClip.needsModelMask(b.defaultBlockState()))) out.add(b);
        }
        return out;
    }

    public static void generate() {
        forget();
        if (done) return;
        done = true;
        long start = System.nanoTime();
        // states drawn with the same model (powered, waterlogged) share its cells: each model's first state makes them
        Map<Object, Integer> modelIndex = new java.util.IdentityHashMap<>();
        List<BlockState> firsts = new ArrayList<>(), states = new ArrayList<>();
        List<Integer> modelOf = new ArrayList<>();
        //? if >=26 {
        var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        //?} else {
        /*var models = com.hbm.backport.client.blockmodel.BlockStateModelSet.current();
        *///?}
        for (Block block : listed()) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                modelOf.add(modelIndex.computeIfAbsent(models.get(state), m -> {
                    firsts.add(state);
                    return firsts.size() - 1;
                }));
                states.add(state);
            }
        }
        if (states.isEmpty()) return;
        List<String> keys = new ArrayList<>(states.size());
        for (BlockState s : states) keys.add(PassableClip.key(s));
        int[] model = modelOf.stream().mapToInt(Integer::intValue).toArray();
        // made on an earlier start with the same build, models and textures (ShapeCache): read, not made again
        byte[] key = cacheKey(firsts, keys, model);
        java.nio.file.Path file = FMLPaths.GAMEDIR.get().resolve(CACHE_FILE);
        ShapeCache.Shapes cached = key == null ? null : ShapeCache.read(file, key);
        if (cached != null && !(cached.keys().equals(keys) && java.util.Arrays.equals(cached.model(), model) && cached.models().size() == firsts.size())) cached = null;
        ShapeCache.Shapes shapes = cached;
        if (shapes == null) {
            List<long[]> cells = new ArrayList<>(firsts.size());
            for (BlockState s : firsts) cells.add(cells(s));
            shapes = new ShapeCache.Shapes(cells, keys, model);
        }
        Map<String, long[]> made = new TreeMap<>(shapes.byKey());
        boolean differs = false;
        for (int i = 0; i < states.size(); i++) {
            long[] had = PassableClip.shape(states.get(i));
            if (had == null || !java.util.Arrays.equals(had, shapes.models().get(model[i]))) differs = true;
        }
        GunFeel.LOGGER.info("Made {} bullet shapes ({} models) in {} ms{}", made.size(), firsts.size(), (System.nanoTime() - start) / 1_000_000,
                cached != null ? ", from the cache" : "");
        if (cached != null && Boolean.getBoolean("ntmgunfeel.standShapesCache")) {
            // the stand: the cache's shapes against shapes made now, long for long
            int same = 0;
            String first = null;
            for (int i = 0; i < firsts.size(); i++) {
                if (java.util.Arrays.equals(cells(firsts.get(i)), cached.models().get(i))) same++;
                else if (first == null) for (int j = 0; j < model.length; j++) if (model[j] == i) {
                    first = keys.get(j);
                    break;
                }
            }
            GunFeel.LOGGER.info("[shapes] cache against made: {} of {} models the same{}", same, firsts.size(), first == null ? "" : ", first other: " + first);
        }
        if (cached == null && key != null) {
            var toWrite = shapes;
            Thread t = new Thread(() -> {
                try {
                    ShapeCache.write(file, key, toWrite);
                } catch (Exception e) {
                    GunFeel.LOGGER.warn("Could not keep the bullet shapes for the next start", e);
                }
            }, "ntmgunfeel shape cache");
            t.setDaemon(true);
            t.start();
        }
        PassableClip.putShapes(made);
        if (differs) write();
    }

    // the bullet shapes kept for the next start (ShapeCache), in the game's folder
    static final String CACHE_FILE = "cache/ntmgunfeel/bullet-shapes.bin";

    /**
     * What the shapes are made from, hashed (SHA-256): the mod's build and its shape code (these classes' bytes), the
     * states' keys and models, and each model's faces (positions, texture coordinates, the texture's place and its
     * pixels' alpha) and hitbox; null if it cannot be worked out (then no cache)
     */
    static byte[] cacheKey(List<BlockState> firsts, List<String> keys, int[] model) {
        try {
            var md = java.security.MessageDigest.getInstance("SHA-256");
            var buf = java.nio.ByteBuffer.allocate(1 << 16);
            KeyFeed f = new KeyFeed(md, buf);
            f.str(acup.gunfeel.compat.Compat.modVersion());
            f.str(acup.gunfeel.compat.Compat.hbmVersion());
            for (Class<?> c : new Class<?>[] {MeshShapes.class, ModelSurface.class, ModelSurfaceBase.class, ShapeCells.class}) {
                try (var in = c.getResourceAsStream("/" + c.getName().replace('.', '/') + ".class")) {
                    if (in == null) return null;
                    f.bytes(in.readAllBytes());
                }
            }
            f.i(keys.size());
            for (int i = 0; i < keys.size(); i++) {
                f.str(keys.get(i));
                f.i(model[i]);
            }
            Map<TextureAtlasSprite, Integer> sprites = new java.util.IdentityHashMap<>();
            f.i(firsts.size());
            for (BlockState state : firsts) {
                var boxes = state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs();
                f.i(boxes.size());
                for (var b : boxes) {
                    f.d(b.minX); f.d(b.minY); f.d(b.minZ); f.d(b.maxX); f.d(b.maxY); f.d(b.maxZ);
                }
                List<BakedQuad> quads = quads(state);
                f.i(quads.size());
                for (BakedQuad q : quads) {
                    for (int k = 0; k < 4; k++) {
                        var p = q.position(k);
                        f.fl(p.x()); f.fl(p.y()); f.fl(p.z());
                        f.l(q.packedUV(k));
                    }
                    TextureAtlasSprite s = q.materialInfo().sprite();
                    Integer known = sprites.get(s);
                    if (known != null) {
                        f.i(known);
                        continue;
                    }
                    sprites.put(s, sprites.size());
                    f.i(-1);
                    var c = s.contents();
                    f.str(c.name().toString());
                    f.fl(s.getU0()); f.fl(s.getU1()); f.fl(s.getV0()); f.fl(s.getV1());
                    int w = c.width(), h = c.height();
                    f.i(w); f.i(h);
                    long bits = 0;
                    int n = 0;
                    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                        if (clear(c, x, y)) bits |= 1L << n;
                        if (++n == 64) {
                            f.l(bits);
                            bits = 0;
                            n = 0;
                        }
                    }
                    f.l(bits);
                }
            }
            return f.done();
        } catch (Exception e) {
            GunFeel.LOGGER.warn("Could not key the bullet shapes for the cache, made as before", e);
            return null;
        }
    }

    // a hash fed through a buffer
    private record KeyFeed(java.security.MessageDigest md, java.nio.ByteBuffer buf) {
        private void room(int n) {
            if (buf.remaining() < n) flush();
        }
        private void flush() {
            buf.flip();
            md.update(buf);
            buf.clear();
        }
        void i(int v) { room(4); buf.putInt(v); }
        void l(long v) { room(8); buf.putLong(v); }
        void fl(float v) { room(4); buf.putFloat(v); }
        void d(double v) { room(8); buf.putDouble(v); }
        void bytes(byte[] b) {
            i(b.length);
            flush();
            md.update(b);
        }
        void str(String s) {
            bytes(s.getBytes(StandardCharsets.UTF_8));
        }
        byte[] done() {
            flush();
            return md.digest();
        }
    }

    private static final ShapeStore STORE=ShapeStore.background();
    private static void write() {
        STORE.request(FMLPaths.CONFIGDIR.get().resolve(PassableClip.SHAPES_FILE),PassableClip.all());
    }

    // ---- big NTM models (cargo door, cargo elevator): their cells from what is drawn, see Structures

    private static int ticks;
    record QuadsCost(long nanos,int of,BlockPos at) {}
    static volatile QuadsCost lastQuads;

    // this machine taken now, not waited for (ShapesStand: a core with no block entity, which tick does not find)
    static void take(BlockPos core,BlockState state) {
        if(QUEUED.add(core.immutable()))QUEUE.addLast(new Candidate(core.immutable(),state));
    }
    // Раз в две секунды только обнаруживаем кандидатов. Сама геометрия обрабатывается между кадрами.
    public static void tick() {
        Minecraft mc=Minecraft.getInstance();ClientLevel level=mc.level;world(level);
        if(level==null || mc.player==null || ++ticks%40!=0 || !ShapePack.ready())return;
        BlockPos me=mc.player.blockPosition();
        Map<BlockPos,BlockState> seen=new java.util.HashMap<>();
        int cx=me.getX()>>4,cz=me.getZ()>>4;
        for(int x=cx-3;x<=cx+3;x++)for(int z=cz-3;z<=cz+3;z++) {
            var chunk=level.getChunkSource().getChunk(x,z,false);if(chunk==null)continue;
            for(BlockEntity be:chunk.getBlockEntities().values()) {
                BlockState state=be.getBlockState();BlockPos pos=be.getBlockPos();
                if(!Structures.taken(state) || pos.distSqr(me)>48*48 || !Structures.atRest(level,pos,state))continue;
                // the jar's pack has it, made with this NTM (ShapePack): unpacked meanwhile, not taken
                if(ShapePack.has(Structures.key(state,0,0,0)))continue;
                seen.put(pos.immutable(),state);
                if(state.equals(CAPTURED.get(pos)) || !state.equals(LAST_SEEN.get(pos)) || !QUEUED.add(pos.immutable()))continue;
                QUEUE.addLast(new Candidate(pos.immutable(),state));
            }
        }
        LAST_SEEN.clear();LAST_SEEN.putAll(seen);
    }
    public static void frame() {
        var mc=Minecraft.getInstance();var level=mc.level;world(level);
        if(level==null || mc.player==null)return;
        if(!warmed){warmed=true;WORKER.execute(new Warm());}
        CaptureSteps.frame(level,FRAME_HOST);
    }
    private static boolean valid(ClientLevel level,BlockPos core,BlockState state) {
        var player=Minecraft.getInstance().player;
        return player!=null && level.hasChunkAt(core) && core.distSqr(player.blockPosition())<=48*48
                && level.getBlockState(core).equals(state) && Structures.atRest(level,core,state);
    }

    // the thread a machine's cells are made on (Capture's last stage)
    private static final java.util.concurrent.ExecutorService WORKER=java.util.concurrent.Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"ntm-gunfeel machine take");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;
    });
    private static final CaptureSteps.Host FRAME_HOST=new FrameHost();
    private static boolean warmed;
    // The classes a machine's first frame makes, loaded and linked before there is one (at the first frame in a world):
    // together they cost the frame that meets the first machine some milliseconds.
    private static final class Warm implements Runnable {
        public void run(){
            for(String name:new String[]{"CaptureSteps$Candidate","CaptureSteps$Capture","MeshShapes$MachineCapture"})
                try {
                    Class.forName("acup.gunfeel."+name,true,MeshShapes.class.getClassLoader());
                } catch(Throwable e) {
                    GunFeel.LOGGER.warn("Could not load {} ahead",name,e);
                }
        }
    }
    private static final class FrameHost implements CaptureSteps.Host {
        public boolean valid(Object level,Object core,Object state){return MeshShapes.valid((ClientLevel)level,(BlockPos)core,(BlockState)state);}
        public CaptureSteps.Capture create(Object state,Object core){
            var pieces=new MachineCapture((BlockState)state,(BlockPos)core);
            return new CaptureSteps.Capture(state,pieces.core,pieces);
        }
        public void lastQuads(CaptureSteps.Pieces pieces){lastQuads=((MachineCapture)pieces).quadsCost;}
        public void publish(Map<String,long[]> made){WORKER.execute(new Publish(made));}
    }
    // Plain classes, not lambdas, for what a frame's piece makes: a lambda's first call links it there (over a
    // millisecond in a client that has taken no machine yet).
    private record Publish(Map<String,long[]> made) implements Runnable {
        public void run(){
            try {
                var changed=new TreeMap<String,long[]>();
                for(var entry:made.entrySet())
                    if(!java.util.Arrays.equals(PassableClip.localByKey(entry.getKey()),entry.getValue()))changed.put(entry.getKey(),entry.getValue());
                if(!changed.isEmpty()){PassableClip.putShapes(changed);write();}
            } catch(Throwable e) {
                GunFeel.LOGGER.warn("Could not keep the bullet shapes taken",e);
            }
        }
    }
    private static final class MachineCapture implements CaptureSteps.Pieces,MachineCells.Access {
        final BlockPos core;
        final BlockState state;
        final boolean rendered;
        List<BlockPos> blocks;
        final net.minecraft.world.level.block.Rotation rotation;
        final Map<BlockPos,long[]> bits=new java.util.HashMap<>();
        final Map<String,long[]> out=new TreeMap<>();
        private List<RenderedMesh.Tri> drawn=List.of();
        private record BlockQuads(BlockPos pos,List<BakedQuad> quads) {}
        private final List<BlockQuads> blockQuads=new ArrayList<>();
        private RenderedMesh.Staged staged;
        private QuadsCost quadsCost;
        MachineCapture(BlockState state,BlockPos core) {
            this.core=core.immutable();this.state=state;rendered=Structures.rendered(state);
            rotation=Structures.toNorth(state.getValue(com.hbm.blocks.multiblock.MultiblockCoreBlock.FACING));
        }
        public boolean rendered(){return rendered;}
        public void blocks(Object world){
            var level=(ClientLevel)world;
            blocks=new ArrayList<>();
            for(BlockPos b:com.hbm.blocks.multiblock.MultiblockSurface.rigidStructureBlocks(level,core))blocks.add(b.immutable());
            for(var pos:blocks)if(Structures.layer(state,pos.getY()-core.getY())==pos.getY()-core.getY())bits.put(pos,new long[65]);
        }
        public boolean extract(Object world){
            var be=((ClientLevel)world).getBlockEntity(core);
            staged=be==null?null:RenderedMesh.stage(be);
            return staged!=null;
        }
        public java.util.concurrent.Future<?> submit(){
            var s=staged;return WORKER.submit(new Runnable(){public void run(){s.submit();}});
        }
        public boolean resolve(){return staged.resolve();}
        public java.util.concurrent.Future<?> prepare(){
            var s=staged;return WORKER.submit(new Runnable(){public void run(){s.prepare();}});
        }
        public boolean emit(){
            if(!staged.emit())return false;
            drawn=staged.tris();staged=null;return true;
        }
        public int blockCount(){return blocks==null?0:blocks.size();}
        public void quad(Object world,int index){
            var pos=blocks.get(index);
            var st=((ClientLevel)world).getBlockState(pos);
            if(st.getRenderShape()==net.minecraft.world.level.block.RenderShape.MODEL) {
                long t0=System.nanoTime();
                var q=MeshShapes.quads(st);
                long t=System.nanoTime()-t0;
                if(quadsCost==null || t>quadsCost.nanos())quadsCost=new QuadsCost(t,q.size(),pos);
                if(!q.isEmpty())blockQuads.add(new BlockQuads(pos,q));
            }
        }
        public java.util.concurrent.Future<?> cells(){return WORKER.submit(new Runnable(){public void run(){makeCells();}});}
        private void makeCells(){
            List<MachineCells.Pos> positions=new ArrayList<>();
            for(var pos:blocks)positions.add(new MachineCells.Pos(pos.getX(),pos.getY(),pos.getZ()));
            List<MachineCells.BlockQuads> quads=new ArrayList<>();
            for(var b:blockQuads)quads.add(new MachineCells.BlockQuads(new MachineCells.Pos(b.pos().getX(),b.pos().getY(),b.pos().getZ()),coreQuads(b.quads())));
            new MachineCells(new MachineCells.Pos(core.getX(),core.getY(),core.getZ()),positions,rendered,new BitMap(bits),this,drawn,quads,out).cells();
        }
        public Map<String,long[]> out(){return out;}
        public boolean glass(MeshTex tex){return tex instanceof RenderedMesh.Window;}
        public boolean window(Object sprite,float[] uv){return RenderedMesh.windowOf((TextureAtlasSprite)sprite,uv)!=null;}
        public boolean opaque(Object sprite,float u,float v){return MeshShapes.opaque((TextureAtlasSprite)sprite,u,v);}
        public ModelSurface.Face surface(double[] p,float[] u,float[] v,Object sprite,boolean glass){return MeshShapes.surface(p,u,v,(TextureAtlasSprite)sprite,glass);}
        public int[] turn(int x,int z){return Structures.turn(x,z,rotation);}
        public boolean overlaps(ModelSurface.Face face,int x,int y,int z){return ModelSurface.overlaps(face,new BlockPos(x,y,z));}
        public ModelSurface.Face local(ModelSurface.Face face,int x,int y,int z){return ModelSurface.local(face,new BlockPos(x,y,z),rotation);}
        public String key(int x,int y,int z){return Structures.key(state,x,y,z);}
    }
    // Each sampler keeps the same HashMap and one mutable lookup position, as before.
    private static final class BitMap implements MachineCells.Bits {
        final Map<BlockPos,long[]> bits;
        final BlockPos.MutableBlockPos at=new BlockPos.MutableBlockPos();
        BitMap(Map<BlockPos,long[]> bits){this.bits=bits;}
        public long[] at(int x,int y,int z){return bits.get(at.set(x,y,z));}
        public boolean contains(int x,int y,int z){return bits.containsKey(new BlockPos(x,y,z));}
        public ShapeSampler.Cells sampler(){return new BitMap(bits);}
    }
    interface Shown extends ShapeSampler.Shown {}
    static final class Sample extends ShapeSampler.Sample {
        Sample(double[] p,Shown shown,float[] uv,Map<BlockPos,long[]> bits){super(p,shown,uv,new BitMap(bits));}
        Sample(double[] p,Shown shown,float[] uv,Map<BlockPos,long[]> bits,BlockPos origin){super(p,shown,uv,new BitMap(bits),origin.getX(),origin.getY(),origin.getZ());}
    }
    private record SpriteView(TextureAtlasSprite sprite,net.minecraft.client.renderer.texture.SpriteContents contents) implements FaceMasks.Sprite {
        SpriteView(TextureAtlasSprite sprite){this(sprite,sprite.contents());}
        public Object key(){return sprite;}
        public int width(){return contents.width();}
        public int height(){return contents.height();}
        public String texture(){return contents.name().getNamespace()+":textures/"+contents.name().getPath()+".png";}
        public boolean isTransparent(int x,int y){return clear(contents,x,y);}
        public float u0(){return sprite.getU0();} public float u1(){return sprite.getU1();}
        public float v0(){return sprite.getV0();} public float v1(){return sprite.getV1();}
    }
    private static List<ShapeFill.Quad> coreQuads(List<BakedQuad> quads){
        List<ShapeFill.Quad> out=new ArrayList<>();
        for(var q:quads){
            float[] p=new float[12],u=new float[4],v=new float[4];
            for(int k=0;k<4;k++){
                var at=q.position(k);p[k*3]=at.x();p[k*3+1]=at.y();p[k*3+2]=at.z();
                u[k]=UVPair.unpackU(q.packedUV(k));v[k]=UVPair.unpackV(q.packedUV(k));
            }
            out.add(new ShapeFill.Quad(p,u,v,q.materialInfo().sprite()));
        }
        return out;
    }
    private static List<double[]> boxes(BlockState state){
        var boxes=state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,BlockPos.ZERO).toAabbs();
        List<double[]> out=new ArrayList<>();
        // A repeated box must keep its reference identity for inOther's self check.
        var converted=new java.util.IdentityHashMap<net.minecraft.world.phys.AABB,double[]>();
        for(var b:boxes){
            var at=converted.get(b);
            if(at==null){at=new double[]{b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ};converted.put(b,at);}
            out.add(at);
        }
        return out;
    }
    private static final ShapeFill.Pixels PIXELS=new Pixels();
    private static final class Pixels implements ShapeFill.Pixels {
        public boolean opaque(Object sprite,float u,float v){return MeshShapes.opaque((TextureAtlasSprite)sprite,u,v);}
        public ModelSurface.Face surface(double[] p,float[] u,float[] v,Object sprite,boolean glass){return MeshShapes.surface(p,u,v,(TextureAtlasSprite)sprite,glass);}
    }

    // all of the model's faces, culled or not
    public static List<BakedQuad> quads(BlockState state) {
        List<BakedQuad> out = new ArrayList<>();
        //? if >=26 {
        var model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
        //?} else {
        /*var model = com.hbm.backport.client.blockmodel.BlockStateModelSet.current().get(state);
        *///?}
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(net.minecraft.util.RandomSource.create(42L), parts);
        for (var part : parts) {
            for (Direction d : Direction.values()) out.addAll(part.getQuads(d));
            out.addAll(part.getQuads(null));
        }
        return out;
    }

    private static long[] cells(BlockState state) {
        List<BakedQuad> quads=quads(state);
        return ShapeFill.cells(coreQuads(quads),boxes(state),PIXELS);
    }
    // glass: the face of a machine's window, its clear pixels shown (MachineGlass)
    private static ModelSurface.Face surface(double[] p,float[] u,float[] v,TextureAtlasSprite sprite,boolean glass) {
        return FaceMasks.surface(p,u,v,new SpriteView(sprite),glass);
    }
    interface PixelShown extends ShapeFill.PixelShown {}
    static void fill(long[] bits,double[] p,boolean behind,PixelShown shown){ShapeFill.fill(bits,p,behind,shown);}
    static boolean shell(BlockState state,List<BakedQuad> quads){return ShapeFill.shell(boxes(state),coreQuads(quads));}

    //? if <26 {
    /*// 1.21.1's pixels are ABGR, 26.2's ARGB: red and blue change places
    private static int argb(int abgr) {
        return abgr & 0xFF00FF00 | (abgr & 0xFF) << 16 | abgr >>> 16 & 0xFF;
    }
    *///?}

    // the sprite's pixel colour at atlas coordinates (u, v), ARGB (0 = not readable)
    public static int color(TextureAtlasSprite sprite, float u, float v) {
        var contents = sprite.contents();
        // the purple and black "missing" texture (a model naming a sprite that is not in the atlas): no colour
        if (contents.name().equals(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation())) return 0;
        float du = sprite.getU1() - sprite.getU0(), dv = sprite.getV1() - sprite.getV0();
        if (du == 0F || dv == 0F) return 0;
        int px = Math.clamp((int) ((u - sprite.getU0()) / du * contents.width()), 0, contents.width() - 1);
        int py = Math.clamp((int) ((v - sprite.getV0()) / dv * contents.height()), 0, contents.height() - 1);
        try {
            //? if >=26 {
            return image(contents).getPixel(px, py);
            //?} else {
            /*return argb(image(contents).getPixelRGBA(px, py));
            *///?}
        } catch (Throwable e) {
            if (!colourFailNoted) {
                colourFailNoted = true;
                GunFeel.LOGGER.warn("Bullet crumbs: no pixel colour from sprite {}", contents.name(), e);
            }
            return 0;
        }
    }

    private static java.lang.invoke.MethodHandle imageGetter;
    private static boolean colourFailNoted;

    // the sprite's image (NeoForge's SpriteContents.getOriginalImage, else its private field), looked up on
    // SpriteContents itself: a subclass of it would hide the field
    private static com.mojang.blaze3d.platform.NativeImage image(net.minecraft.client.renderer.texture.SpriteContents contents) throws Throwable {
        if (imageGetter == null) {
            var lookup = java.lang.invoke.MethodHandles.lookup();
            Class<?> c = net.minecraft.client.renderer.texture.SpriteContents.class;
            try {
                imageGetter = lookup.unreflect(c.getMethod("getOriginalImage"));
            } catch (NoSuchMethodException e) {
                var f = c.getDeclaredField("originalImage");
                f.setAccessible(true);
                imageGetter = lookup.unreflectGetter(f);
            }
        }
        return (com.mojang.blaze3d.platform.NativeImage) imageGetter.invoke(contents);
    }

    // the sprite's pixel at atlas coordinates (u, v) is shown
    public static boolean opaque(TextureAtlasSprite sprite, float u, float v) {
        var contents = sprite.contents();
        float du = sprite.getU1() - sprite.getU0(), dv = sprite.getV1() - sprite.getV0();
        if (du == 0F || dv == 0F) return true;
        int px = Math.clamp((int) ((u - sprite.getU0()) / du * contents.width()), 0, contents.width() - 1);
        int py = Math.clamp((int) ((v - sprite.getV0()) / dv * contents.height()), 0, contents.height() - 1);
        return !clear(contents, px, py);
    }

    // a sprite's clear pixel. While the game loads its resources anew the old models' sprites are closed already and the
    // new models not there yet: such a sprite has none, a hole made that moment is drawn whole
    static boolean clear(net.minecraft.client.renderer.texture.SpriteContents contents, int x, int y) {
        try {
            return contents.isTransparent(0, x, y);
        } catch (IllegalStateException closed) {
            return false;
        }
    }
}
