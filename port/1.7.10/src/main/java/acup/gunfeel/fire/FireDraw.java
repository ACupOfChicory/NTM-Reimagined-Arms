package acup.gunfeel.fire;

import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLContext;

import acup.gunfeel.GunFeel;
import acup.gunfeel.render.GlProgram;
import net.minecraft.client.renderer.OpenGlHelper;

/**
 * The fire's cubes drawn (26.2: its pipelines): the glowing ones laid over the frame by their alpha, their light added
 * by night (the colour already times its alpha), black fire's laid over it; then both once more for their depth alone,
 * so that what is drawn over the frame later does not show through a fire in front of it. A card or a driver without
 * OpenGL 3.3 has none of it: {@link #can}, NTM's own look.
 */
final class FireDraw {
    private static final int STATE = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_POLYGON_BIT;
    // a cube's 12 triangles: corner i's x from bit 0, y from bit 1, z from bit 2 (the shaders' own table)
    private static final int[] FACES = {0, 4, 6, 0, 6, 2, 1, 3, 7, 1, 7, 5, 0, 1, 5, 0, 5, 4, 2, 6, 7, 2, 7, 3, 0, 2, 3, 0, 3, 1, 4, 5, 7, 4, 7, 6};

    private static boolean can;
    private static GlProgram colour, depth;
    private static int array;
    private static FloatBuffer sixteen;

    private FireDraw() {
    }

    /** once, with the game's GL context there */
    static void init() {
        can = GLContext.getCapabilities().OpenGL33;
        if (!can) GunFeel.LOGGER.info("[fire] no OpenGL 3.3 here: NTM's own fire");
    }

    /** the cubes can be drawn here */
    static boolean can() {
        return can;
    }

    /**
     * The cube's corners by the shaders' vertex number, each corner always by the first number that has it: the card works
     * it out once for the triangles it is in, not for each of the 36.
     */
    static short[] indices() {
        short[] out = new short[FACES.length];
        for (int i = 0; i < FACES.length; i++) {
            int first = 0;
            while (FACES[first] != FACES[i]) first++;
            out[i] = (short) first;
        }
        return out;
    }

    private static boolean ready() {
        if (array != 0) return true;
        try {
            colour = new GlProgram("fire_cubes", "core/fire_cubes.vsh", "core/fire_cubes.fsh", null);
            depth = new GlProgram("fire_cubes_depth", "core/fire_cubes_depth.vsh", "core/fire_cubes_depth.fsh", null);
        } catch (IOException | RuntimeException ex) {
            can = false;
            GunFeel.LOGGER.error("[fire] the cubes' shaders cannot be used here: NTM's own fire", ex);
            return false;
        }
        sixteen = BufferUtils.createFloatBuffer(16);
        ShortBuffer corners = BufferUtils.createShortBuffer(FACES.length);
        corners.put(indices());
        corners.flip();
        array = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(array);
        // (the corners' buffer is the array's own from here on)
        GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, GL15.glGenBuffers());
        GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, corners, GL15.GL_STATIC_DRAW);
        for (int i = 0; i < 2; i++) {
            GL20.glEnableVertexAttribArray(i);
            GL33.glVertexAttribDivisor(i, 1);
        }
        GL30.glBindVertexArray(0);
        return true;
    }

    static void draw(FireCubeSim.Batch b, Matrix4f view, Matrix4f projection) {
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        if (!ready()) return;
        GL11.glPushAttrib(STATE);
        try {
            GL30.glBindVertexArray(array);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glCullFace(GL11.GL_BACK);
            GL11.glPolygonMode(GL11.GL_FRONT_AND_BACK, GL11.GL_FILL);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_BLEND);
            use(colour, view, projection);
            OpenGlHelper.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            cubes(b.buffer(), b.glowAt(), b.glow());
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            cubes(b.buffer(), b.darkAt(), b.dark());
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glColorMask(false, false, false, false);
            GL11.glDepthMask(true);
            use(depth, view, projection);
            cubes(b.buffer(), b.glowAt(), b.glow());
            cubes(b.buffer(), b.darkAt(), b.dark());
        } finally {
            GL30.glBindVertexArray(0);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
            GL20.glUseProgram(program);
            // (the blending too as the game has it: its own OpenGlHelper keeps nothing of it)
            GL11.glPopAttrib();
        }
    }

    private static void use(GlProgram p, Matrix4f view, Matrix4f projection) {
        GL20.glUseProgram(p.id);
        matrix(p, "ModelViewMat", view);
        matrix(p, "ProjMat", projection);
    }

    private static void matrix(GlProgram p, String name, Matrix4f m) {
        // (JOML writes at the buffer's place and leaves it there)
        GL20.glUniformMatrix4(p.uniform(name), false, m.get(sixteen));
    }

    private static void cubes(int buffer, long at, int n) {
        if (n == 0) return;
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, FireCubeSim.STRIDE, at);
        GL20.glVertexAttribPointer(1, 4, GL11.GL_UNSIGNED_BYTE, true, FireCubeSim.STRIDE, at + 12);
        GL31.glDrawElementsInstanced(GL11.GL_TRIANGLES, FACES.length, GL11.GL_UNSIGNED_SHORT, 0L, n);
    }
}
