package acup.ntmarms.smoke.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

/** The flashes Flywheel draws: noted while they burn, where they are, and no longer than their visual is seen. */
class GpuFlashesTest {
    private record Visual(Vec3i ntmarms$origin) implements GpuFlashes.Placed {
    }

    private final Visual visual = new Visual(new Vec3i(3000000, 64, -2999984));
    private final Object flash = new Object(), other = new Object();

    private static List<GpuFlashes.Quad> quads(int n) {
        List<GpuFlashes.Quad> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new GpuFlashes.Quad(null, new Matrix4f()));
        return out;
    }

    private static PoseStack.Pose at(float x, float y, float z) {
        PoseStack.Pose p = new PoseStack.Pose();
        p.pose().translate(x, y, z).rotateY(0.5F);
        return p;
    }

    @AfterEach
    void clear() {
        GpuFlashes.gone(visual);
    }

    @Test
    void itIsWhereTheCameraSeesIt() {
        GpuFlashes.placed(flash, visual, null, at(5, 6, 7), -1, quads(1));
        PoseStack.Pose seen = new PoseStack.Pose();
        GpuFlashes.seen(GpuFlashes.of(flash), new Vec3(3000004.25, 65.5, -2999980.5), seen);
        Vector3f p = seen.pose().transformPosition(new Vector3f());
        assertEquals(0.75F, p.x, 1e-6F);
        assertEquals(4.5F, p.y, 1e-6F);
        assertEquals(3.5F, p.z, 1e-6F);
        // turned as it was: only moved
        assertEquals(at(0, 0, 0).pose().transformPosition(new Vector3f(1, 0, 0)).x, seen.pose().transformPosition(new Vector3f(1, 0, 0)).x - p.x, 1e-6F);
    }

    @Test
    void whatNtmWritesOverIsCopied() {
        var pose = at(1, 2, 3);
        var given = quads(2);
        GpuFlashes.placed(flash, visual, null, pose, -1, given);
        pose.pose().translate(9, 9, 9);
        given.clear();
        assertEquals(2, GpuFlashes.of(flash).quads().size());
        assertEquals(1F, GpuFlashes.of(flash).pose().pose().m30());
    }

    @Test
    void itIsKeptUntilItIsOverHiddenOrGone() {
        GpuFlashes.placed(flash, visual, null, at(0, 0, 0), -1, quads(1));
        GpuFlashes.placed(other, visual, null, at(0, 0, 0), -1, quads(1));
        assertTrue(GpuFlashes.any());
        GpuFlashes.placed(flash, visual, null, at(0, 0, 0), -1, quads(0));
        assertNull(GpuFlashes.of(flash));
        assertNotNull(GpuFlashes.of(other), "the gun's other barrel still burns");
        GpuFlashes.gone(new Visual(null));
        assertNotNull(GpuFlashes.of(other), "of another gun");
        GpuFlashes.gone(visual);
        assertFalse(GpuFlashes.any());
    }

    // the cell asked about is the muzzle's own, from where the visual counts
    @Test
    void theWaterIsLookedForAtTheMuzzle() {
        List<BlockPos> asked = new ArrayList<>();
        BlockGetter level = (BlockGetter) java.lang.reflect.Proxy.newProxyInstance(BlockGetter.class.getClassLoader(), new Class<?>[] {BlockGetter.class}, (p, m, a) -> {
            if (!m.getName().equals("getFluidState")) throw new AssertionError(m);
            asked.add(((BlockPos) a[0]).immutable());
            throw new IllegalStateException("asked");
        });
        assertThrows(IllegalStateException.class, () -> GpuFlashes.wet(level, visual.ntmarms$origin(), at(5.5F, -6.5F, -7.25F)));
        assertEquals(List.of(new BlockPos(3000005, 57, -2999992)), asked);
    }

    // on a thing that moves by itself the pose is counted from that thing, not from the world
    @Test
    void oneWithNoPlaceInTheWorldIsLeftOut() {
        GpuFlashes.placed(flash, new Visual(null), null, at(0, 0, 0), -1, quads(1));
        assertFalse(GpuFlashes.any());
    }
}
