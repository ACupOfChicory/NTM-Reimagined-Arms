package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.packet.toclient.MukePayload;

// NTM's muke packet's fields (package-private), read when MixinMiniNukeSend takes the packet over
@Mixin(value = MukePayload.class, remap = false)
public interface MukePayloadAccess {
    @Accessor("x")
    double ntmarms$x();

    @Accessor("y")
    double ntmarms$y();

    @Accessor("z")
    double ntmarms$z();

    @Accessor("tinytot")
    boolean ntmarms$tinytot();

    @Accessor("balefire")
    boolean ntmarms$balefire();
}
