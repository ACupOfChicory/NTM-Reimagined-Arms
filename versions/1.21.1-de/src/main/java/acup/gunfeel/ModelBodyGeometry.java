package acup.gunfeel;

import java.util.List;
import java.util.Map;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;

// 1.21.1's own ModelBodyGeometry (delta's part). 26.2 builds the layers over a mob's body (the breeze's wind, the
// sheep's wool, the slime's shell) from their layer definitions, for the two paths that see only the main model:
// Vanillin's visuals (MixinVanillateModelHit) and the vanilla prepared submit (ModelHitClient.rendered). 1.21.1 has
// neither: the layers are drawn by their RenderLayers inside the entity's frame and taken as drawn (NtmMeshHits,
// MixinLivingModelHits names the fur's and the shell's parts). What is left is the player's skin layers.
public final class ModelBodyGeometry {
    public static final String SHELL_SUFFIX = LayerParts.SHELL;

    private ModelBodyGeometry() {}

    public static ModelPoseCapture.Parts parts(EntityModel<?> model, ResourceLocation texture) {
        var base = ModelTextureMask.parts(texture);
        if (model instanceof net.minecraft.client.model.PlayerModel<?> && SkinLayerGeometry.enabled()) return new ModelPoseCapture.Parts() {
            public List<ModelPart.Cube> cubes(ModelPart part) { return base.cubes(part); }
            public Map<String, ModelPart> children(ModelPart part) { return base.children(part); }
            public ModelCubeGeometry geometry(ModelPart.Cube cube) { return base.geometry(cube); }
            public boolean custom(ModelPart part, String name, com.mojang.blaze3d.vertex.PoseStack pose, List<ModelBox> out, double x, double y, double z) {
                return SkinLayerGeometry.append(part, name, pose, out, x, y, z);
            }
        };
        return base;
    }

    public static void clear() {}
}
