package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** SkinQuads against SkinLayerGeometry.Vertices as it was (main c69f232), its body word for word without VertexConsumer. */
class SkinQuadsSameTest {
    private static final class OldVertices {
        private float[] xyz=new float[3072];private int used;
        public OldVertices addVertex(float x,float y,float z) {
            if(used>=1200000) throw new IllegalArgumentException("Слишком много вершин слоя скина");
            if(used+3>xyz.length) xyz=Arrays.copyOf(xyz,xyz.length*2);
            xyz[used++]=x;xyz[used++]=y;xyz[used++]=z;return this;
        }
        float[] triangles() {
            if(used%12!=0) throw new IllegalArgumentException("Слой скина выдал неполные квады");
            float[] data=new float[used/12*30];int at=0;
            for(int q=0;q<used;q+=12) for(int v:new int[]{0,1,2,0,2,3}) {
                for(int a=0;a<3;a++) data[at++]=xyz[q+v*3+a];at+=2;
            }
            return data;
        }
    }

    private static String outcome(Runnable run) {
        try { run.run(); return "ok"; } catch (IllegalArgumentException e) { return e.getMessage(); }
    }

    @Test
    void sameTrianglesAndRefusals() {
        var random = new Random(7);
        for (int vertices : new int[]{0, 1, 3, 4, 5, 8, 12, 1023, 1024, 1025, 4000, 399_999, 400_000, 400_001, 400_004}) {
            var old = new OldVertices(); var now = new SkinQuads();
            String oldAdd = "ok", nowAdd = "ok";
            for (int i = 0; i < vertices; i++) {
                float x = random.nextInt(50) == 0 ? -0f : random.nextFloat() * 4 - 2, y = random.nextFloat(), z = i == 5 ? Float.NaN : random.nextFloat();
                if (oldAdd.equals("ok")) oldAdd = outcome(() -> old.addVertex(x, y, z));
                if (nowAdd.equals("ok")) nowAdd = outcome(() -> now.add(x, y, z));
            }
            assertEquals(oldAdd, nowAdd, vertices + " vertices");
            float[][] out = new float[2][];
            String a = outcome(() -> out[0] = old.triangles()), b = outcome(() -> out[1] = now.triangles());
            assertEquals(a, b, vertices + " vertices");
            if (out[0] != null) {
                assertEquals(out[0].length, out[1].length);
                for (int i = 0; i < out[0].length; i++)
                    assertEquals(Float.floatToRawIntBits(out[0][i]), Float.floatToRawIntBits(out[1][i]), vertices + " #" + i);
            }
        }
    }

    @Test
    void theLimitAndTheCutAreReached() {
        var quads = new SkinQuads();
        for (int i = 0; i < 400_000; i++) quads.add(i, 0, 0);
        assertThrows(IllegalArgumentException.class, () -> quads.add(0, 0, 0));
        assertEquals(400_000 / 4 * 2 * 3 * 5, quads.triangles().length);
        var ragged = new SkinQuads(); ragged.add(1, 2, 3);
        assertThrows(IllegalArgumentException.class, ragged::triangles);
    }
}
