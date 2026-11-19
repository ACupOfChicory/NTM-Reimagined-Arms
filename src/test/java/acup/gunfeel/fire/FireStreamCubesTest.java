package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

// the stream's burning fuel in FireCubes (the core drawn one frame, a drop falling to a tongue) and the lingering
// fires' blot (a spot, not a square)
class FireStreamCubesTest {
    @Test
    void coreIsDrawnOneFrame() {
        FireCubes c = new FireCubes(16);
        c.spawn(1, 2, 3, 0, 0, 0, 1F, 0, FireCubes.FIRE, 0F, 0F, 0F, 0.2F);
        c.step(1 / 60F, 0F);
        assertEquals(1, c.count, "drawn the frame it is put there");
        c.step(1 / 60F, 0F);
        assertEquals(0, c.count, "gone the next");
    }

    @Test
    void dropFallsAndBecomesATongue() {
        FireCubes c = new FireCubes(16);
        c.spawn(0, 3, 0, 1F, 0, 0, 3F, 0, FireCubes.FIRE, 0F, FireStream.FALL, 0F, -0.2F);
        float y0 = c.y[0];
        c.step(0.05F, 0F);
        assertTrue(c.y[0] < y0, "falls");
        assertTrue(c.x[0] > 0F, "goes on the way it was thrown");
        for (int i = 0; i < 40 && c.held[0] != 0F; i++) c.step(0.05F, 0F);
        assertEquals(0F, c.held[0], "on the ground it is fuel no more");
        assertTrue(c.vy[0] > 0F && c.rise[0] == 1F, "a tongue rising off it");
        assertTrue(c.y[0] >= FireCubes.LIFT - 1e-4F, "over the ground");
    }

    @Test
    void lingeringFireIsABlotNotASquare() {
        double half = 1.25;
        int inSquare = 0, burning = 0, corners = 0;
        float centre = FireFuel.blot(0.01, 0.01, half, 0, 0, 42), rim = 0F;
        for (int i = -10; i < 10; i++) for (int j = -10; j < 10; j++) {
            double dx = (i + 0.5) / 8, dz = (j + 0.5) / 8;
            inSquare++;
            float w = FireFuel.blot(dx, dz, half, i, j, 42);
            if (w >= 0) burning++;
            if (Math.abs(dx) > 0.9 * half && Math.abs(dz) > 0.9 * half && w >= 0) corners++;
            if (Math.abs(Math.hypot(dx, dz) / half - 0.6) < 0.05 && w > rim) rim = w;
        }
        assertTrue(burning < inSquare * 0.8, "not the whole square: " + burning + " of " + inSquare);
        assertTrue(corners <= 2, "the corners mostly empty: " + corners);
        assertTrue(centre > rim, "thickest in the middle: " + centre + " vs " + rim);
    }
}
