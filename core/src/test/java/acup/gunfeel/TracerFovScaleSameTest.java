package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

// Tracers.view's scale (main fd26003) and GunAtWall.fovScale as they were, against TracerGeometry.fovScale: the point
// they scale, bit for bit, over the fields of view in and around 1..179.
class TracerFovScaleSameTest {
    // Tracers.view: x and y scaled only inside the range
    static float[] oldView(float x, float y, float fov, float hud) {
        if (hud > 1F && hud < 179F && fov > 1F && fov < 179F) {
            float k = (float) (Math.tan(Math.toRadians(fov * 0.5)) / Math.tan(Math.toRadians(hud * 0.5)));
            x *= k;
            y *= k;
        }
        return new float[] {x, y};
    }

    static float oldWall(float world, float hud) {
        if (!(hud > 1F && hud < 179F && world > 1F && world < 179F)) return 1F;
        return (float) (Math.tan(Math.toRadians(world * 0.5)) / Math.tan(Math.toRadians(hud * 0.5)));
    }

    @Test
    void sameScaleAndSamePoint() {
        float[] edges = {Float.NaN, Float.NEGATIVE_INFINITY, -1F, -0F, 0F, 1F, Math.nextUp(1F), 30F, 70F, 70.5F, 110F,
                Math.nextDown(179F), 179F, 180F, Float.POSITIVE_INFINITY};
        float[] points = {0F, -0F, 0.25F, -3.5F, 1e-30F, Float.NaN, Float.MAX_VALUE};
        java.util.SplittableRandom r = new java.util.SplittableRandom(54);
        float[] fovs = new float[edges.length + 400];
        System.arraycopy(edges, 0, fovs, 0, edges.length);
        for (int i = edges.length; i < fovs.length; i++) fovs[i] = (float) (r.nextDouble() * 200 - 10);
        for (float world : fovs) for (int j = 0; j < fovs.length; j += 7) {
            float hud = fovs[j];
            float k = TracerGeometry.fovScale(world, hud);
            assertEquals(Float.floatToRawIntBits(oldWall(world, hud)), Float.floatToRawIntBits(k), world + " " + hud);
            for (float x : points) {
                float y = -x * 0.5F;
                float[] old = oldView(x, y, world, hud);
                assertEquals(Float.floatToRawIntBits(old[0]), Float.floatToRawIntBits(x * k), world + " " + hud + " " + x);
                assertEquals(Float.floatToRawIntBits(old[1]), Float.floatToRawIntBits(y * k), world + " " + hud + " " + y);
            }
        }
    }
}
