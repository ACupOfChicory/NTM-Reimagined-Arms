package acup.gunfeel;

import java.util.Arrays;

/**
 * The vertices a skin layer's mesh draws (3D Skin Layers: quads), gathered and cut into triangles for
 * ModelSurfaceGeometry.bake (x,y,z,u,v; u and v left 0). 26.2's SkinLayerGeometry feeds it from a VertexConsumer.
 */
public final class SkinQuads {
    private float[] xyz=new float[3072];private int used;
    public void add(float x,float y,float z) {
        if(used>=1200000) throw new IllegalArgumentException("Слишком много вершин слоя скина");
        if(used+3>xyz.length) xyz=Arrays.copyOf(xyz,xyz.length*2);
        xyz[used++]=x;xyz[used++]=y;xyz[used++]=z;
    }
    public float[] triangles() {
        if(used%12!=0) throw new IllegalArgumentException("Слой скина выдал неполные квады");
        float[] data=new float[used/12*30];int at=0;
        for(int q=0;q<used;q+=12) for(int v:new int[]{0,1,2,0,2,3}) {
            for(int a=0;a<3;a++) data[at++]=xyz[q+v*3+a];at+=2;
        }
        return data;
    }
}
