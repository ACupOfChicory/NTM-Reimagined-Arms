package acup.ntmarms.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import acup.ntmarms.ai.AiTerrain;
import acup.ntmarms.ai.BlockWatch;
import acup.ntmarms.ai.TacticalMap;
import acup.ntmarms.mixin.MixinCarvedBlock;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.loading.FMLPaths;

/** A crater NTM's nukes write past the chunk reaches the AI's maps and the fire on blocks. */
class CarvedBlock26Test {
    private static final String CHUNK_UTIL = "com/hbm/util/ChunkUtil";
    private static sun.misc.Unsafe unsafe;
    // the bullets' rules for blocks, which the map reads, are kept in the game's config folder
    @TempDir static Path config;
    private static final Map<Field, Object> CONFIG = new HashMap<>();

    private ServerLevel level;

    /** A level of nothing but the blocks put in it. */
    private abstract static class Fake extends ServerLevel {
        MinecraftServer server;
        Map<BlockPos, BlockState> blocks;

        private Fake() {
            super(null, null, null, null, null, null, false, 0L, null, false);
        }

        @Override
        public MinecraftServer getServer() {
            return server;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }

        @Override
        public int getMinY() {
            return -64;
        }

        @Override
        public int getHeight() {
            return 384;
        }
    }

    private static final class Level extends Fake {
    }

    /** The test's own thread is its. */
    private static final class Server extends DedicatedServer {
        private Server() {
            super(null, null, null, null, null, null, null, null, null, null);
        }

        @Override
        public boolean isSameThread() {
            return true;
        }
    }

    @BeforeAll
    static void registries() throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        unsafe = (sun.misc.Unsafe) f.get(null);
        // the game's registries without a game: a loader in production with no mods (as NtmHurt26Test)
        Class<?> type = Class.forName("net.neoforged.fml.loading.FMLLoader");
        Field now = type.getDeclaredField("current"), production = type.getDeclaredField("production"), mods = type.getDeclaredField("loadingModList");
        for (Field x : new Field[] {now, production, mods}) x.setAccessible(true);
        @SuppressWarnings("unchecked") AtomicReference<Object> current = (AtomicReference<Object>) now.get(null);
        Object was = current.get(), loader = unsafe.allocateInstance(type);
        production.setBoolean(loader, true);
        mods.set(loader, net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), List.of(), Map.of()));
        current.set(loader);
        try {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
        } finally {
            current.set(was);
        }
        for (Field x : FMLPaths.CONFIGDIR.getClass().getDeclaredFields()) {
            if (x.getType() != Path.class || Modifier.isStatic(x.getModifiers())) continue;
            x.setAccessible(true);
            CONFIG.put(x, x.get(FMLPaths.CONFIGDIR));
            x.set(FMLPaths.CONFIGDIR, config);
        }
    }

    @AfterAll
    static void configBack() throws Exception {
        for (var e : CONFIG.entrySet()) e.getKey().set(FMLPaths.CONFIGDIR, e.getValue());
        CONFIG.clear();
    }

    @BeforeEach
    void level() throws Exception {
        Level l = (Level) unsafe.allocateInstance(Level.class);
        ((Fake) l).blocks = new HashMap<>();
        ((Fake) l).server = (MinecraftServer) unsafe.allocateInstance(Server.class);
        level = l;
    }

    @AfterEach
    void forget() {
        TacticalMap.forget(level);
        AiTerrain.forget(level);
    }

    /** As NTM tells it, the block in the level the new one already. */
    private void carved(BlockPos pos, BlockState was, BlockState now) throws Exception {
        for (Method m : MixinCarvedBlock.class.getDeclaredMethods()) {
            if (!m.getName().equals("ntmarms$carved")) continue;
            m.setAccessible(true);
            m.invoke(null, level, pos, was, now, null);
            return;
        }
        throw new AssertionError("no handler");
    }

    @Test
    void theMapAndTheTerrainHearOfTheCrater() throws Exception {
        TacticalMap map = TacticalMap.of(level);
        AiTerrain terrain = AiTerrain.of(level);
        map.want(8, 70, 8, 4, 4);
        terrain.want(8, 8);
        Field f = AiTerrain.class.getDeclaredField("core");
        f.setAccessible(true);
        Object core = f.get(terrain);
        Field marks = core.getClass().getDeclaredField("marks");
        marks.setAccessible(true);
        long changes = map.changes(), marked = marks.getLong(core);
        carved(new BlockPos(8, 70, 8), Blocks.STONE.defaultBlockState(), Blocks.AIR.defaultBlockState());
        assertEquals(changes + 1, map.changes());
        assertEquals(marked + 1, marks.getLong(core));
    }

    @Test
    void theFireIsToldTheBlockThatWas() throws Exception {
        BlockState stone = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        FireBlockWatch.Hook before = FireBlockWatch.onFire;
        int watch = FireBlockWatch.server;
        List<BlockState> told = new ArrayList<>();
        FireBlockWatch.onFire = (l, p, was, now) -> {
            told.add(was);
            told.add(now);
        };
        try {
            FireBlockWatch.server = 1;
            carved(new BlockPos(0, 64, 0), stone, air);
        } finally {
            FireBlockWatch.onFire = before;
            FireBlockWatch.server = watch;
        }
        assertEquals(2, told.size());
        assertSame(stone, told.get(0));
        assertSame(air, told.get(1));
    }

    /** The support is broken in {@code how}'s way, the lump in the next chunk: another block's change leaves it, the support's own takes it. */
    private void lumpFalls(Break how) throws Exception {
        BlockState stone = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        BlockPos on = FireLumpsReviewTest.SUPPORT;
        FireBlockWatch.Hook before = FireBlockWatch.onServer;
        int watch = FireBlockWatch.server;
        FireBlockWatch.server = 0;
        FireBlockWatch.onServer = FireLumpsReviewTest.listener();
        try {
            Object lumps = FireLumpsReviewTest.lumpAcrossChunkBorder(level);
            how.at(on.above(), stone, air);
            assertEquals(1, FireBlockWatch.server, "the block above does not hold it");
            // of the same shape: it still holds
            how.at(on, stone, Blocks.DIRT.defaultBlockState());
            assertEquals(1, FireBlockWatch.server);
            how.at(on, stone, air);
            FireLumpsReviewTest.assertNoLump(lumps, 0);
        } finally {
            FireBlockWatch.onServer = before;
            FireBlockWatch.server = watch;
            FireLumpsReviewTest.forget(level);
        }
    }

    private interface Break {
        void at(BlockPos pos, BlockState was, BlockState now) throws Exception;
    }

    @Test
    void aLumpInTheNextChunkGoesWithItsSupportBrokenInTheOrdinaryWay() throws Exception {
        // the game's own change (MixinAiBlockChange): the level still has the old block
        Map<BlockPos, BlockState> blocks = ((Fake) level).blocks;
        lumpFalls((pos, was, now) -> {
            blocks.put(pos, was);
            BlockWatch.changing(level, pos, level.getBlockState(pos), now);
            blocks.put(pos, now);
        });
    }

    @Test
    void aLumpInTheNextChunkGoesWithItsSupportCarvedPastTheChunk() throws Exception {
        // NTM's: the new one is there already
        Map<BlockPos, BlockState> blocks = ((Fake) level).blocks;
        lumpFalls((pos, was, now) -> {
            blocks.put(pos, now);
            carved(pos, was, now);
        });
    }

    @Test
    void aFireLosesItsLastSupportBeforeAndAfterTheChange() {
        BlockState stone = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        BlockPos a = new BlockPos(0, 64, 0), b = new BlockPos(1, 64, 0);
        AABB fire = new AABB(0.5, 64.95, 0.4, 1.5, 65.5, 0.6);
        Map<BlockPos, BlockState> blocks = ((Fake) level).blocks;
        // the game's own change: the level still has the old block
        blocks.put(a, stone);
        assertTrue(FireSupport.drops(level, fire, a, stone, air));
        blocks.put(b, stone);
        assertFalse(FireSupport.drops(level, fire, a, stone, air), "the other block holds it");
        // a crater: both are gone from the level by the time the first is told
        blocks.clear();
        assertTrue(FireSupport.drops(level, fire, a, stone, air));
        // one that hung in the air before is left
        assertFalse(FireSupport.drops(level, fire, a, air, air));
    }

    private static boolean calls(String owner, String method, String to) throws Exception {
        ClassNode c = new ClassNode();
        try (InputStream in = CarvedBlock26Test.class.getClassLoader().getResourceAsStream(owner + ".class")) {
            new ClassReader(in).accept(c, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
        }
        for (MethodNode m : c.methods) {
            if (!m.name.equals(method)) continue;
            for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext())
                if (i instanceof MethodInsnNode mi && mi.owner.equals(CHUNK_UTIL) && mi.name.equals(to)) return true;
        }
        return false;
    }

    @Test
    void ntmTellsEveryCraterThere() throws Exception {
        assertTrue(calls(CHUNK_UTIL, "postCarveBlockUpdate", "dispatchRemovalHook"));
        assertTrue(calls("com/hbm/explosion/spiral/FleijaColumnProcessor", "flush", "postCarveBlockUpdate"), "Fleija");
        assertTrue(calls("com/hbm/explosion/ExplosionNukeRayParallelized", "chunkFixup", "postCarveBlockUpdate"), "MK5");
        assertTrue(calls("com/hbm/explosion/FalloutJournal", "replay", "dispatchRemovalHook"), "the fallout");
    }
}
