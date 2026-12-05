package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// H3: 26.2's PlaneHitPolicy, LimbPolicy, AvatarHitPolicy.avatar and ModelWool before (Old, main's word for word) against
// core's HitFilters: the boxes kept, the volumes made and their marks. A mesh keeps its volume (ModelMesh.volume), so it
// and the marks are put back before each side. What it allocates interpreted (-Xint) no more.
@SuppressWarnings({"unused", "all"})
class HitFiltersSameTest {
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

    // the game's Identifier: two strings
    record Identifier(String namespace, String path) {
        static Identifier withDefaultNamespace(String path) {
            return new Identifier("minecraft", path);
        }
    }

    static final class Old {
    public static final float LARGE_SIZE=1.3F;
    static boolean large(float width,float height) { return Math.max(width,height)>=LARGE_SIZE; }
    public static boolean flat(ModelBox box) {
        if(box.mesh()==0) return false;
        var bounds=ModelMesh.get(box.mesh()).boundsData();
        return bounds[0]==bounds[3] || bounds[1]==bounds[4] || bounds[2]==bounds[5];
    }
    static List<ModelBox> filter(float width,float height,List<ModelBox> boxes) {
        if(!large(width,height)) return boxes;
        var solid=new java.util.ArrayList<ModelBox>();
        for(var box:boxes) {
            if(box.mesh()==0) solid.add(box);
            else volumeOf(ModelMesh.get(box.mesh())).ifPresent(mesh -> solid.add(mesh.id()==box.mesh()?box:box.withMesh(mesh.id())));
        }
        return solid.isEmpty() && !boxes.isEmpty()?List.of(Empty.BOX):solid;
    }
    private static java.util.Optional<ModelMesh> volumeOf(ModelMesh mesh) {
        var volume=mesh.volume;
        if(volume==null) mesh.volume=volume=java.util.Optional.ofNullable(volume(mesh));
        // the volume is its mesh's piece for F3+B too (ModelMesh.grouped: NTM's suit on the FBI agent and the bots,
        // flywheel), the mark as it is now: Flywheel may take the mesh after the volume was made
        volume.ifPresent(v -> {
            if(mesh.grouped && !v.grouped) v.grouped=true;
            if(mesh.flywheel && !v.flywheel) v.flywheel=true;
        });
        return volume;
    }
    // Плоские островки могут находиться внутри объёмной OBJ-группы и быть
    // повёрнуты под любым углом. Ограничивающая коробка этого не определяет.
    static ModelMesh volume(ModelMesh mesh) {
        float[] data=mesh.triangles(); int count=data.length/9;
        int[] parent=new int[count]; for(int i=0;i<count;i++) parent[i]=i;
        var vertices=new java.util.HashMap<String,Integer>();
        for(int i=0;i<count;i++) for(int v=0;v<9;v+=3) {
            int p=i*9+v;
            String key=Math.round(data[p]*1e6)+":"+Math.round(data[p+1]*1e6)+":"+Math.round(data[p+2]*1e6);
            Integer old=vertices.putIfAbsent(key,i);
            if(old!=null) parent[root(parent,i)]=root(parent,old);
        }
        var groups=new java.util.LinkedHashMap<Integer,java.util.List<Integer>>();
        for(int i=0;i<count;i++) groups.computeIfAbsent(root(parent,i),k -> new java.util.ArrayList<>()).add(i);
        var keep=new java.util.ArrayList<Integer>();
        for(var group:groups.values()) {
            int p=group.getFirst()*9;
            double ux=data[p+3]-data[p],uy=data[p+4]-data[p+1],uz=data[p+5]-data[p+2];
            double vx=data[p+6]-data[p],vy=data[p+7]-data[p+1],vz=data[p+8]-data[p+2];
            double nx=uy*vz-uz*vy,ny=uz*vx-ux*vz,nz=ux*vy-uy*vx;
            double tolerance=Math.sqrt(nx*nx+ny*ny+nz*nz)*1e-6;
            boolean volume=false;
            for(int t:group) for(int v=0;v<9;v+=3) {
                int a=t*9+v;
                if(Math.abs(nx*(data[a]-data[p])+ny*(data[a+1]-data[p+1])+nz*(data[a+2]-data[p+2]))>tolerance) volume=true;
            }
            if(volume) keep.addAll(group);
        }
        if(keep.size()==count) return mesh;
        if(keep.isEmpty()) return null;
        float[] result=new float[keep.size()*9];
        for(int i=0;i<keep.size();i++) System.arraycopy(data,keep.get(i)*9,result,i*9,9);
        return ModelMesh.register(new ModelMesh(result));
    }
    private static int root(int[] parents,int i) {
        while(parents[i]!=i) { parents[i]=parents[parents[i]]; i=parents[i]; } return i;
    }
    // Известная пустая геометрия не должна возвращаться к ванильной коробке.
    // Нулевая по площади грань кодирует её в существующем сетевом формате:
    // нет ни попаданий, ни рёбер, ни изменения протокола.
    private static final class Empty {
        static final ModelBox BOX=new ModelBox("empty_geometry",0,0,0,1,0,0,0,1,0,0,0,1)
                .withMesh(ModelMesh.register(new ModelMesh(new float[9])).id());
    }
    static boolean eligible(float width,float height) { return Math.max(width,height)>=1.3F; }
    public static final String SUFFIX="/wool";
    public static boolean isWool(ModelBox box) { return box.part().endsWith(SUFFIX); }
    private static final Identifier PLAYER=Identifier.withDefaultNamespace("player"),MANNEQUIN=Identifier.withDefaultNamespace("mannequin");
    static boolean avatar(Identifier type) { return type.equals(PLAYER) || type.equals(MANNEQUIN); }
    }
    static float q(Random r) {
        return r.nextInt(9) / 8F;
    }

    // a tetrahedron, a flat triangle, a flat fan, a near-flat piece (the tolerance's edge), a repeated corner, a
    // piece flat across x, a tetrahedron whose triangles' corners lie 1e-5 apart
    static void island(Random r, List<Float> out) {
        float[][] p = new float[4][];
        for (int i = 0; i < 4; i++) p[i] = new float[] {q(r), q(r), q(r)};
        int kind = r.nextInt(7), axis = r.nextInt(3);
        if (kind == 1) for (int i = 0; i < 4; i++) p[i][2] = .25F;
        if (kind == 5) for (int i = 0; i < 4; i++) p[i][0] = .5F;
        if (kind == 2) for (int i = 0; i < 4; i++) p[i][0] = p[i][1];
        if (kind == 3) {
            for (int i = 0; i < 4; i++) p[i][2] = .25F;
            p[3][2] += r.nextInt(5) * 1e-6F;
        }
        if (kind == 4) p[2] = p[0].clone();
        int[][] tri = {{0, 1, 2}, {0, 2, 3}, {0, 3, 1}, {1, 3, 2}};
        int n = kind == 0 || kind == 3 || kind == 6 || r.nextBoolean() ? 4 : 1;
        for (int t = 0; t < n; t++) for (int v : tri[t]) for (int c = 0; c < 3; c++) out.add(kind == 6 ? p[v][c] * .9F + (c == axis ? t * 1e-5F : 0F) : p[v][c]);
    }

    static ModelMesh mesh(Random r) {
        List<Float> f = new ArrayList<>();
        for (int i = 0, n = 1 + r.nextInt(3); i < n; i++) island(r, f);
        float[] a = new float[f.size()];
        for (int i = 0; i < a.length; i++) a[i] = f.get(i);
        return ModelMesh.register(new ModelMesh(a));
    }

    static List<ModelMesh> meshes(Random r, int n) {
        LinkedHashSet<ModelMesh> out = new LinkedHashSet<>();
        for (int i = 0; i < n; i++) out.add(mesh(r));
        return List.copyOf(out);
    }

    static ModelBox box(Random r, List<ModelMesh> meshes) {
        ModelBox b = new ModelBox("part" + r.nextInt(5) + (r.nextInt(4) == 0 ? "/wool" : r.nextInt(4) == 0 ? "/wool/x" : ""), r.nextGaussian(), 0, 1, 1, 0, 0, 0, 1, 0, 0, 0, 1);
        return r.nextInt(4) == 0 ? b : b.withMesh(meshes.get(r.nextInt(meshes.size())).id());
    }

    static float size(Random r) {
        return switch (r.nextInt(6)) {
            case 0 -> 1.3F;
            case 1 -> Math.nextDown(1.3F);
            case 2 -> Math.nextUp(1.3F);
            case 3 -> r.nextBoolean() ? Float.NaN : -0F;
            default -> r.nextFloat() * 3;
        };
    }

    static void reset(List<ModelMesh> meshes, boolean[] grouped, boolean[] flywheel) {
        for (int i = 0; i < meshes.size(); i++) {
            ModelMesh m = meshes.get(i);
            m.volume = null;
            m.grouped = grouped[i];
            m.flywheel = flywheel[i];
        }
    }

    // a mesh after a call: its volume's triangles and marks
    static String state(List<ModelMesh> meshes) {
        StringBuilder s = new StringBuilder();
        for (ModelMesh m : meshes) {
            s.append(m.grouped).append(m.flywheel);
            var v = m.volume;
            if (v == null) s.append(" -;");
            else if (v.isEmpty()) s.append(" none;");
            else s.append(' ').append(v.get().id()).append(v.get() == m).append(Arrays.hashCode(v.get().triangles())).append(v.get().grouped).append(v.get().flywheel).append(';');
        }
        return s.toString();
    }

    @Test
    void boxesAsBefore() {
        Random r = new Random(51);
        int same = 0, empty = 0, less = 0, moved = 0, small = 0;
        for (int k = 0; k < 1500; k++) {
            List<ModelMesh> meshes = k % 20 == 0 || k < 1 ? POOL = meshes(r, 12) : POOL;
            boolean[] grouped = new boolean[meshes.size()], flywheel = new boolean[meshes.size()];
            for (int i = 0; i < grouped.length; i++) {
                grouped[i] = r.nextBoolean();
                flywheel[i] = r.nextInt(3) == 0;
            }
            List<ModelBox> boxes = new ArrayList<>();
            for (int i = 0, n = r.nextInt(6); i < n; i++) boxes.add(box(r, meshes));
            float w = size(r), h = size(r);
            for (int side = 0; side < 2; side++) {
                if (side == 0) {
                    reset(meshes, grouped, flywheel);
                    // a volume is one object for equal triangles: its marks, put back too
                    A = Old.filter(w, h, boxes);
                    SA = state(meshes);
                    unmark(meshes);
                } else {
                    reset(meshes, grouped, flywheel);
                    List<ModelBox> b = HitFilters.filter(w, h, boxes);
                    assertEquals(A, b, () -> w + " " + h + " " + boxes);
                    assertEquals(A == boxes, b == boxes);
                    assertEquals(SA, state(meshes));
                    unmark(meshes);
                    if (b == boxes) small++;
                    else if (b.size() == 1 && b.get(0).part().equals("empty_geometry")) empty++;
                    else if (b.size() < boxes.size()) less++;
                    else if (!b.equals(boxes)) moved++;
                    else same++;
                }
            }
            for (ModelBox b : boxes) {
                assertEquals(Old.isWool(b), HitFilters.isWool(b));
                assertEquals(Old.flat(b), HitFilters.flat(b));
            }
            assertEquals(Old.large(w, h), HitFilters.large(w, h));
            assertEquals(Old.eligible(w, h), HitFilters.limbs(w, h));
        }
        System.out.println("HitFiltersSameTest: small " + small + ", same " + same + ", empty " + empty + ", less " + less + ", moved " + moved);
        assertTrue(small > 200 && same > 50 && empty > 50 && less > 50 && moved > 30, "cover");
        assertEquals(Old.LARGE_SIZE, HitFilters.LARGE_SIZE);
        assertEquals(Old.SUFFIX, HitFilters.WOOL);
    }

    static List<ModelMesh> POOL;
    static List<ModelBox> A;
    static String SA;

    // the volumes' marks (set in place by volumeOf) and their meshes'
    static void unmark(List<ModelMesh> meshes) {
        for (ModelMesh m : meshes) if (m.volume != null) m.volume.ifPresent(v -> {
            v.grouped = false;
            v.flywheel = false;
        });
    }

    @Test
    void volumesAsBefore() {
        Random r = new Random(52);
        int whole = 0, none = 0, part = 0;
        for (int k = 0; k < 2000; k++) {
            ModelMesh m = k < 400 ? mesh(r) : meshUnregistered(r);
            ModelMesh a = Old.volume(m), b = HitFilters.volume(m);
            if (a == null) none++;
            else if (a == m) whole++;
            else part++;
            assertEquals(a == null ? null : a.id(), b == null ? null : b.id());
            if (a != null) assertTrue(Arrays.equals(a.triangles(), b.triangles()) && (a == m) == (b == m));
        }
        assertTrue(whole > 100 && none > 100 && part > 100, whole + " " + none + " " + part);
    }

    static ModelMesh meshUnregistered(Random r) {
        List<Float> f = new ArrayList<>();
        for (int i = 0, n = 1 + r.nextInt(2); i < n; i++) island(r, f);
        float[] a = new float[f.size()];
        for (int i = 0; i < a.length; i++) a[i] = f.get(i);
        return new ModelMesh(a);
    }

    @Test
    void namesAsBefore() {
        String[] ns = {"minecraft", "hbm", "", "Minecraft"}, path = {"player", "mannequin", "zombie", "player/x", "", "Player"};
        for (String n : ns) for (String p : path)
            assertEquals(Old.avatar(new Identifier(n, p)), HitFilters.avatar(n, p), n + ":" + p);
        assertTrue(HitFilters.avatar("minecraft", "player") && HitFilters.avatar("minecraft", "mannequin"));
    }

    @Test
    void allocatesNoMore() throws Exception {
        String jvm = java.nio.file.Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process p = new ProcessBuilder(jvm, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName()).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        assertEquals(0, p.waitFor(), out);
        String[] line = out.trim().split("\\n");
        String[] n = line[line.length - 1].split(" ");
        System.out.println("HitFiltersSameTest: bytes interpreted (filter cold, filter warm, flat, small rules), old new: " + line[line.length - 1]);
        for (int i = 0; i < n.length; i += 2) assertTrue(Long.parseLong(n[i + 1]) <= Long.parseLong(n[i]), out);
    }

    static final class Alloc {
        static final com.sun.management.ThreadMXBean BEAN = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();

        static long at() {
            return BEAN.getThreadAllocatedBytes(Thread.currentThread().getId());
        }

        public static void main(String[] args) {
            run();
            long[] n = run();
            StringBuilder s = new StringBuilder();
            for (long v : n) s.append(v).append(' ');
            System.out.println(s.toString().trim());
        }

        static long[] run() {
            Random r = new Random(53);
            long[] n = new long[8];
            List<ModelMesh> meshes = meshes(r, 40);
            boolean[] off = new boolean[meshes.size()];
            for (int k = 0; k < 1500; k++) {
                List<ModelBox> boxes = new ArrayList<>();
                for (int i = 0; i < 4; i++) boxes.add(box(r, meshes));
                Identifier id = new Identifier("hbm", "x");
                for (int warm = 0; warm < 2; warm++) for (int side = 0; side < 2; side++) {
                    if (warm == 0) reset(meshes, off, off);
                    long s = at();
                    if (side == 0) Old.filter(2F, 2F, boxes);
                    else HitFilters.filter(2F, 2F, boxes);
                    n[warm * 2 + side] += at() - s;
                }
                long s = at();
                for (ModelBox b : boxes) if (b.mesh() != 0) Old.flat(b);
                n[4] += at() - s;
                s = at();
                for (ModelBox b : boxes) if (b.mesh() != 0) HitFilters.flat(b);
                n[5] += at() - s;
                s = at();
                Old.avatar(id);
                Old.isWool(boxes.get(0));
                Old.eligible(1F, 2F);
                n[6] += at() - s;
                s = at();
                HitFilters.avatar(id.namespace(), id.path());
                HitFilters.isWool(boxes.get(0));
                HitFilters.limbs(1F, 2F);
                n[7] += at() - s;
            }
            return n;
        }
    }
}
