package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;

// The foot of a wall by a fire in daylight: the game's own smooth lighting over the light the fires' mixin gives it.
class FireSolidLightTest {
    private static final BlockPos FLOOR = new BlockPos(1, 64, 0), AIR = new BlockPos(1, 65, 0);

    @BeforeEach
    void aFire() {
        FireLight.clear();
        FireHeldLights.drop(false);
        FireLight.candidate(0.5, 65.5, 0.5, 4, FireCubes.FIRE);
        FireLight.pick(0, 66, 0, false);
        FireHeldLights.look();
        assertTrue(FireBlockLight.level(FLOOR) > 0 && FireBlockLight.level(AIR) > 0, "lit");
    }

    @AfterEach
    void out() {
        FireLight.clear();
        FireHeldLights.drop(false);
    }

    // ModelBlockRenderer's average of a corner's four lights (a face's own the last)
    private static int blend(int a, int b, int c, int own) throws ReflectiveOperationException {
        Class<?> face = Class.forName("net.minecraft.client.renderer.block.ModelBlockRenderer$AmbientOcclusionFace");
        var made = face.getDeclaredConstructor();
        made.setAccessible(true);
        Method m = face.getDeclaredMethod("blend", int.class, int.class, int.class, int.class);
        m.setAccessible(true);
        return (int) m.invoke(made.newInstance(), a, b, c, own);
    }

    @Test
    void aWallsFootKeepsItsSkyLight() throws ReflectiveOperationException {
        int air = FireSolidLight.lit(LightTexture.pack(0, 15), AIR, false), floor = FireSolidLight.lit(0, FLOOR, true);
        assertEquals(15, LightTexture.sky(blend(floor, floor, air, air)));
        // the fires' light in the solid floor, as it was: half the sky gone
        int was = FireBlockLight.lit(0, FLOOR);
        assertEquals(7, LightTexture.sky(blend(was, was, air, air)));
    }

    @Test
    void theRestIsLitAsBefore() {
        assertEquals(FireBlockLight.lit(0, AIR), FireSolidLight.lit(0, AIR, false), "a dark place");
        int glow = LightTexture.pack(3, 0);
        assertEquals(FireBlockLight.lit(glow, FLOOR), FireSolidLight.lit(glow, FLOOR, true), "a solid block that glows");
    }
}
