package acup.gunfeel;

import java.nio.FloatBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Triangles of F3+B's on the card: a buffer and its vertex array, attributes 0, 1... of the sizes given. */
final class ModelDebugMesh {
    private final int array, buffer;
    private final int floats;
    private int vertices;
    int bytes;

    ModelDebugMesh(int... sizes) {
        array = GL30.glGenVertexArrays();
        buffer = GL15.glGenBuffers();
        int sum = 0;
        for (int s : sizes) sum += s;
        floats = sum;
        GL30.glBindVertexArray(array);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        int at = 0;
        for (int i = 0; i < sizes.length; i++) {
            GL20.glEnableVertexAttribArray(i);
            GL20.glVertexAttribPointer(i, sizes[i], GL11.GL_FLOAT, false, floats * 4, at * 4L);
            at += sizes[i];
        }
    }

    ModelDebugMesh put(float[] data, int length, boolean kept) {
        FloatBuffer b = BufferUtils.createFloatBuffer(length);
        b.put(data, 0, length).flip();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, b, kept ? GL15.GL_STATIC_DRAW : GL15.GL_STREAM_DRAW);
        vertices = length / floats;
        bytes = length * 4;
        return this;
    }

    void draw() {
        GL30.glBindVertexArray(array);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, vertices);
    }

    void delete() {
        GL30.glDeleteVertexArrays(array);
        GL15.glDeleteBuffers(buffer);
    }
}
