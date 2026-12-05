package acup.gunfeel;

import java.util.*;

// On the worker: triangles, cells and exact faces, with the version's transforms kept behind Access.
final class MachineCells {
    record Pos(int x,int y,int z) {}
    record BlockQuads(Pos pos,List<ShapeFill.Quad> quads) {}
    interface Bits extends ShapeSampler.Cells {
        boolean contains(int x,int y,int z);
        default ShapeSampler.Cells sampler(){return this;}
    }
    interface Access extends ShapeFill.Pixels {
        boolean glass(MeshTex tex);
        boolean window(Object sprite,float[] uv);
        int[] turn(int x,int z);
        boolean overlaps(ModelSurfaceBase.Face face,int x,int y,int z);
        ModelSurfaceBase.Face local(ModelSurfaceBase.Face face,int x,int y,int z);
        String key(int x,int y,int z);
    }
    // Packed positions only where every coordinate fits; elsewhere equality retains all three ints.
    static Object key(int x,int y,int z) {
        long packed=PosLong.block(x,y,z);
        return PosLong.blockX(packed)==x && PosLong.blockY(packed)==y && PosLong.blockZ(packed)==z
                ? Long.valueOf(packed) : new Pos(x,y,z);
    }
    // window: the sprite of a block model's face whose clear pixels may be a window (looked into on the worker)
    private record Triangle(double[] p,float[] uv,ShapeSampler.Shown shown,java.util.function.Supplier<ModelSurfaceBase.Face> face,Object window) {
        Triangle(double[] p,float[] uv,ShapeSampler.Shown shown,java.util.function.Supplier<ModelSurfaceBase.Face> face){this(p,uv,shown,face,null);}
    }
    final List<Triangle> triangles=new ArrayList<>();
    final Pos core;
    final List<Pos> blocks;
    final boolean rendered;
    final Bits bits;
    final Access access;
    final List<? extends MeshTri> drawn;
    final List<BlockQuads> blockQuads;
    final Map<String,long[]> out;
    MachineCells(Pos core,List<Pos> blocks,boolean rendered,Bits bits,Access access,List<? extends MeshTri> drawn,List<BlockQuads> blockQuads,Map<String,long[]> out) {
        this.core=core;this.blocks=blocks;this.rendered=rendered;this.bits=bits;this.access=access;this.drawn=drawn;this.blockQuads=blockQuads;this.out=out;
    }
    // Plain classes, not lambdas, for what a frame's piece makes: a lambda's first call links it there (over a
    // millisecond in a client that has taken no machine yet).
    // a triangle the renderer drew: a window (MachineGlass) is a face of its own and fills no cells
    private record TriShown(MeshTri tri,Access access) implements ShapeSampler.Shown {
        public boolean at(float u,float v){return !access.glass(tri.tex()) && tri.tex().opaque(u,v);}
    }
    private record TriFace(MeshTri tri,Access access) implements java.util.function.Supplier<ModelSurfaceBase.Face> {
        public ModelSurfaceBase.Face get(){return FaceMasks.surface(tri.p(),tri.uv(),tri.tex(),access.glass(tri.tex()));}
    }
    private record SpriteShown(Object sprite,Access access) implements ShapeSampler.Shown {
        public boolean at(float u,float v){return access.opaque(sprite,u,v);}
    }
    private record QuadFace(double[] p,float[] uv,Object sprite,Access access) implements java.util.function.Supplier<ModelSurfaceBase.Face> {
        public ModelSurfaceBase.Face get(){return access.surface(p,new float[]{uv[0],uv[2],uv[4]},new float[]{uv[1],uv[3],uv[5]},sprite,false);}
    }
    // the triangles of one face of a block's model
    private void quad(Pos pos,ShapeFill.Quad quad) {
        for(int k=0;k<2;k++) {
            int[] corners=k==0?new int[]{0,1,2}:new int[]{0,2,3};
            double[] p=new double[9];float[] uv=new float[6];
            for(int i=0;i<3;i++) {
                p[i*3]=pos.x()+(double)quad.p()[corners[i]*3];p[i*3+1]=pos.y()+(double)quad.p()[corners[i]*3+1];p[i*3+2]=pos.z()+(double)quad.p()[corners[i]*3+2];
                uv[i*2]=quad.u()[corners[i]];uv[i*2+1]=quad.v()[corners[i]];
            }
            var sprite=quad.sprite();
            triangles.add(new Triangle(p,uv,new SpriteShown(sprite,access),new QuadFace(p,uv,sprite,access),sprite));
        }
    }
    // on the worker: the cells the triangles cover, the faces, each block turned to face north
    void cells() {
        // what the renderer drew comes first, then the blocks' models. A window (MachineGlass) is a face of its own
        // and fills no cells: the cells are what the casing holds
        for(var tri:drawn)triangles.add(new Triangle(tri.p(),tri.uv(),new TriShown(tri,access),new TriFace(tri,access)));
        for(var b:blockQuads)for(var q:b.quads())quad(b.pos(),q);
        List<ModelSurfaceBase.Face> surfaces=new ArrayList<>();
        long tf=0,ts=0,c0=System.nanoTime();
        for(var tri:triangles) {
            long a=System.nanoTime();
            surfaces.add(tri.face().get());
            long b=System.nanoTime();tf+=b-a;
            // the machine's window baked into its block model (the chemical plant's): a glass face, no cells
            if(tri.window()!=null && access.window(tri.window(),tri.uv())) {
                float[] uv=tri.uv();
                surfaces.add(access.surface(tri.p(),new float[]{uv[0],uv[2],uv[4]},new float[]{uv[1],uv[3],uv[5]},tri.window(),true));
            }
            long c=System.nanoTime();
            new ShapeSampler.Sample(tri.p(),tri.shown(),tri.uv(),bits.sampler(),core.x(),core.y(),core.z()).step(Long.MAX_VALUE);
            ts+=System.nanoTime()-c;
        }
        long c1=System.nanoTime();
        // the faces by the blocks their bounds reach: a big machine has thousands of blocks and faces
        Map<Object,List<ModelSurfaceBase.Face>> near=new java.util.HashMap<>();
        if(rendered)for(var face:surfaces) {
            double[] p=face.p();int[] lo=new int[3],hi=new int[3];
            for(int a=0;a<3;a++){double min=Math.min(p[a],Math.min(p[a+3],p[a+6])),max=Math.max(p[a],Math.max(p[a+3],p[a+6]));lo[a]=(int)Math.floor(min-1e-3);hi[a]=(int)Math.floor(max+1e-3);}
            for(int x=lo[0];x<=hi[0];x++)for(int y=lo[1];y<=hi[1];y++)for(int z=lo[2];z<=hi[2];z++) {
                Object at=key(x,y,z);
                if(bits.contains(x,y,z))near.computeIfAbsent(at,k->new ArrayList<>()).add(face);
            }
        }
        for(var pos:blocks) {
            var world=bits.at(pos.x(),pos.y(),pos.z());if(world==null)continue;
            long[] north=new long[65];
            for(int x=0;x<16;x++)for(int z=0;z<16;z++) {
                int[] n=access.turn(x,z);
                for(int y=0;y<16;y++)if(ShapeCells.cell(world,x,y,z)) {
                    int at=n[0]+16*(y+16*n[1]);north[at>>6]|=1L<<(at&63);
                }
            }
            if(rendered) {
                List<ModelSurfaceBase.Face> local=new ArrayList<>();
                for(var face:near.getOrDefault(key(pos.x(),pos.y(),pos.z()),List.of()))if(access.overlaps(face,pos.x(),pos.y(),pos.z())){var cut=ModelSurfaceBase.crop(access.local(face,pos.x(),pos.y(),pos.z()));if(cut!=null)local.add(cut);}
                north=ModelSurfaceBase.attach(north,local);
            }
            out.put(access.key(pos.x()-core.x(),pos.y()-core.y(),pos.z()-core.z()),north);
        }
        FaceMasks.clear();
        ModLog.LOGGER.debug("Machine cells of {} triangles: faces {} ms, sample {} ms, blocks {} ms",triangles.size(),tf/1_000_000,ts/1_000_000,(System.nanoTime()-c1)/1_000_000);
    }
}
