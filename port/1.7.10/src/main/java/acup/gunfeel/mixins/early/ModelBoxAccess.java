package acup.gunfeel.mixins.early;

// The faces of a model's box, which 1.7.10 keeps only to make its display list (DrawCapture).

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.TexturedQuad;

@Mixin(ModelBox.class)
public interface ModelBoxAccess {
    @Accessor("quadList")
    TexturedQuad[] gunfeel$quads();
}
