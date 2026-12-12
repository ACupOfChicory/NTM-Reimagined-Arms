package acup.gunfeel.ai.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.loader.HFRWavefrontObjectVBO;
import com.hbm.render.loader.ModelRendererObj;
import com.hbm.render.loader.S_Face;
import com.hbm.render.loader.S_GroupObject;
import com.hbm.render.model.ModelArmorBase;

import acup.gunfeel.ai.SuitBendBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraftforge.client.model.IModelCustom;

/**
 * An NTM suit's own mesh (T-51, HEV and the rest) bent at a bot's knee or elbow (26.2: SuitBend, MixinBotSuitFit).
 * 1.7.10's suits are ModelArmorBase: each limb a ModelRendererObj holding groups of an OBJ mesh in the model's frame,
 * posed as the body model's limb (copied from it as the suit is set up). For a bot (BotRender) that limb is split
 * (BotModel): its group is cut once by the plane of the joint, the half above drawn as NTM draws the limb, the half
 * below turned as the forearm or the shin is (two rigid pieces, nothing joining them: the owner's, 12-11). A boot goes
 * whole with the shin. A straight joint, and any suit not on a bot, is NTM's own draw, untouched.
 */
public final class SuitBend {
    private SuitBend() {}

    /** off: the mesh rigid on the upper part, as NTM draws it */
    public static volatile boolean on = !Boolean.getBoolean("ntmgunfeel.suitBendOff");

    /** a suit limb on a bot this draw: the body's split limb it follows, and whether it is a boot (all on the lower part) */
    private record Limb(ModelRenderer upper, ModelRenderer lower, float[] rest, boolean foot) {}

    // the suit limbs of the suit being drawn on a bot (ModelArmorBase.setRotationAngles); render thread only
    private static final Map<ModelRendererObj, Limb> LIMBS = new WeakHashMap<>();
    /** the cuts by group (NTM's mesh; a reload makes new groups) and by plane */
    private static final Map<S_GroupObject, Map<Integer, SuitBendBase.Halves>> CUTS = new WeakHashMap<>();

    /** ModelArmorBase.setRotationAngles' end: its limbs noted if it is drawn on a bot with split limbs, forgotten if not */
    public static void note(ModelArmorBase m, Entity e) {
        ModelBiped main = null;
        if (on && BotRender.now(e) != null) {
            Render r = RenderManager.instance.getEntityRenderObject(e);
            if (r instanceof RenderBiped b) main = b.modelBipedMain;
        }
        note(m.leftArm, main == null ? null : main.bipedLeftArm, false);
        note(m.rightArm, main == null ? null : main.bipedRightArm, false);
        note(m.leftLeg, main == null ? null : main.bipedLeftLeg, false);
        note(m.rightLeg, main == null ? null : main.bipedRightLeg, false);
        note(m.leftFoot, main == null ? null : main.bipedLeftLeg, true);
        note(m.rightFoot, main == null ? null : main.bipedRightLeg, true);
    }

    private static void note(@Nullable ModelRendererObj obj, @Nullable ModelRenderer limb, boolean foot) {
        if (obj == null) return;
        ModelRenderer lower = limb == null ? null : BotModel.lower(limb);
        float[] rest = lower == null ? null : BotModel.rest(lower);
        if (rest == null) LIMBS.remove(obj);
        else LIMBS.put(obj, new Limb(limb, lower, rest, foot));
    }

    /** the part's mesh as NTM holds it: an OBJ, or a VBO made of one (its source then found in NTM's map) */
    static @Nullable HFRWavefrontObject source(@Nullable IModelCustom model) {
        if (model instanceof HFRWavefrontObject o) return o;
        if (model instanceof HFRWavefrontObjectVBO v) return HFRWavefrontObject.allVBOs.get(v);
        return null;
    }

    /**
     * ModelRendererObj.render's start: a noted limb with its joint bent drawn here, in two halves (true); anything else
     * left to NTM (false).
     */
    public static boolean draw(ModelRendererObj o, String @Nullable [] parts, @Nullable IModelCustom model, float scale) {
        if (!on || parts == null || parts.length == 0) return false;
        Limb l = LIMBS.get(o);
        if (l == null) return false;
        ModelRenderer lower = l.lower();
        float[] j = l.rest();
        if (lower.rotateAngleX == 0F && lower.rotateAngleY == 0F && lower.rotateAngleZ == 0F && lower.rotationPointX == j[0]
                && lower.rotationPointY == j[1] && lower.rotationPointZ == j[2]) return false;
        HFRWavefrontObject mesh = source(model);
        if (mesh == null) return false;
        List<S_GroupObject> groups = new ArrayList<>(parts.length);
        for (String name : parts) {
            S_GroupObject g = group(mesh, name);
            // a mesh whose groups are gone (destroyed, not loaded again): NTM's own
            if (g == null) return false;
            groups.add(g);
        }
        // the mesh's frame to the limb's: less the limb's rest pivot (origin) and NTM's offset
        float cx = o.originPointX + o.offsetX, cy = o.originPointY + o.offsetY, cz = o.originPointZ + o.offsetZ;
        // the lower part's move from straight to now, in the mesh's frame (px)
        org.joml.Matrix4f turn = new org.joml.Matrix4f().translation(cx + lower.rotationPointX, cy + lower.rotationPointY, cz + lower.rotationPointZ)
                .rotateZYX(lower.rotateAngleZ, lower.rotateAngleY, lower.rotateAngleX).translate(-cx - j[0], -cy - j[1], -cz - j[2]);
        java.nio.FloatBuffer turnGl = BufferUtils.createFloatBuffer(16);
        turn.get(turnGl);
        float plane = cy + j[1];

        // NTM's own transform (ModelRendererObj.render)
        GL11.glPushMatrix();
        GL11.glTranslatef(o.rotationPointX * scale, o.rotationPointY * scale, o.rotationPointZ * scale);
        if (o.rotateAngleZ != 0F) GL11.glRotatef(o.rotateAngleZ * (180F / (float) Math.PI), 0F, 0F, 1F);
        if (o.rotateAngleY != 0F) GL11.glRotatef(o.rotateAngleY * (180F / (float) Math.PI), 0F, 1F, 0F);
        if (o.rotateAngleX != 0F) GL11.glRotatef(o.rotateAngleX * (180F / (float) Math.PI), 1F, 0F, 0F);
        GL11.glTranslatef(-o.originPointX * scale, -o.originPointY * scale, -o.originPointZ * scale);
        GL11.glTranslatef(-o.offsetX * scale, -o.offsetY * scale, -o.offsetZ * scale);
        GL11.glScalef(scale, scale, scale);
        if (o.doRender) {
            if (l.foot()) {
                // a boot: whole on the shin
                GL11.glPushMatrix();
                GL11.glMultMatrix(turnGl);
                for (String name : parts) model.renderPart(name);
                GL11.glPopMatrix();
            } else {
                for (S_GroupObject g : groups) {
                    SuitBendBase.Halves h = cut(g, plane);
                    quads(h.upper());
                    GL11.glPushMatrix();
                    GL11.glMultMatrix(turnGl);
                    quads(h.lower());
                    GL11.glPopMatrix();
                }
            }
        }
        GL11.glPopMatrix();
        return true;
    }

    private static @Nullable S_GroupObject group(HFRWavefrontObject mesh, String name) {
        for (S_GroupObject g : mesh.groupObjects) if (g.name.equalsIgnoreCase(name) && !g.faces.isEmpty()) return g;
        return null;
    }

    /** the group cut at y = plane of the mesh's frame (y down the limb), built once */
    static SuitBendBase.Halves cut(S_GroupObject g, float plane) {
        int key = Math.round(plane * 1000F);
        return CUTS.computeIfAbsent(g, k -> new HashMap<>()).computeIfAbsent(key, k -> SuitBendBase.cut(quads(g), g.faces.size(), plane));
    }

    /** the group's faces as core's quads: four corners (x, y, z, u, v, normal), a triangle with its last corner twice */
    static float[] quads(S_GroupObject g) {
        float[] out = new float[g.faces.size() * SuitBendBase.QUAD];
        int k = 0;
        for (S_Face f : g.faces) {
            if (f.faceNormal == null) f.faceNormal = f.calculateFaceNormal();
            int n = Math.min(4, f.vertices.length);
            for (int c = 0; c < 4; c++) {
                int i = Math.min(c, n - 1);
                out[k++] = f.vertices[i].x;
                out[k++] = f.vertices[i].y;
                out[k++] = f.vertices[i].z;
                boolean uv = f.textureCoordinates != null && f.textureCoordinates.length > i;
                out[k++] = uv ? f.textureCoordinates[i].u : 0F;
                out[k++] = uv ? f.textureCoordinates[i].v : 0F;
                boolean smooth = f.vertexNormals != null && f.vertexNormals.length > i && f.vertexNormals[i] != null;
                out[k++] = smooth ? f.vertexNormals[i].x : f.faceNormal.x;
                out[k++] = smooth ? f.vertexNormals[i].y : f.faceNormal.y;
                out[k++] = smooth ? f.vertexNormals[i].z : f.faceNormal.z;
            }
        }
        return out;
    }

    /** core's quads drawn as they are, in the frame at hand */
    private static void quads(float[] q) {
        if (q.length == 0) return;
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        for (int k = 0; k < q.length; k += SuitBendBase.STRIDE) {
            t.setNormal(q[k + 5], q[k + 6], q[k + 7]);
            t.addVertexWithUV(q[k], q[k + 1], q[k + 2], q[k + 3], q[k + 4]);
        }
        t.draw();
    }
}
