package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.util.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// H7: the old arithmetic and ordering against core, including cache hits and moving frames.
@SuppressWarnings({"unused", "all"})
class ContourSameTest {
    private Object meshes;

    @BeforeEach void keepMeshes() throws Exception {
        Class.forName(HeadProfiles.class.getName());
        Class.forName(ModelHeads.class.getName());
        Class.forName(Old.ModelHeads.class.getName());
        meshes=meshCache().get(null);
        ModelContours.clear();
        Old.ModelContours.clear();
        ContourAge.clear();
        Old.ContourAge.clear();
        headCache(ModelHeads.class).clear();
        headCache(Old.ModelHeads.class).clear();
    }
    @AfterEach void meshesBack() throws Exception {
        ModelContours.clear();
        Old.ModelContours.clear();
        ContourAge.clear();
        Old.ContourAge.clear();
        headCache(ModelHeads.class).clear();
        headCache(Old.ModelHeads.class).clear();
        meshCache().set(null,meshes);
    }
    private static Field meshCache() throws Exception {
        var field=ModelMesh.class.getDeclaredField("CACHE");
        field.setAccessible(true);
        return field;
    }
    private static Map<?,?> headCache(Class<?> type) throws Exception {
        var field=type.getDeclaredField("CACHE");
        field.setAccessible(true);
        return (Map<?,?>)field.get(null);
    }
    /** Bit for bit, the zeros' signs too; a NaN's sign and payload are the JIT's choice and count as one NaN. */
    private static void bits(double expected,double actual) {
        assertEquals(Double.doubleToLongBits(expected),Double.doubleToLongBits(actual));
    }
    private static void point(Old.Vec3 expected,Vec3d actual) {
        bits(expected.x,actual.x());bits(expected.y,actual.y());bits(expected.z,actual.z());
    }
    private static Old.Vec3 old(Vec3d p) { return new Old.Vec3(p.x(),p.y(),p.z()); }
    private static List<Old.Vec3[]> old(List<Vec3d[]> strips) {
        return strips.stream().map(s->Arrays.stream(s).map(ContourSameTest::old).toArray(Old.Vec3[]::new)).toList();
    }
    private static int lines(List<Old.Vec3[]> expected,List<Vec3d[]> actual) {
        assertEquals(expected.size(),actual.size());
        int count=0;
        for(int s=0;s<expected.size();s++) {
            assertEquals(expected.get(s).length,actual.get(s).length);
            for(int p=0;p<expected.get(s).length;p++) point(expected.get(s)[p],actual.get(s)[p]);
            count+=actual.get(s).length/2;
        }
        return count;
    }
    private static void frame(Old.ModelContours.Frame expected,ModelContours.Frame actual,Vec3d p,ModelBox box) {
        point(expected.origin(),actual.origin());point(expected.u(),actual.u());
        point(expected.v(),actual.v());point(expected.w(),actual.w());
        point(expected.local(old(p)),actual.local(p));
        point(expected.world(old(p)),actual.world(p));
        point(expected.direction(old(p)),actual.direction(p));
        box(expected.local(box),actual.local(box));
    }
    private static void box(ModelBox expected,ModelBox actual) {
        assertEquals(expected.part(),actual.part());assertEquals(expected.mesh(),actual.mesh());
        var a=expected.numbers();var b=actual.numbers();
        for(int i=0;i<a.length;i++) bits(a[i],b[i]);
    }
    private static void boxes(List<ModelBox> expected,List<ModelBox> actual) {
        assertEquals(expected.size(),actual.size());
        for(int i=0;i<expected.size();i++) box(expected.get(i),actual.get(i));
    }
    private static void span(double[] expected,double[] actual) {
        if(expected==null) { assertNull(actual);return; }
        assertNotNull(actual);assertEquals(expected.length,actual.length);
        for(int i=0;i<expected.length;i++) bits(expected[i],actual[i]);
    }
    private static ModelBox unit(String name,double x,double y,double z,double sx,double sy,double sz,long mesh) {
        return new ModelBox(name,x,y,z,sx,0,0,0,sy,0,0,0,sz,mesh);
    }
    private static ModelBox move(ModelBox b,double angle,double x,double y,double z) {
        double c=Math.cos(angle),s=Math.sin(angle);
        return new ModelBox(b.part(),c*b.x()+s*b.z()+x,b.y()+y,-s*b.x()+c*b.z()+z,
                c*b.ux()+s*b.uz(),b.uy(),-s*b.ux()+c*b.uz(),
                c*b.vx()+s*b.vz(),b.vy(),-s*b.vx()+c*b.vz(),
                c*b.wx()+s*b.wz(),b.wy(),-s*b.wx()+c*b.wz(),b.mesh());
    }
    private static ModelMesh mesh(Random r,int kind) {
        float h=.2F+r.nextFloat()*.6F;
        float[] data=kind==0?new float[]{0,0,0, 1,0,0, 0,1,0, 0,0,0, 0,1,0, 0,0,h,
                0,0,0, 0,0,h, 1,0,0, 1,0,0, 0,0,h, 0,1,0}
                :kind==1?new float[]{0,0,h, 1,0,h, 1,1,h, 0,0,h, 1,1,h, 0,1,h}
                :ModelMesh.CUBE.clone();
        return ModelMesh.register(new ModelMesh(data));
    }
    private static List<ModelBox> sample(Random r,int kind) {
        double w=.4+r.nextDouble()*2,h=.4+r.nextDouble()*2,d=.4+r.nextDouble()*2;
        var out=new ArrayList<ModelBox>();
        String root="root"+r.nextInt(512);
        out.add(unit(root,0,0,0,w,h,d,0));
        out.add(unit(root+"/lining",w*.1,h*.1,d*.1,w*.8,h*.8,d*.8,0));
        out.add(unit("neighbor",kind==1?w:w*(r.nextDouble()*.9),kind==2?h:0,0,w*.7,h*1.3,d,0));
        if(kind==3) out.add(unit("flat",-.2,0,.2,1,0,1,0));
        if(kind>=4) {
            var mesh=mesh(r,kind==4?0:1);
            mesh.grouped=true;
            out.add(unit("mesh/armor",-.3,-.2,-.1,w*1.1,h*.8,d*1.2,mesh.id()));
            out.add(unit("mesh/armor",-.3,-.2,-.1,w*1.1,h*.8,d*1.2,mesh.id()));
            out.add(unit("mesh/armor/lining",0,0,0,w*.2,h*.2,d*.2,mesh.id()));
            var fly=mesh(r,0);fly.grouped=true;fly.flywheel=true;
            out.add(unit("mesh/flywheel",w*.8,0,0,w,h*.5,d*.5,fly.id()));
        }
        if(kind==0) {
            var b=out.get(2);
            out.set(2,new ModelBox(b.part(),b.x(),b.y(),b.z(),b.ux(),.17,.23,.11,b.vy(),-.13,-.19,.07,b.wz()));
        }
        return out;
    }
    @Test void contoursSurfacesSelectionAndFramesAreBitwiseTheSame() {
        var random=new Random(0x4837);
        int segments=0,surfaceSegments=0,selectedSegments=0,groups=0;
        for(int kind=0;kind<6;kind++) for(int set=0;set<200;set++) {
            var base=sample(random,kind);
            for(int tick=0;tick<3;tick++) {
                double angle=random.nextDouble()*6-3,x=random.nextDouble()*1000,y=random.nextDouble()*100,z=random.nextDouble()*1000;
                var posed=base.stream().map(b->move(b,angle,x,y,z)).toList();
                var p=new Vec3d(random.nextDouble(),random.nextDouble(),random.nextDouble());
                frame(Old.ModelContours.Frame.of(posed.getFirst()),ModelContours.Frame.of(posed.getFirst()),p,posed.getLast());
                for(var b:posed) point(Old.ModelContours.point(b,p.x(),p.y(),p.z()),ModelContours.point(b,p.x(),p.y(),p.z()));
                var a=Old.ModelContours.split(posed);var b=ModelContours.split(posed);
                boxes(a.together(),b.together());assertEquals(a.groups().size(),b.groups().size());groups+=b.groups().size();
                for(int g=0;g<a.groups().size();g++) boxes(a.groups().get(g),b.groups().get(g));
                int[][] parents=Old.ModelContours.parents(posed);
                int[][] actual=parents(posed);
                assertEquals(parents.length,actual.length);
                for(int i=0;i<parents.length;i++) assertArrayEquals(parents[i],actual[i]);
                assertSame(actual,parents(posed));
                for(int repeat=0;repeat<2;repeat++) {
                    var expected=Old.ModelContours.outline(posed);var outline=ModelContours.outline(posed);
                    frame(expected.frame(),outline.frame(),p,posed.getLast());
                    segments+=lines(expected.edges(),outline.edges());
                    var oldEdges=Old.ModelContours.edges(posed);var edges=ModelContours.edges(posed);
                    segments+=lines(oldEdges,edges);
                    var selected=List.<Vec3d[]>of(new Vec3d[]{ModelContours.point(posed.getFirst(),0,0,0),
                            ModelContours.point(posed.getFirst(),.37,0,0)});
                    selectedSegments+=lines(Old.SelectionContours.remaining(oldEdges,old(selected)),SelectionContours.remaining(edges,selected));
                    if(!MobBenchMetrics.LEGACY) assertSame(outline.edges(),ModelContours.outline(posed).edges());
                }
                var surface=new ContourSurface(posed);var before=new Old.ContourSurface(posed);
                for(var box:posed) {
                    var data=box.mesh()==0?ModelMesh.CUBE:ModelMesh.get(box.mesh()).triangles();
                    for(int at=0;at<data.length;at+=9) {
                        var from=ModelContours.point(box,data[at],data[at+1],data[at+2]);
                        var to=ModelContours.point(box,data[at+3],data[at+4],data[at+5]);
                        for(int i=0;i<posed.size();i++) span(before.interiorSpan(i,old(from),old(to)),surface.interiorSpan(i,from,to));
                        var expected=new ArrayList<Old.Vec3>();var actualPoints=new ArrayList<Vec3d>();
                        var visible=List.of(new double[]{0,.23},new double[]{.41,1});
                        before.append(expected,old(from),old(to),visible,box);
                        surface.append(actualPoints,from,to,visible,box);
                        assertEquals(expected.size(),actualPoints.size());
                        for(int i=0;i<expected.size();i++) point(expected.get(i),actualPoints.get(i));
                        surfaceSegments+=actualPoints.size()/2;
                    }
                }
                assertEquals(before.triangleChecks(),surface.triangleChecks());
            }
        }
        assertTrue(segments>0);assertTrue(surfaceSegments>0);assertTrue(selectedSegments>0);assertTrue(groups>0);
    }
    private static int[][] parents(List<ModelBox> boxes) {
        try {
            var method=ModelContours.class.getDeclaredMethod("parents",List.class);
            method.setAccessible(true);return (int[][])method.invoke(null,boxes);
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    @Test void cutsGeometryAndPickingAreBitwiseTheSame() {
        var random=new Random(0x483743);
        assertArrayEquals(Old.ModelDebugRender.CUBE,ModelMesh.CUBE);
        int hits=0,segments=0,inside=0;
        for(int kind=0;kind<6;kind++) for(int set=0;set<200;set++) {
            var base=sample(random,kind);
            double angle=random.nextDouble()*6;
            var boxes=base.stream().map(b->move(b,angle,13,-7,29)).toList();
            var b=boxes.getFirst();
            var from=ModelContours.point(b,.31,.37,-1);var to=ModelContours.point(b,.31,.37,2);
            for(int repeat=0;repeat<2;repeat++) {
                var expected=Old.HeadLabelGeometry.pick(boxes,old(from),old(to));
                var actual=HeadLabelGeometry.pick(boxes,from,to);
                assertEquals(expected==null,actual==null);
                if(expected!=null) {
                    hits++;assertEquals(expected.box(),actual.box());assertEquals(expected.triangle(),actual.triangle());bits(expected.t(),actual.t());
                    assertEquals(expected.token(true),actual.token(true));assertEquals(expected.token(false),actual.token(false));
                }
                for(int i=0;i<boxes.size();i++) {
                    var box=boxes.get(i);
                    assertArrayEquals(Old.HeadLabelGeometry.triangles(box),HeadLabelGeometry.triangles(box));
                    var data=HeadLabelGeometry.triangles(box);
                    for(int at=0;at<data.length;at+=3) point(Old.HeadLabelGeometry.point(box,data,at),HeadLabelGeometry.point(box,data,at));
                    for(String token:List.of(i+":-1",i+":0",i+":"+(data.length/9-1))) {
                        var tokens=List.of(token);
                        segments+=lines(Old.HeadLabelGeometry.edges(boxes,tokens),HeadLabelGeometry.edges(boxes,tokens));
                        var p=new HeadLabelCuts.Plane(0,1,0,-box.y()-.3*box.vy());
                        var q=new HeadLabelCuts.Plane(Math.cos(angle),0,-Math.sin(angle),2);
                        var op=new Old.HeadLabelCuts.Plane(p.nx(),p.ny(),p.nz(),p.d());
                        var oq=new Old.HeadLabelCuts.Plane(q.nx(),q.ny(),q.nz(),q.d());
                        for(var planes:List.of(List.<HeadLabelCuts.Plane>of(),List.of(p),List.of(p,q),List.of(p.flip()))) {
                            var oldPlanes=planes.stream().map(v->new Old.HeadLabelCuts.Plane(v.nx(),v.ny(),v.nz(),v.d())).toList();
                            segments+=lines(Old.HeadLabelCuts.edges(boxes,tokens,Map.of(token,oldPlanes)),HeadLabelCuts.edges(boxes,tokens,Map.of(token,planes)));
                            for(var testPoint:List.of(from,to,ModelContours.point(box,.5,.5,.5))) {
                                boolean yes=HeadLabelCuts.contains(testPoint,planes);
                                assertEquals(Old.HeadLabelCuts.contains(old(testPoint),oldPlanes),yes);
                                if(yes) inside++;
                            }
                        }
                        for(var testPoint:List.of(from,to)) {
                            bits(op.distance(old(testPoint)),p.distance(testPoint));
                            bits(oq.distance(old(testPoint)),q.distance(testPoint));
                        }
                        bits(op.flip().nx(),p.flip().nx());bits(op.flip().ny(),p.flip().ny());
                        bits(op.flip().nz(),p.flip().nz());bits(op.flip().d(),p.flip().d());
                    }
                }
                var tokens=List.of("0:-1","1:-1");
                segments+=lines(Old.HeadLabelCuts.edges(boxes,tokens,Map.of()),HeadLabelCuts.edges(boxes,tokens,Map.of()));
                segments+=lines(Old.HeadLabelGeometry.edges(boxes,List.of("-1:-1",boxes.size()+":-1","0:99999")),
                        HeadLabelGeometry.edges(boxes,List.of("-1:-1",boxes.size()+":-1","0:99999")));
            }
        }
        assertTrue(hits>0);assertTrue(segments>0);assertTrue(inside>0);
        assertSame(ModelMesh.CUBE,HeadLabelGeometry.triangles(unit("cube",0,0,0,1,1,1,0)));
        for(double[] p:new double[][]{{0,0,0,0},{Double.NaN,0,1,0},{1,0,0,Double.POSITIVE_INFINITY}}) {
            assertThrows(IllegalArgumentException.class,()->new Old.HeadLabelCuts.Plane(p[0],p[1],p[2],p[3]));
            assertThrows(IllegalArgumentException.class,()->new HeadLabelCuts.Plane(p[0],p[1],p[2],p[3]));
        }
    }
    private record Owner(int id) {}
    @Test void batchedOutlinesAndAgeKeepOrderAndWeakKeyEquality() throws Exception {
        var random=new Random(0x483741);
        int segments=0;
        for(int set=0;set<240;set++) {
            ModelContours.clear();Old.ModelContours.clear();
            ContourAge.clear();Old.ContourAge.clear();
            var base=sample(random,set%6);
            var owner=new Owner(set);
            long built=ModelContours.builds(),oldBuilt=Old.ModelContours.builds();
            for(int tick=0;tick<3;tick++) {
                int frame=tick;
                var posed=base.stream().map(b->move(b,frame*.17,frame*.3,frame*.1,-frame*.4)).toList();
                var all=List.of(posed,posed,List.of(posed.getFirst()),List.of(posed.getLast()));
                var expected=Old.ModelContours.outlines(all,null);
                var actual=ModelContours.outlines(all,null);
                assertEquals(expected.size(),actual.size());
                for(int i=0;i<expected.size();i++) {
                    frame(expected.get(i).frame(),actual.get(i).frame(),new Vec3d(.2,.3,.4),posed.getFirst());
                    segments+=lines(expected.get(i).edges(),actual.get(i).edges());
                }
                var equalOwner=tick==0?owner:new Owner(set);
                ContourAge.check(equalOwner,posed,actual.getFirst());
                Old.ContourAge.check(equalOwner,posed,expected.getFirst());
                assertEquals(Old.ContourAge.points,ContourAge.points);
                assertEquals(Old.ContourAge.now,ContourAge.now);
                assertEquals(Old.ContourAge.earlier,ContourAge.earlier);
                assertEquals(Old.ContourAge.older,ContourAge.older);
                assertEquals(Old.ModelContours.builds()-oldBuilt,ModelContours.builds()-built);
            }
            var field=ContourAge.class.getDeclaredField("PAST");field.setAccessible(true);
            var oldField=Old.ContourAge.class.getDeclaredField("PAST");oldField.setAccessible(true);
            var past=(Map<?,?>)field.get(null);var previous=(Map<?,?>)oldField.get(null);
            assertEquals(previous.size(),past.size());
            assertEquals(3,((Deque<?>)past.get(owner)).size());
            assertEquals(3,((Deque<?>)previous.get(owner)).size());
            assertTrue(ContourAge.points>0);
        }
        assertTrue(segments>0);
    }
    @Test void legacyWhenEnabled() {
        org.junit.jupiter.api.Assumptions.assumeTrue(MobBenchMetrics.LEGACY,
                "LEGACY is static final: needs ntmgunfeel.benchMobs and ntmgunfeel.benchLegacy at JVM startup");
        var random=new Random(0x48374c);
        int segments=0;
        for(int set=0;set<240;set++) {
            var boxes=sample(random,set%6);
            var p=new Vec3d(random.nextDouble(),random.nextDouble(),random.nextDouble());
            frame(Old.ModelContours.Frame.of(boxes.getFirst()),ModelContours.Frame.of(boxes.getFirst()),p,boxes.getLast());
            segments+=lines(Old.ModelContours.edges(boxes),ModelContours.edges(boxes));
            segments+=lines(Old.ModelContours.edges(boxes),ModelContours.edges(boxes));
        }
        assertTrue(segments>0);
    }
    private static List<ModelBox> profile(HeadProfiles.Profile profile) {
        var out=new ArrayList<ModelBox>();
        for(var ref:profile.parts()) {
            var c=ref.center();var s=ref.size();
            out.add(unit(ref.name(),c.x()-s[0]/2,c.y()-s[1]/2,c.z()-s[2]/2,s[0],s[1],s[2],0));
        }
        return out;
    }
    private static void resolution(Old.ModelHeads.Resolution expected,ModelHeads.Resolution actual) {
        assertEquals(expected.source(),actual.source());assertEquals(expected.reason(),actual.reason());
        assertEquals(Float.floatToRawIntBits(expected.confidence()),Float.floatToRawIntBits(actual.confidence()));
        assertEquals(expected.missing(),actual.missing());assertEquals(expected.zones().size(),actual.zones().size());
        for(int i=0;i<expected.zones().size();i++) {
            var a=expected.zones().get(i);var b=actual.zones().get(i);
            box(a.box(),b.box());boxes(a.pieces(),b.pieces());assertEquals(a.planes().size(),b.planes().size());
            for(int p=0;p<a.planes().size();p++) {
                var x=a.planes().get(p);var y=b.planes().get(p);
                bits(x.x(),y.x());bits(x.y(),y.y());bits(x.z(),y.z());bits(x.d(),y.d());
            }
        }
    }
    @Test void headsUseTheSameResourceLayoutsAndCache() throws Exception {
        assertNotNull(getClass().getResource("/ntmgunfeel-heads.json"));
        assertNotNull(getClass().getResource("/ntmgunfeel-limbs.json"));
        var bank=HeadProfiles.all();
        assertTrue(bank.size()>=200);
        var cube=ModelMesh.register(new ModelMesh(ModelMesh.CUBE));
        int checked=0,zones=0,limbs=0,none=0;
        for(var entry:new TreeMap<>(bank).entrySet()) {
            String type=entry.getKey();
            var boxes=profile(entry.getValue());
            if(boxes.isEmpty()) boxes=List.of(unit("root",0,0,0,1,1,1,0));
            for(int tick=0;tick<3;tick++) {
                double scale=1+tick*.31;
                var posed=new ArrayList<ModelBox>();
                for(var b:boxes) posed.add(new ModelBox(b.part(),b.x()*scale,b.y()*scale,b.z()*scale,
                        b.ux()*scale,b.uy()*scale,b.uz()*scale,b.vx()*scale,b.vy()*scale,b.vz()*scale,b.wx()*scale,b.wy()*scale,b.wz()*scale,tick==1?cube.id():b.mesh()));
                Collections.rotate(posed,tick);
                double angle=-Math.toRadians(tick*17);
                var turned=posed.stream().map(b->move(b,angle,0,0,0)).toList();
                for(int repeat=0;repeat<2;repeat++) {
                    var head=ModelHeads.resolve(type,turned,tick*17);
                    resolution(Old.ModelHeads.resolve(type,turned,tick*17),head);zones+=head.zones().size();
                    var limb=ModelHeads.limbs(type,turned,tick*17);
                    resolution(Old.ModelHeads.limbs(type,turned,tick*17),limb);limbs+=limb.zones().size();
                    resolution(Old.ModelHeads.resolve("foreign:"+type,turned,tick*17),ModelHeads.resolve("foreign:"+type,turned,tick*17));
                }
                assertEquals(Old.ModelHeads.layout(turned),layout(turned));
                checked++;
            }
            assertEquals(Old.ModelHeads.noHead(type),ModelHeads.noHead(type));
            if(ModelHeads.noHead(type)) none++;
        }
        for(int i=0;i<200;i++) for(boolean head:new boolean[]{false,true}) for(boolean limb:new boolean[]{false,true})
            bits(Old.ModelHeads.multiplier(head,limb),ModelHeads.multiplier(head,limb));
        assertTrue(checked>=200);assertTrue(zones>0);assertTrue(limbs>0);assertTrue(none>0);
    }
    private static long layout(List<ModelBox> boxes) throws Exception {
        var method=ModelHeads.class.getDeclaredMethod("layout",List.class);
        method.setAccessible(true);return (long)method.invoke(null,boxes);
    }

    static final class Old {

/**
 * A point or a direction in the world, for core's code: what Minecraft's {@code Vec3} is to the version's code, with the
 * very same arithmetic (each method does the operations of 26.2's {@code Vec3} in the same order, so its doubles come out
 * bit for bit the same; Vec3dTest on 26.2 holds it). The version turns one into the other where its code meets core's
 * (on 26.2 {@code Vecs}).
 */
public record Vec3(double x, double y, double z) {
    public static final Vec3 ZERO = new Vec3(0.0, 0.0, 0.0);

    /** Vec3.normalize's floor: a shorter vector has no direction and comes out as {@link #ZERO}. */
    private static final double NORMALIZE_FLOOR = 1.0E-5F;

    public Vec3 add(double dx, double dy, double dz) {
        return new Vec3(x + dx, y + dy, z + dz);
    }

    public Vec3 add(Vec3 v) {
        return add(v.x, v.y, v.z);
    }

    // as Vec3: the negated amounts added
    public Vec3 subtract(double dx, double dy, double dz) {
        return add(-dx, -dy, -dz);
    }

    public Vec3 subtract(Vec3 v) {
        return subtract(v.x, v.y, v.z);
    }

    /** {@code v - this}. */
    public Vec3 vectorTo(Vec3 v) {
        return new Vec3(v.x - x, v.y - y, v.z - z);
    }

    public Vec3 multiply(double fx, double fy, double fz) {
        return new Vec3(x * fx, y * fy, z * fz);
    }

    public Vec3 multiply(Vec3 v) {
        return multiply(v.x, v.y, v.z);
    }

    public Vec3 scale(double f) {
        return multiply(f, f, f);
    }

    public Vec3 reverse() {
        return scale(-1.0);
    }

    public Vec3 normalize() {
        double d = Math.sqrt(x * x + y * y + z * z);
        return d < NORMALIZE_FLOOR ? ZERO : new Vec3(x / d, y / d, z / d);
    }

    public double dot(Vec3 v) {
        return x * v.x + y * v.y + z * v.z;
    }

    public Vec3 cross(Vec3 v) {
        return new Vec3(y * v.z - z * v.y, z * v.x - x * v.z, x * v.y - y * v.x);
    }

    public double length() {
        return Math.sqrt(x * x + y * y + z * z);
    }

    public double lengthSqr() {
        return x * x + y * y + z * z;
    }

    public double horizontalDistance() {
        return Math.sqrt(x * x + z * z);
    }

    public double horizontalDistanceSqr() {
        return x * x + z * z;
    }

    public double distanceTo(Vec3 v) {
        double dx = v.x - x, dy = v.y - y, dz = v.z - z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public double distanceToSqr(Vec3 v) {
        double dx = v.x - x, dy = v.y - y, dz = v.z - z;
        return dx * dx + dy * dy + dz * dz;
    }

    public double distanceToSqr(double px, double py, double pz) {
        double dx = px - x, dy = py - y, dz = pz - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** As Vec3.lerp (Mth.lerp on each axis): {@code this + t·(v - this)}. */
    public Vec3 lerp(Vec3 v, double t) {
        return new Vec3(x + t * (v.x - x), y + t * (v.y - y), z + t * (v.z - z));
    }

    /** This along {@code v}; {@code v} itself when it is zero. */
    public Vec3 projectedOn(Vec3 v) {
        return v.lengthSqr() == 0.0 ? v : v.scale(dot(v)).scale(1.0 / v.lengthSqr());
    }
}



// Объединение обводки разных частей. Физические коробки и треугольники
// не меняются. Малый допуск убирает служебный сдвиг от z-fighting (например,
// 0.001 пикселя у ног лисы), но не склеивает настоящие щели между деталями.
// Арифметика повторяет Vec3 и ModelBox операция в операцию: результат тот же
// до бита, но без временных векторов и массивов на каждое ребро.
static final class ContourSurface {
    private static final double EPS=1.0/8192,STEP=EPS*4;
    private record Triangle(Vec3 a,Vec3 b,Vec3 c,Vec3 normal,ModelBox owner,Bounds bounds) {}
    private record Bounds(double x0,double y0,double z0,double x1,double y1,double z1) {
        static Bounds of(Vec3 a,Vec3 b,Vec3 c) {
            return new Bounds(Math.min(a.x,Math.min(b.x,c.x)),Math.min(a.y,Math.min(b.y,c.y)),
                    Math.min(a.z,Math.min(b.z,c.z)),Math.max(a.x,Math.max(b.x,c.x)),
                    Math.max(a.y,Math.max(b.y,c.y)),Math.max(a.z,Math.max(b.z,c.z)));
        }
        boolean meets(Vec3 a,Vec3 b) {
            return x1+EPS>=Math.min(a.x,b.x) && x0-EPS<=Math.max(a.x,b.x)
                    && y1+EPS>=Math.min(a.y,b.y) && y0-EPS<=Math.max(a.y,b.y)
                    && z1+EPS>=Math.min(a.z,b.z) && z0-EPS<=Math.max(a.z,b.z);
        }
        double center(int axis) { return axis==0?x0+x1:axis==1?y0+y1:z0+z1; }
    }
    private record Node(Bounds bounds,Node left,Node right,int from,int to) {}
    private static final class Plane {
        final Vec3 normal,perpendicular,side;
        final List<Triangle> triangles=new ArrayList<>();
        Plane(Vec3 normal,Vec3 direction) {
            this.normal=normal; perpendicular=normal.cross(direction).normalize(); side=perpendicular.scale(STEP);
        }
    }
    // Аффинная система коробки: те же кофакторы и определитель, что в ModelBox.
    private static final class Solid {
        final double x,y,z,det,r00,r01,r02,r10,r11,r12,r20,r21,r22;
        final boolean solid;
        final double x0,y0,z0,x1,y1,z1;
        Solid(ModelBox b) {
            x=b.x(); y=b.y(); z=b.z(); solid=b.mesh()==0;
            double ux=b.ux(),uy=b.uy(),uz=b.uz(),vx=b.vx(),vy=b.vy(),vz=b.vz(),wx=b.wx(),wy=b.wy(),wz=b.wz();
            r00=vy*wz-vz*wy; r01=vz*wx-vx*wz; r02=vx*wy-vy*wx;
            r10=wy*uz-wz*uy; r11=wz*ux-wx*uz; r12=wx*uy-wy*ux;
            r20=uy*vz-uz*vy; r21=uz*vx-ux*vz; r22=ux*vy-uy*vx;
            det=ux*r00+uy*r01+uz*r02;
            // Запас много больше ошибки округления локальных координат. NaN
            // оставляет границы NaN, и проверка тогда ничего не отбрасывает.
            double lx=x,ly=y,lz=z,hx=x,hy=y,hz=z;
            for(int i=1;i<8;i++) {
                double px=x+((i&1)==0?0:ux)+((i&2)==0?0:vx)+((i&4)==0?0:wx);
                double py=y+((i&1)==0?0:uy)+((i&2)==0?0:vy)+((i&4)==0?0:wy);
                double pz=z+((i&1)==0?0:uz)+((i&2)==0?0:vz)+((i&4)==0?0:wz);
                lx=Math.min(lx,px); ly=Math.min(ly,py); lz=Math.min(lz,pz);
                hx=Math.max(hx,px); hy=Math.max(hy,py); hz=Math.max(hz,pz);
            }
            double margin=1e-6*(1+Math.max(Math.max(Math.abs(lx),Math.abs(hx)),Math.max(Math.max(Math.abs(ly),Math.abs(hy)),Math.max(Math.abs(lz),Math.abs(hz)))));
            x0=lx-margin; y0=ly-margin; z0=lz-margin; x1=hx+margin; y1=hy+margin; z1=hz+margin;
        }
        // ModelBox.span без массивов: результат в out, false вместо null.
        boolean span(double fx,double fy,double fz,double tx,double ty,double tz,double min,double max,double[] out) {
            if(Math.max(fx,tx)<x0 || Math.min(fx,tx)>x1 || Math.max(fy,ty)<y0 || Math.min(fy,ty)>y1
                    || Math.max(fz,tz)<z0 || Math.min(fz,tz)>z1) return false;
            if(Math.abs(det)<1e-12) return false;
            double a=fx-x,b=fy-y,c=fz-z;
            double a0=(a*r00+b*r01+c*r02)/det,a1=(a*r10+b*r11+c*r12)/det,a2=(a*r20+b*r21+c*r22)/det;
            a=tx-x; b=ty-y; c=tz-z;
            double b0=(a*r00+b*r01+c*r02)/det,b1=(a*r10+b*r11+c*r12)/det,b2=(a*r20+b*r21+c*r22)/det;
            double lo=0,hi=1;
            for(int i=0;i<3;i++) {
                double from=i==0?a0:i==1?a1:a2,d=(i==0?b0:i==1?b1:b2)-from;
                if(Math.abs(d)<1e-12) { if(from<min || from>max) return false; }
                else {
                    double p=(min-from)/d,q=(max-from)/d;
                    lo=Math.max(lo,Math.min(p,q)); hi=Math.min(hi,Math.max(p,q));
                    if(lo>=hi) return false;
                }
            }
            out[0]=lo; out[1]=hi; return true;
        }
    }
    private record Point(long x,long y,long z) implements Comparable<Point> {
        Point(Vec3 p) { this(Math.round(p.x*1e6),Math.round(p.y*1e6),Math.round(p.z*1e6)); }
        public int compareTo(Point p) {
            int c=Long.compare(x,p.x); if(c==0) c=Long.compare(y,p.y); return c==0?Long.compare(z,p.z):c;
        }
    }
    private record Edge(Point a,Point b) {}
    private final Solid[] solids;
    private final Node root;
    private final Triangle[] ordered;
    private long triangleChecks;
    long triangleChecks() { return triangleChecks; }
    private final Set<Edge> seen=new HashSet<>();
    private final double[] span=new double[2];
    private double[] cuts=new double[64];
    private int cutCount;
    ContourSurface(List<ModelBox> boxes) {
        solids=new Solid[boxes.size()];
        for(int i=0;i<solids.length;i++) solids[i]=new Solid(boxes.get(i));
        List<Triangle> triangles=new ArrayList<>();
        for(var box:boxes) {
            float[] data=box.mesh()==0?CUBE:ModelMesh.get(box.mesh()).triangles();
            for(int i=0;i<data.length;i+=9) {
                var a=ModelContours.point(box,data[i],data[i+1],data[i+2]);
                var b=ModelContours.point(box,data[i+3],data[i+4],data[i+5]);
                var c=ModelContours.point(box,data[i+6],data[i+7],data[i+8]);
                var normal=b.subtract(a).cross(c.subtract(a));
                if(normal.lengthSqr()>1e-20) triangles.add(new Triangle(a,b,c,normal.normalize(),box,Bounds.of(a,b,c)));
            }
        }
        ordered=triangles.toArray(Triangle[]::new);
        root=build(0,ordered.length);
    }
    private Node build(int from,int to) {
        if(from==to) return null;
        var first=ordered[from].bounds;
        double x0=first.x0,y0=first.y0,z0=first.z0,x1=first.x1,y1=first.y1,z1=first.z1;
        for(int i=from+1;i<to;i++) {
            var t=ordered[i].bounds;
            x0=Math.min(x0,t.x0); y0=Math.min(y0,t.y0); z0=Math.min(z0,t.z0);
            x1=Math.max(x1,t.x1); y1=Math.max(y1,t.y1); z1=Math.max(z1,t.z1);
        }
        var b=new Bounds(x0,y0,z0,x1,y1,z1);
        if(to-from<=8) return new Node(b,null,null,from,to);
        int axis=b.y1-b.y0>b.x1-b.x0?1:0;
        if(b.z1-b.z0>(axis==0?b.x1-b.x0:b.y1-b.y0)) axis=2;
        final int split=axis;
        Arrays.sort(ordered,from,to,java.util.Comparator.comparingDouble(t -> t.bounds.center(split)));
        int mid=(from+to)/2;
        return new Node(b,build(from,mid),build(mid,to),from,to);
    }
    // Кандидаты обрабатываются сразу при обходе, в том же порядке, что
    // и прежний список: плоскости и разрезы получаются те же.
    private void visit(Node node,Vec3 a,Vec3 b,Vec3 direction,double lengthSquared,List<Plane> planes) {
        if(node==null || !node.bounds.meets(a,b)) return;
        if(node.left!=null) {
            visit(node.left,a,b,direction,lengthSquared,planes); visit(node.right,a,b,direction,lengthSquared,planes); return;
        }
        for(int i=node.from;i<node.to;i++) {
            triangleChecks++;
            var t=ordered[i];
            if(!t.bounds.meets(a,b) || !overlaps(t,a,b) || Math.abs(offsetDot(a,t.a,t.normal))>EPS
                    || Math.abs(offsetDot(b,t.a,t.normal))>EPS) continue;
            Plane plane=null;
            for(var p:planes) if(Math.abs(p.normal.dot(t.normal()))>1-1e-9) { plane=p; break; }
            if(plane==null) { plane=new Plane(t.normal(),direction); planes.add(plane); }
            plane.triangles.add(t);
            cutTriangle(t,a,direction,lengthSquared,plane.perpendicular);
        }
    }
    // Часть отрезка [from,to] строго внутри сплошной (без меша) детали index, с отступом 1e-6 от граней; null — не проходит.
    double[] interiorSpan(int index,Vec3 from,Vec3 to) {
        var solid=solids[index];
        if(!solid.solid || !solid.span(from.x,from.y,from.z,to.x,to.y,to.z,1e-6,1-1e-6,span)) return null;
        return new double[]{span[0],span[1]};
    }

    void append(List<Vec3> output,Vec3 a,Vec3 b,List<double[]> visible,ModelBox source) {
        Vec3 direction=b.subtract(a); double lengthSquared=direction.lengthSqr();
        if(lengthSquared<1e-16 || visible.isEmpty()) return;
        cutCount=0;
        for(var s:visible) { cut(s[0]); cut(s[1]); }
        for(var solid:solids) if(solid.span(a.x,a.y,a.z,b.x,b.y,b.z,0,1,span)) { cut(span[0]); cut(span[1]); }
        List<Plane> planes=new ArrayList<>(4);
        visit(root,a,b,direction,lengthSquared,planes);
        // Как TreeSet<Double>: порядок Double.compare, равные значения один раз.
        Arrays.sort(cuts,0,cutCount);
        for(int k=1;k<cutCount;k++) {
            double start=cuts[k-1],next=cuts[k];
            if(Double.compare(start,next)==0) continue;
            if(next-start<1e-7) continue;
            double mid=(start+next)/2;
            boolean shown=false;
            for(var s:visible) if(mid>=s[0] && mid<=s[1]) { shown=true; break; }
            if(!shown) continue;
            var point=a.add(direction.scale(mid)); boolean seam=false,sourceSeam=false,sourceCorner=false;
            double px=point.x,py=point.y,pz=point.z;
            for(var plane:planes) {
                var side=plane.side;
                double lx=px+side.x,ly=py+side.y,lz=pz+side.z,rx=px+-side.x,ry=py+-side.y,rz=pz+-side.z;
                boolean flatSeam=false;
                if(covered(plane,lx,ly,lz,null) && covered(plane,rx,ry,rz,null)) {
                    int l=exteriorSide(lx,ly,lz,plane.normal),r=exteriorSide(rx,ry,rz,plane.normal);
                    flatSeam=l!=0 && r!=0 && (l==r || l==2 || r==2);
                }
                if(flatSeam) seam=true;
                if(source!=null && source.mesh()!=0) {
                    boolean leftOwned=covered(plane,lx,ly,lz,source),rightOwned=covered(plane,rx,ry,rz,source);
                    if(leftOwned && rightOwned) sourceSeam=true;
                    else if(leftOwned || rightOwned) sourceCorner=true;
                }
            }
            // Собственный шов меша может одновременно быть его настоящим
            // углом. Шов, возникший между разными частями, по-прежнему убираем.
            if(sourceSeam && sourceCorner) seam=false;
            if(seam) continue;
            Vec3 from=a.add(direction.scale(start)),to=a.add(direction.scale(next));
            Point p=new Point(from),q=new Point(to);
            Edge key=p.compareTo(q)<0?new Edge(p,q):new Edge(q,p);
            if(!p.equals(q) && seen.add(key)) { output.add(from); output.add(to); }
        }
    }
    private void cut(double t) {
        if(cutCount==cuts.length) cuts=Arrays.copyOf(cuts,cutCount*2);
        cuts[cutCount++]=t;
    }

    // (p-origin)·normal так же, как p.subtract(origin).dot(normal).
    private static double offsetDot(Vec3 p,Vec3 origin,Vec3 normal) {
        return (p.x+-origin.x)*normal.x+(p.y+-origin.y)*normal.y+(p.z+-origin.z)*normal.z;
    }
    private int exteriorSide(double x,double y,double z,Vec3 normal) {
        double sx=normal.x*STEP,sy=normal.y*STEP,sz=normal.z*STEP;
        boolean positive=inside(x+sx,y+sy,z+sz),negative=inside(x+-sx,y+-sy,z+-sz);
        // При смене стороны занятого объёма это настоящий угол, а не шов.
        if(positive && negative) return 0;
        return positive?-1:negative?1:2;
    }
    private boolean inside(double x,double y,double z) {
        for(var solid:solids) if(solid.solid && solid.span(x,y,z,x,y,z,1e-6,1-1e-6,span)) return true;
        return false;
    }
    private static boolean overlaps(Triangle t,Vec3 a,Vec3 b) {
        var o=t.bounds;
        return Math.max(a.x,b.x)+EPS>=o.x0 && Math.min(a.x,b.x)-EPS<=o.x1
                && Math.max(a.y,b.y)+EPS>=o.y0 && Math.min(a.y,b.y)-EPS<=o.y1
                && Math.max(a.z,b.z)+EPS>=o.z0 && Math.min(a.z,b.z)-EPS<=o.z1;
    }
    private void cutTriangle(Triangle triangle,Vec3 a,Vec3 d,double lengthSquared,Vec3 side) {
        double t0=0,t1=0,t2=0,s0=0,s1=0,s2=0;
        for(int i=0;i<3;i++) {
            var p=i==0?triangle.a:i==1?triangle.b:triangle.c;
            double ox=p.x+-a.x,oy=p.y+-a.y,oz=p.z+-a.z;
            double t=(ox*d.x+oy*d.y+oz*d.z)/lengthSquared,s=ox*side.x+oy*side.y+oz*side.z;
            if(i==0) { t0=t; s0=s; } else if(i==1) { t1=t; s1=s; } else { t2=t; s2=s; }
        }
        edgeCut(t0,s0,t1,s1); edgeCut(t1,s1,t2,s2); edgeCut(t2,s2,t0,s0);
    }
    private void edgeCut(double ti,double si,double tj,double sj) {
        if(Math.abs(si)<=EPS) cutInside(ti);
        if(si*sj<0) cutInside(ti+(tj-ti)*si/(si-sj));
    }
    private void cutInside(double t) { if(t>0 && t<1) cut(t); }
    private static boolean covered(Plane plane,double x,double y,double z,ModelBox owner) {
        for(var t:plane.triangles) {
            if(owner!=null && t.owner()!=owner) continue;
            var o=t.bounds;
            if(!(x+EPS>=o.x0 && x-EPS<=o.x1 && y+EPS>=o.y0 && y-EPS<=o.y1 && z+EPS>=o.z0 && z-EPS<=o.z1)) continue;
            boolean positive=true,negative=true;
            for(int i=0;i<3 && (positive || negative);i++) {
                var v=i==0?t.a:i==1?t.b:t.c; var w=i==0?t.b:i==1?t.c:t.a;
                double ex=w.x+-v.x,ey=w.y+-v.y,ez=w.z+-v.z;
                double qx=x+-v.x,qy=y+-v.y,qz=z+-v.z;
                double value=(ey*qz-ez*qy)*t.normal.x+(ez*qx-ex*qz)*t.normal.y+(ex*qy-ey*qx)*t.normal.z;
                double tolerance=EPS*Math.sqrt(ex*ex+ey*ey+ez*ez);
                positive&=value>=-tolerance; negative&=value<=tolerance;
            }
            if(positive || negative) return true;
        }
        return false;
    }
    private static final float[] CUBE=cube();
    private static float[] cube() {
        float[] data=new float[108]; int at=0;
        for(int axis=0;axis<3;axis++) for(int side=0;side<2;side++) for(int corner:new int[]{0,1,3,0,3,2}) {
            float[] p=new float[3]; p[axis]=side; p[(axis+1)%3]=corner&1; p[(axis+2)%3]=(corner>>1)&1;
            for(float value:p) data[at++]=value;
        }
        return data;
    }
}



// Обводка объединения частей: рёбра, спрятанные внутри соседней детали,
// не являются внешним контуром. Геометрия попаданий от этого не меняется.
public static final class ModelContours {
    private ModelContours() {}
    private static final float[] BOX_EDGES=boxEdges();
    // sum и alt — суммы чисел формы (простая и знакопеременная): дешёвый
    // отсев заведомо разных поз до поэлементного сравнения.
    private record Cached(List<ModelBox> shape,List<Vec3[]> edges,double sum,double alt) {}
    // Прежний кэш на 16 форм: только для замера LEGACY.
    private static final java.util.ArrayDeque<Cached> LEGACY_CACHE=new java.util.ArrayDeque<>();
    // Корзина — формы с одинаковым набором частей и мешей. Числа внутри
    // сверяются с допуском, поэтому в ключ они не входят.
    private static final int BUCKET=128,TOTAL=1024;
    private static final java.util.LinkedHashMap<Long,ArrayList<Cached>> CACHE=new java.util.LinkedHashMap<>(64,.75F,true);
    private static int cachedShapes;
    private static long builds;
    // Анимированный моб меняет позу каждый кадр. Пока новая форма строится
    // в фоне, показывается прежний контур этого моба в текущей системе его
    // тела, но только не старше правила: контур с прошлого кадра (не дольше
    // 0,25 с) или моложе LAG. Старше — кадр ждёт фоновую сборку этого моба
    // (не дольше 0,5 с), а если и она старая, строит контур сразу.
    // born и frame — время и номер вызова outlines, чья поза построена.
    private record Shown(long key,List<Vec3[]> edges,long born,long frame) {
        Shown(long key,List<Vec3[]> edges) { this(key,edges,callAt,calls); }
    }
    private static final class Flight {
        final Request request; final List<Object> owners=new ArrayList<>(2);
        final long born=callAt,frame=calls;
        Flight(Request request) { this.request=request; }
    }
    private static final java.util.Map<Object,Shown> SHOWN=new java.util.WeakHashMap<>();
    // Сборки моба в пути: сколько и время и номер вызова новейшей. Следующая
    // начинается, не дожидаясь прежней, если новейшая начата раньше STAGGER
    // (не больше AHEAD сразу): так контур моложе сборки плюс шаг и кадр не ждёт.
    // Без сборки в пути новая поза строится, лишь когда показанный контур старше
    // STAGGER: иначе идущий моб при сотнях кадров в секунду начинал бы сборку
    // каждый кадр (десять идущих ботов держали два ядра), а возраст тот же.
    private static final class Pending { int count; long born,frame; }
    private static final java.util.Map<Object,Pending> WAITING=new java.util.WeakHashMap<>();
    private static final int AHEAD=3;
    // Мобы, чья последняя фоновая сборка упала: им показывается прежний
    // контур, как до правила, а сборка повторяется в фоне.
    private static final java.util.Set<Object> FAILED=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static final List<Flight> FLIGHTS=new ArrayList<>();
    private static long generation;
    // Часы контура: номер и начало каждого вызова outlines с владельцами
    // (кадра F3+B). По ним же стенд меряет возраст показанного контура.
    private static long calls,callAt;
    // Насколько старым может быть показанный контур, если он не с прошлого
    // кадра: -PcontourLag=<мс>, по умолчанию 1/60 с.
    static final long LAG=(long)(Double.parseDouble(System.getProperty("ntmgunfeel.contourLag","16.667"))*1e6);
    private static final long STAGGER=LAG/3;
    // Сколько вызов outlines может ждать фоновые сборки, на все мобы вместе.
    private static long deadline;
    static synchronized long builds() { return builds; }
    static synchronized long callAt() { return callAt; }
    record Frame(Vec3 origin,Vec3 u,Vec3 v,Vec3 w) {
        Vec3 direction(Vec3 p) { return new Vec3(p.dot(u),p.dot(v),p.dot(w)); }
        Vec3 local(Vec3 p) { return direction(p.subtract(origin)); }
        Vec3 world(Vec3 p) {
            if(MobBenchMetrics.LEGACY) return origin.add(u.scale(p.x)).add(v.scale(p.y)).add(w.scale(p.z));
            return new Vec3(origin.x+u.x*p.x+v.x*p.y+w.x*p.z,origin.y+u.y*p.x+v.y*p.y+w.y*p.z,
                    origin.z+u.z*p.x+v.z*p.y+w.z*p.z);
        }
        static Frame of(ModelBox b) {
            Vec3 u=unit(new Vec3(b.ux(),b.uy(),b.uz()));
            Vec3 v=new Vec3(b.vx(),b.vy(),b.vz()); v=unit(v.subtract(u.scale(u.dot(v))));
            Vec3 w=u.cross(v);
            if(w.dot(new Vec3(b.wx(),b.wy(),b.wz()))<0) w=w.scale(-1);
            return new Frame(new Vec3(b.x(),b.y(),b.z()),u,v,w);
        }
        private static Vec3 unit(Vec3 p) { return p.scale(1/Math.sqrt(p.lengthSqr())); }
        ModelBox local(ModelBox b) {
            Vec3 p=local(new Vec3(b.x(),b.y(),b.z())),a=direction(new Vec3(b.ux(),b.uy(),b.uz())),
                    c=direction(new Vec3(b.vx(),b.vy(),b.vz())),d=direction(new Vec3(b.wx(),b.wy(),b.wz()));
            return new ModelBox(b.part(),p.x,p.y,p.z,a.x,a.y,a.z,c.x,c.y,c.z,d.x,d.y,d.z,b.mesh());
        }
    }
    record Outline(Frame frame,List<Vec3[]> edges) {}
    public static synchronized void clear() {
        LEGACY_CACHE.clear(); CACHE.clear(); cachedShapes=0;
        SHOWN.clear(); WAITING.clear(); FAILED.clear(); FLIGHTS.clear(); generation++;
        ModelContours.class.notifyAll();
    }
    public static synchronized List<Vec3[]> edges(List<ModelBox> boxes) {
        if(boxes.isEmpty()) return List.of();
        var outline=outline(boxes);
        List<Vec3[]> result=new ArrayList<>(outline.edges().size());
        for(var strip:outline.edges()) {
            Vec3[] transformed=new Vec3[strip.length];
            for(int i=0;i<strip.length;i++) transformed[i]=outline.frame().world(strip[i]);
            result.add(transformed);
        }
        return result;
    }
    private record Request(Frame frame,List<ModelBox> shape,long key,double sum,double alt) {}
    static synchronized Outline outline(List<ModelBox> boxes) {
        var request=request(boxes);
        if(MobBenchMetrics.LEGACY) {
            var shape=request.shape();
            Cached cached=null;
            for(var candidate:LEGACY_CACHE) if(same(candidate.shape(),shape)) { cached=candidate; break; }
            if(cached==null) { builds++; cached=new Cached(shape,List.copyOf(collect(shape)),0,0); }
            else LEGACY_CACHE.remove(cached);
            LEGACY_CACHE.addFirst(cached); if(LEGACY_CACHE.size()>16) LEGACY_CACHE.removeLast();
            return new Outline(request.frame(),cached.edges());
        }
        var edges=lookup(request);
        if(edges==null) edges=store(request,List.copyOf(collect(request.shape())));
        return new Outline(request.frame(),edges);
    }
    // Контуры всех мобов кадра. Формы, которых нет в кэше, строятся
    // параллельно: сборка одной формы не зависит от других, результат тот же.
    // owners: владелец каждой формы (сущность) или null, если прежний контур
    // показывать нельзя.
    static synchronized List<Outline> outlines(List<List<ModelBox>> all,List<?> owners) {
        if(MobBenchMetrics.LEGACY) return all.stream().map(ModelContours::outline).toList();
        if(owners!=null) { calls++; callAt=System.nanoTime(); deadline=callAt+500_000_000L; }
        var out=new Outline[all.size()];
        var frames=new Frame[all.size()];
        var refs=new int[all.size()];
        List<Request> pending=new ArrayList<>();
        for(int i=0;i<out.length;i++) {
            var request=request(all.get(i));
            var owner=owners==null?null:owners.get(i);
            refs[i]=-1;
            // Одинаковая поза двух мобов строится один раз, как и прежде,
            // когда второй находил форму, только что добавленную первым.
            for(int p=pending.size()-1;p>=0 && refs[i]<0;p--)
                if(pending.get(p).key()==request.key() && near(pending.get(p).sum(),pending.get(p).alt(),request)
                        && same(pending.get(p).shape(),request.shape())) refs[i]=p;
            if(refs[i]>=0) { frames[i]=request.frame(); continue; }
            var edges=lookup(request);
            if(edges!=null) {
                out[i]=new Outline(request.frame(),edges);
                if(owner!=null) show(owner,new Shown(request.key(),edges));
                continue;
            }
            // Тот же набор частей уже показывался: прежний контур сейчас,
            // новая форма в фоне. Первый показ строится сразу, как раньше.
            var shown=owner==null?null:SHOWN.get(owner);
            if(shown!=null && shown.key()==request.key() && (shown=fresh(shown,owner,request.key()))!=null) {
                out[i]=new Outline(request.frame(),shown.edges());
                var waiting=WAITING.get(owner);
                if(waiting==null?callAt-shown.born()>STAGGER:waiting.count<AHEAD && callAt-waiting.born>STAGGER) later(request,owner);
                continue;
            }
            refs[i]=pending.size(); frames[i]=request.frame(); pending.add(request);
        }
        List<List<Vec3[]>> built=pending.size()<2?pending.stream().map(r -> List.copyOf(collect(r.shape()))).toList()
                :pending.parallelStream().map(r -> List.copyOf(collect(r.shape()))).toList();
        List<List<Vec3[]>> stored=new ArrayList<>(built.size());
        for(int p=0;p<pending.size();p++) stored.add(store(pending.get(p),built.get(p)));
        for(int i=0;i<out.length;i++) if(out[i]==null) {
            out[i]=new Outline(frames[i],stored.get(refs[i]));
            var owner=owners==null?null:owners.get(i);
            if(owner!=null) show(owner,new Shown(pending.get(refs[i]).key(),stored.get(refs[i])));
        }
        return List.of(out);
    }
    // Показанный контур, если он годится по правилу; иначе ждёт фоновую сборку
    // этого моба, если в пути есть годная. null — годного нет, строить сразу.
    private static Shown fresh(Shown shown,Object owner,long key) {
        if(FAILED.contains(owner)) return shown;
        for(long now;!good(shown) && WAITING.get(owner) instanceof Pending p && good(p.born,p.frame)
                && deadline-(now=System.nanoTime())>0;) {
            try { ModelContours.class.wait(Math.max(1,Math.min(50,(deadline-now)/1_000_000))); }
            catch(InterruptedException e) { Thread.currentThread().interrupt(); break; }
            var next=SHOWN.get(owner);
            if(next==null || next.key()!=key) return null;
            shown=next;
        }
        return good(shown)?shown:null;
    }
    private static boolean good(Shown s) { return good(s.born(),s.frame()); }
    private static boolean good(long born,long frame) {
        long age=callAt-born;
        return age<=LAG || frame>=calls-1 && age<=250_000_000L;
    }
    // сборка кончилась: снять её с мобов
    private static void landed(Flight flight) {
        FLIGHTS.remove(flight);
        for(var owner:flight.owners) {
            var waiting=WAITING.get(owner);
            if(waiting!=null && --waiting.count<=0) WAITING.remove(owner);
        }
        ModelContours.class.notifyAll();
    }
    // Одна фоновая сборка на позу: моб с той же позой ждёт уже начатую.
    private static void later(Request request,Object owner) {
        Flight flight=null;
        for(var candidate:FLIGHTS)
            if(candidate.request.key()==request.key() && near(candidate.request.sum(),candidate.request.alt(),request)
                    && same(candidate.request.shape(),request.shape())) { flight=candidate; break; }
        if(flight!=null && flight.owners.contains(owner)) return;
        var waiting=WAITING.computeIfAbsent(owner,k -> new Pending());
        if(flight!=null) {
            flight.owners.add(owner); waiting.count++;
            if(flight.born>waiting.born) { waiting.born=flight.born; waiting.frame=flight.frame; }
            return;
        }
        flight=new Flight(request); flight.owners.add(owner); FLIGHTS.add(flight);
        waiting.count++; waiting.born=flight.born; waiting.frame=flight.frame;
        var started=generation; var launched=flight;
        try { java.util.concurrent.ForkJoinPool.commonPool().execute(() -> land(launched,started)); }
        catch(java.util.concurrent.RejectedExecutionException ex) { landed(launched); }
    }
    // поток сборки: построить форму и показать её мобам полёта
    private static void land(Flight flight,long started) {
        var request=flight.request;
        List<Vec3[]> edges=null;
        try {
            try { edges=List.copyOf(collect(request.shape())); }
            catch(RuntimeException ex) { ModelHitLog.event("client","contour_failed",null,ex::toString); }
        } finally {
            // сборка снимается с мобов при любом исходе, и при Error: иначе кадр ждал бы её до срока,
            // а моб с AHEAD такими сборками не начал бы новых
            synchronized(ModelContours.class) {
                if(started!=generation) ModelContours.class.notifyAll();
                else {
                    landed(flight);
                    // упала последняя сборка моба: прежний контур, пока фоновая не выйдет
                    if(edges==null) { for(var owner:flight.owners) if(!WAITING.containsKey(owner)) FAILED.add(owner); }
                    else {
                        var stored=store(request,edges);
                        // сборка, начатая раньше, не затирает более свежий контур
                        for(var owner:flight.owners) {
                            var old=SHOWN.get(owner);
                            if(old==null || old.born()<=flight.born) show(owner,new Shown(request.key(),stored,flight.born,flight.frame));
                        }
                    }
                }
            }
        }
    }
    private static void show(Object owner,Shown shown) { SHOWN.put(owner,shown); FAILED.remove(owner); }
    private static Request request(List<ModelBox> boxes) {
        // Общее перемещение и поворот не меняют топологию контура. Храним
        // его в ортонормированной системе первой детали, без масштаба:
        // изменение размеров или относительной позы всё ещё меняет ключ.
        var frame=Frame.of(boxes.getFirst());
        var local=new ModelBox[boxes.size()];
        for(int i=0;i<local.length;i++) local[i]=frame.local(boxes.get(i));
        var shape=List.of(local);
        long key=shape.size();
        for(var box:shape) key=(key*31+box.part().hashCode())*31+Long.hashCode(box.mesh());
        double sum=0,alt=0;
        for(var box:shape) {
            sum+=box.x()+box.y()+box.z()+box.ux()+box.uy()+box.uz()+box.vx()+box.vy()+box.vz()+box.wx()+box.wy()+box.wz();
            alt+=box.x()-box.y()+box.z()-box.ux()+box.uy()-box.uz()+box.vx()-box.vy()+box.vz()-box.wx()+box.wy()-box.wz();
        }
        return new Request(frame,shape,key,sum,alt);
    }
    // Попадание возвращает тот же список рёбер: по нему же GPU-кэш
    // ModelDebugLines находит готовый буфер.
    private static List<Vec3[]> lookup(Request request) {
        var bucket=CACHE.get(request.key());
        if(bucket==null) return null;
        for(int i=0;i<bucket.size();i++) {
            var candidate=bucket.get(i);
            if(!near(candidate.sum(),candidate.alt(),request) || !same(candidate.shape(),request.shape())) continue;
            if(i>0) { bucket.remove(i); bucket.addFirst(candidate); }
            return candidate.edges();
        }
        return null;
    }
    private static List<Vec3[]> store(Request request,List<Vec3[]> edges) {
        builds++;
        var bucket=CACHE.computeIfAbsent(request.key(),k -> new ArrayList<>());
        bucket.addFirst(new Cached(request.shape(),edges,request.sum(),request.alt())); cachedShapes++;
        if(bucket.size()>BUCKET) { bucket.removeLast(); cachedShapes--; }
        // Сначала уходят формы из давно не встречавшихся корзин.
        var iterator=CACHE.values().iterator();
        while(cachedShapes>TOTAL && iterator.hasNext()) {
            var eldest=iterator.next();
            if(eldest==bucket) continue;
            cachedShapes-=eldest.size(); iterator.remove();
        }
        return edges;
    }
    private static final double TOLERANCE=1./32768;
    // Необходимое условие same(): каждое из 12·n чисел отличается не больше
    // допуска, значит, и суммы — не больше 12·n·допуск (плюс округление).
    // Ответ same() не меняется, отсеиваются лишь заведомо разные позы.
    private static boolean near(double sum,double alt,Request request) {
        if(MobBenchMetrics.LEGACY) return true;
        double bound=12*request.shape().size()*TOLERANCE+1e-9;
        // Через отрицание, как в same(): NaN там не отсекает, не отсекает и здесь.
        return !(Math.abs(sum-request.sum())>bound) && !(Math.abs(alt-request.alt())>bound);
    }
    private static boolean same(List<ModelBox> a,List<ModelBox> b) {
        if(a.size()!=b.size()) return false;
        // Матрицы GPU содержат float: обратный поворот даёт шум в несколько
        // миллионных блока. Допуск меньше допуска объединения поверхностей.
        final double tolerance=TOLERANCE;
        if(MobBenchMetrics.LEGACY) {
            for(int i=0;i<a.size();i++) {
                var x=a.get(i); var y=b.get(i);
                if(x.mesh()!=y.mesh() || !x.part().equals(y.part())) return false;
                double[] p=x.numbers(),q=y.numbers();
                for(int n=0;n<p.length;n++) if(Math.abs(p[n]-q[n])>tolerance) return false;
            }
            return true;
        }
        // Сначала дешёвые числа и меши, имена частей — только у совпавшей формы.
        for(int i=0;i<a.size();i++) {
            var x=a.get(i); var y=b.get(i);
            if(x.mesh()!=y.mesh()) return false;
            if(Math.abs(x.x()-y.x())>tolerance || Math.abs(x.y()-y.y())>tolerance || Math.abs(x.z()-y.z())>tolerance
                    || Math.abs(x.ux()-y.ux())>tolerance || Math.abs(x.uy()-y.uy())>tolerance || Math.abs(x.uz()-y.uz())>tolerance
                    || Math.abs(x.vx()-y.vx())>tolerance || Math.abs(x.vy()-y.vy())>tolerance || Math.abs(x.vz()-y.vz())>tolerance
                    || Math.abs(x.wx()-y.wx())>tolerance || Math.abs(x.wy()-y.wy())>tolerance || Math.abs(x.wz()-y.wz())>tolerance) return false;
        }
        for(int i=0;i<a.size();i++) if(!a.get(i).part().equals(b.get(i).part())) return false;
        return true;
    }
    // The parts of a mob for F3+B: the pieces of NTM's own models (its suits, its OBJ models: ModelMesh.grouped) by
    // group, the rest (cubes, Flywheel's meshes) together as before. The pieces of one group lie in one box, one after
    // another, and the group is outlined on its own in its own box, the same outline whatever the pose, so it is built
    // once and only its matrix moves. What a group loses is what lay between it and the rest: a seam where it lies
    // flush on another part is not taken out. The rest goes to collect whole, which leaves out an inner layer itself (so
    // the list, the key its background builds go by, is the same whatever the pose); a group inside any other part is
    // left out here. A part of the rest inside a group stays (collect does not see the group): the mask hides it.
    record Split(List<ModelBox> together,List<List<ModelBox>> groups) {}
    static Split split(List<ModelBox> boxes) {
        List<ModelBox> together=new ArrayList<>(boxes.size());
        List<List<ModelBox>> groups=new ArrayList<>();
        int[][] parents=null;
        ModelBox last=null;
        for(int b=0;b<boxes.size();b++) {
            var box=boxes.get(b);
            if(box.mesh()==0 || !ModelMesh.grouped(box.mesh())) { together.add(box); continue; }
            if(parents==null) parents=parents(boxes);
            boolean nested=false;
            for(int i:parents[b]) if(boxes.get(i).encloses(box)) { nested=true; break; }
            if(nested) continue;
            if(last!=null && sameBox(last,box)) groups.getLast().add(box);
            else { var group=new ArrayList<ModelBox>(2); group.add(box); groups.add(group); }
            last=box;
        }
        return new Split(together,groups);
    }
    // the parts each part could lie inside (its name under theirs, as collect asks it), by the mob's names: a mob's
    // parts are the same from frame to frame, and it is only whether one lies in the other that the pose changes
    private static final java.util.LinkedHashMap<List<String>,int[][]> PARENTS=new java.util.LinkedHashMap<>(64,.75F,true);
    private static synchronized int[][] parents(List<ModelBox> boxes) {
        var names=new String[boxes.size()];
        for(int i=0;i<names.length;i++) names[i]=boxes.get(i).part();
        var key=List.of(names);
        var cached=PARENTS.get(key);
        if(cached!=null) return cached;
        var out=new int[names.length][];
        for(int b=0;b<names.length;b++) {
            int[] found=new int[0];
            for(int i=0;i<names.length;i++)
                if(i!=b && names[b].length()>names[i].length() && names[b].startsWith(names[i]) && names[b].charAt(names[i].length())=='/') {
                    found=java.util.Arrays.copyOf(found,found.length+1); found[found.length-1]=i;
                }
            out[b]=found;
        }
        PARENTS.put(key,out);
        if(PARENTS.size()>256) PARENTS.remove(PARENTS.keySet().iterator().next());
        return out;
    }
    private static boolean sameBox(ModelBox a,ModelBox b) {
        return a.x()==b.x() && a.y()==b.y() && a.z()==b.z() && a.ux()==b.ux() && a.uy()==b.uy() && a.uz()==b.uz()
                && a.vx()==b.vx() && a.vy()==b.vy() && a.vz()==b.vz() && a.wx()==b.wx() && a.wy()==b.wy() && a.wz()==b.wz()
                && a.part().equals(b.part());
    }
    private static List<Vec3[]> collect(List<ModelBox> boxes) {
        List<Vec3[]> out=new ArrayList<>();
        var surface=new ContourSurface(boxes);
        var prefixes=new String[boxes.size()];
        for(int i=0;i<prefixes.length;i++) prefixes[i]=boxes.get(i).part()+"/";
        for(var box:boxes) {
            // Вложенная внутренняя деталь (например, внутренний слой головы)
            // не добавляет второй каркас под внешней частью того же узла.
            boolean nested=false;
            for(int i=0;i<prefixes.length && !nested;i++) {
                var parent=boxes.get(i);
                nested=parent!=box && box.part().startsWith(prefixes[i]) && parent.encloses(box);
            }
            if(nested) continue;
            float[] edges=box.mesh()==0?BOX_EDGES:ModelMesh.get(box.mesh()).edges();
            List<Vec3> visible=new ArrayList<>();
            for(int i=0;i<edges.length;i+=6) {
                Vec3 a=point(box,edges[i],edges[i+1],edges[i+2]),b=point(box,edges[i+3],edges[i+4],edges[i+5]);
                List<double[]> intervals=new ArrayList<>(); intervals.add(new double[]{0,1});
                for(int o=0;o<boxes.size();o++) {
                    var other=boxes.get(o);
                    if(other==box || other.mesh()!=0) continue;
                    var hidden=surface.interiorSpan(o,a,b);
                    if(hidden==null) continue;
                    List<double[]> next=new ArrayList<>();
                    for(var span:intervals) {
                        if(hidden[1]<=span[0] || hidden[0]>=span[1]) next.add(span);
                        else {
                            if(hidden[0]>span[0]) next.add(new double[]{span[0],hidden[0]});
                            if(hidden[1]<span[1]) next.add(new double[]{hidden[1],span[1]});
                        }
                    }
                    intervals=next;
                    if(intervals.isEmpty()) break;
                }
                surface.append(visible,a,b,intervals,box);
            }
            if(!visible.isEmpty()) out.add(visible.toArray(Vec3[]::new));
        }
        return out;
    }
    static Vec3 point(ModelBox b,double x,double y,double z) {
        return new Vec3(b.x()+x*b.ux()+y*b.vx()+z*b.wx(),b.y()+x*b.uy()+y*b.vy()+z*b.wy(),b.z()+x*b.uz()+y*b.vz()+z*b.wz());
    }
    private static float[] boxEdges() {
        float[] out=new float[72]; int at=0;
        for(int i=0;i<8;i++) for(int bit=1;bit<=4;bit<<=1) if((i&bit)==0) for(int p:new int[]{i,i|bit}) {
            out[at++]=(p&1)==0?0:1; out[at++]=(p&2)==0?0:1; out[at++]=(p&4)==0?0:1;
        }
        return out;
    }
}



/** Убирает выбранные отрезки из общей обводки, включая частичное перекрытие длинного ребра. */
static final class SelectionContours {
    private SelectionContours() {}
    static List<Vec3[]> remaining(List<Vec3[]> all,List<Vec3[]> selected) {
        var result=new ArrayList<Vec3[]>();
        for(var strip:all) for(int i=0;i<strip.length;i+=2) {
            var a=strip[i];var b=strip[i+1];var d=b.subtract(a);double length=d.lengthSqr();
            if(length<1e-16) continue;
            var intervals=new ArrayList<double[]>();
            for(var chosen:selected) for(int k=0;k<chosen.length;k+=2) {
                var p=chosen[k].subtract(a);var q=chosen[k+1].subtract(a);
                if(p.cross(d).lengthSqr()>length*1e-12 || q.cross(d).lengthSqr()>length*1e-12) continue;
                double x=p.dot(d)/length,y=q.dot(d)/length;
                double lo=Math.max(0,Math.min(x,y)),hi=Math.min(1,Math.max(x,y));
                if(hi>lo) intervals.add(new double[]{lo,hi});
            }
            intervals.sort(Comparator.comparingDouble(t->t[0]));double from=0;
            for(var cut:intervals) {
                if(cut[0]>from+1e-7) result.add(new Vec3[]{a.add(d.scale(from)),a.add(d.scale(cut[0]))});
                from=Math.max(from,cut[1]);
            }
            if(from<1-1e-7) result.add(new Vec3[]{a.add(d.scale(from)),b});
        }
        return List.copyOf(result);
    }
}



/** Полупространства разметки. Геометрия столкновений сущности не меняется. */
static final class HeadLabelCuts {
    record Plane(double nx,double ny,double nz,double d) {
        Plane {
            if(!Double.isFinite(nx+ny+nz+d) || nx*nx+ny*ny+nz*nz<1e-16) throw new IllegalArgumentException("Неверная плоскость");
        }
        double distance(Vec3 point) { return nx*point.x+ny*point.y+nz*point.z+d; }
        Plane flip() { return new Plane(-nx,-ny,-nz,-d); }
    }
    private HeadLabelCuts() {}
    static List<Vec3[]> edges(List<ModelBox> boxes,Collection<String> tokens,Map<String,List<Plane>> cuts) {
        if(!tokens.isEmpty() && tokens.stream().allMatch(t->t.endsWith(":-1") && cuts.getOrDefault(t,List.of()).isEmpty())) {
            var selected=tokens.stream().map(t->boxes.get(Integer.parseInt(t.substring(0,t.indexOf(':'))))).toList();
            return ModelContours.edges(selected);
        }
        var result=new ArrayList<Vec3[]>();
        for(String token:tokens) {
            var planes=cuts.getOrDefault(token,List.of());
            var original=HeadLabelGeometry.edges(boxes,List.of(token));
            for(var strip:original) for(int i=0;i<strip.length;i+=2) add(result,strip[i],strip[i+1],planes);
            if(planes.isEmpty()) continue;
            String[] fields=token.split(":");var box=boxes.get(Integer.parseInt(fields[0]));
            int triangle=Integer.parseInt(fields[1]);var data=HeadLabelGeometry.triangles(box);
            for(int at=triangle<0?0:triangle*9;at<(triangle<0?data.length:(triangle+1)*9);at+=9) {
                var vertices=List.of(HeadLabelGeometry.point(box,data,at),HeadLabelGeometry.point(box,data,at+3),HeadLabelGeometry.point(box,data,at+6));
                for(var plane:planes) {
                    var crossing=new ArrayList<Vec3>();
                    for(int i=0;i<3;i++) {
                        var a=vertices.get(i);var b=vertices.get((i+1)%3);
                        double da=plane.distance(a),db=plane.distance(b);
                        if(Math.abs(da)<1e-8 && crossing.stream().noneMatch(p->p.distanceToSqr(a)<1e-16)) crossing.add(a);
                        if(da*db<0) crossing.add(a.add(b.subtract(a).scale(da/(da-db))));
                    }
                    if(crossing.size()==2) add(result,crossing.get(0),crossing.get(1),planes);
                }
            }
        }
        return result;
    }
    private static void add(List<Vec3[]> result,Vec3 a,Vec3 b,List<Plane> planes) {
        for(var plane:planes) {
            double da=plane.distance(a),db=plane.distance(b);
            if(da< -1e-8 && db< -1e-8) return;
            if(da<0 && db>=0) a=a.add(b.subtract(a).scale(da/(da-db)));
            else if(db<0 && da>=0) b=a.add(b.subtract(a).scale(da/(da-db)));
        }
        if(a.distanceToSqr(b)>1e-16) result.add(new Vec3[]{a,b});
    }
    static boolean contains(Vec3 point,List<Plane> planes) { return planes.stream().allMatch(p->p.distance(point)>=-1e-8); }
}



static final class HeadLabelGeometry {
    record Pick(int box,int triangle,double t) {
        String token(boolean faces) { return box+":"+(faces?triangle:-1); }
    }
    private HeadLabelGeometry() {}
    static float[] triangles(ModelBox box) { return box.mesh()==0?ModelDebugRender.CUBE:ModelMesh.get(box.mesh()).triangles(); }
    static Pick pick(List<ModelBox> boxes,Vec3 from,Vec3 to) {
        Pick best=null;
        for(int i=0;i<boxes.size();i++) {
            var box=boxes.get(i); var data=triangles(box);
            if(box.clip(from.x,from.y,from.z,to.x,to.y,to.z)<0) continue;
            for(int at=0;at<data.length;at+=9) {
                Vec3 a=point(box,data,at),b=point(box,data,at+3),c=point(box,data,at+6);
                double t=intersection(from,to,a,b,c);
                if(t>=0 && (best==null || t<best.t())) best=new Pick(i,at/9,t);
            }
        }
        return best;
    }
    static Vec3 point(ModelBox box,float[] data,int at) { return ModelContours.point(box,data[at],data[at+1],data[at+2]); }
    private static double intersection(Vec3 from,Vec3 to,Vec3 a,Vec3 b,Vec3 c) {
        var d=to.subtract(from); var u=b.subtract(a); var v=c.subtract(a); var p=d.cross(v);
        double determinant=u.dot(p); if(Math.abs(determinant)<1e-12) return -1;
        var s=from.subtract(a); double x=s.dot(p)/determinant; if(x<0 || x>1) return -1;
        var q=s.cross(u); double y=d.dot(q)/determinant;
        double t=v.dot(q)/determinant;
        return y>=0 && x+y<=1 && t>=0 && t<=1?t:-1;
    }
    static List<Vec3[]> edges(List<ModelBox> boxes,Collection<String> tokens) {
        var edges=new ArrayList<Vec3[]>();
        for(String token:tokens) {
            String[] fields=token.split(":"); int i=Integer.parseInt(fields[0]),triangle=Integer.parseInt(fields[1]);
            if(i<0 || i>=boxes.size()) continue;
            var box=boxes.get(i);
            if(triangle<0) edges.addAll(ModelContours.edges(List.of(box)));
            else {
                var data=triangles(box); int at=triangle*9; if(at+9>data.length) continue;
                var a=point(box,data,at); var b=point(box,data,at+3); var c=point(box,data,at+6);
                edges.add(new Vec3[]{a,b,b,c,c,a});
            }
        }
        return edges;
    }
}



// Возраст контура F3+B (-PcontourAge, в замере мобов): каждый кадр каждую
// точку контура моба (три на отрезок, в системе его тела) кладём на рёбра
// модели этого кадра, затем прошлого и тех, что моложе ModelContours.LAG.
// Не легла ни на одну — контур старше правила: «прошлый кадр или 1/60 с».
// Время кадра — ModelContours.callAt(), те же часы, по которым контур
// держит свой возраст. Проверка дорогая: время кадра в этом прогоне не мерить.
static final class ContourAge {
    static final boolean ENABLED=Boolean.getBoolean("ntmgunfeel.contourAge");
    private static final double UNDER=1e-3;
    private record Past(long at,List<ModelBox> boxes) {}
    private static final Map<Object,ArrayDeque<Past>> PAST=new WeakHashMap<>();
    // счёт фазы: точек, на модели кадра, на прошлой или моложе порога, старше
    static long points,now,earlier,older;
    private ContourAge() {}

    static void reset() { points=now=earlier=older=0; }
    static void clear() { PAST.clear(); reset(); }

    // после ModelContours.outlines в ModelHitDebug: моб, его части этого кадра и его контур
    static void check(Object entity,List<ModelBox> boxes,ModelContours.Outline outline) {
        if(boxes.isEmpty()) return;
        long at=ModelContours.callAt();
        var past=PAST.computeIfAbsent(entity,k -> new ArrayDeque<>());
        var current=edges(boxes);
        var allowed=new ArrayList<Index>();
        boolean last=true;
        for(var it=past.descendingIterator();it.hasNext();last=false) {
            var p=it.next();
            // прошлый кадр — не дольше 0,25 с назад, как в ModelContours.good
            if(at-p.at()>(last?250_000_000L:ModelContours.LAG)) break;
            if(p.boxes().size()==boxes.size()) allowed.add(edges(p.boxes()));
        }
        for(var edge:outline.edges())
            for(int i=0;i+1<edge.length;i+=2)
                for(double f:new double[]{.25,.5,.75}) {
                    Vec3 p=edge[i].lerp(edge[i+1],f);
                    points++;
                    if(current.on(p)) now++;
                    else if(allowed.stream().anyMatch(e -> e.on(p))) earlier++;
                    else older++;
                }
        past.addLast(new Past(at,List.copyOf(boxes)));
        while(past.size()>1 && at-past.getFirst().at()>2*ModelContours.LAG) past.removeFirst();
    }

    // рёбра частей в системе тела (ModelContours.Frame первой части, в ней же лежит контур): кубы по 12 рёбер,
    // меш — его собственный контур
    private static Index edges(List<ModelBox> boxes) {
        var frame=ModelContours.Frame.of(boxes.getFirst());
        var out=new ArrayList<Vec3[]>();
        for(var box:boxes) {
            if(box.mesh()!=0) {
                for(var strip:ModelContours.edges(List.of(box)))
                    for(int i=0;i+1<strip.length;i+=2) out.add(new Vec3[]{frame.local(strip[i]),frame.local(strip[i+1])});
                continue;
            }
            for(int corner=0;corner<8;corner++)
                for(int axis=1;axis<=4;axis<<=1)
                    if((corner&axis)==0) {
                        int other=corner|axis;
                        out.add(new Vec3[]{frame.local(ModelContours.point(box,corner&1,corner>>1&1,corner>>2&1)),
                                frame.local(ModelContours.point(box,other&1,other>>1&1,other>>2&1))});
                    }
        }
        return new Index(out);
    }

    // отрезки по ячейкам сетки (ячейка — две средние длины, от 4 UNDER до четверти блока); отрезок кладётся
    // кусками длиной в ячейку, каждый в ячейки своих границ, расширенных на UNDER
    private static final class Index {
        private final double cell;
        private final Map<Long,List<Vec3[]>> cells=new HashMap<>();
        Index(List<Vec3[]> segments) {
            double sum=0;
            for(var s:segments) sum+=s[0].distanceTo(s[1]);
            cell=Math.max(4*UNDER,Math.min(.25,segments.isEmpty()?.25:2*sum/segments.size()));
            for(var s:segments) {
                int pieces=Math.max(1,(int)Math.ceil(s[0].distanceTo(s[1])/cell));
                for(int k=0;k<pieces;k++) {
                    Vec3 a=s[0].lerp(s[1],(double)k/pieces),b=s[0].lerp(s[1],(double)(k+1)/pieces);
                    for(int x=cell(Math.min(a.x,b.x)-UNDER);x<=cell(Math.max(a.x,b.x)+UNDER);x++)
                        for(int y=cell(Math.min(a.y,b.y)-UNDER);y<=cell(Math.max(a.y,b.y)+UNDER);y++)
                            for(int z=cell(Math.min(a.z,b.z)-UNDER);z<=cell(Math.max(a.z,b.z)+UNDER);z++) {
                                var list=cells.computeIfAbsent(key(x,y,z),key -> new ArrayList<>());
                                if(list.isEmpty() || list.getLast()!=s) list.add(s);
                            }
                }
            }
        }
        private int cell(double v) { return (int)Math.floor(v/cell); }
        private static long key(int x,int y,int z) { return ((long)x&0x1FFFFF)<<42|((long)y&0x1FFFFF)<<21|(long)z&0x1FFFFF; }
        // в пределах UNDER от одного из отрезков
        boolean on(Vec3 p) {
            var list=cells.get(key(cell(p.x),cell(p.y),cell(p.z)));
            if(list==null) return false;
            for(var s:list) {
                Vec3 d=s[1].subtract(s[0]);
                double length=d.lengthSqr();
                double t=length<1e-18?0:Math.max(0,Math.min(1,p.subtract(s[0]).dot(d)/length));
                if(s[0].add(d.scale(t)).distanceToSqr(p)<UNDER*UNDER) return true;
            }
            return false;
        }
    }
}



/** Привязка роли к неизменной структуре; анимация меняет только аффинные рамки. */
public static final class ModelHeads {
    public record Hit(boolean applied,boolean head,String source,String reason,float confidence) {}
    public record Resolution(List<HeadZone> zones,String source,String reason,float confidence,int missing) {}
    private record Key(String type,long layout) {}
    private record Definition(HeadProfiles.Binding binding,String source,float confidence) {}
    private static final LinkedHashMap<Key,Definition> CACHE=new LinkedHashMap<>(32,.75F,true);
    private static final Map<String,HeadProfiles.Profile> LIMBS=HeadProfiles.loadBank("/ntmgunfeel-limbs.json",java.nio.file.Path.of("config/ntmgunfeel-limbs.json"),false);
    private ModelHeads() {}
    static float multiplier(boolean head,boolean limb) { return head?1.75F:limb?.5F:1F; }
    static boolean noHead(String type) { var p=HeadProfiles.get(type);return p!=null && p.none(); }
    private static long layout(List<ModelBox> boxes) {
        double largest=0;for(var b:boxes) for(double size:HeadProfiles.size(b)) largest=Math.max(largest,size);
        long hash=1469598103934665603L;
        for(var box:boxes) {
            hash=(hash^box.part().hashCode())*1099511628211L;hash=(hash^HeadProfiles.shape(box))*1099511628211L;
            for(double size:HeadProfiles.size(box)) hash=(hash^Math.round(size/Math.max(largest,1e-9)*200))*1099511628211L;
        }
        return hash;
    }
    public static synchronized Resolution resolve(String type,List<ModelBox> boxes,float yaw) {
        return resolve(type,boxes,yaw,HeadProfiles.all(),"head","height");
    }
    static synchronized Resolution limbs(String type,List<ModelBox> boxes,float yaw) {
        return resolve(type,boxes,yaw,LIMBS,"limbs","body");
    }
    private static Resolution resolve(String type,List<ModelBox> boxes,float yaw,Map<String,HeadProfiles.Profile> bank,String role,String fallback) {
        if(bank.isEmpty()) return new Resolution(List.of(),fallback,"нет проверенной разметки",0F,0);
        var profile=HeadProfiles.get(bank,type);
        if(profile!=null && profile.none()) return new Resolution(List.of(),"dataset","manual none",1F,0);
        var cubes=boxes;var names=profile==null?boxes:HeadProfiles.renamed(profile,boxes);if(profile!=null) boxes=HeadProfiles.unite(profile,boxes);
        var key=new Key(role+":"+type,layout(boxes));var definition=CACHE.get(key);
        if(definition==null) {
            if(profile!=null) {
                var binding=HeadProfiles.bind(profile,boxes,yaw);
                if(binding.missing()==0) definition=new Definition(binding,"dataset",1F);
            }
            if(definition==null) {
                var template=ZoneTemplates.find(bank,boxes,yaw);
                definition=template!=null?new Definition(template,"template",1F):
                        new Definition(new HeadProfiles.Binding(List.of(),0,"нет проверенной совместимой формы"),fallback,0F);
            }
            CACHE.put(key,definition);while(CACHE.size()>256) CACHE.remove(CACHE.keySet().iterator().next());
        }
        return new Resolution(HeadProfiles.zones(definition.binding(),boxes,cubes,names),definition.source(),definition.binding().reason(),definition.confidence(),definition.binding().missing());
    }
}

    static final class ModelDebugRender {
    static final float[] CUBE=cube();
    private static float[] cube() {
        float[] data=new float[108]; int at=0;
        for(int axis=0;axis<3;axis++) for(int side=0;side<2;side++) for(int corner:new int[]{0,1,3,0,3,2}) {
            float[] p=new float[3]; p[axis]=side; p[(axis+1)%3]=corner&1; p[(axis+2)%3]=(corner>>1)&1;
            for(float value:p) data[at++]=value;
        }
        return data;
    }
    }
    static final class ModelHitLog {
        static void event(String side,String stage,Object entity,Supplier<String> details) {
            throw new AssertionError(details.get());
        }
    }
    }
}
