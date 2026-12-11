package acup.gunfeel;

import com.hbm.render.loader.GroupObject;
import java.util.Map;

// Нормализация исходных граней выполняется один раз на группу ресурса, а не каждый кадр.
public final class ModelMeshCapture {
    private static final Map<GroupObject, ModelMesh> CACHE = new java.util.WeakHashMap<>();
    private record Key(net.minecraft.resources.Identifier texture,float us,float vs,float uo,float vo,int generation) {}
    private static final Map<GroupObject,Map<Key,ModelSurfaceGeometry>> SURFACES=new java.util.WeakHashMap<>();
    private ModelMeshCapture() {}
    public static synchronized ModelSurfaceGeometry geometry(GroupObject group,net.minecraft.resources.Identifier texture,float us,float vs,float uo,float vo) {
        var key=new Key(texture,us,vs,uo,vo,ModelTextureMask.generation());
        return SURFACES.computeIfAbsent(group,g -> new java.util.HashMap<>()).computeIfAbsent(key,k -> {
            float[] triangles=GroupTriangles.surface(group.quads(true),us,vs,uo,vo);
            var geometry=ModelSurfaceGeometry.bake(triangles,ModelTextureMask.mask(texture));
            for(var mesh:geometry.meshes()) mesh.grouped=true;
            return geometry;
        });
    }

    public static synchronized ModelMesh mesh(GroupObject group) {
        return CACHE.computeIfAbsent(group, g -> {
            float[] bounds = g.bounds(), q = g.quads(true);
            float[] triangles = GroupTriangles.normalized(q, bounds);
            var mesh = ModelMesh.register(new ModelMesh(triangles));
            mesh.grouped = true;
            return mesh;
        });
    }
}
