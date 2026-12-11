package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;

// Неизменная геометрия Flywheel отделена от уже рассчитанных им анимационных трансформаций.
// Пути частей, слои и цепочка матриц — в core ModelPoseLayoutBase; здесь кубы, текстуры и маска 26.2.
public final class ModelPoseLayout extends ModelPoseLayoutBase<ModelPart.Cube, Identifier> {
    public ModelPoseLayout(ModelPart[] parts, String[] names, int[] parents) {
        super(names, parents, captured(parts));
    }
    // Перегрузка для проверки без Mixin и без окна.
    public ModelPoseLayout(String[] names, int[] parents, List<List<ModelPart.Cube>> cubes) {
        super(names, parents, cubes);
    }
    private static List<List<ModelPart.Cube>> captured(ModelPart[] parts) {
        List<List<ModelPart.Cube>> cubes = new ArrayList<>(parts.length);
        for (var part : parts) cubes.add(List.copyOf(ModelPoseCapture.ACCESS.cubes(part)));
        return cubes;
    }
    @Override protected boolean visible(ModelPart.Cube cube, Identifier texture) { return ModelTextureMask.visible(cube, texture); }
    @Override protected ModelCubeGeometry geometry(ModelPart.Cube cube, Identifier texture) { return ModelTextureMask.geometry(cube, texture); }
    @Override protected int maskGeneration() { return ModelTextureMask.generation(); }
    @Override protected int maxBoxes() { return ModelPosePayload.MAX_BOXES; }
}
