package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraftforge.client.ForgeHooksClient;

/** Which pass of the chunk is drawn, as the mods' block renderers ask Forge (BlockQuads). */
@Mixin(value = ForgeHooksClient.class, remap = false)
public interface ForgeHooksClientAccess {
    @Accessor("worldRenderPass")
    static int gunfeel$pass() {
        throw new AssertionError();
    }

    @Accessor("worldRenderPass")
    static void gunfeel$pass(int pass) {
        throw new AssertionError();
    }
}
