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
        states().remove(null);
        FireBlockWatch.server = previousWatch;
        FireLumps.standNanos = previousNanos;
    }

    @Test
    void breakingSupportAcrossChunkBorderRemovesLump() throws Exception {
        // the east face of the block at x=15: the lump already in the next chunk
        Object state = state();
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

        Method changing = FireLumps.class.getDeclaredMethod("changing", ServerLevel.class, BlockPos.class, BlockState.class);
        changing.setAccessible(true);
        changing.invoke(null, null, new BlockPos(15, 64, 0), null);

        assertFalse(lumps(state).containsKey(lump.id), "Комок пережил разрушение своей опоры в соседнем чанке");
        assertTrue(chunks(state).isEmpty());
        assertEquals(0, field(state, "lying").getInt(state));
        assertEquals(previousWatch, FireBlockWatch.server);
    }

    @Test
    void ordinaryGameDoesNotAccumulateStandTime() throws Exception {
        assertFalse(ParticleStandHooks.ON, "Зонд запускается без стенда частиц");
        state();
        FireLumps.standNanos = 123;
        FireLumps.tick();
        assertEquals(123, FireLumps.standNanos, "В обычной игре замер не должен накапливаться");
    }

    private static Object state() throws Exception {
        Class<?> type = Class.forName("acup.gunfeel.fire.FireLumps$State");
        var constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        Object state = constructor.newInstance();
        states().put(null, state);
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
