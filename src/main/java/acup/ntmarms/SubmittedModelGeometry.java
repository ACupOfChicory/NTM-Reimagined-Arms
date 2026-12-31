package acup.ntmarms;

import com.mojang.blaze3d.PrimitiveTopology;
import com.hbm.interfaces.injected.BufferBuilderExtension;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;

// Общий выход CustomGeometryRenderer: читаем те же вершины, которые получает
// игра, не вызывая рендер или анимацию второй раз. Названия модов не нужны.
//
// The game's buffer behind it keeps its own fast ways: the eleven-number vertex goes to it whole, and NTM's bulk
// writes (BufferBuilderExtension: a group's whole mesh in one call, a block of vertices) go to it when it is NTM's
// buffer (Fast). Hidden behind a plain VertexConsumer, every vertex of an NTM suit went through six calls here and six
// there: with ten bots in a suit that was most of what the hitboxes cost a frame. What is read off is what was before,
// to the bit: the place and the texture point of each vertex as NTM works them out for its slow way. In front of any
// other buffer it is the plain VertexConsumer it was, and NTM sends it its slow way as before.
class SubmittedModelGeometry implements VertexConsumer {
    private static final int MAX_VERTICES=SubmittedShapes.MAX_VERTICES, MAX_SHAPES=2048;
    private record Key(Identifier texture,boolean shell,int generation,float[] data) {
        @Override public int hashCode() {
            return 31*(31*(31*java.util.Objects.hashCode(texture)+(shell?1:0))+generation)+Arrays.hashCode(data);
        }
        @Override public boolean equals(Object value) {
            return value instanceof Key key && shell==key.shell && generation==key.generation
                    && java.util.Objects.equals(texture,key.texture) && Arrays.equals(data,key.data);
        }
    }
    private static final Map<Key,ModelSurfaceGeometry> CACHE=new java.util.LinkedHashMap<>(128,.75F,true);
    private final VertexConsumer delegate;
    private float[] vertices=new float[120];
    private int count;
    private boolean overflow;
    boolean ignored;

    SubmittedModelGeometry(VertexConsumer delegate) { this.delegate=delegate; }
    /** the buffer to read a draw off: one with NTM's fast ways in front of NTM's buffer, a plain one in front of any other */
    static SubmittedModelGeometry of(VertexConsumer delegate) {
        return delegate instanceof BufferBuilderExtension fast?new Fast(delegate,fast):new SubmittedModelGeometry(delegate);
    }
    static void clear() { CACHE.clear(); }
    void ignore() { ignored=true; count=0; }

    final void record(float x,float y,float z,float u,float v) {
        if(ignored) return;
        if(count>=MAX_VERTICES) { overflow=true; return; }
        if((count+1)*5>vertices.length) vertices=Arrays.copyOf(vertices,Math.min(MAX_VERTICES*5,vertices.length*2));
        int p=count++*5; vertices[p]=x; vertices[p+1]=y; vertices[p+2]=z; vertices[p+3]=u; vertices[p+4]=v;
    }

    @Override public VertexConsumer addVertex(float x,float y,float z) {
        delegate.addVertex(x,y,z);
        if(ignored) return delegate;
        if(count>=MAX_VERTICES) { overflow=true; return this; }
        if((count+1)*5>vertices.length) vertices=Arrays.copyOf(vertices,Math.min(MAX_VERTICES*5,vertices.length*2));
        int p=count++*5; vertices[p]=x; vertices[p+1]=y; vertices[p+2]=z;
        vertices[p+3]=vertices[p+4]=0;
        return this;
    }
    @Override public void addVertex(float x,float y,float z,int color,float u,float v,int overlay,int light,float nx,float ny,float nz) {
        delegate.addVertex(x,y,z,color,u,v,overlay,light,nx,ny,nz);
        record(x,y,z,u,v);
    }
    @Override public VertexConsumer setUv(float u,float v) {
        delegate.setUv(u,v);
        if(count>0 && !overflow && !ignored) { vertices[count*5-2]=u; vertices[count*5-1]=v; }
        return this;
    }
    @Override public VertexConsumer setColor(int r,int g,int b,int a) { delegate.setColor(r,g,b,a); return this; }
    @Override public VertexConsumer setColor(int value) { delegate.setColor(value); return this; }
    @Override public VertexConsumer setUv1(int u,int v) { delegate.setUv1(u,v); return this; }
    @Override public VertexConsumer setUv2(int u,int v) { delegate.setUv2(u,v); return this; }
    @Override public VertexConsumer setNormal(float x,float y,float z) { delegate.setNormal(x,y,z); return this; }
    //? if >=26 {
    @Override public VertexConsumer setLineWidth(float width) { delegate.setLineWidth(width); return this; }
    //?}

    /** in front of NTM's buffer: NTM's bulk writes go on to it, and what they write is read off as the slow way reads it */
    static final class Fast extends SubmittedModelGeometry implements BufferBuilderExtension {
        private final BufferBuilderExtension fast;
        private final Vector3f scratch=new Vector3f();
        Fast(VertexConsumer delegate,BufferBuilderExtension fast) { super(delegate); this.fast=fast; }
        // false (the buffer declined) sends NTM its slow way, through the calls above
        @Override public boolean hbm$putPart(float[] src,int stride,int vertexCount,PoseStack.Pose pose,int color,int overlay,int light,
                float uScale,float vScale,float uOff,float vOff) {
            //? if >=26 {
            if(!fast.hbm$putPart(src,stride,vertexCount,pose,color,overlay,light,uScale,vScale,uOff,vOff)) return false;
            //?} else {
            /*if(!KeptParts.keep(fast,src,stride,vertexCount,pose,color,overlay,light,uScale,vScale,uOff,vOff)
                    && !fast.hbm$putPart(src,stride,vertexCount,pose,color,overlay,light,uScale,vScale,uOff,vOff)) return false;
            *///?}
            if(!ignored) for(int i=0,at=0;i<vertexCount;i++,at+=stride) {
                // GroupObject's slow way: the place by the pose, the texture point scaled and moved
                pose.pose().transformPosition(src[at],src[at+1],src[at+2],scratch);
                record(scratch.x,scratch.y,scratch.z,src[at+3]*uScale+uOff,src[at+4]*vScale+vOff);
            }
            return true;
        }
        @Override public boolean hbm$beginBlock(int vertexCount) { return fast.hbm$beginBlock(vertexCount); }
        @Override public void hbm$blockVertex(float x,float y,float z,int color,float u,float v,int overlay,int light,float nx,float ny,float nz) {
            fast.hbm$blockVertex(x,y,z,color,u,v,overlay,light,nx,ny,nz);
            record(x,y,z,u,v);
        }
        @Override public boolean hbm$beginColorBlock(int vertexCount) { return fast.hbm$beginColorBlock(vertexCount); }
        @Override public void hbm$colorVertex(float x,float y,float z,int color) {
            fast.hbm$colorVertex(x,y,z,color);
            record(x,y,z,0,0);
        }
        @Override public boolean hbm$positionColor(float x,float y,float z,int color) {
            if(!fast.hbm$positionColor(x,y,z,color)) return false;
            record(x,y,z,0,0);
            return true;
        }
        @Override public void hbm$endBlock() { fast.hbm$endBlock(); }
        // a tracer's ribbon, light and not a mob's shape: the buffer's own
        @Override public void hbm$ribbon(float hx,float hy,float hz,float tx,float ty,float tz,int headColor,int tailColor,
                float headWidth,float tailWidth,int light) {
            fast.hbm$ribbon(hx,hy,hz,tx,ty,tz,headColor,tailColor,headWidth,tailWidth,light);
        }
    }

    // ntm: the geometry is NTM's own (its renderer is NTM's): its pieces are outlined on their own (ModelMesh.grouped)
    List<ModelBox> boxes(PrimitiveTopology topology,Identifier texture,boolean blended,boolean ntm,double x,double y,double z) {
        if(overflow) throw new IllegalArgumentException("слишком много вершин custom geometry");
        return capture(recorded(),topology,texture,blended,ntm,x,y,z);
    }
    /** what is read off so far: x, y, z, u, v a vertex */
    float[] recorded() { return Arrays.copyOf(vertices,count*5); }

    // Отдельная функция принимает настоящий поток вершин и пригодна для
    // проверки разными моделями, включая не использующие ModelPart.
    static List<ModelBox> capture(float[] raw,PrimitiveTopology topology,Identifier texture,boolean blended,
            double x,double y,double z) {
        return capture(raw,topology,texture,blended,false,x,y,z);
    }
    static List<ModelBox> capture(float[] raw,PrimitiveTopology topology,Identifier texture,boolean blended,boolean ntm,
            double x,double y,double z) {
        // the shapes in the stream: core SubmittedShapes; the baked ones are kept here by texture
        int stride=topology==PrimitiveTopology.QUADS?4:topology==PrimitiveTopology.TRIANGLES?3:0;
        return SubmittedShapes.capture(raw,stride,texture,blended,ntm,x,y,z,SubmittedModelGeometry::geometry);
    }

    private static ModelSurfaceGeometry geometry(float[] raw,Identifier texture,boolean shell) {
        var key=new Key(texture,shell,ModelTextureMask.generation(),raw);
        var geometry=CACHE.get(key);
        if(geometry==null) {
            if(CACHE.size()>=MAX_SHAPES) CACHE.remove(CACHE.keySet().iterator().next());
            geometry=ModelSurfaceGeometry.bake(raw,shell?null:ModelTextureMask.mask(texture));
            CACHE.put(key,geometry);
        }
        return geometry;
    }
}
