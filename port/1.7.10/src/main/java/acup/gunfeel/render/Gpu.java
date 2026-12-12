package acup.gunfeel.render;

import java.nio.ByteBuffer;

import org.joml.Matrix4fc;

import acup.gunfeel.host.render.MaterialSpec;

/**
 * What {@link RenderPort1710} asks of the graphics card: {@link GlGpu} in the game, a recording one in the tests (the
 * port's own rules are then held by core's RenderSinkContract with no game and no GL). Names of 0 are none.
 * <p>
 * Every vertex is {@link Vertices#STRIDE} bytes, laid as 1.7.10's Tessellator lays them, whatever the layout.
 */
interface Gpu {
    /** whether {@link #instanced} can draw that material here: OpenGL 3.3 and a program that compiles */
    boolean ready(Instanced material);

    /** vertices into a store (0: a new one), {@code bytes} from the buffer's start; the store it is in now */
    int vertices(int store, ByteBuffer data, int bytes, boolean kept);

    void deleteVertices(int store);

    /** a uniform buffer (0: a new one) given {@code length} bytes from the data's start; the buffer */
    int params(int buffer, ByteBuffer data, int length);

    void deleteParams(int buffer);

    int paramsAlignment();

    /** an RGBA texture, linear, clamped */
    int texture(int width, int height);

    void texels(int texture, int x, int y, int width, int height, ByteBuffer data);

    void deleteTexture(int texture);

    /**
     * The GL state of a place kept, to be given back by {@link #end}. {@code view}: the world's view from the eye, for
     * the draws until then; null: the matrices as the caller set them (an item in the hand).
     */
    void begin(Matrix4fc view);

    /** quads of a store with a material, moved by (x, y, z), the view scaled by {@code pull} about the eye */
    void draw(MaterialSpec material, int store, int first, int count, float x, float y, float z, float pull);

    /** {@code n} instances of a mesh of triangles, the program's params block at {@code offset} in a params buffer */
    void instanced(Instanced material, int mesh, int count, int params, int offset, int n);

    void end();
}
