package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/** The cubes' indices (FireDraw.indices) make the shaders' own 36 corners, of eight vertices in all (as 26.2's test). */
class FireDrawIndicesTest {
    private static int[] faces(String shader) throws Exception {
        String s;
        try (InputStream in = FireDrawIndicesTest.class.getResourceAsStream("/assets/ntmgunfeel/shaders/core/" + shader)) {
            s = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Matcher m = Pattern.compile("FACES\\[36\\] = int\\[36\\]\\(([^;]*)\\);").matcher(s);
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
        Set<Short> ids = new HashSet<>();
        for (int v = 0; v < 36; v++) {
            assertEquals(faces[v], faces[idx[v]], "index " + v);
            ids.add(idx[v]);
        }
        assertEquals(8, ids.size());
    }
}
