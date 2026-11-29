package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;

import org.junit.jupiter.api.Test;

// ArmLayers keeps no player of a world left for the main menu: the player is held weakly and let go on leaving
class ArmLayersLeaveTest {
    private static Field field(String name) throws Exception {
        Field f = ArmLayers.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @Test
    void playerIsHeldWeakly() throws Exception {
        assertEquals(WeakReference.class, field("owner").getType());
    }

    @Test
    void leavingLetsThePlayerGo() throws Exception {
        Field owner = field("owner");
        Field prepared = field("prepared");
        Object player = new Object();
        // the erased type takes any object: a stand-in for the LocalPlayer of the world being left
        owner.set(null, new WeakReference<>(player));
        prepared.setBoolean(null, true);
        // the render state read from that player (made without a game: only its being there counts)
        Field u = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        u.setAccessible(true);
        Field state = field("state");
        state.set(null, ((sun.misc.Unsafe) u.get(null)).allocateInstance(state.getType()));
        assertNotNull(state.get(null));
        ArmLayers.leave();
        assertNull(((WeakReference<?>) owner.get(null)).get());
        assertFalse(prepared.getBoolean(null));
        assertNull(state.get(null));
    }

    @Test
    void leavingOnlyAsksTheRenderThreadToClearFailures() throws Exception {
        Field left = ArmLayerFails.class.getDeclaredField("left");
        left.setAccessible(true);
        assertTrue(java.lang.reflect.Modifier.isVolatile(left.getModifiers()));
        ArmLayerFails.settle();
        var key = new ArmLayerFails.Failed(ArmLayersLeaveTest.class, new Object[4]);
        ArmLayerFails.failed(key, null);
        assertTrue(ArmLayerFails.warn(ArmLayersLeaveTest.class));
        ArmLayers.leave();
        assertTrue(left.getBoolean(null));
        assertNotNull(ArmLayerFails.get(key));
        Thread render = new Thread(ArmLayers::newFrame);
        render.start();
        render.join();
        assertFalse(left.getBoolean(null));
        assertNull(ArmLayerFails.get(key));
        assertTrue(ArmLayerFails.warn(ArmLayersLeaveTest.class));
        ArmLayers.leave();
    }
}
