package acup.gunfeel.mixins.early;

import java.nio.FloatBuffer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.ActiveRenderInfo;

/** The world's matrices as the game read them back after setting its camera. */
@Mixin(ActiveRenderInfo.class)
public interface ActiveRenderInfoAccess {
    @Accessor("modelview")
    static FloatBuffer gunfeel$modelview() {
        throw new AssertionError();
    }

    @Accessor("projection")
    static FloatBuffer gunfeel$projection() {
        throw new AssertionError();
    }
}
