package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.ParticleStandHooks;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/** Probes of the server's lumps' bookkeeping, with no world nor client running. */
class FireLumpsReviewTest {
    private final int previousWatch = FireBlockWatch.server;
    private final long previousNanos = FireLumps.standNanos;

    @AfterEach
    void restore() throws Exception {
        forget(null);
        FireBlockWatch.server = previousWatch;
        FireLumps.standNanos = previousNanos;
    }

    /** the block that holds the lump of {@link #lumpAcrossChunkBorder} */
    static final BlockPos SUPPORT = new BlockPos(15, 64, 0);

    /** A lump lying on the east face of {@link #SUPPORT}, already in the next chunk; the level's state of lumps. */
    static Object lumpAcrossChunkBorder(ServerLevel level) throws Exception {
        Object state = state(level);
        FireLumps.Lump lump = new FireLumps.Lump();
        lump.id = 1;
        lump.x = 16.03;
        lump.y = 64.5;
        lump.z = 0.5;
        lump.on = BlockPos.asLong(15, 64, 0);
        lump.in = BlockPos.asLong(16, 64, 0);
        lump.chunk = ChunkPos.pack(1, 0);
        lumps(state).put(lump.id, lump);
        chunks(state).put(lump.chunk, new IntArrayList(new int[] {lump.id}));
        field(state, "lying").setInt(state, 1);
        FireBlockWatch.server++;
        return state;
    }

    static void assertNoLump(Object state, int watch) throws Exception {
        assertTrue(lumps(state).isEmpty(), "Комок пережил разрушение своей опоры в соседнем чанке");
        assertTrue(chunks(state).isEmpty());
        assertEquals(0, field(state, "lying").getInt(state));
        assertEquals(watch, FireBlockWatch.server);
    }

    /** the mod's own listener of the blocks (FireLumps.register) */
    static FireBlockWatch.Hook listener() throws Exception {
        Method changing = FireLumps.class.getDeclaredMethod("changing", ServerLevel.class, BlockPos.class, BlockState.class, BlockState.class);
        changing.setAccessible(true);
        return (level, pos, was, now) -> {
            try {
                changing.invoke(null, level, pos, was, now);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        };
    }

    static void forget(ServerLevel level) throws Exception {
        states().remove(level);
    }

    // (the same through the game's own change of a block and through NTM's past the chunk: CarvedBlock26Test)
    @Test
    void breakingSupportAcrossChunkBorderRemovesLump() throws Exception {
        Object state = lumpAcrossChunkBorder(null);
        listener().changing(null, SUPPORT.above(), null, null);
        assertEquals(1, lumps(state).size(), "Комок лежит не на этом блоке");
        listener().changing(null, SUPPORT, null, null);
        assertNoLump(state, previousWatch);
    }

    @Test
    void ordinaryGameDoesNotAccumulateStandTime() throws Exception {
        assertFalse(ParticleStandHooks.ON, "Зонд запускается без стенда частиц");
        state(null);
        FireLumps.standNanos = 123;
        FireLumps.tick();
        assertEquals(123, FireLumps.standNanos, "В обычной игре замер не должен накапливаться");
    }

    private static Object state(ServerLevel level) throws Exception {
        Class<?> type = Class.forName("acup.gunfeel.fire.FireLumps$State");
        var constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        Object state = constructor.newInstance();
        states().put(level, state);
        return state;
    }

    private static Field field(Object owner, String name) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @SuppressWarnings("unchecked")
    private static Map<ServerLevel, Object> states() throws Exception {
        Field field = FireLumps.class.getDeclaredField("STATES");
        field.setAccessible(true);
        return (Map<ServerLevel, Object>) field.get(null);
    }

    @SuppressWarnings("unchecked")
    private static Int2ObjectOpenHashMap<FireLumps.Lump> lumps(Object state) throws Exception {
        return (Int2ObjectOpenHashMap<FireLumps.Lump>) field(state, "lumps").get(state);
    }

    @SuppressWarnings("unchecked")
    private static Long2ObjectOpenHashMap<IntArrayList> chunks(Object state) throws Exception {
        return (Long2ObjectOpenHashMap<IntArrayList>) field(state, "byChunk").get(state);
    }
}
