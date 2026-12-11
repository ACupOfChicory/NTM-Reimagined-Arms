package acup.gunfeel;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

/**
 * The checks' entry on the client (src/checks, never in the jar): the game's port of checks becomes theirs
 * (ClientCheckHooks, through Wiring), and the client's check starts if its run asked for it, as GunFeel did for it.
 */
@Mod(value = "ntmgunfeel", dist = Dist.CLIENT)
public final class CheckModClient {
    public CheckModClient() {
        Wiring.checks(new ClientCheckHooks());
        ClientSmoke.init();
    }
}
