package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.TexturedQuad;

/** A cube's faces as drawn: grown, mirrored, with their texture points (its posX1... are the cube before that). */
@Mixin(ModelBox.class)
public interface ModelBoxAccess {
    @Accessor("quadList")
    TexturedQuad[] gunfeel$quads();
}
