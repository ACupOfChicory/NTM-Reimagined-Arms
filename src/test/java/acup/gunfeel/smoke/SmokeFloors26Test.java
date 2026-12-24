package acup.gunfeel.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

// The floors a pixel or two short of a full block hold the smoke and the gas: SmokeMask.closed takes a block for closed
// when its collision fills the cell or it is tagged ntmgunfeel:blocks_smoke, and these four are tagged. Slabs, stairs
// and snow stay as they were
class SmokeFloors26Test {
    private static Set<String> tagged() throws Exception {
        Set<String> out = new TreeSet<>();
        try (var in = SmokeMask.class.getResourceAsStream("/data/ntmgunfeel/tags/block/blocks_smoke.json")) {
            assertNotNull(in);
            for (JsonElement e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("values"))
                out.add(e.isJsonObject() ? e.getAsJsonObject().get("id").getAsString() : e.getAsString());
        }
        return out;
    }

    // the game's registries without a game: a loader in production with no mods (as BulletBlocks26Test)
    private static void bootstrap() throws Exception {
        Field u = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        u.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) u.get(null);
        Class<?> type = Class.forName("net.neoforged.fml.loading.FMLLoader");
        Field f = type.getDeclaredField("current"), production = type.getDeclaredField("production"), mods = type.getDeclaredField("loadingModList");
        for (Field x : new Field[] {f, production, mods}) x.setAccessible(true);
        @SuppressWarnings("unchecked") AtomicReference<Object> current = (AtomicReference<Object>) f.get(null);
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
    }

    private static String id(Block b) {
        return BuiltInRegistries.BLOCK.getKey(b).toString();
    }

    private static boolean full(BlockState s) {
        return s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    @Test
    void theNearlyFullFloorsAreClosedAndNoOthersAreNew() throws Exception {
        bootstrap();
        Set<String> tagged = tagged();
        for (Block b : List.of(Blocks.FARMLAND, Blocks.DIRT_PATH, Blocks.SOUL_SAND, Blocks.MUD)) {
            BlockState s = b.defaultBlockState();
            assertFalse(full(s), id(b) + ": its shape alone does not close it");
            assertTrue(tagged.contains(id(b)), id(b));
            // the height GasFloor.under takes for a floor of the cell above
            double top = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).max(net.minecraft.core.Direction.Axis.Y);
            assertTrue(top >= 0.8 && top < 1, id(b) + " is " + top + " high");
        }
        for (Block b : List.of(Blocks.OAK_SLAB, Blocks.OAK_STAIRS, Blocks.SNOW, Blocks.HONEY_BLOCK, Blocks.CHEST)) {
            assertFalse(full(b.defaultBlockState()), id(b));
            assertFalse(tagged.contains(id(b)), id(b));
        }
        assertEquals(Set.of("#c:glass_panes", "#minecraft:walls", "minecraft:farmland", "minecraft:dirt_path", "minecraft:soul_sand", "minecraft:mud"), tagged);
    }
}
