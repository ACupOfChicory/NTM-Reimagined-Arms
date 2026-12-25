package acup.gunfeel;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

/** 1.21.1's entry of the stands on the client (src/dev, never in the jar), as the shared CheckModClient is 26.2's. */
@Mod(value = "ntmgunfeel", dist = Dist.CLIENT)
public final class CheckModClient {
    public CheckModClient() {
        Wiring.checks(new ClientCheckHooks());
        ClientSmoke.init();
    }
}
