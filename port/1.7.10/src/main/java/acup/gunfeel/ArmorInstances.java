package acup.gunfeel;

import java.util.IdentityHashMap;
import java.util.Map;

import org.lwjgl.opengl.GL11;

import acup.gunfeel.ai.client.SuitBend;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.IReloadableResourceManager;

/**
 * NTM's suits drawn by the GPU (26.2: ArmorInstances). 26.2's NTM turns every vertex of a suit's piece on the CPU each
 * frame, and ArmorInstances sends the meshes to the GPU once. 1.7.10's NTM already draws a straight piece from a VBO,
 * so here only the halves of a bent one (SuitBend) are left: each half is compiled into a display list the first time
 * it is drawn (on the render thread, so Angelica's emulation takes it too) and called from then on. The lists go with
 * a resource reload, as NTM's meshes do.
 */
public final class ArmorInstances {
    private ArmorInstances() {}

    /** off: the halves sent vertex by vertex each frame */
    public static volatile boolean on = !Boolean.getBoolean("ntmgunfeel.armorInstancesOff");

    // a half's quads (SuitBend's cut, kept while the cut is) to its display list; render thread only
    private static final Map<float[], Integer> LISTS = new IdentityHashMap<>();

    /** the lists and the cuts dropped on a resource reload */
    public static void init() {
        if (Minecraft.getMinecraft().getResourceManager() instanceof IReloadableResourceManager m)
            m.registerReloadListener(r -> clear());
    }

    static void clear() {
        for (int id : LISTS.values()) GL11.glDeleteLists(id, 1);
        LISTS.clear();
        SuitBend.forget();
    }

    /** core's quads ({@code stride} floats a corner: x, y, z, u, v, normal) drawn in the frame at hand */
    public static void draw(float[] q, int stride) {
        if (q.length == 0) return;
        if (!on) {
            emit(q, stride);
            return;
        }
        Integer id = LISTS.get(q);
        if (id == null) {
            int list = GL11.glGenLists(1);
            if (list == 0) {
                emit(q, stride);
                return;
            }
            GL11.glNewList(list, GL11.GL_COMPILE);
            emit(q, stride);
            GL11.glEndList();
            LISTS.put(q, id = list);
        }
        GL11.glCallList(id);
    }

    private static void emit(float[] q, int stride) {
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        for (int k = 0; k < q.length; k += stride) {
            t.setNormal(q[k + 5], q[k + 6], q[k + 7]);
            t.addVertexWithUV(q[k], q[k + 1], q[k + 2], q[k + 3], q[k + 4]);
        }
        t.draw();
    }
}
