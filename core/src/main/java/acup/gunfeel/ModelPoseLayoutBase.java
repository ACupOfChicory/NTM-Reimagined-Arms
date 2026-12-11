package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;

/**
 * A posed model's boxes from its parts' fixed geometry and the transforms the renderer (Flywheel, vanilla) worked out
 * for a frame: the parts' paths, the extra layers' cubes (wool, wind, a slime's shell), which cubes the texture shows and
 * the chain of part matrices. The version gives its cube ({@code C}) and texture ({@code T}) types and their mask: on
 * 26.2 {@code ModelPoseLayout} (ModelPart.Cube, Identifier, ModelTextureMask).
 */
public abstract class ModelPoseLayoutBase<C, T> {
    private final String[] names;
    private final int[] parents;
    private final List<List<C>> cubes;
    private final java.util.Map<C,T> cubeTextures=new java.util.IdentityHashMap<>();
    private final java.util.Map<C,String> cubeSuffixes=new java.util.IdentityHashMap<>();
    private final java.util.Map<T, List<List<C>>> visible = new java.util.HashMap<>();
    private int maskGeneration = -1;

    protected ModelPoseLayoutBase(String[] names, int[] parents, List<List<C>> cubes) {
        this.names = java.util.Arrays.stream(names).map(n -> n.isEmpty() ? "root" : "root/" + n).toArray(String[]::new);
        this.parents = parents.clone(); this.cubes = new ArrayList<>(cubes);
    }

    /** Whether the texture shows the cube (26.2: ModelTextureMask.visible). */
    protected abstract boolean visible(C cube, T texture);

    /** The cube's surface under the texture's mask (26.2: ModelTextureMask.geometry). */
    protected abstract ModelCubeGeometry geometry(C cube, T texture);

    /** The masks' generation: a new one drops the cubes seen through each texture (26.2: ModelTextureMask.generation). */
    protected abstract int maskGeneration();

    /** The most boxes a pose may hold (26.2: ModelPosePayload.MAX_BOXES); past it the pose has none. */
    protected abstract int maxBoxes();

    public void supplement(java.util.Map<String,List<C>> extra,T texture) {
        supplement(extra,texture,"");
    }

    public void supplement(java.util.Map<String,List<C>> extra,T texture,String suffix) {
        String[] paths=new String[names.length];
        for(int i=0;i<names.length;i++) {
            paths[i]=parents[i]<0?"root":paths[parents[i]]+"/"+names[i].substring(names[i].lastIndexOf('/')+1);
            var added=extra.get(paths[i]);
            if(added==null || added.isEmpty()) continue;
            var combined=new ArrayList<>(cubes.get(i)); combined.addAll(added);
            for(var cube:added) { cubeTextures.put(cube,texture); cubeSuffixes.put(cube,suffix); }
            cubes.set(i,List.copyOf(combined));
        }
        visible.clear();
    }

    public List<ModelBox> boxes(Matrix4f root, float[] transforms, boolean[] draw, T texture) {
        int n = names.length;
        if (n > 2048 || parents.length != n || cubes.size() != n || transforms.length != n * 9 || draw.length != n) return List.of();
        if (maskGeneration != maskGeneration()) { visible.clear(); maskGeneration = maskGeneration(); }
        var drawnCubes = texture == null ? cubes : visible.computeIfAbsent(texture,
                t -> cubes.stream().map(part -> part.stream().filter(c -> visible(c, cubeTextures.getOrDefault(c,t))).toList()).toList());
        Matrix4f[] matrices = new Matrix4f[n];
        List<ModelBox> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (parents[i] >= i || parents[i] < -1) return List.of();
            int k = i * 9;
            Matrix4f m = new Matrix4f(parents[i] < 0 ? root : matrices[parents[i]])
                    .translate(transforms[k] / 16, transforms[k + 1] / 16, transforms[k + 2] / 16)
                    .rotateZYX(transforms[k + 5], transforms[k + 4], transforms[k + 3])
                    .scale(transforms[k + 6], transforms[k + 7], transforms[k + 8]);
            matrices[i] = m;
            if (!draw[i]) continue;
            String name = names[i];
            if (name.length() > ModelBox.MAX_PART_NAME) return List.of();
            for (var cube : drawnCubes.get(i)) {
                geometry(cube,cubeTextures.getOrDefault(cube,texture)).append(out,name+cubeSuffixes.getOrDefault(cube,""),m,0,0,0);
                if (out.size() > maxBoxes()) return List.of();
            }
        }
        return out;
    }
}
