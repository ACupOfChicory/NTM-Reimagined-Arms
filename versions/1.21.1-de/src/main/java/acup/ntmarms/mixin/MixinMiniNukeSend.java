package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.handler.threading.TargetPoint;
import com.hbm.packet.PacketWire;
import com.hbm.packet.threading.ThreadedPayload;
import com.hbm.packet.toclient.MukePayload;

import acup.ntmarms.nuke.MiniNukeCloud;

// Server: NTM's muke packet (the particles of every small nuclear blast) not sent; the cloud of NTM's bombs spawned in
// its place (MiniNukeCloud), where a player would see it. Any other packet goes out untouched. Not applied: NTM's muke
// particles stay. Its blast's ground laid waste either way (MiniNukeCloud.waste): every small nuclear blast sends it,
// each by a way of its own (the Fat Mine its own blast, the shells NTM's ExplosionNukeSmall).
@Mixin(value = PacketWire.class, remap = false)
public abstract class MixinMiniNukeSend {
    @Inject(method = "sendToAllAround(Lcom/hbm/packet/threading/ThreadedPayload;Lcom/hbm/handler/threading/TargetPoint;)V",
            at = @At("HEAD"), cancellable = true)
    private static void ntmarms$muke(ThreadedPayload payload, TargetPoint tp, CallbackInfo ci) {
        if (!(payload instanceof MukePayload) || tp == null || tp.level() == null || MiniNukeCloud.passing()) return;
        MukePayloadAccess m = (MukePayloadAccess) (Object) payload;
        MiniNukeCloud.waste(tp.level(), m.ntmarms$x(), m.ntmarms$y(), m.ntmarms$z(), m.ntmarms$tinytot());
        if (!MiniNukeCloud.on()) return;
        if (MiniNukeCloud.fromMuke(tp.level(), m.ntmarms$x(), m.ntmarms$y(), m.ntmarms$z(), m.ntmarms$tinytot(), m.ntmarms$balefire())) ci.cancel();
    }
}
