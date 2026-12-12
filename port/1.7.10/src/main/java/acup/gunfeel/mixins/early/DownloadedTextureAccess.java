package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.ThreadDownloadImageData;

/** A skin: whether its picture from the net is on the card yet. */
@Mixin(ThreadDownloadImageData.class)
public interface DownloadedTextureAccess {
    @Accessor("textureUploaded")
    boolean gunfeel$uploaded();
}
