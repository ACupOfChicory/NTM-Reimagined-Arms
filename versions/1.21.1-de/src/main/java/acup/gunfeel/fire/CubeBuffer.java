package acup.gunfeel.fire;

import java.nio.ByteBuffer;

import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

// 1.21.1's own (26.2: MappableRingBuffer): the fire cubes' instance buffer, one GL buffer mapped for writing each
// frame. Mapped with its old contents invalidated, so the driver hands over fresh memory while the GPU may still read
// the last frame's, as 26.2's ring of buffers does by hand. Render thread only.
final class CubeBuffer {
    private final int size;
    private int id;
    private boolean mapped;

    CubeBuffer(int size) {
        this.size = size;
    }

    /** The whole buffer to write, from 0 (native order is the caller's). */
    ByteBuffer map() {
        RenderSystem.assertOnRenderThread();
        if (mapped) throw new IllegalStateException("the fire cubes' buffer is mapped already");
        if (id == 0) {
            id = GlStateManager._glGenBuffers();
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, id);
            GlStateManager._glBufferData(GL15.GL_ARRAY_BUFFER, size, GL15.GL_STREAM_DRAW);
        } else {
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, id);
        }
        ByteBuffer b = GL30.glMapBufferRange(GL15.GL_ARRAY_BUFFER, 0, size, GL30.GL_MAP_WRITE_BIT | GL30.GL_MAP_INVALIDATE_BUFFER_BIT);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        if (b == null) throw new IllegalStateException("the fire cubes' buffer could not be mapped");
        mapped = true;
        return b;
    }

    /** Done writing: the buffer's GL name, for the draw. */
    int unmap() {
        if (!mapped) throw new IllegalStateException("the fire cubes' buffer is not mapped");
        mapped = false;
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, id);
        GL15.glUnmapBuffer(GL15.GL_ARRAY_BUFFER);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        return id;
    }
}
