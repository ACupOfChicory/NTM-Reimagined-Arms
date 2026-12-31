package acup.ntmarms.mixin.mc;

import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ModelPart.class)
public interface ModelPartAccess {
    @Accessor("cubes")
    List<ModelPart.Cube> ntmarms$cubes();

    @Accessor("children")
    Map<String, ModelPart> ntmarms$children();
}
