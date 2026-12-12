package acup.gunfeel.fire;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;

/**
 * The fire's instances on the card (26.2: a ring of mapped buffers): one GL buffer mapped each frame with what was in it
 * let go, so the driver gives it new memory while the card still reads the last frame's.
 */
final class CubeBuffer {
    private final int size;
    private int id;
    private ByteBuffer mapped;

    CubeBuffer(int size) {
        this.size = size;
    }

    /** the buffer's memory to write into, this frame's; null when the driver gives none */
    ByteBuffer map() {
        boolean fresh = id == 0;
        if (fresh) id = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, id);
        if (fresh) GL15.glBufferData(GL15.GL_ARRAY_BUFFER, size, GL15.GL_STREAM_DRAW);
        mapped = GL30.glMapBufferRange(GL15.GL_ARRAY_BUFFER, 0, size, GL30.GL_MAP_WRITE_BIT | GL30.GL_MAP_INVALIDATE_BUFFER_BIT, mapped);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        return mapped == null ? null : mapped.order(ByteOrder.nativeOrder());
    }

    /** written: its name for the draw, 0 when the driver lost what was written */
    int unmap() {
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, id);
        boolean kept = GL15.glUnmapBuffer(GL15.GL_ARRAY_BUFFER);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        return kept ? id : 0;
    }
}
