package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4fc;

// Неизменная поверхность куба: прозрачные пиксели вырезаются один раз, до анимации.
public record ModelCubeGeometry(float[] bounds, List<ModelMesh> meshes, boolean visible) {
    /** where a face's three corners (0, 1 and 3: x, y, z, u, v) start in the faces' array */
    static final int CORNERS=15;

    /** the bounds before any vertex */
    static float[] none() {
        return new float[]{Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
    }

    /** the bounds with one more vertex */
    static void grow(float[] bounds,float x,float y,float z) {
        bounds[0]=Math.min(bounds[0],x); bounds[3]=Math.max(bounds[3],x);
        bounds[1]=Math.min(bounds[1],y); bounds[4]=Math.max(bounds[4],y);
        bounds[2]=Math.min(bounds[2],z); bounds[5]=Math.max(bounds[5],z);
    }

    /** it has a surface (or nothing of it is seen) */
    static boolean surfaced(float[] bounds) {
        return MeshModelPose.hasSurface(bounds[3]-bounds[0], bounds[4]-bounds[1], bounds[5]-bounds[2]);
    }

    /** the cube without a mask, or without a surface */
    static ModelCubeGeometry plain(float[] bounds) {
        return new ModelCubeGeometry(bounds, List.of(), surfaced(bounds));
    }

    /** a cube with a surface under a mask: f's faces, CORNERS floats each */
    static ModelCubeGeometry bake(float[] bounds, float[] f, MaskAlpha mask) {
        for(int axis=0;axis<3;axis++) if(bounds[axis]==bounds[axis+3]) return plane(f,bounds,mask,axis);
        List<Float> triangles = new ArrayList<>();
        boolean solid = true;
        int faces=0;
        for(int o=0;o<f.length;o+=CORNERS) {
            float ux=f[o+5]-f[o], uy=f[o+6]-f[o+1], uz=f[o+7]-f[o+2];
            float vx=f[o+10]-f[o], vy=f[o+11]-f[o+1], vz=f[o+12]-f[o+2];
            if (Math.abs(uy*vz-uz*vy)+Math.abs(uz*vx-ux*vz)+Math.abs(ux*vy-uy*vx)<1e-8) continue;
            faces++;
            int ns=Math.max(1,Math.round(Math.max(Math.abs(f[o+8]-f[o+3])*mask.width(),Math.abs(f[o+9]-f[o+4])*mask.height())));
            int nt=Math.max(1,Math.round(Math.max(Math.abs(f[o+13]-f[o+3])*mask.width(),Math.abs(f[o+14]-f[o+4])*mask.height())));
            boolean[][] pixels=new boolean[nt][ns];
            for(int t=0;t<nt;t++) for(int s=0;s<ns;s++) {
                float fs=(s+.5F)/ns, ft=(t+.5F)/nt;
                pixels[t][s]=mask.pixel(f[o+3]+fs*(f[o+8]-f[o+3])+ft*(f[o+13]-f[o+3]),f[o+4]+fs*(f[o+9]-f[o+4])+ft*(f[o+14]-f[o+4]));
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
                    float[] p={f[o]+ss[corner]*ux+tt[corner]*vx,f[o+1]+ss[corner]*uy+tt[corner]*vy,f[o+2]+ss[corner]*uz+tt[corner]*vz};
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
    private static ModelCubeGeometry plane(float[] f,float[] bounds,MaskAlpha mask,int axis) {
        int a=(axis+1)%3,b=(axis+2)%3;
        List<float[]> faces=new ArrayList<>();
        int ns=1,nt=1;
        for(int o=0;o<f.length;o+=CORNERS) {
            float[] p={f[o],f[o+1],f[o+2]};
            float[] u={f[o+5]-p[0],f[o+6]-p[1],f[o+7]-p[2]};
            float[] w={f[o+10]-p[0],f[o+11]-p[1],f[o+12]-p[2]};
            float det=u[a]*w[b]-u[b]*w[a];
            if(Math.abs(det)<1e-8) continue;
            float us=f[o+8]-f[o+3],vs=f[o+9]-f[o+4],ut=f[o+13]-f[o+3],vt=f[o+14]-f[o+4];
            faces.add(new float[]{p[a],p[b],u[a],u[b],w[a],w[b],det,f[o+3],f[o+4],us,vs,ut,vt});
            int s=Math.max(1,Math.round(Math.max(Math.abs(us)*mask.width(),Math.abs(vs)*mask.height())));
            int t=Math.max(1,Math.round(Math.max(Math.abs(ut)*mask.width(),Math.abs(vt)*mask.height())));
            ns=Math.max(ns,u[a]!=0?s:t); nt=Math.max(nt,u[b]!=0?s:t);
        }
        boolean[][] pixels=new boolean[nt][ns];
        boolean solid=true;
        for(int y=0;y<nt;y++) for(int x=0;x<ns;x++) {
            float pa=bounds[a]+(x+.5F)/ns*(bounds[a+3]-bounds[a]);
            float pb=bounds[b]+(y+.5F)/nt*(bounds[b+3]-bounds[b]);
            for(var g:faces) {
                float da=pa-g[0],db=pb-g[1];
                float s=(da*g[5]-db*g[4])/g[6],t=(g[2]*db-g[3]*da)/g[6];
                pixels[y][x]|=mask.pixel(g[7]+s*g[9]+t*g[11],g[8]+s*g[10]+t*g[12]);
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
