package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * The cubes' indices (FireDraw.indices) make the shaders' own 36 corners: index v names a gl_VertexID whose corner is v's
 * corner (the same triangles in the same order), eight ids in all; the shaders' FACES are FireDraw's.
 */
class FireDrawIndicesTest {
    private static final Path SHADERS = Path.of("src/main/resources/assets/ntmgunfeel/shaders/core");

    private static int[] faces(String shader) throws Exception {
        Path p = SHADERS.resolve(shader);
        if (!Files.exists(p)) p = Path.of("../..").resolve(SHADERS).resolve(shader);
        String s = Files.readString(p);
        var m = Pattern.compile("FACES\\[36\\] = int\\[36\\]\\(([^;]*)\\);").matcher(s);
        assertTrue(m.find(), shader + ": no FACES");
        String[] n = m.group(1).replaceAll("//[^\\n]*", "").replaceAll("\\s", "").split(",");
        int[] out = new int[n.length];
        for (int i = 0; i < n.length; i++) out[i] = Integer.parseInt(n[i]);
        return out;
    }

    @Test
    void theSameCornersInTheSameOrder() throws Exception {
        int[] faces = faces("fire_cubes.vsh");
        assertArrayEquals(faces, faces("fire_cubes_depth.vsh"));
        short[] idx = FireDraw.indices();
        assertEquals(36, idx.length);
        java.util.Set<Short> ids = new java.util.HashSet<>();
        for (int v = 0; v < 36; v++) {
            assertEquals(faces[v], faces[idx[v]], "index " + v);
            ids.add(idx[v]);
        }
        assertEquals(8, ids.size());
    }
}
