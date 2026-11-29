package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// H4: 26.2's ModelTextureMask.Alpha, alpha and difference, ModelCubeGeometry and MeshModelPose before (Old, word for
// word) and after (core's MaskAlpha, ModelCubeGeometry, MeshModelPose and the cube's reading, ModelCubes): bits.
// The game's cube is a stand-in and ModelCubes 26.2's text; the game's own: 26.2's ModelCubesSameTest.
@SuppressWarnings({"unused", "all"})
class ModelCubeGeometrySameTest {
    // Many new meshes: ModelMesh's cache (4096 a JVM, held by static state) as it was before each test, so that the next
    // test classes of the JVM still have room. The planes, which MeshModelPose holds for good, stay in it.
    private Object meshes;

    @BeforeEach
    void keepMeshes() throws Exception {
        var plane = MeshModelPose.class.getDeclaredMethod("plane", int.class);
        plane.setAccessible(true);
        for (int axis = 0; axis < 3; axis++) plane.invoke(null, axis);
        meshes = meshCache().get(null);
    }

    @AfterEach
    void meshesBack() throws Exception {
        meshCache().set(null, meshes);
    }

    private static java.lang.reflect.Field meshCache() throws Exception {
        var cache = ModelMesh.class.getDeclaredField("CACHE");
        cache.setAccessible(true);
        return cache;
    }

    static final class ModelPart {
        record Vertex(float x, float y, float z, float u, float v) {}

        record Polygon(Vertex[] vertices, Vector3f normal) {}

        static final class Cube {
            final Polygon[] polygons;

            Cube(Polygon[] p) {
                polygons = p;
            }
        }
    }

    static ModelPart.Cube cube(ModelPart.Polygon[] p) {
        return new ModelPart.Cube(p);
    }

static final class ModelCubes {
    private ModelCubes() {}

    static ModelCubeGeometry bake(ModelPart.Cube cube, MaskAlpha mask) {
        float[] bounds = ModelCubeGeometry.none();
        for (var face : cube.polygons) for (var v : face.vertices()) ModelCubeGeometry.grow(bounds, v.x(), v.y(), v.z());
        if (mask == null || !ModelCubeGeometry.surfaced(bounds)) return ModelCubeGeometry.plain(bounds);
        float[] f = new float[cube.polygons.length * ModelCubeGeometry.CORNERS];
        int at = 0;
        for (var face : cube.polygons) {
            var v = face.vertices();
            at = put(f, at, v[0]);
            at = put(f, at, v[1]);
            at = put(f, at, v[3]);
        }
        return ModelCubeGeometry.bake(bounds, f, mask);
    }

    private static int put(float[] f, int at, ModelPart.Vertex v) {
        f[at] = v.x();
        f[at + 1] = v.y();
        f[at + 2] = v.z();
        f[at + 3] = v.u();
        f[at + 4] = v.v();
        return at + 5;
    }
}
    static final class Old {
    static final class ModelTextureMask {
    public record Alpha(int width, int height, int[] sums) {
        public boolean pixel(float u,float v) {
            int x=Math.clamp((int)Math.floor(u*width),0,width-1), y=Math.clamp((int)Math.floor(v*height),0,height-1);
            int stride=width+1;
            return sums[(y+1)*stride+x+1]-sums[y*stride+x+1]-sums[(y+1)*stride+x]+sums[y*stride+x]>0;
        }
        public boolean any(float u0, float v0, float u1, float v1) {
            int x0 = Math.clamp((int) Math.floor(u0 * width + 1e-4), 0, width);
            int y0 = Math.clamp((int) Math.floor(v0 * height + 1e-4), 0, height);
            int x1 = Math.clamp((int) Math.ceil(u1 * width - 1e-4), 0, width);
            int y1 = Math.clamp((int) Math.ceil(v1 * height - 1e-4), 0, height);
            int stride = width + 1;
            return x1 > x0 && y1 > y0 && sums[y1 * stride + x1] - sums[y0 * stride + x1]
                    - sums[y1 * stride + x0] + sums[y0 * stride + x0] > 0;
        }
    }
    public static Alpha alpha(int width, int height, int[] argb) {
        int stride = width + 1;
        int[] sums = new int[stride * (height + 1)];
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++)
            sums[(y + 1) * stride + x + 1] = ((argb[y * width + x] >>> 24) != 0 ? 1 : 0)
                    + sums[y * stride + x + 1] + sums[(y + 1) * stride + x] - sums[y * stride + x];
        return new Alpha(width, height, sums);
    }

    // Трещины голема или ошейник лежат на уже видимой поверхности тела и формы
    // не добавляют. Поля шляпы жителя, прозрачные в основе, остаются.
    // Без маски основа закрывает весь куб, а слой без маски — непрозрачен.
    public static Alpha difference(Alpha overlay, Alpha base) {
        if (base == null) return alpha(1, 1, new int[1]);
        var size = overlay == null ? base : overlay;
        int width = size.width(), height = size.height();
        int[] argb = new int[width * height];
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            float u = (x + .5F) / width, v = (y + .5F) / height;
            if ((overlay == null || overlay.pixel(u, v)) && !base.pixel(u, v)) argb[y * width + x] = 0xFF000000;
        }
        return alpha(width, height, argb);
    }

    }
public static record ModelCubeGeometry(float[] bounds, List<ModelMesh> meshes, boolean visible) {
    public static ModelCubeGeometry bake(ModelPart.Cube cube, ModelTextureMask.Alpha mask) {
        float[] bounds = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        for (var face : cube.polygons) for (var v : face.vertices()) {
            float[] p = {v.x(), v.y(), v.z()};
            for (int a = 0; a < 3; a++) { bounds[a] = Math.min(bounds[a], p[a]); bounds[a+3] = Math.max(bounds[a+3], p[a]); }
        }
        if (!MeshModelPose.hasSurface(bounds[3]-bounds[0], bounds[4]-bounds[1], bounds[5]-bounds[2]))
            return new ModelCubeGeometry(bounds, List.of(), false);
        if (mask == null) return new ModelCubeGeometry(bounds, List.of(), true);
        for(int axis=0;axis<3;axis++) if(bounds[axis]==bounds[axis+3]) return plane(cube,bounds,mask,axis);
        List<Float> triangles = new ArrayList<>();
        boolean solid = true;
        int faces=0;
        for (var face : cube.polygons) {
            var v = face.vertices();
            var a = v[0]; var b = v[1]; var d = v[3];
            float ux=b.x()-a.x(), uy=b.y()-a.y(), uz=b.z()-a.z();
            float vx=d.x()-a.x(), vy=d.y()-a.y(), vz=d.z()-a.z();
            if (Math.abs(uy*vz-uz*vy)+Math.abs(uz*vx-ux*vz)+Math.abs(ux*vy-uy*vx)<1e-8) continue;
            faces++;
            int ns=Math.max(1,Math.round(Math.max(Math.abs(b.u()-a.u())*mask.width(),Math.abs(b.v()-a.v())*mask.height())));
            int nt=Math.max(1,Math.round(Math.max(Math.abs(d.u()-a.u())*mask.width(),Math.abs(d.v()-a.v())*mask.height())));
            boolean[][] pixels=new boolean[nt][ns];
            for(int t=0;t<nt;t++) for(int s=0;s<ns;s++) {
                float fs=(s+.5F)/ns, ft=(t+.5F)/nt;
                pixels[t][s]=mask.pixel(a.u()+fs*(b.u()-a.u())+ft*(d.u()-a.u()),a.v()+fs*(b.v()-a.v())+ft*(d.v()-a.v()));
                solid &= pixels[t][s];
            }
            // Соседние непрозрачные пиксели объединяются в прямоугольники.
            for(int t=0;t<nt;t++) for(int s=0;s<ns;s++) if(pixels[t][s]) {
                int end=s+1, bottom=t+1;
                while(end<ns && pixels[t][end]) end++;
                outer: while(bottom<nt) {
                    for(int k=s;k<end;k++) if(!pixels[bottom][k]) break outer;
                    bottom++;
                }
                for(int y=t;y<bottom;y++) for(int x=s;x<end;x++) pixels[y][x]=false;
                float[] ss={(float)s/ns,(float)end/ns,(float)end/ns,(float)s/ns};
                float[] tt={(float)t/nt,(float)t/nt,(float)bottom/nt,(float)bottom/nt};
                for(int corner:new int[]{0,1,2,0,2,3}) {
                    float[] p={a.x()+ss[corner]*ux+tt[corner]*vx,a.y()+ss[corner]*uy+tt[corner]*vy,a.z()+ss[corner]*uz+tt[corner]*vz};
                    for(int axis=0;axis<3;axis++) triangles.add(bounds[axis+3]==bounds[axis]?0F:
                            Math.clamp((p[axis]-bounds[axis])/(bounds[axis+3]-bounds[axis]),0F,1F));
                }
            }
        }
        if(solid && faces==6) return new ModelCubeGeometry(bounds,List.of(),true);
        return mesh(bounds,triangles);
    }

    private static ModelCubeGeometry mesh(float[] bounds,List<Float> triangles) {
        List<ModelMesh> meshes=new ArrayList<>();
        for(int start=0;start<triangles.size();start+=ModelMesh.MAX_TRIANGLES*9) {
            float[] data=new float[Math.min(ModelMesh.MAX_TRIANGLES*9,triangles.size()-start)];
            for(int i=0;i<data.length;i++) data[i]=triangles.get(start+i);
            meshes.add(ModelMesh.register(new ModelMesh(data)));
        }
        return new ModelCubeGeometry(bounds,List.copyOf(meshes),!triangles.isEmpty());
    }

    // Обе стороны нулевой толщины объединяются в одну маску в координатах
    // модели. Наложенные треугольники с разной диагональю не гасят контур.
    private static ModelCubeGeometry plane(ModelPart.Cube cube,float[] bounds,ModelTextureMask.Alpha mask,int axis) {
        int a=(axis+1)%3,b=(axis+2)%3;
        List<float[]> faces=new ArrayList<>();
        int ns=1,nt=1;
        for(var face:cube.polygons) {
            var v=face.vertices();
            float[] p={v[0].x(),v[0].y(),v[0].z()};
            float[] u={v[1].x()-p[0],v[1].y()-p[1],v[1].z()-p[2]};
            float[] w={v[3].x()-p[0],v[3].y()-p[1],v[3].z()-p[2]};
            float det=u[a]*w[b]-u[b]*w[a];
            if(Math.abs(det)<1e-8) continue;
            float us=v[1].u()-v[0].u(),vs=v[1].v()-v[0].v(),ut=v[3].u()-v[0].u(),vt=v[3].v()-v[0].v();
            faces.add(new float[]{p[a],p[b],u[a],u[b],w[a],w[b],det,v[0].u(),v[0].v(),us,vs,ut,vt});
            int s=Math.max(1,Math.round(Math.max(Math.abs(us)*mask.width(),Math.abs(vs)*mask.height())));
            int t=Math.max(1,Math.round(Math.max(Math.abs(ut)*mask.width(),Math.abs(vt)*mask.height())));
            ns=Math.max(ns,u[a]!=0?s:t); nt=Math.max(nt,u[b]!=0?s:t);
        }
        boolean[][] pixels=new boolean[nt][ns];
        boolean solid=true;
        for(int y=0;y<nt;y++) for(int x=0;x<ns;x++) {
            float pa=bounds[a]+(x+.5F)/ns*(bounds[a+3]-bounds[a]);
            float pb=bounds[b]+(y+.5F)/nt*(bounds[b+3]-bounds[b]);
            for(var f:faces) {
                float da=pa-f[0],db=pb-f[1];
                float s=(da*f[5]-db*f[4])/f[6],t=(f[2]*db-f[3]*da)/f[6];
                pixels[y][x]|=mask.pixel(f[7]+s*f[9]+t*f[11],f[8]+s*f[10]+t*f[12]);
            }
            solid&=pixels[y][x];
        }
        if(solid) return new ModelCubeGeometry(bounds,List.of(),true);
        List<Float> triangles=new ArrayList<>();
        for(int y=0;y<nt;y++) for(int x=0;x<ns;x++) if(pixels[y][x]) {
            int right=x+1,bottom=y+1;
            while(right<ns && pixels[y][right]) right++;
            outer: while(bottom<nt) {
                for(int k=x;k<right;k++) if(!pixels[bottom][k]) break outer;
                bottom++;
            }
            for(int j=y;j<bottom;j++) for(int i=x;i<right;i++) pixels[j][i]=false;
            for(int corner:new int[]{0,1,3,0,3,2}) {
                float[] p=new float[3];
                p[a]=(float)((corner&1)==0?x:right)/ns; p[b]=(float)((corner&2)==0?y:bottom)/nt;
                for(float value:p) triangles.add(value);
            }
        }
        return mesh(bounds,triangles);
    }

    public void append(List<ModelBox> out,String name,Matrix4fc matrix,double x,double y,double z) {
        if(!visible) return;
        var box=MeshModelPose.surface(name,bounds[0]/16,bounds[1]/16,bounds[2]/16,
                (bounds[3]-bounds[0])/16,(bounds[4]-bounds[1])/16,(bounds[5]-bounds[2])/16,matrix,x,y,z);
        if(meshes.isEmpty()) out.add(box);
        else for(var mesh:meshes) out.add(box.withMesh(mesh.id()));
    }
}
public static final class MeshModelPose {
    private MeshModelPose() {}

    public static ModelBox box(String name, float[] bounds, Matrix4fc matrix, double x, double y, double z) {
        if (bounds.length != 6) return null;
        String part = "mesh/" + name;
        if (part.length() > ModelBox.MAX_PART_NAME) part = part.substring(0, ModelBox.MAX_PART_NAME);
        return surface(part,bounds[0],bounds[1],bounds[2],bounds[3]-bounds[0],bounds[4]-bounds[1],bounds[5]-bounds[2],matrix,x,y,z);
    }

    public static boolean hasSurface(float dx,float dy,float dz) {
        return dx>=0 && dy>=0 && dz>=0 && (dx>0?1:0)+(dy>0?1:0)+(dz>0?1:0)>=2;
    }

    // Плоскость хранится сеткой из двух треугольников. Ненулевой служебный базис
    // нужен только для обратной матрицы; столкновение и обводка берутся из сетки.
    public static ModelBox surface(String part,float px,float py,float pz,float dx,float dy,float dz,
            Matrix4fc matrix,double x,double y,double z) {
        if(!hasSurface(dx,dy,dz)) return null;
        var p=matrix.transformPosition(px,py,pz,new Vector3f());
        var u=matrix.transformDirection(dx==0?1/16F:dx,0,0,new Vector3f());
        var v=matrix.transformDirection(0,dy==0?1/16F:dy,0,new Vector3f());
        var w=matrix.transformDirection(0,0,dz==0?1/16F:dz,new Vector3f());
        var box=new ModelBox(part,p.x+x,p.y+y,p.z+z,u.x,u.y,u.z,v.x,v.y,v.z,w.x,w.y,w.z);
        int axis=dx==0?0:dy==0?1:dz==0?2:-1;
        return axis<0?box:box.withMesh(plane(axis).id());
    }

    private static final ModelMesh[] PLANES=new ModelMesh[3];
    private static synchronized ModelMesh plane(int axis) {
        if(PLANES[axis]==null) {
            float[] data=new float[18];
            int[] corners={0,1,3,0,3,2};
            for(int i=0;i<6;i++) {
                data[i*3+(axis+1)%3]=corners[i]&1;
                data[i*3+(axis+2)%3]=(corners[i]>>1)&1;
            }
            PLANES[axis]=ModelMesh.register(new ModelMesh(data));
        }
        return PLANES[axis];
    }
}
    }
    static final int[] SEEN = new int[8];

    // ---- masks

    static int[] pixels(Random r, int w, int h) {
        int[] p = new int[w * h];
        int kind = r.nextInt(6);
        for (int i = 0; i < p.length; i++) {
            boolean on = kind == 0 || kind == 1 && r.nextInt(8) != 0 || kind == 2 && r.nextBoolean() || kind == 3 && r.nextInt(8) == 0 || kind == 4;
            p[i] = on ? r.nextInt() | (r.nextBoolean() ? 0xFF000000 : 0x01000000) : r.nextInt() & 0xFFFFFF;
        }
        if (kind == 4) p[r.nextInt(p.length)] &= 0xFFFFFF;
        return p;
    }

    static int side(Random r) {
        return new int[] {1, 2, 3, 8, 16, 17, 32, 64}[r.nextInt(8)];
    }

    // ---- cubes

    static ModelPart.Vertex v(float[] p, float u, float w) {
        return new ModelPart.Vertex(p[0], p[1], p[2], u, w);
    }

    static ModelPart.Polygon quad(Random r, float[] a, float[] b, float[] c, float[] d, float u0, float v0, float u1, float v1) {
        if (r.nextInt(4) == 0) { float t = u0; u0 = u1; u1 = t; }
        if (r.nextInt(4) == 0) { float t = v0; v0 = v1; v1 = t; }
        boolean turn = r.nextInt(6) == 0;
        return new ModelPart.Polygon(new ModelPart.Vertex[] {v(a, u0, v0), turn ? v(b, u0, v1) : v(b, u1, v0), v(c, u1, v1), turn ? v(d, u1, v0) : v(d, u0, v1)}, new Vector3f());
    }

    static float[] p(float x, float y, float z) {
        return new float[] {x, y, z};
    }

    static ModelPart.Polygon[] box(Random r) {
        float[] lo = new float[3], hi = new float[3];
        for (int a = 0; a < 3; a++) {
            lo[a] = r.nextInt(17) - 8 + (r.nextInt(3) == 0 ? r.nextFloat() : 0);
            hi[a] = lo[a] + (r.nextInt(9) == 0 ? 0 : 1 + r.nextInt(12)) + (r.nextInt(5) == 0 ? r.nextFloat() : 0);
        }
        int flat = r.nextInt(8);
        if (flat < 3) hi[flat] = lo[flat];
        List<ModelPart.Polygon> out = new ArrayList<>();
        float scale = r.nextInt(3) == 0 ? 32 : 64;
        for (int a = 0; a < 3; a++) for (int s = 0; s < 2; s++) {
            int b = (a + 1) % 3, c = (a + 2) % 3;
            float[][] q = new float[4][3];
            for (int k = 0; k < 4; k++) {
                q[k][a] = s == 0 ? lo[a] : hi[a];
                q[k][b] = k == 1 || k == 2 ? hi[b] : lo[b];
                q[k][c] = k >= 2 ? hi[c] : lo[c];
            }
            float u = r.nextInt(40), w = r.nextInt(40);
            float du = hi[b] - lo[b], dv = hi[c] - lo[c];
            out.add(quad(r, q[0], q[1], q[2], q[3], u / scale, w / scale, (u + du) / scale, (w + dv) / scale));
        }
        if (r.nextInt(5) == 0) out.remove(r.nextInt(6));
        if (r.nextInt(9) == 0) out.add(out.get(r.nextInt(out.size())));
        return out.toArray(new ModelPart.Polygon[0]);
    }

    static ModelPart.Polygon[] loose(Random r) {
        ModelPart.Polygon[] out = new ModelPart.Polygon[r.nextInt(7)];
        int flat = r.nextInt(6);
        float size = r.nextInt(4) == 0 ? 2E-4F : 10;
        float[] only = p(r.nextFloat() * 4, r.nextFloat() * 4, r.nextFloat() * 4);
        for (int i = 0; i < out.length; i++) {
            float[][] q = new float[4][3];
            for (float[] c : q) for (int a = 0; a < 3; a++) c[a] = a == flat ? only[a] : (r.nextFloat() - .5F) * size;
            if (r.nextInt(6) == 0) q[3] = q[1].clone();
            if (r.nextInt(12) == 0) q[2][r.nextInt(3)] = -0F;
            float u = (r.nextFloat() - .2F) * 1.4F, w = (r.nextFloat() - .2F) * 1.4F;
            out[i] = quad(r, q[0], q[1], q[2], q[3], u, w, u + r.nextFloat() * .4F, w + r.nextFloat() * .4F);
        }
        return out;
    }

    static ModelPart.Cube cube(Random r) {
        return cube(r.nextInt(3) == 0 ? loose(r) : box(r));
    }

    // ---- the same

    static void same(Old.ModelCubeGeometry a, ModelCubeGeometry b, Random r, String at) {
        assertEquals(a.visible(), b.visible(), at);
        bits(a.bounds(), b.bounds(), at);
        assertEquals(a.meshes().size(), b.meshes().size(), at);
        for (int i = 0; i < a.meshes().size(); i++) {
            assertEquals(a.meshes().get(i).id(), b.meshes().get(i).id(), at);
            bits(a.meshes().get(i).triangles(), b.meshes().get(i).triangles(), at);
        }
        Matrix4f m = matrix(r);
        double x = r.nextDouble() * 9, y = -r.nextDouble() * 9, z = r.nextInt(3);
        List<ModelBox> oa = new ArrayList<>(), ob = new ArrayList<>();
        a.append(oa, "leg/" + at, m, x, y, z);
        b.append(ob, "leg/" + at, m, x, y, z);
        assertEquals(oa, ob, at);
        for (int i = 0; i < oa.size(); i++) assertArrayEquals(raw(oa.get(i)), raw(ob.get(i)), at);
        SEEN[a.visible() ? a.meshes().isEmpty() ? 0 : a.meshes().size() == 1 ? 1 : 2 : a.meshes().isEmpty() ? 3 : 4]++;
    }

    static long[] raw(ModelBox b) {
        double[] n = b.numbers();
        long[] out = new long[n.length];
        for (int i = 0; i < n.length; i++) out[i] = Double.doubleToRawLongBits(n[i]);
        return out;
    }

    static Matrix4f matrix(Random r) {
        Matrix4f m = new Matrix4f();
        if (r.nextInt(5) == 0) return m;
        return m.translate(r.nextFloat() * 3, -r.nextFloat(), r.nextFloat()).rotateXYZ(r.nextFloat() * 6, r.nextFloat() * 6, r.nextFloat() * 6).scale(.5F + r.nextFloat(), .5F + r.nextFloat(), r.nextBoolean() ? 1 : -1.5F);
    }

    static void bits(float[] a, float[] b, String at) {
        assertEquals(a.length, b.length, at);
        for (int i = 0; i < a.length; i++) assertEquals(Float.floatToRawIntBits(a[i]), Float.floatToRawIntBits(b[i]), at + " " + i);
    }

    @Test
    void cubesAsBefore() {
        Random r = new Random(54);
        for (int k = 0; k < 12000; k++) {
            int w = side(r), h = side(r);
            int[] px = pixels(r, w, h);
            boolean none = r.nextInt(12) == 0;
            ModelPart.Cube c = cube(r);
            same(Old.ModelCubeGeometry.bake(c, none ? null : Old.ModelTextureMask.alpha(w, h, px)), ModelCubes.bake(c, none ? null : MaskAlpha.alpha(w, h, px)), r, "" + k);
        }
        System.out.println("ModelCubeGeometrySameTest: solid " + SEEN[0] + " cut " + SEEN[1] + " cut in parts " + SEEN[2] + " unseen " + SEEN[3] + " unseen meshes " + SEEN[4]);
        for (int i = 0; i < 4; i++) if (i != 2) assertTrue(SEEN[i] > 200, "" + i);
        assertTrue(SEEN[2] > 5);
    }

    // a face of many pixels: more than MAX_TRIANGLES
    @Test
    void largeCubesAsBefore() {
        Random r = new Random(55);
        for (int k = 0; k < 20; k++) {
            int[] px = new int[4096];
            for (int i = 0; i < px.length; i++) px[i] = r.nextBoolean() ? -1 : 0;
            float s = 40 + r.nextInt(20);
            ModelPart.Cube c = cube(new ModelPart.Polygon[] {quad(r, p(0, 0, 0), p(s, 0, 0), p(s, s, 0), p(0, s, 0), 0, 0, s / 64, s / 64), quad(r, p(0, 0, k % 2), p(s, 0, k % 2), p(s, s, k % 2), p(0, s, k % 2), 0, 0, s / 64, s / 64)});
            same(Old.ModelCubeGeometry.bake(c, Old.ModelTextureMask.alpha(64, 64, px)), ModelCubes.bake(c, MaskAlpha.alpha(64, 64, px)), r, "large " + k);
        }
    }

    @Test
    void masksAsBefore() {
        Random r = new Random(56);
        for (int k = 0; k < 2000; k++) {
            int w = side(r), h = side(r), w2 = r.nextInt(3) == 0 ? w : side(r), h2 = r.nextInt(3) == 0 ? h : side(r);
            int[] px = pixels(r, w, h), px2 = pixels(r, w2, h2);
            var a = Old.ModelTextureMask.alpha(w, h, px);
            var b = MaskAlpha.alpha(w, h, px);
            mask(a, b);
            var a2 = Old.ModelTextureMask.alpha(w2, h2, px2);
            var b2 = MaskAlpha.alpha(w2, h2, px2);
            boolean noOver = r.nextInt(5) == 0, noBase = r.nextInt(5) == 0;
            mask(Old.ModelTextureMask.difference(noOver ? null : a, noBase ? null : a2), MaskAlpha.difference(noOver ? null : b, noBase ? null : b2));
            for (int i = 0; i < 40; i++) {
                float u = i < 10 ? r.nextInt(w + 1) / (float) w : r.nextFloat() * 1.4F - .2F, v = i < 10 ? r.nextInt(h + 1) / (float) h : r.nextFloat() * 1.4F - .2F;
                assertEquals(a.pixel(u, v), b.pixel(u, v));
                float u1 = i % 3 == 0 ? r.nextInt(w + 1) / (float) w + (r.nextInt(3) - 1) * 1E-4F / w : r.nextFloat() * 1.4F - .2F, v1 = i % 3 == 0 ? r.nextInt(h + 1) / (float) h + (r.nextInt(3) - 1) * 1E-4F / h : r.nextFloat() * 1.4F - .2F;
                assertEquals(a.any(u, v, u1, v1), b.any(u, v, u1, v1));
                assertEquals(a.any(u1, v1, u, v), b.any(u1, v1, u, v));
            }
        }
    }

    static void mask(Old.ModelTextureMask.Alpha a, MaskAlpha b) {
        assertEquals(a.width(), b.width());
        assertEquals(a.height(), b.height());
        assertArrayEquals(a.sums(), b.sums());
    }

    @Test
    void boxesAsBefore() {
        Random r = new Random(57);
        assertNull(MeshModelPose.box("x", new float[5], new Matrix4f(), 0, 0, 0));
        for (int k = 0; k < 4000; k++) {
            float[] b = new float[6];
            for (int a = 0; a < 3; a++) {
                b[a] = r.nextFloat() * 4 - 2;
                b[a + 3] = b[a] + (r.nextInt(5) == 0 ? 0 : r.nextInt(12) == 0 ? -.1F : r.nextFloat());
            }
            String name = "n".repeat(r.nextInt(80));
            Matrix4f m = matrix(r);
            ModelBox x = Old.MeshModelPose.box(name, b, m, 1.1, 2.2, -3.3), y = MeshModelPose.box(name, b, m, 1.1, 2.2, -3.3);
            assertEquals(x, y);
            if (x != null) assertArrayEquals(raw(x), raw(y));
        }
    }

    @Test
    void allocatesNoMore() throws Exception {
        String jvm = java.nio.file.Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process p = new ProcessBuilder(jvm, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName()).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        assertEquals(0, p.waitFor(), out);
        String[] line = out.trim().split("\\n");
        String[] n = line[line.length - 1].split(" ");
        System.out.println("ModelCubeGeometrySameTest: bytes interpreted (bake null, masked, append, masks), old new: " + line[line.length - 1]);
        for (int i = 0; i < n.length; i += 2) assertTrue(Long.parseLong(n[i + 1]) <= Long.parseLong(n[i]), out);
    }

    static final class Alloc {
        static final com.sun.management.ThreadMXBean BEAN = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();

        static long at() {
            return BEAN.getThreadAllocatedBytes(Thread.currentThread().getId());
        }

        public static void main(String[] args) {
            run();
            StringBuilder s = new StringBuilder();
            for (long v : run()) s.append(v).append(' ');
            System.out.println(s.toString().trim());
        }

        static long[] run() {
            long[] n = new long[8];
            Random r = new Random(58);
            Matrix4f m = new Matrix4f();
            for (int k = 0; k < 60; k++) {
                int[] px = pixels(r, 16, 16);
                ModelPart.Cube c = cube(r);
                // both meshes registered before either side
                ModelCubes.bake(c, MaskAlpha.alpha(16, 16, px));
                long s = at();
                Old.ModelCubeGeometry.bake(c, null);
                n[0] += at() - s;
                s = at();
                ModelCubes.bake(c, null);
                n[1] += at() - s;
                var oa = Old.ModelTextureMask.alpha(16, 16, px);
                var ob = MaskAlpha.alpha(16, 16, px);
                s = at();
                var ga = Old.ModelCubeGeometry.bake(c, oa);
                n[2] += at() - s;
                s = at();
                var gb = ModelCubes.bake(c, ob);
                n[3] += at() - s;
                List<ModelBox> out = new ArrayList<>(64);
                s = at();
                ga.append(out, "x", m, 1, 2, 3);
                n[4] += at() - s;
                out.clear();
                s = at();
                gb.append(out, "x", m, 1, 2, 3);
                n[5] += at() - s;
                s = at();
                Old.ModelTextureMask.difference(oa, Old.ModelTextureMask.alpha(16, 16, px));
                n[6] += at() - s;
                s = at();
                MaskAlpha.difference(ob, MaskAlpha.alpha(16, 16, px));
                n[7] += at() - s;
            }
            return n;
        }
    }
}
