package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShapeCacheTest {
    private static ShapeCache.Shapes shapes() {
        Random r = new Random(5);
        List<long[]> models = new java.util.ArrayList<>();
        for (int m = 0; m < 7; m++) {
            long[] bits = new long[65 + r.nextInt(40)];
            for (int i = 0; i < bits.length; i++) bits[i] = r.nextLong();
            models.add(bits);
        }
        return new ShapeCache.Shapes(models, List.of("hbm:a", "hbm:a[powered=true]", "hbm:b", "minecraft:c", "hbm:d", "hbm:e", "hbm:f", "hbm:g"),
                new int[] {0, 0, 1, 2, 3, 4, 5, 6});
    }

    @Test
    void readBackLongForLong(@TempDir Path dir) throws Exception {
        byte[] key = {1, 2, 3, 4};
        var made = shapes();
        Path f = dir.resolve("cache/shapes.bin");
        ShapeCache.write(f, key, made);
        var read = ShapeCache.read(f, key);
        assertNotNull(read);
        assertEquals(made.keys(), read.keys());
        assertArrayEquals(made.model(), read.model());
        for (int i = 0; i < made.models().size(); i++) assertArrayEquals(made.models().get(i), read.models().get(i));
        assertArrayEquals(ShapeCache.bytes(key, made), Files.readAllBytes(f), "the same file again");
        var byKey = read.byKey();
        assertSame(byKey.get("hbm:a"), byKey.get("hbm:a[powered=true]"), "a model's states share its cells");
    }

    @Test
    void anotherKeyOrABrokenFileIsNotUsed(@TempDir Path dir) throws Exception {
        byte[] key = {1, 2, 3, 4};
        byte[] data = ShapeCache.bytes(key, shapes());
        assertNull(ShapeCache.parse(data, new byte[] {1, 2, 3, 5}), "another key");
        assertNull(ShapeCache.read(dir.resolve("none.bin"), key), "no file");
        assertNull(ShapeCache.parse(java.util.Arrays.copyOf(data, data.length - 3), key), "cut short");
        for (int at : new int[] {0, 5, 30, data.length / 2, data.length - 1}) {
            byte[] bad = data.clone();
            bad[at] ^= 0x10;
            assertNull(ShapeCache.parse(bad, key), "a byte changed at " + at);
        }
        assertNull(ShapeCache.parse(new byte[0], key), "empty");
    }
}
