package acup.gunfeel;

import java.nio.DoubleBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.loader.S_Face;
import com.hbm.render.loader.S_GroupObject;

import acup.gunfeel.mixins.early.ModelBoxAccess;
import acup.gunfeel.mixins.early.TessellatorAccess;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.obj.Face;
import net.minecraftforge.client.model.obj.GroupObject;
import net.minecraftforge.client.model.obj.TextureCoordinate;
import net.minecraftforge.client.model.obj.Vertex;
import net.minecraftforge.client.model.obj.WavefrontObject;

/**
 * What a block entity's renderer draws, kept instead of drawn (26.2: RenderedMesh's Recorder). 1.7.10's renderers hand
 * nothing over: they turn GL's matrix and draw at once. So while one is run here, each way of drawing (NTM's and Forge's
 * OBJ models, the game's box models, NTM's animated door, the Tessellator) is caught by a mixin at its call and kept with
 * the matrix, the texture and the clip planes of that moment; none of it reaches the screen.
 *
 * <p>The renderer is run at the world's origin under an identity matrix, so GL's matrix is the part's pose from its block
 * entity, and the clip planes (which GL keeps in the eye's space) are in the block entity's space.
 */
public final class DrawCapture {
    /** polygons of a drawn part in its own space, read when its triangles are made (any thread) */
    interface Shape {
        void faces(Faces to);
    }

    /** takes polygons: x, y, z, u, v of each corner; alpha of each (0-255), null: the part's */
    interface Faces {
        void face(float[] xyzuv, int corners, int @Nullable [] alpha);
    }

    /** one draw */
    static final class Part {
        final Shape shape;
        final @Nullable ResourceLocation texture;
        final boolean cull;
        final int alpha;
        final RenderedMesh.@Nullable PartKey key;
        final RenderedMesh.PartPose pose;

        Part(Shape shape, @Nullable ResourceLocation texture, boolean cull, int alpha, RenderedMesh.@Nullable PartKey key, RenderedMesh.PartPose pose) {
            this.shape = shape;
            this.texture = texture;
            this.cull = cull;
            this.alpha = alpha;
            this.key = key;
            this.pose = pose;
        }
    }

    private static final Shape NOTHING = to -> {
    };

    // set on the game's thread alone, and only there asked for by what it draws
    private static volatile @Nullable DrawCapture active;
    private static Thread thread;

    final List<Part> parts = new ArrayList<>();
    final Map<RenderedMesh.PartKey, RenderedMesh.PartPose> poses = new HashMap<>();
    private final PartKeys keys = new PartKeys();
    private final boolean geometry;
    // a model's display list is being made: what it draws goes there, the list's call is what is caught
    private boolean compiling;

    private DrawCapture(boolean geometry) {
        this.geometry = geometry;
    }

    /** a renderer is run here, on this thread (asked at every draw of the game's: one field read when none is) */
    public static boolean on() {
        return active != null && thread == Thread.currentThread();
    }

    /** the Tessellator's draw is to be kept: a renderer's run here, or a block's on its way into a chunk (BlockModels) */
    public static boolean tessellating(Tessellator tessellator) {
        return on() ? tessellator(tessellator) : BlockModels.tessellator(tessellator);
    }

    // ---- the run

    interface Draws {
        void run() throws Exception;
    }

    /** what {@code draws} draws; {@code geometry} false: only the parts' poses are wanted */
    static DrawCapture run(boolean geometry, Draws draws) throws Exception {
        if (active != null) throw new IllegalStateException("a renderer run from within another");
        DrawCapture c = new DrawCapture(geometry);
        float lightX = OpenGlHelper.lastBrightnessX, lightY = OpenGlHelper.lastBrightnessY;
        int mode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        // as TileEntityRendererDispatcher finds things, and nothing that slips past the capture is seen
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        for (int i = 0; i < PLANES; i++) GL11.glDisable(GL11.GL_CLIP_PLANE0 + i);
        GL11.glColor4f(1F, 1F, 1F, 1F);
        GL11.glDepthMask(false);
        GL11.glColorMask(false, false, false, false);
        thread = Thread.currentThread();
        active = c;
        boolean whole = false;
        try {
            draws.run();
            whole = true;
        } finally {
            active = null;
            drop(Tessellator.instance);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            // a renderer that threw halfway leaves its own matrices on the stack
            if (!whole) for (int d = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH); d > depth + 1; d--) GL11.glPopMatrix();
            GL11.glPopMatrix();
            GL11.glMatrixMode(mode);
            GL11.glPopAttrib();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
        }
        return c;
    }

    /** the Tessellator left in the middle of a draw by something that threw: free for the game's next one */
    static void drop(Tessellator tessellator) {
        TessellatorAccess t = (TessellatorAccess) tessellator;
        if (!t.gunfeel$isDrawing()) return;
        t.gunfeel$setDrawing(false);
        t.gunfeel$reset();
    }

    // ---- GL's state at a draw

    private static final int PLANES = 6;
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final DoubleBuffer PLANE = BufferUtils.createDoubleBuffer(4);

    /** the planes GL cuts this draw with, in the part's space: kept where n . p - d >= 0 */
    private static float @Nullable [][] planes(Matrix4f pose) {
        List<float[]> out = null;
        for (int i = 0; i < PLANES; i++) {
            if (!GL11.glIsEnabled(GL11.GL_CLIP_PLANE0 + i)) continue;
            PLANE.clear();
            GL11.glGetClipPlane(GL11.GL_CLIP_PLANE0 + i, PLANE);
            if (out == null) out = new ArrayList<>(2);
            out.add(PlaneCut.local(pose, PLANE.get(0), PLANE.get(1), PLANE.get(2), PLANE.get(3), new Vector4f()));
        }
        return out == null ? null : out.toArray(new float[0][]);
    }

    private void add(Shape shape, Class<?> code, Object... from) {
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        // added to what is behind it: light (a beam, a glow over the machine's own lamp), nothing to hit
        if (blend && GL11.glGetInteger(GL11.GL_BLEND_DST) == GL11.GL_ONE) return;
        int alpha = 255;
        if (geometry && (blend || GL11.glIsEnabled(GL11.GL_ALPHA_TEST))) {
            MATRIX.clear();
            GL11.glGetFloat(GL11.GL_CURRENT_COLOR, MATRIX);
            alpha = Math.round(Math.min(1F, Math.max(0F, MATRIX.get(3))) * 255F);
        }
        ResourceLocation texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D) ? TextureNames.bound() : null;
        MATRIX.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX);
        Matrix4f at = new Matrix4f().set(MATRIX);
        PartKeys.Captured got = PartKeys.captured(null, from, OBJECTS);
        RenderedMesh.PartKey key = new RenderedMesh.PartKey(texture, code, got.from(), keys.number(texture, code, got.from()));
        RenderedMesh.PartPose pose = new RenderedMesh.PartPose(at, planes(at));
        poses.put(key, pose);
        parts.add(new Part(shape, texture, GL11.glIsEnabled(GL11.GL_CULL_FACE), alpha, key, pose));
    }

    // what a part is drawn from, compared by identity as core compares what 26.2's lambdas hold
    private static final PartKeys.Fields<Object> OBJECTS = new PartKeys.Fields<>() {
        @Override public boolean skip(Object o) { return false; }
        @Override public Object get(Object o, Object lambda) { return o; }
    };

    // ---- the ways of drawing (mixins): each returns true when the draw was kept and must not be made

    /** all of an OBJ model, or the groups under these names ({@link #ONLY}), or all but those ({@link #EXCEPT}) */
    public static final int ALL = 0, ONLY = 1, EXCEPT = 2;

    private static boolean named(int how, String group, String[] names) {
        if (how == ALL) return true;
        for (String n : names) if (group.equalsIgnoreCase(n)) return how == ONLY;
        return how == EXCEPT;
    }

    /** an NTM model ({@code drawn}: the model or the buffers made from it) */
    public static boolean ntm(Object drawn, int how, String... names) {
        DrawCapture c = active;
        if (c == null) return false;
        HFRWavefrontObject model = Arms.source(drawn);
        // buffers of no known model: nothing to read, and nothing to be seen of it either
        if (model == null) return true;
        for (S_GroupObject g : model.groupObjects) if (named(how, g.name, names)) c.add(new NtmGroup(g), HFRWavefrontObject.class, model, g);
        return true;
    }

    /** Forge's own loader */
    public static boolean forge(WavefrontObject model, int how, String... names) {
        DrawCapture c = active;
        if (c == null) return false;
        for (GroupObject g : model.groupObjects) if (named(how, g.name, names)) c.add(new ForgeGroup(g), WavefrontObject.class, model, g);
        return true;
    }

    /** the boxes of a game's model part, at the call of its display list: GL's matrix is the part's own */
    public static boolean boxes(ModelRenderer part, float scale) {
        DrawCapture c = active;
        if (c == null) return false;
        c.add(new Boxes(part, scale), ModelRenderer.class, part);
        return true;
    }

    /** a display list made from Tessellator draws that were kept ({@link #keep}): NTM's animated door */
    public static boolean list(int list) {
        DrawCapture c = active;
        if (c == null) return false;
        Raw raw = LISTS.get(list);
        // a list no one kept has no triangles to give; its call draws nothing with the colour mask shut
        if (raw != null) c.add(raw, DrawCapture.class, raw);
        return true;
    }

    /** what the Tessellator was about to draw */
    private static boolean tessellator(Tessellator tessellator) {
        DrawCapture c = active;
        if (c == null || c.compiling) return false;
        c.add(c.geometry ? Raw.of(tessellator) : NOTHING, Tessellator.class);
        drop(tessellator);
        return true;
    }

    /** a game's model part makes its display list, or has made it */
    public static void compiling(boolean now) {
        DrawCapture c = active;
        if (c != null) c.compiling = now;
    }

    private static final Map<Integer, Raw> LISTS = new ConcurrentHashMap<>();

    /** the display list being made holds what the Tessellator draws now */
    public static void keep(int list, Tessellator tessellator) {
        LISTS.put(list, Raw.of(tessellator));
    }

    // ---- the shapes

    private record NtmGroup(S_GroupObject group) implements Shape {
        @Override
        public void faces(Faces to) {
            for (S_Face f : group.faces) obj(f.vertices, f.textureCoordinates, to);
        }
    }

    private record ForgeGroup(GroupObject group) implements Shape {
        @Override
        public void faces(Faces to) {
            for (Face f : group.faces) obj(f.vertices, f.textureCoordinates, to);
        }
    }

    private static void obj(Vertex[] at, TextureCoordinate @Nullable [] uv, Faces to) {
        float[] v = new float[at.length * 5];
        boolean has = uv != null && uv.length >= at.length;
        for (int i = 0; i < at.length; i++) {
            v[i * 5] = at[i].x;
            v[i * 5 + 1] = at[i].y;
            v[i * 5 + 2] = at[i].z;
            if (has) {
                v[i * 5 + 3] = uv[i].u;
                v[i * 5 + 4] = uv[i].v;
            }
        }
        to.face(v, at.length, null);
    }

    private record Boxes(ModelRenderer part, float scale) implements Shape {
        @Override
        public void faces(Faces to) {
            for (Object box : part.cubeList) {
                for (TexturedQuad q : ((ModelBoxAccess) (ModelBox) box).gunfeel$quads()) {
                    float[] v = new float[q.vertexPositions.length * 5];
                    for (int i = 0; i < q.vertexPositions.length; i++) {
                        PositionTextureVertex p = q.vertexPositions[i];
                        v[i * 5] = (float) (p.vector3D.xCoord * scale);
                        v[i * 5 + 1] = (float) (p.vector3D.yCoord * scale);
                        v[i * 5 + 2] = (float) (p.vector3D.zCoord * scale);
                        v[i * 5 + 3] = p.texturePositionX;
                        v[i * 5 + 4] = p.texturePositionY;
                    }
                    to.face(v, q.vertexPositions.length, null);
                }
            }
        }
    }

    /** vertices the Tessellator was given: {@code data} x, y, z, u, v; {@code alpha} null: it was given no colours */
    record Raw(int mode, float[] data, int @Nullable [] alpha) implements Shape {
        /** a copy of what the Tessellator holds now */
        static Raw of(Tessellator tessellator) {
            TessellatorAccess t = (TessellatorAccess) tessellator;
            int n = t.gunfeel$vertexCount();
            int[] raw = t.gunfeel$rawBuffer();
            // eight words a vertex: x, y, z, u, v, colour, normal, light
            int stride = n == 0 ? 8 : t.gunfeel$rawBufferIndex() / n;
            float[] data = new float[n * 5];
            int[] alpha = t.gunfeel$hasColor() ? new int[n] : null;
            boolean uv = t.gunfeel$hasTexture();
            for (int i = 0; i < n; i++) {
                int at = i * stride;
                data[i * 5] = Float.intBitsToFloat(raw[at]);
                data[i * 5 + 1] = Float.intBitsToFloat(raw[at + 1]);
                data[i * 5 + 2] = Float.intBitsToFloat(raw[at + 2]);
                if (uv) {
                    data[i * 5 + 3] = Float.intBitsToFloat(raw[at + 3]);
                    data[i * 5 + 4] = Float.intBitsToFloat(raw[at + 4]);
                }
                if (alpha != null) alpha[i] = java.nio.ByteOrder.nativeOrder() == java.nio.ByteOrder.LITTLE_ENDIAN ? raw[at + 5] >>> 24 : raw[at + 5] & 255;
            }
            return new Raw(t.gunfeel$drawMode(), data, alpha);
        }

        @Override
        public void faces(Faces to) {
            int n = data.length / 5;
            switch (mode) {
                case GL11.GL_QUADS: for (int i = 0; i + 3 < n; i += 4) give(to, i, i + 1, i + 2, i + 3); break;
                case GL11.GL_TRIANGLES: for (int i = 0; i + 2 < n; i += 3) give(to, i, i + 1, i + 2); break;
                // every second triangle of a strip is wound the other way round
                case GL11.GL_TRIANGLE_STRIP: for (int i = 0; i + 2 < n; i++) if ((i & 1) == 0) give(to, i, i + 1, i + 2); else give(to, i + 1, i, i + 2); break;
                case GL11.GL_QUAD_STRIP: for (int i = 0; i + 3 < n; i += 2) give(to, i, i + 1, i + 3, i + 2); break;
                case GL11.GL_TRIANGLE_FAN:
                case GL11.GL_POLYGON: for (int i = 1; i + 1 < n; i++) give(to, 0, i, i + 1); break;
                // lines and points: nothing to hit
                default: break;
            }
        }

        private void give(Faces to, int... corners) {
            float[] v = new float[corners.length * 5];
            int[] a = alpha == null ? null : new int[corners.length];
            for (int i = 0; i < corners.length; i++) {
                System.arraycopy(data, corners[i] * 5, v, i * 5, 5);
                if (a != null) a[i] = alpha[corners[i]];
            }
            to.face(v, corners.length, a);
        }
    }
}
