package acup.gunfeel.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class ViewBoxTest {
    @Test
    void onlyWhatTheFrameShows() {
        ViewBox box = new ViewBox();
        Matrix4f projection = new Matrix4f().perspective((float) Math.toRadians(70), 16F / 9F, 0.05F, 256F);
        // turned to +x
        box.set(projection, new Matrix4f().rotationY((float) Math.toRadians(90)));
        assertEquals(true, box.cube(10, 0, 0, 0.25F));
        assertEquals(false, box.cube(-10, 0, 0, 0.25F), "behind");
        assertEquals(false, box.cube(1, 10, 0, 0.25F), "over");
        assertEquals(false, box.cube(300, 0, 0, 0.25F), "past the far plane");
        assertEquals(true, box.cube(10, (float) (10 * Math.tan(Math.toRadians(35))) + 0.2F, 0, 0.25F), "half over the edge");
    }
}
