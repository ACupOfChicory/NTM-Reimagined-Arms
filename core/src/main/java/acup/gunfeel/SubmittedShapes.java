package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The shapes in a stream of vertices a renderer drew (CustomGeometryRenderer's output, read off as the game gets it):
 * each run of 24 quad vertices that is truly a box (eight corners, six faces) is one, any other quad or triangle is a
 * flat surface; each is baked in its own frame (its affine basis) and placed back by it. 26.2's SubmittedModelGeometry
 * reads the vertices and keeps the baked shapes by texture ({@link Bake}).
 */
public final class SubmittedShapes {
    public static final int MAX_VERTICES=32768;
    /** a shape's surface from its triangles (x,y,z,u,v) in its own frame; {@code shell}: a blended box, taken whole */
    public interface Bake<T> {
        ModelSurfaceGeometry geometry(float[] data,T texture,boolean shell);
    }
    private SubmittedShapes() {}

    /**
     * The boxes of {@code raw} (x,y,z,u,v a vertex) drawn as quads ({@code stride} 4) or triangles (3); any other
     * topology (0) has none. ntm: the geometry is NTM's own (its renderer is NTM's): its pieces are outlined on their
     * own (ModelMesh.grouped).
     */
    public static <T> List<ModelBox> capture(float[] raw,int stride,T texture,boolean blended,boolean ntm,
            double x,double y,double z,Bake<T> bake) {
        if(raw.length%5!=0 || raw.length>MAX_VERTICES*5) throw new IllegalArgumentException("поток вершин");
        if(stride!=4 && stride!=3) return List.of();
        if(raw.length/5%stride!=0) throw new IllegalArgumentException("неполный примитив");
        for(int i=0;i<raw.length;i++) if(!Float.isFinite(raw[i]) || (i%5>=3 && Math.abs(raw[i])>1000000))
            throw new IllegalArgumentException("недопустимая координата или UV: индекс="+i+", значение="+raw[i]);
        var result=new ArrayList<ModelBox>();
        int at=0;
        while(at<raw.length/5) {
            // В потоке куба шесть граней. Проверяем их настоящую аффинную
            // геометрию, а не предполагаем, что любые 24 вершины — коробка.
            Basis basis=null; int count=stride;
            if(stride==4 && at+24<=raw.length/5) {
                basis=cube(raw,at); if(basis!=null) count=24;
            }
            if(basis==null) basis=surface(raw,at,stride);
            if(basis!=null) {
                float[] data=triangles(raw,at,count,stride,basis);
                var shape=bake.geometry(data,texture,blended && count==24);
                if(ntm) for(var mesh:shape.meshes()) if(!mesh.grouped) mesh.grouped=true;
                shape.append(result,"submitted",basis.matrix(),x,y,z);
            }
            at+=count;
        }
        return result;
    }

    private record Basis(Matrix4f matrix,Matrix4f inverse,boolean cube) {}
    private static Vector3f point(float[] raw,int vertex) {
        int p=vertex*5; return new Vector3f(raw[p],raw[p+1],raw[p+2]);
    }
    private static Basis basis(Vector3f p,Vector3f u,Vector3f v,Vector3f w,boolean cube) {
        var matrix=new Matrix4f().m00(u.x).m01(u.y).m02(u.z).m10(v.x).m11(v.y).m12(v.z)
                .m20(w.x).m21(w.y).m22(w.z).m30(p.x).m31(p.y).m32(p.z);
        if(Math.abs(matrix.determinant())<1e-12) return null;
        return new Basis(matrix,new Matrix4f(matrix).invert(),cube);
    }
    private static Basis cube(float[] raw,int at) {
        var p=point(raw,at); var u=point(raw,at+1).sub(p); var v=point(raw,at+3).sub(p);
        if(new Vector3f(u).cross(v).lengthSquared()<1e-14) return null;
        for(int i=4;i<24;i++) {
            var candidate=basis(p,u,v,point(raw,at+i).sub(p),true);
            if(candidate==null) continue;
            boolean valid=true; int corners=0;
            for(int j=0;j<24;j++) {
                var q=candidate.inverse().transformPosition(point(raw,at+j));
                int corner=0;
                for(int a=0;a<3;a++) {
                    float value=q.get(a),rounded=Math.round(value);
                    if(rounded<0 || rounded>1 || Math.abs(value-rounded)>.001F) { valid=false; break; }
                    corner|=(int)rounded<<a;
                }
                if(!valid) break;
                corners|=1<<corner;
            }
            // Все восемь углов и шесть настоящих граней: наклонный меш
            // или шесть независимых плоскостей не превращаются в полный куб.
            if(valid && corners==255 && sixFaces(raw,at,candidate)) return candidate;
        }
        return null;
    }
    private static boolean sixFaces(float[] raw,int at,Basis basis) {
        int faces=0;
        for(int f=0;f<6;f++) {
            int found=-1;
            for(int a=0;a<3;a++) {
                int side=Math.round(basis.inverse().transformPosition(point(raw,at+f*4)).get(a));
                boolean same=true;
                for(int j=1;j<4;j++) if(Math.round(basis.inverse().transformPosition(point(raw,at+f*4+j)).get(a))!=side) same=false;
                if(same) { found=a*2+side; break; }
            }
            if(found<0 || (faces&(1<<found))!=0) return false;
            faces|=1<<found;
        }
        return faces==63;
    }
    private static Basis surface(float[] raw,int at,int count) {
        var p=point(raw,at); var u=point(raw,at+1).sub(p);
        var v=point(raw,at+count-1).sub(p); var w=new Vector3f(u).cross(v);
        if(w.lengthSquared()<1e-14) return null;
        w.normalize(); return basis(p,u,v,w,false);
    }
    private static float[] triangles(float[] raw,int at,int count,int stride,Basis basis) {
        int[] order=stride==4?new int[]{0,1,2,0,2,3}:new int[]{0,1,2};
        float[] out=new float[count/stride*order.length*5]; int p=0;
        for(int face=0;face<count;face+=stride) for(int vertex:order) {
            int index=at+face+vertex; var point=basis.inverse().transformPosition(point(raw,index));
            for(int a=0;a<3;a++) {
                float value=point.get(a),rounded=Math.round(value);
                // У восстановленного аффинного прямоугольника дробный шум
                // после GPU-переноса не должен создавать новый меш каждый кадр.
                out[p++]=basis.cube() || Math.abs(value-rounded)<.001F?rounded:Math.round(value*10000F)/10000F;
            }
            out[p++]=raw[index*5+3]; out[p++]=raw[index*5+4];
        }
        return out;
    }
}
