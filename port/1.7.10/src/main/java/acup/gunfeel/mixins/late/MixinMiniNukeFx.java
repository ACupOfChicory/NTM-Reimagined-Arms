package acup.gunfeel.mixins.late;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.main.ModEventHandlerClient;
import com.hbm.render.entity.effect.RenderTorex;

import acup.gunfeel.nuke.MiniNukeCloud;
import net.minecraft.entity.Entity;

// Client: a small nuclear blast's cloud (MiniNukeCloud) without a bomb's screen flash; its sound and its shake go with
// the simulation it does not run (MixinMiniNukeTorex). The sky's flash stays. Not applied: a bomb's flash with each
// small blast.
@Mixin(value = RenderTorex.class, remap = false)
public abstract class MixinMiniNukeFx {
    @Redirect(method = "doRender", remap = true, at = @At(value = "FIELD", opcode = Opcodes.PUTSTATIC,
            target = "Lcom/hbm/main/ModEventHandlerClient;flashTimestamp:J", remap = false))
    private void gunfeel$flash(long now, Entity entity, double x, double y, double z, float yaw, float partial) {
        if (!(entity instanceof EntityNukeTorex torex) || !MiniNukeCloud.mini(torex)) ModEventHandlerClient.flashTimestamp = now;
    }
}
