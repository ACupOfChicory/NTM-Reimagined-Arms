package acup.gunfeel.render;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import org.joml.Matrix4fc;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GLContext;

import acup.gunfeel.GunFeel;
import acup.gunfeel.host.render.Blend;
import acup.gunfeel.host.render.Layouts;
import acup.gunfeel.host.render.MaterialSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.util.ResourceLocation;

/**
 * {@link Gpu} on LWJGL 2. Decals, ribbons and particles go through the fixed pipeline from vertex buffers (OpenGL 1.5):
 * it is there in bare Forge on any card, and under Angelica such a draw gets the shader pack's own program, as NTM's
 * models do. Instanced draws are a program of the mod's (OpenGL 3.3). The game's GL state is as it was at
 * {@link #end}: 1.7.10 sets its state by hand as it goes and counts on finding it.
 */
final class GlGpu implements Gpu {
    // the fog is kept apart: its parameters are the world's and are only read
    private static final int STATE = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_POLYGON_BIT
            | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_TRANSFORM_BIT;
    // GL_NV_fog_distance, which the game turns on where it is there: the fog goes by the distance, not by the depth
    private static final int FOG_DISTANCE_MODE = 34138, EYE_RADIAL = 34139;
    private static final int BLOCK = 7;

    private final Supplier<Matrix4fc> projection;
    private final FloatBuffer matrix = BufferUtils.createFloatBuffer(16), fog = BufferUtils.createFloatBuffer(16);
    private final Map<String, ResourceLocation> textures = new HashMap<>();
    private final Map<String, GlProgram> programs = new HashMap<>();
    // a mesh's vertex array, by its store
    private final Map<Integer, Integer> arrays = new HashMap<>();

    private Matrix4fc view;
    private MaterialSpec set;
    private GlProgram used;
    private int programWas;

    GlGpu(Supplier<Matrix4fc> projection) {
        this.projection = projection;
    }

    // ---- what is kept on the card

    @Override
    public int vertices(int store, ByteBuffer data, int bytes, boolean kept) {
        int s = store == 0 ? GL15.glGenBuffers() : store;
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, s);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, kept ? GL15.GL_STATIC_DRAW : GL15.GL_STREAM_DRAW);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        return s;
    }

    @Override
    public void deleteVertices(int store) {
        Integer array = arrays.remove(store);
        if (array != null) GL30.glDeleteVertexArrays(array);
        GL15.glDeleteBuffers(store);
    }

    @Override
    public int params(int buffer, ByteBuffer data, int length) {
        int b = buffer == 0 ? GL15.glGenBuffers() : buffer;
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, b);
        GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, data, GL15.GL_STREAM_DRAW);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);
        return b;
    }

    @Override
    public void deleteParams(int buffer) {
        GL15.glDeleteBuffers(buffer);
    }

    @Override
    public int paramsAlignment() {
        return GLContext.getCapabilities().OpenGL31 ? GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_OFFSET_ALIGNMENT) : 256;
    }

    @Override
    public int texture(int width, int height) {
        int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D), t = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, t);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, was);
        return t;
    }

    @Override
    public void texels(int texture, int x, int y, int width, int height, ByteBuffer data) {
        int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, x, y, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, data);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, was);
    }

    @Override
    public void deleteTexture(int texture) {
        GL11.glDeleteTextures(texture);
    }

    // ---- a place of the frame

    @Override
    public void begin(Matrix4fc worldView) {
        view = worldView;
        GL11.glPushAttrib(STATE);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        if (view != null) load(view);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY);
        set = null;
    }

    private void load(Matrix4fc m) {
        matrix.clear();
        m.get(matrix);
        GL11.glLoadMatrix(matrix);
    }

    @Override
    public void end() {
        fixed();
        client(OpenGlHelper.lightmapTexUnit, false);
        client(OpenGlHelper.defaultTexUnit, false);
        GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY);
        GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
        view = null;
        set = null;
    }

    private static void client(int unit, boolean on) {
        OpenGlHelper.setClientActiveTexture(unit);
        if (on) GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        else GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    private static void on(int what, boolean on) {
        if (on) GL11.glEnable(what);
        else GL11.glDisable(what);
    }

    private void material(MaterialSpec m) {
        if (set == m) return;
        set = m;
        on(GL11.GL_BLEND, m.blend() != Blend.OPAQUE);
        // the alpha adds up instead of being replaced: what is under a hole stays whole for a pack's composite
        if (m.blend() == Blend.PREMULTIPLIED) OpenGlHelper.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        else OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        on(GL11.GL_ALPHA_TEST, m.alphaCutout() > 0F);
        if (m.alphaCutout() > 0F) GL11.glAlphaFunc(GL11.GL_GEQUAL, m.alphaCutout());
        // no depth test writes no depth either, so it is "always" instead
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(m.depthTest() ? GL11.GL_LEQUAL : GL11.GL_ALWAYS);
        GL11.glDepthMask(m.depthWrite());
        boolean bias = m.biasScale() != 0F || m.biasConstant() != 0F;
        on(GL11.GL_POLYGON_OFFSET_FILL, bias);
        if (bias) GL11.glPolygonOffset(-m.biasScale(), -m.biasConstant());
        on(GL11.GL_CULL_FACE, m.cull());
        // the plain colours have no fog in 26.2 either; in the hand the fog is as the game has it
        if (view != null) on(GL11.GL_FOG, m.layout() != Layouts.COLOR);
        Minecraft mc = Minecraft.getMinecraft();
        on(GL11.GL_TEXTURE_2D, m.texture() != null);
        if (m.texture() != null) {
            ResourceLocation at = textures.get(m.texture());
            if (at == null) textures.put(m.texture(), at = new ResourceLocation(m.texture()));
            mc.getTextureManager().bindTexture(at);
        }
        if (m.lightmap()) mc.entityRenderer.enableLightmap(0);
        else mc.entityRenderer.disableLightmap(0);
        client(OpenGlHelper.defaultTexUnit, m.texture() != null);
        client(OpenGlHelper.lightmapTexUnit, m.lightmap());
    }

    @Override
    public void draw(MaterialSpec m, int store, int first, int count, float x, float y, float z, float pull) {
        fixed();
        material(m);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, store);
        GL11.glVertexPointer(3, GL11.GL_FLOAT, Vertices.STRIDE, 0L);
        GL11.glColorPointer(4, GL11.GL_UNSIGNED_BYTE, Vertices.STRIDE, (long) Vertices.COLOR);
        GL11.glNormalPointer(GL11.GL_BYTE, Vertices.STRIDE, (long) Vertices.NORMAL);
        if (m.texture() != null) GL11.glTexCoordPointer(2, GL11.GL_FLOAT, Vertices.STRIDE, (long) Vertices.UV);
        if (m.lightmap()) {
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glTexCoordPointer(2, GL11.GL_SHORT, Vertices.STRIDE, (long) Vertices.LIGHT);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        }
        boolean moved = x != 0F || y != 0F || z != 0F || pull != 1F;
        if (moved) {
            GL11.glPushMatrix();
            if (pull != 1F) GL11.glScalef(pull, pull, pull);
            GL11.glTranslatef(x, y, z);
        }
        GL11.glDrawArrays(GL11.GL_QUADS, first, count);
        if (moved) GL11.glPopMatrix();
    }

    // ---- instanced

    @Override
    public boolean ready(Instanced m) {
        if (!GLContext.getCapabilities().OpenGL33) return false;
        GlProgram p = programs.get(m.program());
        if (p != null) return true;
        try {
            p = new GlProgram(m.program(), "core/" + m.program() + ".vsh", "core/" + m.program() + ".fsh", null);
            p.block(m.block(), BLOCK);
            programs.put(m.program(), p);
            return true;
        } catch (IOException | RuntimeException ex) {
            GunFeel.LOGGER.error("The program {} cannot be used here, the game draws it its own way", m.program(), ex);
            return false;
        }
    }

    // a mesh's attributes: 0 position, 1 uv, 2 colour, 3 normal
    private int array(int mesh) {
        Integer known = arrays.get(mesh);
        if (known != null) return known;
        int a = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(a);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, mesh);
        for (int i = 0; i < 4; i++) GL20.glEnableVertexAttribArray(i);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, Vertices.STRIDE, 0L);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, Vertices.STRIDE, (long) Vertices.UV);
        GL20.glVertexAttribPointer(2, 4, GL11.GL_UNSIGNED_BYTE, true, Vertices.STRIDE, (long) Vertices.COLOR);
        GL20.glVertexAttribPointer(3, 3, GL11.GL_BYTE, true, Vertices.STRIDE, (long) Vertices.NORMAL);
        arrays.put(mesh, a);
        return a;
    }

    // the program and what it reads of the world, once for the draws one after another
    private void program(Instanced m) {
        GlProgram p = programs.get(m.program());
        if (used == p) return;
        if (used == null) programWas = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        used = p;
        set = null;
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        Minecraft.getMinecraft().entityRenderer.enableLightmap(0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, m.texture().getAsInt());
        GL20.glUseProgram(p.id);
        GL20.glUniform1i(p.uniform("Sampler0"), 0);
        GL20.glUniform1i(p.uniform("Sampler2"), 1);
        matrix.clear();
        view.get(matrix);
        GL20.glUniformMatrix4(p.uniform("ModelViewMat"), false, matrix);
        matrix.clear();
        projection.get().get(matrix);
        GL20.glUniformMatrix4(p.uniform("ProjMat"), false, matrix);
        fog(p);
    }

    /** the world's fog as it is now, for a program with include/fog.glsl (in use) */
    void fog(GlProgram p) {
        int mode = GL11.glGetInteger(GL11.GL_FOG_MODE);
        GL20.glUniform1i(p.uniform("FogMode"), mode == GL11.GL_LINEAR ? 0 : mode == GL11.GL_EXP ? 1 : 2);
        GL20.glUniform1i(p.uniform("FogRadial"), GLContext.getCapabilities().GL_NV_fog_distance
                && GL11.glGetInteger(FOG_DISTANCE_MODE) == EYE_RADIAL ? 1 : 0);
        GL20.glUniform3f(p.uniform("FogRange"), GL11.glGetFloat(GL11.GL_FOG_START), GL11.glGetFloat(GL11.GL_FOG_END),
                GL11.glGetFloat(GL11.GL_FOG_DENSITY));
        fog.clear();
        GL11.glGetFloat(GL11.GL_FOG_COLOR, fog);
        GL20.glUniform4f(p.uniform("FogColor"), fog.get(0), fog.get(1), fog.get(2), fog.get(3));
    }

    // back from an instanced program to the fixed pipeline (or to the program there was)
    private void fixed() {
        if (used == null) return;
        used = null;
        GL30.glBindVertexArray(0);
        GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, BLOCK, 0);
        GL20.glUseProgram(programWas);
    }

    @Override
    public void instanced(Instanced m, int mesh, int count, int params, int offset, int n) {
        if (view == null) throw new IllegalStateException("instances are the world's");
        program(m);
        GL30.glBindVertexArray(array(mesh));
        GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, BLOCK, params, offset, m.bytes());
        GL31.glDrawArraysInstanced(GL11.GL_TRIANGLES, 0, count, n);
    }
}
