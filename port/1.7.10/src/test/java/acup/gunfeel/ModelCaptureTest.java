package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import io.netty.buffer.Unpooled;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.network.PacketBuffer;

/** The client's model hitboxes as far as they go without a game: a part's turn, its name, its groups, the packets. */
class ModelCaptureTest {
    private static final float SCALE = 0.0625F;

    private static class Crab extends ModelBase {
        final ModelRenderer shell = new ModelRenderer(this, "shell");
        final ModelRenderer claw = new ModelRenderer(this, "claw");
        final ModelRenderer[] legs = {new ModelRenderer(this, "a"), new ModelRenderer(this, "b")};

        Crab() {
            shell.addChild(new ModelRenderer(this, "eye"));
        }
    }

    private static Vector3f at(ModelRenderer r, boolean rotated, float x, float y, float z) {
        Matrix4f m = new Matrix4f();
        ModelCubes.local(m, r, SCALE, rotated);
        return m.transformPosition(new Vector3f(x, y, z));
    }

    private static void near(Vector3f v, double x, double y, double z) {
        assertEquals(x, v.x, 1e-5);
        assertEquals(y, v.y, 1e-5);
        assertEquals(z, v.z, 1e-5);
    }

    @Test
    void aPartTurnsAsTheGameTurnsIt() {
        ModelRenderer r = new Crab().claw;
        r.setRotationPoint(16, 32, 0);
        r.offsetX = 0.5F;
        near(at(r, false, 1, 0, 0), 2.5, 2, 0);
        // renderWithRotation leaves the offset out
        near(at(r, true, 1, 0, 0), 2, 2, 0);
        r.rotateAngleX = (float) Math.PI / 2;
        r.rotateAngleY = (float) Math.PI / 2;
        // render: z, y, x on the matrix, so x turns the point first; renderWithRotation: y, x, z
        near(at(r, false, 0, 1, 0), 2.5, 2, 0);
        near(at(r, false, 0, 0, 1), 1.5, 1, 0);
        r.rotateAngleZ = (float) Math.PI / 2;
        near(at(r, true, 1, 0, 0), 2, 2, 0);
    }

    @Test
    void aPartIsCalledByItsField() {
        Crab crab = new Crab();
        var names = ModelNames.of(crab);
        assertEquals("root/shell", names.get(crab.shell));
        assertEquals("root/legs1", names.get(crab.legs[1]));
        assertEquals("root/shell/0", names.get(crab.shell.childModels.get(0)));
    }

    @Test
    void theGroupsOfACall() {
        assertTrue(NtmMeshHits.takes(NtmMeshHits.ALL, "Body"));
        assertTrue(NtmMeshHits.takes(NtmMeshHits.ONLY, "Body", "head", "body"));
        assertFalse(NtmMeshHits.takes(NtmMeshHits.ONLY, "Body", "head"));
        assertFalse(NtmMeshHits.takes(NtmMeshHits.EXCEPT, "Body", "body"));
        assertTrue(NtmMeshHits.takes(NtmMeshHits.EXCEPT, "Body", "head"));
    }

    @Test
    void aFaceGetsItsNormal() {
        int s = GunGeometry.STRIDE;
        float[] q = new float[4 * s];
        float[][] corners = {{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {0, 1, 0}};
        for (int i = 0; i < 4; i++) System.arraycopy(corners[i], 0, q, i * s, 3);
        Silhouette.normals(q, s);
        assertArrayEquals(new float[] {0, 0, 1}, new float[] {q[5], q[6], q[7]}, 1e-6F);
        // a triangle: the last corner twice
        System.arraycopy(corners[2], 0, q, 3 * s, 3);
        Silhouette.normals(q, s);
        assertArrayEquals(new float[] {0, 0, 1}, new float[] {q[5], q[6], q[7]}, 1e-6F);
    }

    @SuppressWarnings("unchecked")
    private static <P> PacketBuffer written(Net.Kind<P> kind, P payload) throws Exception {
        Field writer = Net.Kind.class.getDeclaredField("writer");
        writer.setAccessible(true);
        PacketBuffer out = new PacketBuffer(Unpooled.buffer());
        ((Net.Writer<P>) writer.get(kind)).write(payload, out);
        return out;
    }

    @Test
    void aMeshComesWhole() throws Exception {
        float[] t = new float[ModelMesh.MAX_TRIANGLES * 9];
        for (int i = 0; i < t.length; i++) t[i] = i / (float) t.length;
        PacketBuffer b = written(ModelMeshPayload.KIND, new ModelMeshPayload(42, t));
        assertTrue(b.readableBytes() < 32767, b.readableBytes() + " bytes");
        ModelMeshPayload got = ModelMeshPayload.KIND.read(b);
        assertEquals(42, got.id());
        assertArrayEquals(t, got.triangles());
    }

    @Test
    void aReportsPartFitsAPacket() throws Exception {
        List<HitReport.Claim> claims = new ArrayList<>();
        for (int i = 0; i < HitReport.MAX_CLAIMS; i++) claims.add(new HitReport.Claim(Integer.MAX_VALUE - i, i, new Vec3d(i, 2, 3), (byte) 1));
        List<HitReport.Entry> entries = new ArrayList<>();
        for (int i = 0; i < HitReportPayload.PER_PACKET; i++) entries.add(new HitReport.Entry(Integer.MAX_VALUE - i, Float.POSITIVE_INFINITY, claims));
        PacketBuffer b = written(HitReportPayload.KIND, new HitReportPayload(entries));
        assertTrue(b.readableBytes() < 32767, b.readableBytes() + " bytes");
        var got = HitReportPayload.KIND.read(b).entries();
        assertEquals(entries.size(), got.size());
        assertEquals(Integer.MAX_VALUE - 1, got.get(1).bullet());
        assertEquals(Float.POSITIVE_INFINITY, got.get(1).tested());
        assertEquals(2, got.get(1).claims().get(2).point().x());
        assertEquals(HitReport.MAX_CLAIMS, got.get(1).claims().size());
    }

    @Test
    void theServersMeshesAreBounded() {
        assertTrue(ModelMeshPayload.fits(0, 0, 0, 0, ModelMesh.MAX_TRIANGLES));
        assertFalse(ModelMeshPayload.fits(ModelMeshPayload.PLAYER_MESHES, 0, 0, 0, 1));
        assertFalse(ModelMeshPayload.fits(0, 0, 0, ModelMeshPayload.SERVER_TRIANGLES, 1));
    }
}
