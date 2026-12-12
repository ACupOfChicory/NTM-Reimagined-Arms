package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import acup.gunfeel.mixins.early.ModelBoxAccess;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;

/** A 1.7.10 cube (ModelBox) as core's: its drawn vertices, its growth in them, what its texture leaves empty cut out. */
final class ModelCubes {
    private ModelCubes() {
    }

    static ModelCubeGeometry bake(ModelBox cube, @Nullable MaskAlpha mask) {
        TexturedQuad[] quads = ((ModelBoxAccess) cube).gunfeel$quads();
        List<PositionTextureVertex[]> faces = new ArrayList<>(6);
        float[] bounds = ModelCubeGeometry.none();
        if (quads != null) for (TexturedQuad q : quads) {
            if (q == null || q.vertexPositions == null || q.vertexPositions.length < 4) continue;
            for (PositionTextureVertex v : q.vertexPositions)
                ModelCubeGeometry.grow(bounds, (float) v.vector3D.xCoord, (float) v.vector3D.yCoord, (float) v.vector3D.zCoord);
            faces.add(q.vertexPositions);
        }
        if (mask == null || faces.isEmpty() || !ModelCubeGeometry.surfaced(bounds)) return ModelCubeGeometry.plain(bounds);
        float[] f = new float[faces.size() * ModelCubeGeometry.CORNERS];
        int o = 0;
        for (PositionTextureVertex[] v : faces) {
            o = corner(f, o, v[0]);
            o = corner(f, o, v[1]);
            o = corner(f, o, v[3]);
        }
        return ModelCubeGeometry.bake(bounds, f, mask);
    }

    /** a part's place and turn put on its parent's matrix, as ModelRenderer.render does and renderWithRotation ({@code rotated}) */
    static void local(Matrix4f m, ModelRenderer r, float scale, boolean rotated) {
        if (!rotated) m.translate(r.offsetX, r.offsetY, r.offsetZ);
        if (r.rotationPointX != 0 || r.rotationPointY != 0 || r.rotationPointZ != 0)
            m.translate(r.rotationPointX * scale, r.rotationPointY * scale, r.rotationPointZ * scale);
        if (rotated) {
            if (r.rotateAngleY != 0) m.rotateY(r.rotateAngleY);
            if (r.rotateAngleX != 0) m.rotateX(r.rotateAngleX);
            if (r.rotateAngleZ != 0) m.rotateZ(r.rotateAngleZ);
        } else {
            if (r.rotateAngleZ != 0) m.rotateZ(r.rotateAngleZ);
            if (r.rotateAngleY != 0) m.rotateY(r.rotateAngleY);
            if (r.rotateAngleX != 0) m.rotateX(r.rotateAngleX);
        }
    }

    private static int corner(float[] f, int o, PositionTextureVertex v) {
        f[o] = (float) v.vector3D.xCoord;
        f[o + 1] = (float) v.vector3D.yCoord;
        f[o + 2] = (float) v.vector3D.zCoord;
        f[o + 3] = v.texturePositionX;
        f[o + 4] = v.texturePositionY;
        return o + 5;
    }
}
